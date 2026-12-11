import type { PublicStatus } from '../api/availability';
import styles from './StatusLabel.module.css';

const STATUS_TEXT: Record<PublicStatus, string> = {
  AVAILABLE: 'Available',
  UNAVAILABLE: 'Not available',
  UNKNOWN: 'Unknown',
};

const MARK_CLASS: Record<PublicStatus, string | undefined> = {
  AVAILABLE: styles.markAvailable,
  UNAVAILABLE: styles.markUnavailable,
  UNKNOWN: styles.markUnknown,
};

interface StatusLabelProps {
  status: PublicStatus;
  size?: 'regular' | 'large';
}

/**
 * The status is carried by the shape of the mark (solid, struck, dashed) and by the word,
 * so it reads without colour and in direct sunlight.
 */
export function StatusLabel({ status, size = 'regular' }: StatusLabelProps) {
  return (
    <span className={`${styles.label} ${size === 'large' ? styles.large : ''}`} data-status={status}>
      <svg className={`${styles.mark} ${MARK_CLASS[status]}`} viewBox="0 0 16 16" aria-hidden="true">
        {status === 'AVAILABLE' && <rect x="1" y="1" width="14" height="14" />}
        {status === 'UNAVAILABLE' && (
          <>
            <rect x="1.75" y="1.75" width="12.5" height="12.5" />
            <line x1="2" y1="14" x2="14" y2="2" />
          </>
        )}
        {status === 'UNKNOWN' && <rect x="1.75" y="1.75" width="12.5" height="12.5" />}
      </svg>
      <span className={styles.text}>{STATUS_TEXT[status]}</span>
    </span>
  );
}
