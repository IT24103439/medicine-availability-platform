import type { UserManager } from 'oidc-client-ts';
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import type { ReactNode } from 'react';
import { AuthContext } from './authContext';
import type { AuthContextValue, AuthStatus } from './authContext';

/** The part of the library this feature uses, so tests can supply a stand-in. */
export type AuthManager = Pick<
  UserManager,
  'getUser' | 'signinRedirect' | 'signinCallback' | 'removeUser' | 'signoutRedirect'
> & { metadataService: Pick<UserManager['metadataService'], 'getEndSessionEndpoint'> };

interface AuthProviderProps {
  /** Null when sign-in is not configured. */
  manager: AuthManager | null;
  children: ReactNode;
}

/** Only a path on this site is a safe place to return to after signing in. */
function safeReturnPath(state: unknown): string {
  return typeof state === 'string' && /^\/(?![/\\])/.test(state) ? state : '/';
}

export function AuthProvider({ manager, children }: AuthProviderProps) {
  const [status, setStatus] = useState<AuthStatus>(manager ? 'loading' : 'unavailable');
  const [signInFailed, setSignInFailed] = useState(false);
  // React runs effects twice in development, and a sign-in response can only be used once.
  const callback = useRef<Promise<string> | null>(null);

  useEffect(() => {
    if (!manager) {
      return;
    }
    let active = true;
    void manager.getUser().then((user) => {
      if (active) {
        setStatus(user && !user.expired ? 'signedIn' : 'signedOut');
      }
    });
    return () => {
      active = false;
    };
  }, [manager]);

  const signIn = useCallback(
    async (returnTo: string) => {
      setSignInFailed(false);
      try {
        await manager?.signinRedirect({ state: returnTo });
      } catch {
        // The provider could not be reached to start sign-in. The reason is not shown to the visitor.
        setSignInFailed(true);
      }
    },
    [manager],
  );

  const completeSignIn = useCallback((): Promise<string> => {
    if (!manager) {
      return Promise.reject(new Error('Sign-in is not configured.'));
    }
    callback.current ??= manager.signinCallback().then((user) => {
      setStatus(user && !user.expired ? 'signedIn' : 'signedOut');
      return safeReturnPath(user?.state);
    });
    // A failed attempt must not block the next one.
    callback.current.catch(() => {
      callback.current = null;
    });
    return callback.current;
  }, [manager]);

  const signOut = useCallback(async () => {
    if (!manager) {
      return;
    }
    await manager.removeUser();
    setStatus('signedOut');
    // Ending the provider session needs an address from the provider; without one, signing out here is all there is.
    if (await manager.metadataService.getEndSessionEndpoint()) {
      await manager.signoutRedirect();
    }
  }, [manager]);

  const getAccessToken = useCallback(async () => {
    const user = await manager?.getUser();
    return user && !user.expired ? user.access_token : null;
  }, [manager]);

  const value = useMemo<AuthContextValue>(
    () => ({ status, signInFailed, signIn, signOut, completeSignIn, getAccessToken }),
    [status, signInFailed, signIn, signOut, completeSignIn, getAccessToken],
  );

  return <AuthContext value={value}>{children}</AuthContext>;
}
