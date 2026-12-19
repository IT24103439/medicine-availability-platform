import { useEffect } from 'react';
import type { ReactNode } from 'react';
import { NavLink } from 'react-router';
import { LoadingPanel, MessagePanel } from '../../shared/ui/StatePanel';
import controls from '../../shared/ui/controls.module.css';
import { useAuth } from '../auth/useAuth';
import { useCurrentUser } from '../auth/useCurrentUser';
import styles from './AdminShell.module.css';

interface AdminShellProps {
  title: string;
  lede: string;
  /** The path of the page, so that signing in returns here. */
  path: string;
  signInTitle: string;
  children: ReactNode;
}

export function NotAdministrator() {
  return (
    <MessagePanel title="This page is for administrators">
      <p>Your account does not have administrator access.</p>
    </MessagePanel>
  );
}

/**
 * The frame shared by the administration pages. The content is shown only to an administrator;
 * the server checks the role again on every request.
 */
export function AdminShell({ title, lede, path, signInTitle, children }: AdminShellProps) {
  useEffect(() => {
    document.title = `${title} | Medicine Availability Finder`;
  }, [title]);

  return (
    <>
      <section className={styles.band} aria-labelledby="admin-heading">
        <div className={styles.bandInner}>
          <h1 id="admin-heading" className={styles.heading}>
            {title}
          </h1>
          <p className={styles.lede}>{lede}</p>
        </div>
      </section>
      <div className={styles.body}>
        <Gate path={path} signInTitle={signInTitle}>
          {children}
        </Gate>
      </div>
    </>
  );
}

function Gate({ path, signInTitle, children }: { path: string; signInTitle: string; children: ReactNode }) {
  const { status, signIn } = useAuth();
  const user = useCurrentUser();

  if (status === 'unavailable') {
    return (
      <MessagePanel title="Administrator sign-in is not available yet">
        <p>Sign-in is not set up for this site.</p>
      </MessagePanel>
    );
  }
  if (status === 'loading' || (status === 'signedIn' && user.isPending && !user.isError)) {
    return <LoadingPanel isSlow={false} what="your account" />;
  }
  if (status === 'signedOut') {
    return (
      <MessagePanel title={signInTitle}>
        <button type="button" className={controls.primary} onClick={() => void signIn(path)}>
          Sign in to continue
        </button>
      </MessagePanel>
    );
  }
  if (user.isError) {
    return <MessagePanel tone="error" title="Your account could not be checked" />;
  }
  if (user.role !== 'ADMIN') {
    return <NotAdministrator />;
  }
  return (
    <>
      <nav aria-label="Administration" className={styles.nav}>
        <NavLink to="/admin/pharmacies" className={styles.navLink}>
          Pharmacies
        </NavLink>
        <NavLink to="/admin/medicines" className={styles.navLink}>
          Medicines
        </NavLink>
        <NavLink to="/admin/localities" className={styles.navLink}>
          Localities
        </NavLink>
        <NavLink to="/admin/reports" className={styles.navLink}>
          Reports
        </NavLink>
      </nav>
      {children}
    </>
  );
}
