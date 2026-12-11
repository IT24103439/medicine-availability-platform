import { useMutation } from '@tanstack/react-query';
import { useId, useState } from 'react';
import type { FormEvent } from 'react';
import { ApiError } from '../../shared/api/client';
import controls from '../../shared/ui/controls.module.css';
import { DESCRIPTION_MAX_LENGTH, DESCRIPTION_MIN_LENGTH, submitReport } from './reportApi';
import type { ReportType } from './reportApi';
import styles from './ReportForm.module.css';

export interface ReportMedicine {
  id: string;
  label: string;
}

interface ReportFormProps {
  pharmacyId: string;
  medicine: ReportMedicine | null;
  onClearMedicine: () => void;
}

function submitErrorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 429) {
      return 'Too many reports have been sent from this connection. Please try again later.';
    }
    if (error.status === 404) {
      return 'This pharmacy is no longer listed, so the report could not be sent.';
    }
    if (error.isTemporary) {
      return 'The service could not be reached. Check your connection and send the report again.';
    }
  }
  return 'The report could not be sent. Please try again.';
}

export function ReportForm({ pharmacyId, medicine, onClearMedicine }: ReportFormProps) {
  const id = useId();
  const [chosenType, setChosenType] = useState<ReportType>('INCORRECT_AVAILABILITY');
  const [description, setDescription] = useState('');
  const [descriptionError, setDescriptionError] = useState<string | null>(null);
  const mutation = useMutation({ mutationFn: submitReport });
  // Picking a medicine from the list always means its availability is in question.
  const reportType: ReportType = medicine ? 'INCORRECT_AVAILABILITY' : chosenType;

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const trimmed = description.trim();
    if (trimmed.length < DESCRIPTION_MIN_LENGTH) {
      setDescriptionError(`Describe the problem in at least ${DESCRIPTION_MIN_LENGTH} characters.`);
      return;
    }
    setDescriptionError(null);
    mutation.mutate({
      pharmacyId,
      medicineId: reportType === 'INCORRECT_AVAILABILITY' ? (medicine?.id ?? null) : null,
      reportType,
      description: trimmed,
    });
  }

  if (mutation.isSuccess) {
    return (
      <div className={styles.done} role="status">
        <p className={styles.doneTitle}>Report sent. Thank you.</p>
        <p>
          An administrator will check it. A report does not change the listing by itself, so the information above stays
          the same until it has been reviewed.
        </p>
      </div>
    );
  }

  const descriptionId = `${id}-description`;
  const descriptionHintId = `${id}-description-hint`;
  const descriptionErrorId = `${id}-description-error`;
  const serverFieldError = mutation.error instanceof ApiError ? mutation.error.fieldErrors[0]?.message : undefined;

  return (
    <form className={styles.form} onSubmit={handleSubmit} noValidate>
      <p className={styles.intro}>
        Tell us if a status or the pharmacy details are wrong. Reports are anonymous: we do not record who sends them.
      </p>

      <fieldset className={styles.fieldset} disabled={medicine !== null}>
        <legend className={styles.legend}>What is wrong?</legend>
        <label className={styles.choice}>
          <input
            type="radio"
            name="reportType"
            value="INCORRECT_AVAILABILITY"
            checked={reportType === 'INCORRECT_AVAILABILITY'}
            onChange={() => setChosenType('INCORRECT_AVAILABILITY')}
          />
          A medicine's status
        </label>
        <label className={styles.choice}>
          <input
            type="radio"
            name="reportType"
            value="INCORRECT_PHARMACY_INFORMATION"
            checked={reportType === 'INCORRECT_PHARMACY_INFORMATION'}
            onChange={() => setChosenType('INCORRECT_PHARMACY_INFORMATION')}
          />
          The address, phone or other details
        </label>
      </fieldset>

      {medicine && (
        <div className={styles.about}>
          <p>
            About <strong>{medicine.label}</strong>
          </p>
          <button type="button" className={styles.clear} onClick={onClearMedicine}>
            Remove<span className="visually-hidden"> {medicine.label} from the report</span>
          </button>
        </div>
      )}

      <div className={controls.field}>
        <label className={controls.fieldLabel} htmlFor={descriptionId}>
          Details
        </label>
        <p id={descriptionHintId} className={controls.hint}>
          For example: "They told me on the phone it is out of stock." Do not include your name or phone number.
        </p>
        <textarea
          id={descriptionId}
          className={`${controls.input} ${styles.textarea}`}
          rows={5}
          maxLength={DESCRIPTION_MAX_LENGTH}
          value={description}
          onChange={(event) => setDescription(event.target.value)}
          aria-invalid={descriptionError ? true : undefined}
          aria-describedby={`${descriptionHintId}${descriptionError ? ` ${descriptionErrorId}` : ''}`}
        />
        <div className={styles.meta}>
          {descriptionError ? (
            <p id={descriptionErrorId} className={controls.fieldError}>
              {descriptionError}
            </p>
          ) : (
            <span />
          )}
          <span className={styles.count} aria-hidden="true">
            {description.length} / {DESCRIPTION_MAX_LENGTH}
          </span>
        </div>
      </div>

      {mutation.isError && (
        <p className={styles.submitError} role="alert">
          {serverFieldError ?? submitErrorMessage(mutation.error)}
        </p>
      )}

      <button type="submit" className={`${controls.secondary} ${styles.submit}`} disabled={mutation.isPending}>
        {mutation.isPending ? 'Sending report' : 'Send report'}
      </button>
    </form>
  );
}
