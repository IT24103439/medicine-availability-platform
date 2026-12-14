import { describe, expect, it } from 'vitest';
import { readAuthConfig } from './authConfig';

const ORIGIN = 'https://app.example.org';
const VALID = {
  VITE_OIDC_AUTHORITY: 'https://idp.example.org/t/acme/oauth2/token',
  VITE_OIDC_CLIENT_ID: 'public-client-id',
};

describe('readAuthConfig', () => {
  it('builds the settings from the public configuration', () => {
    expect(readAuthConfig(VALID, ORIGIN)).toEqual({
      authority: 'https://idp.example.org/t/acme/oauth2/token',
      clientId: 'public-client-id',
      scope: 'openid',
      redirectUri: 'https://app.example.org/auth/callback',
      postLogoutRedirectUri: 'https://app.example.org/',
    });
  });

  it('asks only for the openid scope unless told otherwise', () => {
    expect(readAuthConfig({ ...VALID, VITE_OIDC_SCOPE: 'openid groups' }, ORIGIN)?.scope).toBe('openid groups');
  });

  it('returns nothing when sign-in is not configured, so the public site still works', () => {
    expect(readAuthConfig({}, ORIGIN)).toBeNull();
    expect(readAuthConfig({ VITE_OIDC_AUTHORITY: VALID.VITE_OIDC_AUTHORITY }, ORIGIN)).toBeNull();
    expect(readAuthConfig({ VITE_OIDC_CLIENT_ID: VALID.VITE_OIDC_CLIENT_ID }, ORIGIN)).toBeNull();
    expect(readAuthConfig({ ...VALID, VITE_OIDC_CLIENT_ID: '   ' }, ORIGIN)).toBeNull();
  });

  it('ignores an authority that is not an http or https address', () => {
    expect(readAuthConfig({ ...VALID, VITE_OIDC_AUTHORITY: 'javascript:alert(1)' }, ORIGIN)).toBeNull();
    expect(readAuthConfig({ ...VALID, VITE_OIDC_AUTHORITY: 'not a url' }, ORIGIN)).toBeNull();
  });
});
