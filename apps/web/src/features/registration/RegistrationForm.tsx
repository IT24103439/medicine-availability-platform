import { useMutation, useQuery } from '@tanstack/react-query';
import { useId, useState } from 'react';
import type { FormEvent } from 'react';
import { ApiError } from '../../shared/api/client';
import { DISTRICTS } from '../../shared/data/districts';
import controls from '../../shared/ui/controls.module.css';
import {
  ADDRESS_MAX_LENGTH,
  NAME_MAX_LENGTH,
  PHONE_PATTERN,
  getLocalities,
  registerPharmacy,
} from './registrationApi';
import type { MyPharmacy } from './registrationApi';
import styles from './MyPharmacyPage.module.css';

interface RegistrationFormProps {
  getToken: () => Promise<string>;
  onRegistered: (pharmacy: MyPharmacy) => void;
}

type FieldName = 'name' | 'district' | 'town' | 'address' | 'phone';
type FieldErrors = Partial<Record<FieldName, string>>;

function validate(values: { name: string; district: string; town: string; address: string; phone: string }): FieldErrors {
  const errors: FieldErrors = {};
  if (values.name.trim().length < 2) {
    errors.name = 'Enter the pharmacy name.';
  }
  if (!values.district) {
    errors.district = 'Choose a district.';
  } else if (!values.town) {
    errors.town = 'Choose a town or city.';
  }
  if (values.address.trim().length < 2) {
    errors.address = 'Enter the street address.';
  }
  const phone = values.phone.trim();
  if (phone && !PHONE_PATTERN.test(phone)) {
    errors.phone = 'Enter 9 to 19 digits, optionally starting with +. Spaces are fine.';
  }
  return errors;
}

function submitErrorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 409) {
      return 'You have already registered a pharmacy. Reload this page to see it.';
    }
    if (error.status === 403) {
      return 'Administrator accounts cannot register a pharmacy. Sign in with a pharmacy staff account.';
    }
    if (error.status === 400 && error.fieldErrors[0]) {
      return `${error.fieldErrors[0].field}: ${error.fieldErrors[0].message}`;
    }
    if (error.isTemporary) {
      return 'The service could not be reached. Check your connection and try again.';
    }
  }
  return 'The registration could not be sent. Please try again.';
}

