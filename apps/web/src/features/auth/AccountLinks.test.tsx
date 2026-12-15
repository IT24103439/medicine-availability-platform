import { screen, waitFor } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { fakeAuthManager, signedInManager } from '../../test/fakeAuth';
import { jsonResponse, mockFetch, renderRoute } from '../../test/renderRoute';

function meApi(respond: () => Response) {
  const tokens: string[] = [];
  mockFetch((url, init) => {
    if (url.pathname === '/api/v1/me') {
      tokens.push(((init?.headers ?? {}) as Record<string, string>).Authorization ?? '');
      return respond();
    }
    return jsonResponse({ status: 404, code: 'NOT_FOUND' }, 404);
  });
  return tokens;
}

describe('account links in the header', () => {
  it('shows none when sign-in is not configured, and asks the API nothing', async () => {
    const tokens = meApi(() => jsonResponse({ role: 'ADMIN' }));
    renderRoute('/for-pharmacies');
    await screen.findByRole('heading', { name: /keep your pharmacy/i });
    expect(screen.queryByRole('link', { name: 'Administration' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'My pharmacy' })).not.toBeInTheDocument();
    expect(tokens).toHaveLength(0);
  });

  it('shows none to a visitor who is signed out', async () => {
    const tokens = meApi(() => jsonResponse({ role: 'ADMIN' }));
    renderRoute('/for-pharmacies', { auth: fakeAuthManager() });
    await screen.findByRole('button', { name: 'Sign in' });
    expect(screen.queryByRole('link', { name: 'Administration' })).not.toBeInTheDocument();
    expect(tokens).toHaveLength(0);
  });

  it('shows the administration link to an administrator, asking with the token', async () => {
    const tokens = meApi(() => jsonResponse({ role: 'ADMIN' }));
    renderRoute('/for-pharmacies', { auth: signedInManager() });
    const link = await screen.findByRole('link', { name: 'Administration' });
    expect(link).toHaveAttribute('href', '/admin/pharmacies');
    expect(screen.queryByRole('link', { name: 'My pharmacy' })).not.toBeInTheDocument();
    expect(tokens).toEqual(['Bearer token-123']);
  });

  it.each([['PHARMACY_STAFF'], [null]])('shows "My pharmacy" for the role %s', async (role) => {
    meApi(() => jsonResponse(role ? { role } : {}));
    renderRoute('/for-pharmacies', { auth: signedInManager() });
    const link = await screen.findByRole('link', { name: 'My pharmacy' });
    expect(link).toHaveAttribute('href', '/my-pharmacy');
    expect(screen.queryByRole('link', { name: 'Administration' })).not.toBeInTheDocument();
  });

  it('shows no account link when the role cannot be loaded', async () => {
    meApi(() => jsonResponse({ status: 500, code: 'INTERNAL_ERROR' }, 500));
    renderRoute('/for-pharmacies', { auth: signedInManager() });
    await screen.findByRole('button', { name: 'Sign out' });
    await waitFor(() => expect(screen.queryByRole('link', { name: 'My pharmacy' })).not.toBeInTheDocument());
    expect(screen.queryByRole('link', { name: 'Administration' })).not.toBeInTheDocument();
  });
});
