import { useLocation } from 'react-router';
import styles from './SignInControl.module.css';
import { useAuth } from './useAuth';

/** Header button. Hidden while sign-in is unavailable or still being checked. */
export function SignInControl() {
  const { status, signIn, signOut } = useAuth();
  const location = useLocation();

  if (status === 'signedIn') {
    return (
      <button type="button" className={styles.button} onClick={() => void signOut()}>
        Sign out
      </button>
    );
  }
  if (status === 'signedOut') {
    return (
      <button
        type="button"
        className={styles.button}
        onClick={() => void signIn(`${location.pathname}${location.search}`)}
      >
        Sign in
      </button>
    );
  }
  return null;
}
