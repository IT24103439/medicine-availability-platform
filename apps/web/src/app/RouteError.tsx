import controls from '../shared/ui/controls.module.css';
import styles from './RouteError.module.css';

/** Last-resort screen for an unexpected rendering error. Shows no technical detail. */
export function RouteError() {
  return (
    <main className={styles.page}>
      <h1 className={styles.heading}>Something went wrong on this page</h1>
      <p>Reload the page to try again.</p>
      <button type="button" className={controls.secondary} onClick={() => window.location.reload()}>
        Reload
      </button>
    </main>
  );
}
