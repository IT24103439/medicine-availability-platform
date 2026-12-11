import { Link } from 'react-router';
import { formatMedicine } from '../../shared/api/availability';
import { Freshness } from '../../shared/ui/Freshness';
import { StatusLabel } from '../../shared/ui/StatusLabel';
import type { SearchResult } from './searchApi';
import styles from './ResultList.module.css';

interface ResultListProps {
  results: SearchResult[];
}

/**
 * Results are rows of one ruled grading table. Every row has the same anatomy so pharmacies
 * can be compared line by line; on narrow screens each row becomes a stacked label.
 */
export function ResultList({ results }: ResultListProps) {
  return (
    <div className={styles.table}>
      <div className={styles.head} aria-hidden="true">
        <span>Pharmacy</span>
        <span>Town</span>
        <span>Medicine</span>
        <span>Status</span>
        <span>Last confirmed</span>
      </div>
      <ol className={styles.rows}>
        {results.map((result) => (
          <ResultRow key={`${result.pharmacyId}-${result.medicineId}`} result={result} />
        ))}
      </ol>
    </div>
  );
}

function ResultRow({ result }: { result: SearchResult }) {
  const medicine = formatMedicine(result.medicineName, result.strength, result.dosageForm);

  return (
    <li className={styles.row} data-status={result.status}>
      <div className={styles.pharmacy}>
        <h3 className={styles.name}>
          <Link
            to={`/pharmacies/${encodeURIComponent(result.pharmacyId)}`}
            state={{ fromSearch: true }}
            className={styles.link}
          >
            {result.pharmacyName}
          </Link>
        </h3>
        <p className={styles.address}>{result.address}</p>
      </div>
      <p className={styles.place}>
        <span className={styles.town}>{result.localityName}</span>
        <span className={styles.district}>{result.districtName} District</span>
      </p>
      <p className={styles.medicine}>{medicine}</p>
      <div className={styles.status}>
        <StatusLabel status={result.status} />
      </div>
      <div className={styles.freshness}>
        <Freshness status={result.status} lastConfirmedAt={result.lastConfirmedAt} />
      </div>
      <svg className={styles.arrow} viewBox="0 0 20 20" aria-hidden="true">
        <path d="M7 4l6 6-6 6" />
      </svg>
    </li>
  );
}
