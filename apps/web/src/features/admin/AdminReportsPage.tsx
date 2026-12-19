import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useId, useState } from 'react';
import { Link } from 'react-router';
import { ApiError } from '../../shared/api/client';
import { useSlowStart } from '../../shared/api/useSlowStart';
import { LoadingPanel, MessagePanel } from '../../shared/ui/StatePanel';
import controls from '../../shared/ui/controls.module.css';
import { useAccessToken } from '../auth/useAccessToken';
import { AdminShell, NotAdministrator } from './AdminShell';
import { closeReport, listReports } from './reportsApi';
import type { AdminReport, ReportStatus, ReportType } from './reportsApi';
import styles from './AdminReportsPage.module.css';

const LIST_KEY = 'admin-reports';

const FILTERS: { value: ReportStatus | 'ALL'; label: string }[] = [
  { value: 'OPEN', label: 'Open' },
  { value: 'RESOLVED', label: 'Resolved' },
  { value: 'DISMISSED', label: 'Dismissed' },
  { value: 'ALL', label: 'All' },
];

const STATUS_LABEL: Record<ReportStatus, string> = { OPEN: 'Open', RESOLVED: 'Resolved', DISMISSED: 'Dismissed' };

const TYPE_LABEL: Record<ReportType, string> = {
  INCORRECT_AVAILABILITY: 'Availability is wrong',
  INCORRECT_PHARMACY_INFORMATION: 'Pharmacy information is wrong',
};

const dateFormat = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' });

export function AdminReportsPage() {
  return (
    <AdminShell
      title="Review reports"
      lede="Customers report availability or pharmacy details that look wrong. A report never changes anything by itself."
      path="/admin/reports"
      signInTitle="Sign in to review reports"
    >
      <ReportList />
    </AdminShell>
  );
}

function ReportList() {
  const getToken = useAccessToken();
  const [filter, setFilter] = useState<ReportStatus | 'ALL'>('OPEN');
  const [page, setPage] = useState(0);
  const filterId = useId();

  const query = useQuery({
    queryKey: [LIST_KEY, filter, page],
    queryFn: async ({ signal }) => listReports(await getToken(), filter === 'ALL' ? null : filter, page, signal),
  });
  const isSlow = useSlowStart(query.isPending);

  function chooseFilter(value: ReportStatus | 'ALL') {
    setFilter(value);
    setPage(0);
  }

  if (query.error instanceof ApiError && query.error.status === 403) {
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
          onChange={(event) => chooseFilter(event.target.value as ReportStatus | 'ALL')}
        >
          {FILTERS.map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </select>
      </div>

      {query.isPending && <LoadingPanel isSlow={isSlow} what="reports" />}
      {query.isError && (
        <MessagePanel tone="error" title="The reports could not be loaded" onRetry={() => void query.refetch()}>
          <p>Check your connection and try again.</p>
        </MessagePanel>
      )}
      {query.data && query.data.content.length === 0 && (
        <MessagePanel title={filter === 'OPEN' ? 'No open reports.' : 'No reports to show.'} />
      )}
      {query.data && query.data.content.length > 0 && (
        <ul className={styles.list}>
          {query.data.content.map((report) => (
            <li key={report.id}>
              <ReportItem report={report} getToken={getToken} />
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

function errorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 409) {
      return 'This report has already been closed by someone else. The list has been refreshed.';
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

function ReportItem({ report, getToken }: { report: AdminReport; getToken: () => Promise<string> }) {
  const queryClient = useQueryClient();
  const titleId = useId();
  const decision = useMutation({
    mutationFn: async (outcome: 'resolve' | 'dismiss') => closeReport(await getToken(), report.id, outcome),
    // Reload even after a failure: a conflict means the list on screen is out of date.
    onSettled: () => queryClient.invalidateQueries({ queryKey: [LIST_KEY] }),
  });

  const pharmacy = report.pharmacyName ?? 'Unknown pharmacy';
  const name = <span className="visually-hidden"> {pharmacy}</span>;
  const medicine = [report.medicineName, report.strength, report.dosageForm].filter(Boolean).join(', ');
  const busy = decision.isPending;

  return (
    <article className={styles.item} aria-labelledby={titleId}>
      <h2 id={titleId} className={styles.name}>
        {pharmacy}
      </h2>
      <span className={styles.badge}>{STATUS_LABEL[report.status]}</span>
      <div className={styles.facts}>
        <p className={styles.type}>{TYPE_LABEL[report.reportType]}</p>
        {medicine && <p>{medicine}</p>}
        <p className={styles.description}>{report.description}</p>
        <p className={styles.meta}>
          Reported {dateFormat.format(new Date(report.createdAt))}
          {report.resolvedAt && ` - Closed ${dateFormat.format(new Date(report.resolvedAt))}`}
        </p>
      </div>
      <Link to={`/pharmacies/${report.pharmacyId}`} className={styles.link}>
        View pharmacy page{name}
      </Link>

      {decision.isError && (
        <p className={styles.error} role="alert">
          {errorMessage(decision.error)}
        </p>
      )}

      {report.status === 'OPEN' && (
        <div className={styles.actions}>
          <button type="button" className={controls.primary} disabled={busy} onClick={() => decision.mutate('resolve')}>
            Mark resolved{name}
          </button>
          <button type="button" className={controls.secondary} disabled={busy} onClick={() => decision.mutate('dismiss')}>
            Dismiss{name}
          </button>
        </div>
      )}
    </article>
  );
}
