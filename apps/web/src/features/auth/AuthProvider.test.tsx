import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { User } from 'oidc-client-ts';
import { describe, expect, it, vi } from 'vitest';
import { AuthProvider } from './AuthProvider';
import type { AuthManager } from './AuthProvider';
import { useAuth } from './useAuth';

function userWith(overrides: { expiresInSeconds?: number; state?: unknown } = {}): User {
  const expiresAt = Math.floor(Date.now() / 1000) + (overrides.expiresInSeconds ?? 3600);
  return new User({
    access_token: 'token-123',
    token_type: 'Bearer',
    profile: { sub: 'user-1', iss: 'https://idp', aud: 'client', exp: expiresAt, iat: 1 },
    expires_at: expiresAt,
    userState: overrides.state,
  });
}

function fakeManager(overrides: Partial<Record<string, unknown>> = {}) {
  return {
    getUser: vi.fn().mockResolvedValue(null),
    signinRedirect: vi.fn().mockResolvedValue(undefined),
    signinCallback: vi.fn().mockResolvedValue(userWith({ state: '/for-pharmacies' })),
    removeUser: vi.fn().mockResolvedValue(undefined),
    signoutRedirect: vi.fn().mockResolvedValue(undefined),
    metadataService: { getEndSessionEndpoint: vi.fn().mockResolvedValue(undefined) },
    ...overrides,
  } as unknown as AuthManager & {
    getUser: ReturnType<typeof vi.fn>;
    signinRedirect: ReturnType<typeof vi.fn>;
    signinCallback: ReturnType<typeof vi.fn>;
    removeUser: ReturnType<typeof vi.fn>;
    signoutRedirect: ReturnType<typeof vi.fn>;
    metadataService: { getEndSessionEndpoint: ReturnType<typeof vi.fn> };
  };
}

function Probe() {
  const auth = useAuth();
  return (
    <div>
      <p data-testid="status">{auth.status}</p>
      <p data-testid="failed">{String(auth.signInFailed)}</p>
      <button onClick={() => void auth.signIn('/for-pharmacies')}>sign in</button>
      <button onClick={() => void auth.signOut()}>sign out</button>
      <button onClick={() => void auth.completeSignIn().then((path) => (document.title = path))}>complete</button>
      <button onClick={() => void auth.getAccessToken().then((token) => (document.title = String(token)))}>token</button>
    </div>
  );
}

function renderWith(manager: AuthManager | null) {
  render(
    <AuthProvider manager={manager}>
      <Probe />
    </AuthProvider>,
  );
}

describe('AuthProvider', () => {
  it('reports that sign-in is unavailable when it is not configured', () => {
    renderWith(null);
    expect(screen.getByTestId('status')).toHaveTextContent('unavailable');
  });

  it('is signed out when there is no user in memory', async () => {
    renderWith(fakeManager());
    expect(screen.getByTestId('status')).toHaveTextContent('loading');
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('signedOut'));
  });

  it('is signed in with a user that has not expired', async () => {
    renderWith(fakeManager({ getUser: vi.fn().mockResolvedValue(userWith()) }));
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('signedIn'));
  });

  it('treats an expired user as signed out and gives no token', async () => {
    renderWith(fakeManager({ getUser: vi.fn().mockResolvedValue(userWith({ expiresInSeconds: -10 })) }));
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('signedOut'));
    await userEvent.click(screen.getByText('token'));
    await waitFor(() => expect(document.title).toBe('null'));
  });

  it('hands out the access token of a signed-in user', async () => {
    renderWith(fakeManager({ getUser: vi.fn().mockResolvedValue(userWith()) }));
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('signedIn'));
    await userEvent.click(screen.getByText('token'));
    await waitFor(() => expect(document.title).toBe('token-123'));
  });

  it('sends the person to the provider and remembers the page to return to', async () => {
    const manager = fakeManager();
    renderWith(manager);
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('signedOut'));
    await userEvent.click(screen.getByText('sign in'));
    expect(manager.signinRedirect).toHaveBeenCalledWith({ state: '/for-pharmacies' });
  });

  it('completes the sign-in once, even when asked twice, and returns the remembered page', async () => {
    const manager = fakeManager();
    renderWith(manager);
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('signedOut'));
    await userEvent.click(screen.getByText('complete'));
    await userEvent.click(screen.getByText('complete'));
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('signedIn'));
    expect(manager.signinCallback).toHaveBeenCalledTimes(1);
    expect(document.title).toBe('/for-pharmacies');
  });

  it('returns to the home page when the remembered page is not a path on this site', async () => {
    for (const state of ['https://evil.example/', '//evil.example/', undefined, 42]) {
      const manager = fakeManager({ signinCallback: vi.fn().mockResolvedValue(userWith({ state })) });
      document.title = '';
      const { unmount } = render(
        <AuthProvider manager={manager}>
          <Probe />
        </AuthProvider>,
      );
      await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('signedOut'));
      await userEvent.click(screen.getByText('complete'));
      await waitFor(() => expect(document.title).toBe('/'));
      unmount();
    }
  });

  it('signs out locally and then at the provider when it has an end-session address', async () => {
    const manager = fakeManager({
      getUser: vi.fn().mockResolvedValue(userWith()),
      metadataService: { getEndSessionEndpoint: vi.fn().mockResolvedValue('https://idp/logout') },
    });
    renderWith(manager);
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('signedIn'));
    await userEvent.click(screen.getByText('sign out'));
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('signedOut'));
    expect(manager.removeUser).toHaveBeenCalled();
    expect(manager.signoutRedirect).toHaveBeenCalled();
  });

  it('only signs out locally when the provider has no end-session address', async () => {
    const manager = fakeManager({ getUser: vi.fn().mockResolvedValue(userWith()) });
    renderWith(manager);
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('signedIn'));
    await userEvent.click(screen.getByText('sign out'));
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('signedOut'));
    expect(manager.removeUser).toHaveBeenCalled();
    expect(manager.signoutRedirect).not.toHaveBeenCalled();
  });

  it('reports a failed start of sign-in instead of failing silently, and clears it on the next try', async () => {
    const signinRedirect = vi.fn().mockRejectedValueOnce(new Error('discovery failed')).mockResolvedValue(undefined);
    renderWith(fakeManager({ signinRedirect }));
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('signedOut'));
    expect(screen.getByTestId('failed')).toHaveTextContent('false');

    await userEvent.click(screen.getByText('sign in'));
    await waitFor(() => expect(screen.getByTestId('failed')).toHaveTextContent('true'));

    await userEvent.click(screen.getByText('sign in'));
    await waitFor(() => expect(screen.getByTestId('failed')).toHaveTextContent('false'));
  });
});
