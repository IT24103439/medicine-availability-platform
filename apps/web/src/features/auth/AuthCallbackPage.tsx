import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router';
import { LoadingPanel, MessagePanel } from '../../shared/ui/StatePanel';
import { useAuth } from './useAuth';

/** The provider sends the person back here with a one-time code; this page exchanges it for tokens. */
export function AuthCallbackPage() {
  const { status, completeSignIn, signIn } = useAuth();
  const navigate = useNavigate();
  const [failed, setFailed] = useState(false);
  const unavailable = status === 'unavailable';

  useEffect(() => {
    document.title = 'Signing in | Medicine Availability Finder';
    if (unavailable) {
      return;
    }
    let active = true;
    completeSignIn().then(
      (returnTo) => {
        if (active) {
          void navigate(returnTo, { replace: true });
        }
      },
      () => {
        // The reason is not shown: it can only help someone tamper with the flow.
        if (active) {
          setFailed(true);
        }
      },
    );
    return () => {
      active = false;
    };
  }, [unavailable, completeSignIn, navigate]);

  if (unavailable) {
    return (
      <MessagePanel title="Sign-in is not available">
        <p>Sign-in is not set up for this site yet.</p>
      </MessagePanel>
    );
  }
  if (failed) {
    return (
      <MessagePanel title="Sign-in did not finish" tone="error" onRetry={() => void signIn('/')}>
        <p>You were not signed in. Try again, and contact us if it keeps happening.</p>
      </MessagePanel>
    );
  }
  return <LoadingPanel isSlow={false} what="your sign-in" />;
}
