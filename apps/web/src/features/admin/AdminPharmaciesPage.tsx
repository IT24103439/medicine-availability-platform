import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useId, useState } from 'react';
import type { FormEvent } from 'react';
import { ApiError } from '../../shared/api/client';
import { useSlowStart } from '../../shared/api/useSlowStart';
import { LoadingPanel, MessagePanel } from '../../shared/ui/StatePanel';
import controls from '../../shared/ui/controls.module.css';
import { useAccessToken } from '../auth/useAccessToken';
import {
  REASON_MAX_LENGTH,
  REASON_MIN_LENGTH,
  approvePharmacy,
  listPharmacies,
  rejectPharmacy,
  suspendPharmacy,
} from './adminApi';
import type { AdminPharmacy, ReviewStatus } from './adminApi';
import { AdminShell, NotAdministrator } from './AdminShell';
import styles from './AdminPharmaciesPage.module.css';

const LIST_KEY = 'admin-pharmacies';

const FILTERS: { value: ReviewStatus | 'ALL'; label: string }[] = [
  { value: 'PENDING', label: 'Pending' },
  { value: 'APPROVED', label: 'Approved' },
  { value: 'REJECTED', label: 'Rejected' },
  { value: 'SUSPENDED', label: 'Suspended' },
  { value: 'ALL', label: 'All' },
];

const dateFormat = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' });

export function AdminPharmaciesPage() {
  return (
    <AdminShell
      title="Review pharmacies"
      lede="Approve registrations before they appear in search, and suspend a pharmacy when needed."
      path="/admin/pharmacies"
      signInTitle="Sign in to review pharmacies"
    >
      <ReviewList />
    </AdminShell>
  );
}

function ReviewList() {
  const getToken = useAccessToken();
  const [filter, setFilter] = useState<ReviewStatus | 'ALL'>('PENDING');
  const [page, setPage] = useState(0);
  const filterId = useId();

  const query = useQuery({
    queryKey: [LIST_KEY, filter, page],
    queryFn: async ({ signal }) => listPharmacies(await getToken(), filter === 'ALL' ? null : filter, page, signal),
  });
  const isSlow = useSlowStart(query.isPending);

  function chooseFilter(value: ReviewStatus | 'ALL') {
    setFilter(value);
    setPage(0);
  }

  const forbidden = query.error instanceof ApiError && query.error.status === 403;
  if (forbidden) {
    return <NotAdministrator />;
  }

  return (
    <>
      <div className={styles.filter}>
        <label className={controls.fieldLabel} htmlFor={filterId}>
          Show
        </label>
        <select
          id={filterId}
          className={controls.input}
          value={filter}
          onChange={(event) => chooseFilter(event.target.value as ReviewStatus | 'ALL')}
        >
          {FILTERS.map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </select>
      </div>

      {query.isPending && <LoadingPanel isSlow={isSlow} what="pharmacies" />}
      {query.isError && (
        <MessagePanel tone="error" title="The pharmacies could not be loaded" onRetry={() => void query.refetch()}>
          <p>Check your connection and try again.</p>
        </MessagePanel>
      )}
      {query.data && query.data.content.length === 0 && (
        <MessagePanel title={filter === 'PENDING' ? 'No pharmacies are waiting for review.' : 'No pharmacies to show.'} />
      )}
      {query.data && query.data.content.length > 0 && (
        <ul className={styles.list}>
          {query.data.content.map((pharmacy) => (
            <li key={pharmacy.id}>
              <PharmacyReview pharmacy={pharmacy} getToken={getToken} />
            </li>
          ))}
        </ul>
      )}
      {query.data && query.data.totalPages > 1 && (
        <div className={styles.pager}>
          <button type="button" className={controls.secondary} disabled={page === 0} onClick={() => setPage(page - 1)}>
            Previous page
          </button>
          <span>
            Page {page + 1} of {query.data.totalPages}
          </span>
          <button
            type="button"
            className={controls.secondary}
            disabled={page + 1 >= query.data.totalPages}
            onClick={() => setPage(page + 1)}
          >
            Next page
          </button>
        </div>
      )}
    </>
  );
}

const STATUS_LABEL: Record<ReviewStatus, string> = {
  PENDING: 'Pending',
  APPROVED: 'Approved',
  REJECTED: 'Rejected',
  SUSPENDED: 'Suspended',
};

function errorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 409) {
      return 'This pharmacy was changed by someone else, so the decision was not applied. The list has been refreshed.';
    }
    if (error.status === 403) {
      return 'Your account no longer has administrator access.';
    }
    if (error.isTemporary) {
      return 'The service could not be reached. Check your connection and try again.';
    }
  }
  return 'The decision could not be saved. Please try again.';
}