export function RegistrationForm({ getToken, onRegistered }: RegistrationFormProps) {
  const id = useId();
  const [name, setName] = useState('');
  const [district, setDistrict] = useState('');
  const [town, setTown] = useState('');
  const [address, setAddress] = useState('');
  const [phone, setPhone] = useState('');
  const [errors, setErrors] = useState<FieldErrors>({});

  const towns = useQuery({
    queryKey: ['localities', district],
    queryFn: ({ signal }) => getLocalities(district, signal),
    enabled: district !== '',
  });

  const mutation = useMutation({
    mutationFn: async (request: Parameters<typeof registerPharmacy>[1]) => registerPharmacy(await getToken(), request),
    onSuccess: onRegistered,
  });

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const found = validate({ name, district, town, address, phone });
    setErrors(found);
    if (Object.keys(found).length > 0) {
      return;
    }
    mutation.mutate({
      name: name.trim(),
      localityId: Number(town),
      address: address.trim(),
      phone: phone.trim() || null,
    });
  }

  function chooseDistrict(value: string) {
    setDistrict(value);
    setTown('');
  }

  function field(name: FieldName) {
    const errorId = `${id}-${name}-error`;
    return {
      'aria-invalid': errors[name] ? (true as const) : undefined,
      'aria-describedby': errors[name] ? errorId : undefined,
      error: errors[name] ? (
        <p id={errorId} className={controls.fieldError}>
          {errors[name]}
        </p>
      ) : null,
    };
  }

  const nameField = field('name');
  const districtField = field('district');
  const townField = field('town');
  const addressField = field('address');
  const phoneField = field('phone');
  const noTowns = towns.isSuccess && towns.data.content.length === 0;

  return (
    <form className={styles.form} onSubmit={handleSubmit} noValidate>
      <h2 className={styles.cardTitle}>Register your pharmacy</h2>
      <p>One account manages one pharmacy. An administrator checks every registration before it appears in search.</p>

      <div className={controls.field}>
        <label className={controls.fieldLabel} htmlFor={`${id}-name`}>
          Pharmacy name
        </label>
        <input
          id={`${id}-name`}
          className={controls.input}
          value={name}
          maxLength={NAME_MAX_LENGTH}
          autoComplete="organization"
          onChange={(event) => setName(event.target.value)}
          aria-invalid={nameField['aria-invalid']}
          aria-describedby={nameField['aria-describedby']}
        />
        {nameField.error}
      </div>

      <div className={styles.row}>
        <div className={controls.field}>
          <label className={controls.fieldLabel} htmlFor={`${id}-district`}>
            District
          </label>
          <select
            id={`${id}-district`}
            className={controls.input}
            value={district}
            onChange={(event) => chooseDistrict(event.target.value)}
            aria-invalid={districtField['aria-invalid']}
            aria-describedby={districtField['aria-describedby']}
          >
            <option value="">Choose a district</option>
            {DISTRICTS.map((option) => (
              <option key={option} value={option}>
                {option}
              </option>
            ))}
          </select>
          {districtField.error}
        </div>

        <div className={controls.field}>
          <label className={controls.fieldLabel} htmlFor={`${id}-town`}>
            Town or city
          </label>
          <select
            id={`${id}-town`}
            className={controls.input}
            value={town}
            disabled={district === '' || !towns.isSuccess || noTowns}
            onChange={(event) => setTown(event.target.value)}
            aria-invalid={townField['aria-invalid']}
            aria-describedby={townField['aria-describedby']}
          >
            <option value="">{towns.isPending && district ? 'Loading towns' : 'Choose a town or city'}</option>
            {towns.data?.content.map((locality) => (
              <option key={locality.id} value={locality.id}>
                {locality.name}
              </option>
            ))}
          </select>
          {townField.error}
          {noTowns && (
            <p className={controls.hint}>
              No towns are listed for this district yet. Check back soon, or contact the administrators.
            </p>
          )}
          {towns.isError && (
            <p className={controls.fieldError} role="alert">
              The towns could not be loaded.{' '}
              <button type="button" onClick={() => void towns.refetch()}>
                Try again
              </button>
            </p>
          )}
        </div>
      </div>

      <div className={controls.field}>
        <label className={controls.fieldLabel} htmlFor={`${id}-address`}>
          Address
        </label>
        <input
          id={`${id}-address`}
          className={controls.input}
          value={address}
          maxLength={ADDRESS_MAX_LENGTH}
          autoComplete="street-address"
          onChange={(event) => setAddress(event.target.value)}
          aria-invalid={addressField['aria-invalid']}
          aria-describedby={addressField['aria-describedby']}
        />
        {addressField.error}
      </div>

      <div className={controls.field}>
        <label className={controls.fieldLabel} htmlFor={`${id}-phone`}>
          Phone (optional)
        </label>
        <input
          id={`${id}-phone`}
          className={controls.input}
          type="tel"
          value={phone}
          autoComplete="tel"
          onChange={(event) => setPhone(event.target.value)}
          aria-invalid={phoneField['aria-invalid']}
          aria-describedby={phoneField['aria-describedby']}
        />
        {phoneField.error}
      </div>

      {mutation.isError && (
        <p className={styles.submitError} role="alert">
          {submitErrorMessage(mutation.error)}
        </p>
      )}

      <button type="submit" className={`${controls.primary} ${styles.submit}`} disabled={mutation.isPending}>
        {mutation.isPending ? 'Registering' : 'Register pharmacy'}
      </button>
    </form>
  );
}
