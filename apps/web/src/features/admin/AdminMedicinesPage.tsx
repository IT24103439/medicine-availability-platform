import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useId, useState } from 'react';
import type { FormEvent } from 'react';
import { ApiError } from '../../shared/api/client';
import { useSlowStart } from '../../shared/api/useSlowStart';
import { LoadingPanel, MessagePanel } from '../../shared/ui/StatePanel';
import controls from '../../shared/ui/controls.module.css';
import { useAccessToken } from '../auth/useAccessToken';
import { AdminShell, NotAdministrator } from './AdminShell';
import {
  FORM_MAX_LENGTH,
  NAME_MAX_LENGTH,
  STRENGTH_MAX_LENGTH,
  createMedicine,
  listMedicines,
  setMedicineActive,
  updateMedicine,
} from './medicinesApi';
import type { Medicine, MedicineInput } from './medicinesApi';
import styles from './AdminMedicinesPage.module.css';

const LIST_KEY = 'admin-medicines';
const GENERIC_MAX_LENGTH = NAME_MAX_LENGTH;

type Filter = 'ACTIVE' | 'INACTIVE' | 'ALL';

const FILTERS: { value: Filter; label: string; active: boolean | null }[] = [
  { value: 'ACTIVE', label: 'Active', active: true },
  { value: 'INACTIVE', label: 'Inactive', active: false },
  { value: 'ALL', label: 'All', active: null },
];

export function AdminMedicinesPage() {
  return (
    <AdminShell
      title="Medicine catalogue"
      lede="Pharmacies choose from this list. Deactivate a medicine to hide it without losing any pharmacy's listing."
      path="/admin/medicines"
      signInTitle="Sign in to manage the catalogue"
    >
      <Catalogue />
    </AdminShell>
  );
}

