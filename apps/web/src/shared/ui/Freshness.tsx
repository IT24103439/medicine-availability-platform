import type { PublicStatus } from '../api/availability';
import { FRESHNESS_WINDOW_HOURS, describeConfirmation, formatConfirmedAt, freshnessUsed } from '../api/availability';
import styles from './Freshness.module.css';

interface FreshnessProps {
  status: PublicStatus;
  lastConfirmedAt: string | null;
}

/**
 * Shows when the status was last confirmed, and draws the time used out of the freshness
 * window as a measured length: a short bar is recent, a full bar is about to become unknown.
 */
export function Freshness({ status, lastConfirmedAt }: FreshnessProps) {
  const description = describeConfirmation(lastConfirmedAt);
  const isFresh = status !== 'UNKNOWN' && lastConfirmedAt !== null;

  return (
    <div className={styles.freshness}>
      {lastConfirmedAt ? (
        <time dateTime={lastConfirmedAt} title={formatConfirmedAt(lastConfirmedAt)} className={styles.text}>
          {description}
        </time>
      ) : (
        <span className={styles.text}>{description}</span>
      )}
      {isFresh ? (
        <span className={styles.window} aria-hidden="true">
          <span className={styles.used} style={{ inlineSize: `${freshnessUsed(lastConfirmedAt) * 100}%` }} />
        </span>
      ) : (
        <span className={styles.note}>No confirmation in the last {FRESHNESS_WINDOW_HOURS} hours</span>
      )}
    </div>
  );
}
