import { useEffect } from 'react';
import { Link } from 'react-router';
import controls from '../../shared/ui/controls.module.css';
import styles from './InfoPage.module.css';

export function NotFoundPage() {
  useEffect(() => {
    document.title = 'Page not found | Medicine Availability Finder';
  }, []);

  return (
    <div className={styles.body}>
      <section className={styles.notFound} aria-labelledby="not-found-heading">
        <h1 id="not-found-heading" className={styles.sectionHeading}>
          This page does not exist
        </h1>
        <p>The link may be old or mistyped.</p>
        <Link to="/" className={controls.secondary}>
          Find a medicine
        </Link>
      </section>
    </div>
  );
}