function Catalogue() {
  const getToken = useAccessToken();
  const [filter, setFilter] = useState<Filter>('ACTIVE');
  const [term, setTerm] = useState('');
  const [searched, setSearched] = useState('');
  const [page, setPage] = useState(0);
  const [adding, setAdding] = useState(false);
  const [editingId, setEditingId] = useState<string | null>(null);
  const filterId = useId();
  const searchId = useId();

  const active = FILTERS.find((option) => option.value === filter)?.active ?? null;
  const query = useQuery({
    queryKey: [LIST_KEY, searched, filter, page],
    queryFn: async ({ signal }) => listMedicines(await getToken(), searched, active, page, signal),
  });
  const isSlow = useSlowStart(query.isPending);

  function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSearched(term.trim());
    setPage(0);
  }

  function chooseFilter(value: Filter) {
    setFilter(value);
    setPage(0);
  }

  if (query.error instanceof ApiError && query.error.status === 403) {
    return <NotAdministrator />;
  }

  return (
    <>
      {adding ? (
        <MedicineForm
          label="Add a medicine"
          submitLabel="Add medicine"
          getToken={getToken}
          onDone={() => setAdding(false)}
          onCancel={() => setAdding(false)}
        />
      ) : (
        <div>
          <button type="button" className={controls.primary} onClick={() => setAdding(true)}>
            Add a medicine
          </button>
        </div>
      )}

      <div className={styles.tools}>
        <form className={styles.search} role="search" onSubmit={search}>
          <div className={controls.field}>
            <label className={controls.fieldLabel} htmlFor={searchId}>
              Search the catalogue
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
            Search
          </button>
        </form>
        <div className={controls.field}>
          <label className={controls.fieldLabel} htmlFor={filterId}>
            Show
          </label>
          <select
            id={filterId}
            className={controls.input}
            value={filter}
            onChange={(event) => chooseFilter(event.target.value as Filter)}
          >
            {FILTERS.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </select>
        </div>
      </div>

      {query.isPending && <LoadingPanel isSlow={isSlow} what="medicines" />}
      {query.isError && (
        <MessagePanel tone="error" title="The medicines could not be loaded" onRetry={() => void query.refetch()}>
          <p>Check your connection and try again.</p>
        </MessagePanel>
      )}
      {query.data && query.data.content.length === 0 && <MessagePanel title="No medicines to show." />}
      {query.data && query.data.content.length > 0 && (
        <ul className={styles.list}>
          {query.data.content.map((medicine) => (
            <li key={medicine.id}>
              <MedicineItem
                medicine={medicine}
                getToken={getToken}
                editing={editingId === medicine.id}
                onEdit={() => setEditingId(medicine.id)}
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
      return 'This medicine is already in the catalogue with the same strength and form.';
    }
    if (error.status === 404) {
      return 'This medicine no longer exists. The list has been refreshed.';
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
  return 'The medicine could not be saved. Please try again.';
}

function MedicineItem({
  medicine,
  getToken,
  editing,
  onEdit,
  onStopEditing,
}: {
  medicine: Medicine;
  getToken: () => Promise<string>;
  editing: boolean;
  onEdit: () => void;
  onStopEditing: () => void;
}) {
  const queryClient = useQueryClient();
  const titleId = useId();
  const toggle = useMutation({
    mutationFn: async () => setMedicineActive(await getToken(), medicine.id, !medicine.active),
    onSettled: () => queryClient.invalidateQueries({ queryKey: [LIST_KEY] }),
  });

  const name = <span className="visually-hidden"> {medicine.name}</span>;
  const details = [medicine.strength, medicine.dosageForm].filter(Boolean).join(', ');

  return (
    <article className={styles.item} aria-labelledby={titleId}>
      <h2 id={titleId} className={styles.name}>
        {medicine.name}
      </h2>
      {!medicine.active && <span className={styles.badge}>Inactive</span>}
      <div className={styles.facts}>
        {medicine.genericName && <p>{medicine.genericName}</p>}
        {details && <p>{details}</p>}
      </div>

      {toggle.isError && (
        <p className={styles.error} role="alert">
          {errorMessage(toggle.error)}
        </p>
      )}

      {editing ? (
        <MedicineForm
          label={`Edit ${medicine.name}`}
          submitLabel="Save changes"
          existing={medicine}
          getToken={getToken}
          onDone={onStopEditing}
          onCancel={onStopEditing}
        />
      ) : (
        <div className={styles.actions}>
          <button type="button" className={controls.secondary} onClick={onEdit}>
            Edit{name}
          </button>
          <button type="button" className={controls.secondary} disabled={toggle.isPending} onClick={() => toggle.mutate()}>
            {medicine.active ? 'Deactivate' : 'Activate'}
            {name}
          </button>
        </div>
      )}
    </article>
  );
}

function MedicineForm({
  label,
  submitLabel,
  existing,
  getToken,
  onDone,
  onCancel,
}: {
  label: string;
  submitLabel: string;
  existing?: Medicine;
  getToken: () => Promise<string>;
  onDone: () => void;
  onCancel: () => void;
}) {
  const queryClient = useQueryClient();
  const id = useId();
  const [name, setName] = useState(existing?.name ?? '');
  const [genericName, setGenericName] = useState(existing?.genericName ?? '');
  const [strength, setStrength] = useState(existing?.strength ?? '');
  const [dosageForm, setDosageForm] = useState(existing?.dosageForm ?? '');
  const [nameError, setNameError] = useState<string | null>(null);

  const save = useMutation({
    mutationFn: async (input: MedicineInput) => {
      const token = await getToken();
      return existing ? updateMedicine(token, existing.id, input) : createMedicine(token, input);
    },
    onSuccess: onDone,
    // Reload even after a failure: a missing or changed entry means the list on screen is out of date.
    onSettled: () => queryClient.invalidateQueries({ queryKey: [LIST_KEY] }),
  });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const trimmedName = name.trim();
    if (!trimmedName) {
      setNameError('Enter the medicine name.');
      return;
    }
    setNameError(null);
    const input: MedicineInput = { name: trimmedName };
    if (genericName.trim()) input.genericName = genericName.trim();
    if (strength.trim()) input.strength = strength.trim();
    if (dosageForm.trim()) input.dosageForm = dosageForm.trim();
    save.mutate(input);
  }

  return (
    <form className={styles.form} aria-label={label} onSubmit={submit} noValidate>
      <div className={controls.field}>
        <label className={controls.fieldLabel} htmlFor={`${id}-name`}>
          Name
        </label>
        <input
          id={`${id}-name`}
          className={controls.input}
          value={name}
          maxLength={NAME_MAX_LENGTH}
          onChange={(event) => setName(event.target.value)}
          aria-invalid={nameError ? true : undefined}
        />
        {nameError && <p className={controls.fieldError}>{nameError}</p>}
      </div>
      <div className={controls.field}>
        <label className={controls.fieldLabel} htmlFor={`${id}-generic`}>
          Generic name (optional)
        </label>
        <input
          id={`${id}-generic`}
          className={controls.input}
          value={genericName}
          maxLength={GENERIC_MAX_LENGTH}
          onChange={(event) => setGenericName(event.target.value)}
        />
      </div>
      <div className={controls.field}>
        <label className={controls.fieldLabel} htmlFor={`${id}-strength`}>
          Strength (optional)
        </label>
        <input
          id={`${id}-strength`}
          className={controls.input}
          value={strength}
          maxLength={STRENGTH_MAX_LENGTH}
          onChange={(event) => setStrength(event.target.value)}
        />
      </div>
      <div className={controls.field}>
        <label className={controls.fieldLabel} htmlFor={`${id}-form`}>
          Dosage form (optional)
        </label>
        <input
          id={`${id}-form`}
          className={controls.input}
          value={dosageForm}
          maxLength={FORM_MAX_LENGTH}
          onChange={(event) => setDosageForm(event.target.value)}
        />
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
