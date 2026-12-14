import { InMemoryWebStorage, UserManager, WebStorageStateStore } from 'oidc-client-ts';
import type { UserManagerSettings } from 'oidc-client-ts';
import type { AuthConfig } from './authConfig';

/**
 * The library implements the authorization code flow with PKCE (S256). Two stores are set on
 * purpose:
 * - the signed-in user, which holds the tokens, lives in memory only, so a script that reads
 *   browser storage finds no token. A page reload means signing in again, which is quick while the
 *   provider session is still active.
 * - the in-flight request (state and PKCE verifier) must survive the redirect to the provider, so
 *   it uses session storage, which is cleared when the tab closes. It holds no token.
 */
export function buildUserManagerSettings(config: AuthConfig): UserManagerSettings {
  return {
    authority: config.authority,
    client_id: config.clientId,
    redirect_uri: config.redirectUri,
    post_logout_redirect_uri: config.postLogoutRedirectUri,
    response_type: 'code',
    scope: config.scope,
    userStore: new WebStorageStateStore({ store: new InMemoryWebStorage() }),
    stateStore: new WebStorageStateStore({ store: window.sessionStorage }),
    // There is no refresh token and no hidden-frame renewal; an expired session means signing in again.
    automaticSilentRenew: false,
    loadUserInfo: false,
  };
}

export function createUserManager(config: AuthConfig): UserManager {
  return new UserManager(buildUserManagerSettings(config));
}
