import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { User } from 'oidc-client-ts';
import { describe, expect, it, vi } from 'vitest';
import type { AuthManager } from './AuthProvider';
import { renderRoute } from '../../test/renderRoute';

function signedInUser(state: unknown = '/for-pharmacies'): User {
  const expiresAt = Math.floor(Date.now() / 1000) + 3600;
  return new User({
    access_token: 'token-123',
    token_type: 'Bearer',
    profile: { sub: 'user-1', iss: 'https://idp', aud: 'client', exp: expiresAt, iat: 1 },
    expires_at: expiresAt,
    userState: state,
  });
}

function manager(overrides: Record<string, unknown> = {}): AuthManager {
  return {
    getUser: vi.fn().mockResolvedValue(null),
    signinRedirect: vi.fn().mockResolvedValue(undefined),
    signinCallback: vi.fn().mockResolvedValue(signedInUser()),
    removeUser: vi.fn().mockResolvedValue(undefined),
    signoutRedirect: vi.fn().mockResolvedValue(undefined),
    metadataService: { getEndSessionEndpoint: vi.fn().mockResolvedValue(undefined) },
    ...overrides,
  } as unknown as AuthManager;
}

describe('sign-in control', () => {
  it('shows no sign-in control when sign-in is not configured', async () => {
    renderRoute('/for-pharmacies');
    await screen.findByRole('heading', { name: /keep your pharmacy/i });
    expect(screen.queryByRole('button', { name: /sign in/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /sign out/i })).not.toBeInTheDocument();
  });

  it('offers sign-in to a visitor and sends them to the provider from the current page', async () => {
    const auth = manager();
    renderRoute('/for-pharmacies', { auth });
    await userEvent.click(await screen.findByRole('button', { name: 'Sign in' }));
    expect(auth.signinRedirect).toHaveBeenCalledWith({ state: '/for-pharmacies' });
  });

  it('offers sign-out to a signed-in person', async () => {
    const auth = manager({ getUser: vi.fn().mockResolvedValue(signedInUser()) });
    renderRoute('/', { auth });
    await userEvent.click(await screen.findByRole('button', { name: 'Sign out' }));
    expect(auth.removeUser).toHaveBeenCalled();
    expect(await screen.findByRole('button', { name: 'Sign in' })).toBeInTheDocument();
  });
});

describe('sign-in callback page', () => {
  it('finishes the sign-in and returns to the page the person came from', async () => {
    const auth = manager();
    const { router } = renderRoute('/auth/callback?code=abc&state=xyz', { auth });
    await waitFor(() => expect(router.state.location.pathname).toBe('/for-pharmacies'));
    expect(auth.signinCallback).toHaveBeenCalledTimes(1);
  });

  it('explains a failed sign-in and lets the person try again', async () => {
    const auth = manager({ signinCallback: vi.fn().mockRejectedValue(new Error('invalid state')) });
    renderRoute('/auth/callback?error=access_denied', { auth });
    expect(await screen.findByRole('alert')).toHaveTextContent('Sign-in did not finish');
    expect(screen.queryByText(/invalid state/)).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(auth.signinRedirect).toHaveBeenCalledWith({ state: '/' });
  });

  it('shows a plain message when sign-in is not configured', async () => {
    renderRoute('/auth/callback');
    expect(await screen.findByText('Sign-in is not available')).toBeInTheDocument();
  });
});
