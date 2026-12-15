import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useId, useState } from 'react';
import type { FormEvent } from 'react';
import { Link } from 'react-router';
import { ApiError } from '../../shared/api/client';
import { useSlowStart } from '../../shared/api/useSlowStart';
import { Freshness } from '../../shared/ui/Freshness';
import { LoadingPanel, MessagePanel } from '../../shared/ui/StatePanel';
import { StatusLabel } from '../../shared/ui/StatusLabel';
import controls from '../../shared/ui/controls.module.css';
import { useAccessToken } from '../auth/useAccessToken';
import { useAuth } from '../auth/useAuth';
import { confirmStatus, listMyMedicines, searchCatalogue, setStatus, stopListing } from './availabilityApi';
import type { CatalogueMedicine, ListedMedicine, StatedStatus } from './availabilityApi';
import styles from './MyMedicinesPage.module.css';

const PATH = '/my-pharmacy/medicines';
const LIST_KEY = 'my-medicines';

const STATED_WORD: Record<StatedStatus, string> = { AVAILABLE: 'available', UNAVAILABLE: 'not available' };

export function MyMedicinesPage() {
  useEffect(() => {
    document.title = 'My medicines | Medicine Availability Finder';
  }, []);

  return (
    <>
      <section className={styles.band} aria-labelledby="my-medicines-heading">
        <div className={styles.bandInner}>
          <h1 id="my-medicines-heading" className={styles.heading}>
            My medicines
          </h1>
          <p className={styles.lede}>
            Tell customers what you have. An entry that is not confirmed for a while shows to customers as unknown.
          </p>
        </div>
      </section>
      <div className={styles.body}>
        <Content />
      </div>
    </>
  );
}

function Content() {
  const { status, signIn } = useAuth();

  if (status === 'unavailable') {
    return (
      <MessagePanel title="Pharmacy sign-in is not available yet">
        <p>Managing medicines opens when sign-in is set up for this site.</p>
      </MessagePanel>
    );
  }
  if (status === 'loading') {
    return <LoadingPanel isSlow={false} what="your sign-in" />;
  }
  if (status === 'signedOut') {
    return (
      <MessagePanel title="Sign in to manage your medicines">
        <button type="button" className={controls.primary} onClick={() => void signIn(PATH)}>
          Sign in to continue
        </button>
      </MessagePanel>
    );
  }
  return <Medicines />;
}

