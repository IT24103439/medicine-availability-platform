import { OidcClient, User } from 'oidc-client-ts';
import { beforeEach, describe, expect, it } from 'vitest';
import { jsonResponse, mockFetch } from '../../test/renderRoute';
import type { AuthConfig } from './authConfig';
import { buildUserManagerSettings, createUserManager } from './createUserManager';

const CONFIG: AuthConfig = {
  authority: 'https://idp.example.org/t/acme/oauth2/token',
  clientId: 'public-client-id',
  scope: 'openid',
  redirectUri: 'https://app.example.org/auth/callback',
  postLogoutRedirectUri: 'https://app.example.org/',
};

const METADATA = {
  issuer: CONFIG.authority,
  authorization_endpoint: 'https://idp.example.org/t/acme/oauth2/authorize',
  token_endpoint: CONFIG.authority,
  jwks_uri: 'https://idp.example.org/t/acme/oauth2/jwks',
};

function allStoredText(): string {
  const parts: string[] = [];
  for (const storage of [localStorage, sessionStorage]) {
    for (let index = 0; index < storage.length; index += 1) {
      const key = storage.key(index) ?? '';
      parts.push(key, storage.getItem(key) ?? '');
    }
  }
  return parts.join('\n');
}

describe('createUserManager', () => {
  beforeEach(() => {
    localStorage.clear();
    sessionStorage.clear();
  });

  it('keeps the signed-in user, and so the access token, out of browser storage', async () => {
    const manager = createUserManager(CONFIG);
    await manager.storeUser(
      new User({
        access_token: 'secret-access-token',
        id_token: 'secret-id-token',
        token_type: 'Bearer',
        scope: 'openid',
        profile: { sub: 'user-1', iss: CONFIG.authority, aud: CONFIG.clientId, exp: 9999999999, iat: 1 },
        expires_at: 9999999999,
      }),
    );

    expect((await manager.getUser())?.access_token).toBe('secret-access-token');
    expect(allStoredText()).not.toContain('secret-access-token');
    expect(allStoredText()).not.toContain('secret-id-token');
  });

  it('starts the authorization code flow with a PKCE challenge and no client secret', async () => {
    mockFetch(() => jsonResponse(METADATA));
    // The manager is built from the same settings; the client builds the request without navigating.
    const client = new OidcClient(buildUserManagerSettings(CONFIG));

    const request = await client.createSigninRequest({ state: '/for-pharmacies' });
    const url = new URL(request.url);

    expect(url.origin + url.pathname).toBe(METADATA.authorization_endpoint);
    expect(url.searchParams.get('response_type')).toBe('code');
    expect(url.searchParams.get('client_id')).toBe(CONFIG.clientId);
    expect(url.searchParams.get('redirect_uri')).toBe(CONFIG.redirectUri);
    expect(url.searchParams.get('scope')).toBe('openid');
    expect(url.searchParams.get('code_challenge_method')).toBe('S256');
    expect(url.searchParams.get('code_challenge')).toMatch(/^[A-Za-z0-9_-]{43}$/);
    expect(url.searchParams.has('client_secret')).toBe(false);
  });

  it('keeps the in-flight request in session storage only, and never the code verifier in local storage', async () => {
    mockFetch(() => jsonResponse(METADATA));
    const client = new OidcClient(buildUserManagerSettings(CONFIG));

    await client.createSigninRequest({ state: '/' });

    expect(localStorage.length).toBe(0);
    expect(sessionStorage.length).toBeGreaterThan(0);
  });
});
