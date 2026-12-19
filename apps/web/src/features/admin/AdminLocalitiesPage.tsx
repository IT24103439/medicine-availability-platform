import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useId, useState } from 'react';
import type { FormEvent } from 'react';
import { ApiError } from '../../shared/api/client';
import { useSlowStart } from '../../shared/api/useSlowStart';
import { DISTRICTS } from '../../shared/data/districts';
import { LoadingPanel, MessagePanel } from '../../shared/ui/StatePanel';
import controls from '../../shared/ui/controls.module.css';
import { useAccessToken } from '../auth/useAccessToken';
import { AdminShell, NotAdministrator } from './AdminShell';
import { LOCALITY_NAME_MAX_LENGTH, createLocality, listLocalities, renameLocality } from './localitiesApi';
import type { Locality } from './localitiesApi';
import styles from './AdminLocalitiesPage.module.css';

const LIST_KEY = 'admin-localities';

export function AdminLocalitiesPage() {
  return (
    <AdminShell
      title="Localities"
      lede="The towns and cities that pharmacies can be registered in. A locality can be renamed but not removed, because pharmacies refer to it."
      path="/admin/localities"
      signInTitle="Sign in to manage localities"
    >
      <Localities />
    </AdminShell>
  );
}

function Localities() {
  const getToken = useAccessToken();
  const [district, setDistrict] = useState('');
  const [page, setPage] = useState(0);
  const [adding, setAdding] = useState(false);
  const [editingId, setEditingId] = useState<number | null>(null);
  const districtId = useId();

  const query = useQuery({
    queryKey: [LIST_KEY, district, page],
    queryFn: async ({ signal }) => listLocalities(await getToken(), district, page, signal),
  });
  const isSlow = useSlowStart(query.isPending);

  function chooseDistrict(value: string) {
    setDistrict(value);
    setPage(0);
  }

  if (query.error instanceof ApiError && query.error.status === 403) {
    return <NotAdministrator />;
  }

  return (
    <>
      {adding ? (
        <LocalityForm
          label="Add a locality"
          submitLabel="Add locality"
          getToken={getToken}
          onDone={() => setAdding(false)}
          onCancel={() => setAdding(false)}
        />
      ) : (
        <div>
          <button type="button" className={controls.primary} onClick={() => setAdding(true)}>
            Add a locality
          </button>
        </div>
      )}

      <div className={styles.tools}>
        <div className={controls.field}>
          <label className={controls.fieldLabel} htmlFor={districtId}>
            District
          </label>
          <select
            id={districtId}
            className={controls.input}
            value={district}
            onChange={(event) => chooseDistrict(event.target.value)}
          >
            <option value="">All districts</option>
            {DISTRICTS.map((name) => (
              <option key={name} value={name}>
                {name}
              </option>
            ))}
          </select>
        </div>
      </div>

      {query.isPending && <LoadingPanel isSlow={isSlow} what="localities" />}
      {query.isError && (
        <MessagePanel tone="error" title="The localities could not be loaded" onRetry={() => void query.refetch()}>
          <p>Check your connection and try again.</p>
        </MessagePanel>
      )}
      {query.data && query.data.content.length === 0 && <MessagePanel title="No localities to show." />}
      {query.data && query.data.content.length > 0 && (
        <ul className={styles.list}>
          {query.data.content.map((locality) => (
            <li key={locality.id}>
              <LocalityItem
                locality={locality}
                getToken={getToken}
                editing={editingId === locality.id}
                onEdit={() => setEditingId(locality.id)}
                onStopEditing={() => setEditingId(null)}
              />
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
      return 'This district already has a locality with that name.';
    }
    if (error.status === 404) {
      return 'This locality no longer exists. The list has been refreshed.';
    }
    if (error.status === 403) {
      return 'Your account no longer has administrator access.';
    }
    if (error.status === 400 && error.fieldErrors[0]) {
      return error.fieldErrors[0].message;
    }
    if (error.isTemporary) {
      return 'The service could not be reached. Check your connection and try again.';
    }
  }
  return 'The locality could not be saved. Please try again.';
}

function LocalityItem({
  locality,
  getToken,
  editing,
  onEdit,
  onStopEditing,
}: {
  locality: Locality;
  getToken: () => Promise<string>;
  editing: boolean;
  onEdit: () => void;
  onStopEditing: () => void;
}) {
  const titleId = useId();
  return (
    <article className={styles.item} aria-labelledby={titleId}>
      <h2 id={titleId} className={styles.name}>
        {locality.name}
      </h2>
      <p>{locality.districtName}</p>
      {editing ? (
        <LocalityForm
          label={`Rename ${locality.name}`}
          submitLabel="Save name"
          existing={locality}
          getToken={getToken}
          onDone={onStopEditing}
          onCancel={onStopEditing}
        />
      ) : (
        <div className={styles.actions}>
          <button type="button" className={controls.secondary} onClick={onEdit}>
            Rename<span className="visually-hidden"> {locality.name}</span>
          </button>
        </div>
      )}
    </article>
  );
}

/** Adds a locality, or renames one when {@code existing} is given. The district of a locality never changes. */
function LocalityForm({
  label,
  submitLabel,
  existing,
  getToken,
  onDone,
  onCancel,
}: {
  label: string;
  submitLabel: string;
  existing?: Locality;
  getToken: () => Promise<string>;
  onDone: () => void;
  onCancel: () => void;
}) {
  const queryClient = useQueryClient();
  const id = useId();
  const [district, setDistrict] = useState('');
  const [name, setName] = useState(existing?.name ?? '');
  const [districtError, setDistrictError] = useState<string | null>(null);
  const [nameError, setNameError] = useState<string | null>(null);

  const save = useMutation({
    mutationFn: async (trimmedName: string) => {
      const token = await getToken();
      return existing ? renameLocality(token, existing.id, trimmedName) : createLocality(token, district, trimmedName);
    },
    onSuccess: onDone,
    // Reload even after a failure: a missing or changed entry means the list on screen is out of date.
    onSettled: () => queryClient.invalidateQueries({ queryKey: [LIST_KEY] }),
  });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const trimmedName = name.trim();
    const missingDistrict = !existing && !district;
    setDistrictError(missingDistrict ? 'Choose the district.' : null);
    setNameError(trimmedName ? null : 'Enter the locality name.');
    if (missingDistrict || !trimmedName) {
      return;
    }
    save.mutate(trimmedName);
  }

  return (
    <form className={styles.form} aria-label={label} onSubmit={submit} noValidate>
      {!existing && (
        <div className={controls.field}>
          <label className={controls.fieldLabel} htmlFor={`${id}-district`}>
            District
          </label>
          <select
            id={`${id}-district`}
            className={controls.input}
            value={district}
            onChange={(event) => setDistrict(event.target.value)}
            aria-invalid={districtError ? true : undefined}
          >
            <option value="">Choose a district</option>
            {DISTRICTS.map((option) => (
              <option key={option} value={option}>
                {option}
              </option>
            ))}
          </select>
          {districtError && <p className={controls.fieldError}>{districtError}</p>}
        </div>
      )}
      <div className={controls.field}>
        <label className={controls.fieldLabel} htmlFor={`${id}-name`}>
          Name
        </label>
        <input
          id={`${id}-name`}
          className={controls.input}
          value={name}
          maxLength={LOCALITY_NAME_MAX_LENGTH}
          onChange={(event) => setName(event.target.value)}
          aria-invalid={nameError ? true : undefined}
        />
        {nameError && <p className={controls.fieldError}>{nameError}</p>}
      </div>

      {save.isError && (
        <p className={styles.error} role="alert">
          {errorMessage(save.error)}
        </p>
      )}

      <div className={styles.actions}>
        <button type="submit" className={controls.primary} disabled={save.isPending}>
          {submitLabel}
        </button>
        <button type="button" className={controls.secondary} disabled={save.isPending} onClick={onCancel}>
          Cancel
        </button>
      </div>
    </form>
  );
}
