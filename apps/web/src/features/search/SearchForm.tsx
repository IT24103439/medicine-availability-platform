import { useId, useState } from 'react';
import type { FormEvent } from 'react';
import controls from '../../shared/ui/controls.module.css';
import { DISTRICTS } from '../../shared/data/districts';
import { MEDICINE_MIN_LENGTH, TEXT_MAX_LENGTH } from './searchApi';
import type { SearchCriteria } from './searchApi';
import { searchText } from './text';
import styles from './SearchForm.module.css';

interface SearchFormProps {
  initial: SearchCriteria;
  onSearch: (criteria: SearchCriteria) => void;
}

export function SearchForm({ initial, onSearch }: SearchFormProps) {
  const id = useId();
  const [medicine, setMedicine] = useState(initial.medicine);
  const [location, setLocation] = useState(initial.location);
  const [medicineError, setMedicineError] = useState<string | null>(null);

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const trimmed = medicine.trim();
    if (trimmed.length < MEDICINE_MIN_LENGTH) {
      setMedicineError(searchText.medicineTooShort);
      return;
    }
    setMedicineError(null);
    onSearch({ medicine: trimmed, location: location.trim(), page: 0 });
  }

  const medicineErrorId = `${id}-medicine-error`;

  return (
    <form className={styles.form} onSubmit={handleSubmit} noValidate role="search" aria-label="Find a medicine">
      <div className={`${controls.field} ${styles.medicine}`}>
        <label className={styles.label} htmlFor={`${id}-medicine`}>
          {searchText.medicineLabel}
        </label>
        <input
          id={`${id}-medicine`}
          className={`${controls.input} ${styles.input}`}
          name="medicine"
          type="search"
          autoComplete="off"
          spellCheck={false}
          enterKeyHint="search"
          maxLength={TEXT_MAX_LENGTH}
          placeholder={searchText.medicinePlaceholder}
          value={medicine}
          onChange={(event) => setMedicine(event.target.value)}
          aria-invalid={medicineError ? true : undefined}
          aria-describedby={medicineError ? medicineErrorId : undefined}
        />
        {medicineError && (
          <p id={medicineErrorId} className={styles.error}>
            {medicineError}
          </p>
        )}
      </div>
      <div className={`${controls.field} ${styles.location}`}>
        <label className={styles.label} htmlFor={`${id}-location`}>
          {searchText.locationLabel}
        </label>
        <input
          id={`${id}-location`}
          className={`${controls.input} ${styles.input}`}
          name="location"
          type="text"
          autoComplete="address-level2"
          enterKeyHint="search"
          maxLength={TEXT_MAX_LENGTH}
          placeholder={searchText.locationPlaceholder}
          list={`${id}-districts`}
          value={location}
          onChange={(event) => setLocation(event.target.value)}
        />
        <datalist id={`${id}-districts`}>
          {DISTRICTS.map((district) => (
            <option key={district} value={district} />
          ))}
        </datalist>
      </div>
      <button type="submit" className={`${controls.primary} ${controls.primaryOnBrand} ${styles.submit}`}>
        <svg viewBox="0 0 20 20" aria-hidden="true" className={styles.icon}>
          <circle cx="8.5" cy="8.5" r="5.75" />
          <line x1="12.75" y1="12.75" x2="17.5" y2="17.5" />
        </svg>
        {searchText.submit}
      </button>
    </form>
  );
}
