import { NavLink, Outlet, ScrollRestoration } from 'react-router';
import { useAuth } from '../features/auth/useAuth';
import { useCurrentUser } from '../features/auth/useCurrentUser';
import { SignInControl } from '../features/auth/SignInControl';
import styles from './Layout.module.css';

const isSampleMode = import.meta.env.MODE === 'sample';

export function Layout() {
  const { role } = useCurrentUser();
  const { signInFailed } = useAuth();
  return (
    <div className={styles.shell}>
      <a href="#main" className={styles.skip}>
        Skip to content
      </a>
      {isSampleMode && (
        <p className={styles.sample}>Sample data: the pharmacies and statuses shown are fictional.</p>
      )}
      <header className={styles.header}>
        <NavLink to="/" className={styles.wordmark} aria-label="Medicine Availability Finder, home">
          <span className={styles.wordmarkTop}>Medicine</span>
          <span className={styles.wordmarkBottom}>Availability Finder</span>
        </NavLink>
        <nav aria-label="Main" className={styles.nav}>
          <NavLink to="/" end className={({ isActive }) => `${styles.navLink} ${isActive ? styles.active : ''}`}>
            Find a medicine
          </NavLink>
          <NavLink
            to="/for-pharmacies"
            className={({ isActive }) => `${styles.navLink} ${isActive ? styles.active : ''}`}
          >
            For pharmacies
          </NavLink>
          {role === 'ADMIN' && (
            <NavLink to="/admin/pharmacies" className={({ isActive }) => `${styles.navLink} ${isActive ? styles.active : ''}`}>
              Administration
            </NavLink>
          )}
          {role !== undefined && role !== 'ADMIN' && (
            <NavLink to="/my-pharmacy" className={({ isActive }) => `${styles.navLink} ${isActive ? styles.active : ''}`}>
              My pharmacy
            </NavLink>
          )}
          <SignInControl />
        </nav>
      </header>
      <main id="main" tabIndex={-1} className={styles.main}>
        {signInFailed && (
          <p role="alert" className={styles.authError}>
            Sign-in is not available right now. Please try again in a few minutes.
          </p>
        )}
        <Outlet />
      </main>
      <footer className={styles.footer}>
        <p className={styles.footerLead}>
          Availability is reported by each pharmacy and can change during the day. Call before you travel.
        </p>
        <p className={styles.footerNote}>
          This service does not give medical advice, take orders or suggest substitutes. In an emergency, go to the nearest hospital.
        </p>
      </footer>
      <ScrollRestoration />
    </div>
  );
}