function Medicines() {
  const getToken = useAccessToken();
  const [page, setPage] = useState(0);

  const query = useQuery({
    queryKey: [LIST_KEY, page],
    queryFn: async ({ signal }) => listMyMedicines(await getToken(), page, signal),
  });
  const isSlow = useSlowStart(query.isPending);

  const error = query.error;
  if (error instanceof ApiError && error.status === 404) {
    return (
      <MessagePanel title="You have not registered a pharmacy">
        <Link to="/my-pharmacy">Go to my pharmacy</Link>
      </MessagePanel>
    );
  }
  if (error instanceof ApiError && error.status === 409) {
    return (
      <MessagePanel title="Your pharmacy is not approved">
        <p>You can list medicines once an administrator has approved your pharmacy.</p>
        <Link to="/my-pharmacy">Go to my pharmacy</Link>
      </MessagePanel>
    );
  }
  if (error instanceof ApiError && error.status === 403) {
    return (
      <MessagePanel title="This page is for pharmacy staff">
        <p>Administrator accounts do not manage a pharmacy.</p>
      </MessagePanel>
    );
  }

  return (
    <>
      <AddMedicine getToken={getToken} />
      <section aria-labelledby="listed-heading" className={styles.section}>
        <h2 id="listed-heading" className={styles.sectionTitle}>
          Your medicines
        </h2>
        {query.isPending && <LoadingPanel isSlow={isSlow} what="your medicines" />}
        {query.isError && (
          <MessagePanel tone="error" title="Your medicines could not be loaded" onRetry={() => void query.refetch()}>
            <p>Check your connection and try again.</p>
          </MessagePanel>
        )}
        {query.data && query.data.content.length === 0 && <MessagePanel title="You have not listed any medicines yet." />}
        {query.data && query.data.content.length > 0 && (
          <ul className={styles.list}>
            {query.data.content.map((medicine) => (
              <li key={medicine.medicineId}>
                <ListedItem medicine={medicine} getToken={getToken} />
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
      </section>
    </>
  );
}

function errorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 404 && error.code === 'AVAILABILITY_NOT_FOUND') {
      return 'This medicine is no longer on your list. The list has been refreshed.';
    }
    if (error.status === 404) {
      return 'This medicine is no longer in the catalogue.';
    }
    if (error.status === 409 || error.status === 403) {
      return 'Your pharmacy can no longer change its medicines. Reload the page to see why.';
    }
    if (error.isTemporary) {
      return 'The service could not be reached. Check your connection and try again.';
    }
  }
  return 'The change could not be saved. Please try again.';
}

function details(medicine: { genericName: string | null; strength: string | null; dosageForm: string | null }) {
  return [medicine.genericName, medicine.strength, medicine.dosageForm].filter(Boolean).join(', ');
}

function ListedItem({ medicine, getToken }: { medicine: ListedMedicine; getToken: () => Promise<string> }) {
  const queryClient = useQueryClient();
  const titleId = useId();
  const other: StatedStatus = medicine.status === 'AVAILABLE' ? 'UNAVAILABLE' : 'AVAILABLE';

  const change = useMutation({
    mutationFn: async (action: 'confirm' | 'switch' | 'remove') => {
      const token = await getToken();
      if (action === 'confirm') {
        return confirmStatus(token, medicine.medicineId);
      }
      if (action === 'switch') {
        return setStatus(token, medicine.medicineId, other);
      }
      return stopListing(token, medicine.medicineId);
    },
    // Reload even after a failure: a refusal means the list on screen is out of date.
    onSettled: () => queryClient.invalidateQueries({ queryKey: [LIST_KEY] }),
  });

  const name = <span className="visually-hidden"> {medicine.medicineName}</span>;
  const busy = change.isPending;
  const rest = details(medicine);

  return (
    <article className={styles.item} aria-labelledby={titleId}>
      <h3 id={titleId} className={styles.name}>
        {medicine.medicineName}
      </h3>
      {rest && <p className={styles.meta}>{rest}</p>}
      <div className={styles.status}>
        <StatusLabel status={medicine.publicStatus} />
        <Freshness status={medicine.publicStatus} lastConfirmedAt={medicine.lastConfirmedAt} />
      </div>
      {medicine.publicStatus === 'UNKNOWN' && (
        <p className={styles.notice}>
          Customers see this as unknown. You last stated it was {STATED_WORD[medicine.status]}; confirm it to show it again.
        </p>
      )}
      {!medicine.medicineActive && (
        <p className={styles.notice}>This medicine was removed from the catalogue, so customers no longer see it.</p>
      )}

      {change.isError && (
        <p className={styles.error} role="alert">
          {errorMessage(change.error)}
        </p>
      )}

      <div className={styles.actions}>
        <button type="button" className={controls.primary} disabled={busy} onClick={() => change.mutate('confirm')}>
          Confirm still {STATED_WORD[medicine.status]}
          {name}
        </button>
        <button type="button" className={controls.secondary} disabled={busy} onClick={() => change.mutate('switch')}>
          Mark {STATED_WORD[other]}
          {name}
        </button>
        <button type="button" className={controls.secondary} disabled={busy} onClick={() => change.mutate('remove')}>
          Remove{name}
        </button>
      </div>
    </article>
  );
}

function AddMedicine({ getToken }: { getToken: () => Promise<string> }) {
  const [term, setTerm] = useState('');
  const [searched, setSearched] = useState<string | null>(null);
  const searchId = useId();

  const results = useQuery({
    queryKey: ['catalogue-search', searched],
    queryFn: async ({ signal }) => searchCatalogue(await getToken(), searched ?? '', signal),
    enabled: searched !== null,
  });

  function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSearched(term.trim());
  }

  return (
    <section aria-labelledby="add-heading" className={styles.section}>
      <h2 id="add-heading" className={styles.sectionTitle}>
        Add a medicine
      </h2>
      <form className={styles.search} role="search" onSubmit={search}>
        <div className={controls.field}>
          <label className={controls.fieldLabel} htmlFor={searchId}>
            Find a medicine to add
          </label>
          <input
            id={searchId}
            type="search"
            className={controls.input}
            value={term}
            maxLength={100}
            onChange={(event) => setTerm(event.target.value)}
          />
        </div>
        <button type="submit" className={controls.secondary}>
          Search medicines
        </button>
      </form>
      {results.isFetching && <LoadingPanel isSlow={false} what="medicines" />}
      {results.isError && (
        <MessagePanel tone="error" title="The catalogue could not be searched" onRetry={() => void results.refetch()}>
          <p>Check your connection and try again.</p>
        </MessagePanel>
      )}
      {results.data && !results.isFetching && results.data.content.length === 0 && (
        <MessagePanel title="No medicines match that search." />
      )}
      {results.data && !results.isFetching && results.data.content.length > 0 && (
        <ul className={styles.results} aria-label="Search results">
          {results.data.content.map((medicine) => (
            <li key={medicine.id}>
              <Candidate medicine={medicine} getToken={getToken} />
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

function Candidate({ medicine, getToken }: { medicine: CatalogueMedicine; getToken: () => Promise<string> }) {
  const queryClient = useQueryClient();
  const add = useMutation({
    mutationFn: async (status: StatedStatus) => setStatus(await getToken(), medicine.id, status),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: [LIST_KEY] }),
  });
  const name = <span className="visually-hidden"> {medicine.name}</span>;
  const rest = details(medicine);

  return (
    <div className={styles.candidate}>
      <div>
        <p className={styles.name}>{medicine.name}</p>
        {rest && <p className={styles.meta}>{rest}</p>}
      </div>
      {add.isError && (
        <p className={styles.error} role="alert">
          {errorMessage(add.error)}
        </p>
      )}
      {add.isSuccess && <p className={styles.meta}>Listed.</p>}
      <div className={styles.actions}>
        <button type="button" className={controls.secondary} disabled={add.isPending} onClick={() => add.mutate('AVAILABLE')}>
          Mark available{name}
        </button>
        <button type="button" className={controls.secondary} disabled={add.isPending} onClick={() => add.mutate('UNAVAILABLE')}>
          Mark not available{name}
        </button>
      </div>
    </div>
  );
}
