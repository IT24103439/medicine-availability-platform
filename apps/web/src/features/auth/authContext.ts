import { createContext } from 'react';

/** `unavailable` means sign-in is not configured; `loading` is the short check at page load. */
export type AuthStatus = 'unavailable' | 'loading' | 'signedOut' | 'signedIn';

export interface AuthContextValue {
  status: AuthStatus;
  /** True after an attempt to start sign-in failed, for example because the provider is unreachable. */
  signInFailed: boolean;
  /** Sends the person to the provider; they come back to `returnTo`, a path on this site. */
  signIn: (returnTo: string) => Promise<void>;
  signOut: () => Promise<void>;
  /** Finishes the sign-in on the callback page and returns the path to go back to. */
  completeSignIn: () => Promise<string>;
  /** The access token for a protected API call, or null when there is no valid sign-in. */
  getAccessToken: () => Promise<string | null>;
}

const unavailable = (): Promise<never> => Promise.reject(new Error('Sign-in is not configured.'));

export const AuthContext = createContext<AuthContextValue>({
  status: 'unavailable',
  signInFailed: false,
  signIn: unavailable,
  signOut: () => Promise.resolve(),
  completeSignIn: unavailable,
  getAccessToken: () => Promise.resolve(null),
});
