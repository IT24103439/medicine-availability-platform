import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { ApiError } from '../../shared/api/client';
import { useAccessToken } from '../auth/useAccessToken';
import { useSlowStart } from '../../shared/api/useSlowStart';
import { LoadingPanel, MessagePanel } from '../../shared/ui/StatePanel';
import controls from '../../shared/ui/controls.module.css';
import { useAuth } from '../auth/useAuth';
import { PharmacyStatusCard } from './PharmacyStatusCard';
import { RegistrationForm } from './RegistrationForm';
import { getMyPharmacy } from './registrationApi';
import type { MyPharmacy } from './registrationApi';
import styles from './MyPharmacyPage.module.css';

const PATH = '/my-pharmacy';
const QUERY_KEY = ['my-pharmacy'];

export function MyPharmacyPage() {
  useEffect(() => {
    document.title = 'My pharmacy | Medicine Availability Finder';
  }, []);

  return (
    <>
      <section className={styles.band} aria-labelledby="my-pharmacy-heading">
        <div className={styles.bandInner}>
          <h1 id="my-pharmacy-heading" className={styles.heading}>
            My pharmacy
          </h1>
          <p className={styles.lede}>Register your pharmacy and follow its approval.</p>
        </div>
      </section>
      <div className={styles.body}>
        <Content />
      </div>
    </>
  );
}

function Content() {
  const { status, signIn } = useAuth();

  if (status === 'unavailable') {
    return (
      <MessagePanel title="Pharmacy sign-in is not available yet">
        <p>Registration opens when sign-in is set up for this site.</p>
      </MessagePanel>
    );
  }
  if (status === 'loading') {
    return <LoadingPanel isSlow={false} what="your sign-in" />;
  }
  if (status === 'signedOut') {
    return (
      <MessagePanel title="Sign in to register your pharmacy">
        <p>You sign in once with the identity provider. We store only an internal id, not your name or email.</p>
        <button type="button" className={controls.primary} onClick={() => void signIn(PATH)}>
          Sign in to continue
        </button>
      </MessagePanel>
    );
  }
  return <SignedInContent />;
}

function SignedInContent() {
  const { signIn } = useAuth();
  const getToken = useAccessToken();
  const queryClient = useQueryClient();
  const [editing, setEditing] = useState(false);

  const query = useQuery({
    queryKey: QUERY_KEY,
    queryFn: async ({ signal }) => getMyPharmacy(await getToken(), signal),
  });
  const isSlow = useSlowStart(query.isPending);

  function saved(pharmacy: MyPharmacy) {
    queryClient.setQueryData(QUERY_KEY, pharmacy);
    setEditing(false);
  }

  if (query.isPending) {
    return <LoadingPanel isSlow={isSlow} what="your pharmacy" />;
  }
  if (query.data) {
    return editing ? (
      <RegistrationForm getToken={getToken} onSaved={saved} existing={query.data} onCancel={() => setEditing(false)} />
    ) : (
      <PharmacyStatusCard pharmacy={query.data} onEdit={() => setEditing(true)} />
    );
  }

  const error = query.error;
  if (error instanceof ApiError && error.status === 404) {
    return <RegistrationForm getToken={getToken} onSaved={saved} />;
  }
  if (error instanceof ApiError && error.status === 401) {
    return (
      <MessagePanel title="Your sign-in has expired">
        <p>Sign in again to continue.</p>
        <button type="button" className={controls.primary} onClick={() => void signIn(PATH)}>
          Sign in again
        </button>
      </MessagePanel>
    );
  }
  return (
    <MessagePanel tone="error" title="Your pharmacy could not be loaded" onRetry={() => void query.refetch()}>
      <p>Check your connection and try again.</p>
    </MessagePanel>
  );
}
