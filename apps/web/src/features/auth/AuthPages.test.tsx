import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { fakeAuthManager, signedInUser } from '../../test/fakeAuth';
import { renderRoute } from '../../test/renderRoute';

describe('sign-in control', () => {
  it('shows no sign-in control when sign-in is not configured', async () => {
    renderRoute('/for-pharmacies');
    await screen.findByRole('heading', { name: /keep your pharmacy/i });
    expect(screen.queryByRole('button', { name: /sign in/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /sign out/i })).not.toBeInTheDocument();
  });

  it('offers sign-in to a visitor and sends them to the provider from the current page', async () => {
    const auth = fakeAuthManager();
    renderRoute('/for-pharmacies', { auth });
    await userEvent.click(await screen.findByRole('button', { name: 'Sign in' }));
    expect(auth.signinRedirect).toHaveBeenCalledWith({ state: '/for-pharmacies' });
  });

  it('offers sign-out to a signed-in person', async () => {
    const auth = fakeAuthManager({ getUser: vi.fn().mockResolvedValue(signedInUser()) });
    renderRoute('/', { auth });
    await userEvent.click(await screen.findByRole('button', { name: 'Sign out' }));
    expect(auth.removeUser).toHaveBeenCalled();
    expect(await screen.findByRole('button', { name: 'Sign in' })).toBeInTheDocument();
  });
});

describe('sign-in failure', () => {
  it('tells the visitor when the sign-in service cannot be reached', async () => {
    const auth = fakeAuthManager({ signinRedirect: vi.fn().mockRejectedValue(new Error('Failed to fetch')) });
    renderRoute('/for-pharmacies', { auth });
    await userEvent.click(await screen.findByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Sign-in is not available right now');
    expect(screen.queryByText(/Failed to fetch/)).not.toBeInTheDocument();
  });
});

describe('sign-in callback page', () => {
  it('finishes the sign-in and returns to the page the person came from', async () => {
    const auth = fakeAuthManager();
    const { router } = renderRoute('/auth/callback?code=abc&state=xyz', { auth });
    await waitFor(() => expect(router.state.location.pathname).toBe('/for-pharmacies'));
    expect(auth.signinCallback).toHaveBeenCalledTimes(1);
  });

  it('explains a failed sign-in and lets the person try again', async () => {
    const auth = fakeAuthManager({ signinCallback: vi.fn().mockRejectedValue(new Error('invalid state')) });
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
