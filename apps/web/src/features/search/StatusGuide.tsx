import { FRESHNESS_WINDOW_HOURS } from '../../shared/api/availability';
import { StatusLabel } from '../../shared/ui/StatusLabel';
import styles from './StatusGuide.module.css';

interface StatusGuideProps {
  headingLevel?: 'h2' | 'h3';
}

/** Explains how to read a result. Shown before the first search and beside results on wide screens. */
export function StatusGuide({ headingLevel = 'h2' }: StatusGuideProps) {
  const Heading = headingLevel;
  return (
    <section className={styles.guide} aria-labelledby="status-guide-heading">
      <Heading id="status-guide-heading" className={styles.heading}>
        How to read a result
      </Heading>
      <dl className={styles.list}>
        <div className={styles.item}>
          <dt>
            <StatusLabel status="AVAILABLE" />
          </dt>
          <dd>The pharmacy confirmed it has the medicine in the last {FRESHNESS_WINDOW_HOURS} hours.</dd>
        </div>
        <div className={styles.item}>
          <dt>
            <StatusLabel status="UNAVAILABLE" />
          </dt>
          <dd>The pharmacy confirmed it does not have it, in the last {FRESHNESS_WINDOW_HOURS} hours.</dd>
        </div>
        <div className={styles.item}>
          <dt>
            <StatusLabel status="UNKNOWN" />
          </dt>
          <dd>
            No confirmation in the last {FRESHNESS_WINDOW_HOURS} hours. Older information is not shown as a yes or
            a no.
          </dd>
        </div>
      </dl>
      <div className={styles.window}>
        <p className={styles.windowTitle}>The bar under each result</p>
        <div className={styles.scale} aria-hidden="true">
          <span className={styles.scaleBar}>
            <span className={styles.scaleUsed} />
          </span>
          <span className={styles.scaleTicks}>
            <span>Now</span>
            <span>24 h</span>
            <span>48 h</span>
            <span>72 h</span>
          </span>
        </div>
        <p className={styles.windowText}>
          It fills as time passes since the last confirmation. A short bar is recent. A full bar means the status is
          about to become unknown.
        </p>
      </div>
      <p className={styles.call}>Stock can change during the day. Call the pharmacy before you travel.</p>
    </section>
  );
}