function PharmacyReview({ pharmacy, getToken }: { pharmacy: AdminPharmacy; getToken: () => Promise<string> }) {
  const queryClient = useQueryClient();
  const id = useId();
  const [rejecting, setRejecting] = useState(false);
  const [reason, setReason] = useState('');
  const [reasonError, setReasonError] = useState<string | null>(null);
  const titleId = `${id}-title`;

  const decision = useMutation({
    mutationFn: async (action: 'approve' | 'suspend' | { reject: string }) => {
      const token = await getToken();
      if (action === 'approve') {
        return approvePharmacy(token, pharmacy.id);
      }
      if (action === 'suspend') {
        return suspendPharmacy(token, pharmacy.id);
      }
      return rejectPharmacy(token, pharmacy.id, action.reject);
    },
    // Reload even after a failure: a conflict means the list on screen is out of date.
    onSettled: () => queryClient.invalidateQueries({ queryKey: [LIST_KEY] }),
  });

  function submitRejection(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const trimmed = reason.trim();
    if (trimmed.length < REASON_MIN_LENGTH) {
      setReasonError(`Give a reason of at least ${REASON_MIN_LENGTH} characters.`);
      return;
    }
    setReasonError(null);
    decision.mutate({ reject: trimmed });
  }

  const name = <span className="visually-hidden"> {pharmacy.name}</span>;
  const busy = decision.isPending;
  const town = [pharmacy.localityName, pharmacy.districtName].filter(Boolean).join(', ');

  return (
    <article className={styles.item} aria-labelledby={titleId}>
      <h2 id={titleId} className={styles.name}>
        {pharmacy.name}
      </h2>
      <span className={styles.badge}>{STATUS_LABEL[pharmacy.status]}</span>
      <div className={styles.facts}>
        {town && <p>{town}</p>}
        <p>{pharmacy.address}</p>
        {pharmacy.phone && <p>{pharmacy.phone}</p>}
        <p className={styles.meta}>Registered {dateFormat.format(new Date(pharmacy.createdAt))}</p>
      </div>
      {pharmacy.status === 'REJECTED' && pharmacy.rejectionReason && (
        <p className={styles.reason}>
          <strong>Reason given: </strong>
          {pharmacy.rejectionReason}
        </p>
      )}

      {decision.isError && (
        <p className={styles.error} role="alert">
          {errorMessage(decision.error)}
        </p>
      )}

      {rejecting ? (
        <form className={styles.reasonForm} onSubmit={submitRejection} noValidate>
          <div className={controls.field}>
            <label className={controls.fieldLabel} htmlFor={`${id}-reason`}>
              Reason for rejecting{name}
            </label>
            <textarea
              id={`${id}-reason`}
              className={controls.input}
              rows={3}
              maxLength={REASON_MAX_LENGTH}
              value={reason}
              onChange={(event) => setReason(event.target.value)}
              aria-invalid={reasonError ? true : undefined}
            />
            {reasonError && <p className={controls.fieldError}>{reasonError}</p>}
          </div>
          <div className={styles.actions}>
            <button type="submit" className={controls.primary} disabled={busy}>
              Send rejection{name}
            </button>
            <button type="button" className={controls.secondary} disabled={busy} onClick={() => setRejecting(false)}>
              Cancel{name}
            </button>
          </div>
        </form>
      ) : (
        <div className={styles.actions}>
          {pharmacy.status === 'PENDING' && (
            <>
              <button type="button" className={controls.primary} disabled={busy} onClick={() => decision.mutate('approve')}>
                Approve{name}
              </button>
              <button type="button" className={controls.secondary} disabled={busy} onClick={() => setRejecting(true)}>
                Reject{name}
              </button>
            </>
          )}
          {pharmacy.status === 'APPROVED' && (
            <button type="button" className={controls.secondary} disabled={busy} onClick={() => decision.mutate('suspend')}>
              Suspend{name}
            </button>
          )}
          {pharmacy.status === 'SUSPENDED' && (
            <button type="button" className={controls.primary} disabled={busy} onClick={() => decision.mutate('approve')}>
              Reinstate{name}
            </button>
          )}
          {pharmacy.status === 'REJECTED' && (
            <button type="button" className={controls.secondary} disabled={busy} onClick={() => decision.mutate('approve')}>
              Approve on appeal{name}
            </button>
          )}
        </div>
      )}
    </article>
  );
}
