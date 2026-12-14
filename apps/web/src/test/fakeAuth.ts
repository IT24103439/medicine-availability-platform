import { User } from 'oidc-client-ts';
import { vi } from 'vitest';
import type { AuthManager } from '../features/auth/AuthProvider';

export function signedInUser(state: unknown = '/for-pharmacies'): User {
  const expiresAt = Math.floor(Date.now() / 1000) + 3600;
  return new User({
    access_token: 'token-123',
    token_type: 'Bearer',
    profile: { sub: 'user-1', iss: 'https://idp', aud: 'client', exp: expiresAt, iat: 1 },
    expires_at: expiresAt,
    userState: state,
  });
}

/** A stand-in for the sign-in library: signed out unless the overrides say otherwise. */
export function fakeAuthManager(overrides: Record<string, unknown> = {}) {
  return {
    getUser: vi.fn().mockResolvedValue(null),
    signinRedirect: vi.fn().mockResolvedValue(undefined),
    signinCallback: vi.fn().mockResolvedValue(signedInUser()),
    removeUser: vi.fn().mockResolvedValue(undefined),
    signoutRedirect: vi.fn().mockResolvedValue(undefined),
    metadataService: { getEndSessionEndpoint: vi.fn().mockResolvedValue(undefined) },
    ...overrides,
  } as unknown as AuthManager & {
    signinRedirect: ReturnType<typeof vi.fn>;
    signinCallback: ReturnType<typeof vi.fn>;
    removeUser: ReturnType<typeof vi.fn>;
  };
}

export function signedInManager() {
  return fakeAuthManager({ getUser: vi.fn().mockResolvedValue(signedInUser()) });
}
