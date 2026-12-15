import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeAuthManager, signedInManager } from '../../test/fakeAuth';
import { jsonResponse, mockFetch, renderRoute } from '../../test/renderRoute';

interface Entry {
  medicineId: string;
  medicineName: string;
  genericName: string | null;
  strength: string | null;
  dosageForm: string | null;
  medicineActive: boolean;
  status: 'AVAILABLE' | 'UNAVAILABLE';
  publicStatus: 'AVAILABLE' | 'UNAVAILABLE' | 'UNKNOWN';
  lastConfirmedAt: string;
}

const HOURS_AGO_2 = new Date(Date.now() - 2 * 3_600_000).toISOString();
const HOURS_AGO_100 = new Date(Date.now() - 100 * 3_600_000).toISOString();

function entry(overrides: Partial<Entry> = {}): Entry {
  return {
    medicineId: 'm-1',
    medicineName: 'Panadol',
    genericName: 'Paracetamol',
    strength: '500 mg',
    dosageForm: 'Tablet',
    medicineActive: true,
    status: 'AVAILABLE',
    publicStatus: 'AVAILABLE',
    lastConfirmedAt: HOURS_AGO_2,
    ...overrides,
  };
}

const CATALOGUE = [
  { id: 'm-9', name: 'Brufen', genericName: 'Ibuprofen', strength: '400 mg', dosageForm: 'Tablet', active: true, createdAt: '2026-12-01T00:00:00Z' },
];

interface Options {
  entries?: Entry[];
  totalPages?: number;
  listFailure?: { status: number; code: string };
  write?: (method: string, path: string) => Response | undefined;
}

function staffApi({ entries = [entry()], totalPages = 1, listFailure, write }: Options = {}) {
  const lists: URL[] = [];
  const writes: { method: string; path: string; body: unknown; token: string }[] = [];
  const searches: URL[] = [];
  const authHeaders: string[] = [];
  mockFetch((url, init) => {
    const method = init?.method ?? 'GET';
    const headers = (init?.headers ?? {}) as Record<string, string>;
    if (url.pathname === '/api/v1/me') {
      return jsonResponse({ role: 'PHARMACY_STAFF' });
    }
    if (url.pathname === '/api/v1/me/pharmacy/availability' && method === 'GET') {
      lists.push(url);
      authHeaders.push(headers.Authorization ?? '');
      if (listFailure) {
        return jsonResponse({ ...listFailure }, listFailure.status);
      }
      return jsonResponse({ content: entries, page: Number(url.searchParams.get('page') ?? 0), size: 20, totalElements: entries.length, totalPages });
    }
    if (url.pathname.startsWith('/api/v1/me/pharmacy/availability/')) {
      const body = init?.body ? JSON.parse(String(init.body)) : null;
      writes.push({ method, path: url.pathname, body, token: headers.Authorization ?? '' });
      const custom = write?.(method, url.pathname);
      if (custom) {
        return custom;
      }
      return method === 'DELETE' ? new Response(null, { status: 204 }) : jsonResponse(entry());
    }
    if (url.pathname === '/api/v1/medicines') {
      searches.push(url);
      return jsonResponse({ content: CATALOGUE, page: 0, size: 20, totalElements: 1, totalPages: 1 });
    }
    return jsonResponse({ status: 404, code: 'NOT_FOUND' }, 404);
  });
  return { lists, writes, searches, authHeaders };
}

const PATH = '/my-pharmacy/medicines';

describe('MyMedicinesPage', () => {
  it('says sign-in is not available when it is not configured', async () => {
    renderRoute(PATH);
    expect(await screen.findByText('Pharmacy sign-in is not available yet')).toBeInTheDocument();
  });

  it('asks a visitor to sign in and returns them to this page', async () => {
    const auth = fakeAuthManager();
    renderRoute(PATH, { auth });
    await userEvent.click(await screen.findByRole('button', { name: 'Sign in to continue' }));
    expect(auth.signinRedirect).toHaveBeenCalledWith({ state: PATH });
  });

  it('sends a person without a pharmacy to register one', async () => {
    staffApi({ listFailure: { status: 404, code: 'PHARMACY_NOT_REGISTERED' } });
    renderRoute(PATH, { auth: signedInManager() });
    expect(await screen.findByText('You have not registered a pharmacy')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Go to my pharmacy' })).toHaveAttribute('href', '/my-pharmacy');
  });

  it('explains that the pharmacy must be approved first', async () => {
    staffApi({ listFailure: { status: 409, code: 'PHARMACY_NOT_APPROVED' } });
    renderRoute(PATH, { auth: signedInManager() });
    expect(await screen.findByText('Your pharmacy is not approved')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Go to my pharmacy' })).toBeInTheDocument();
  });

  it('says administrators have no pharmacy to manage', async () => {
    staffApi({ listFailure: { status: 403, code: 'FORBIDDEN' } });
    renderRoute(PATH, { auth: signedInManager() });
    expect(await screen.findByText('This page is for pharmacy staff')).toBeInTheDocument();
  });

  it('lists the pharmacy medicines with their status, asking with the token', async () => {
    const { lists, authHeaders } = staffApi();
    renderRoute(PATH, { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Panadol' });
    expect(within(item).getByText('Paracetamol, 500 mg, Tablet')).toBeInTheDocument();
    expect(within(item).getByText('Available')).toBeInTheDocument();
    expect(within(item).getByText('Confirmed 2 hours ago')).toBeInTheDocument();
    expect(lists[0]?.searchParams.get('page')).toBe('0');
    expect(authHeaders[0]).toBe('Bearer token-123');
  });

  it('says when no medicines are listed yet', async () => {
    staffApi({ entries: [] });
    renderRoute(PATH, { auth: signedInManager() });
    expect(await screen.findByText('You have not listed any medicines yet.')).toBeInTheDocument();
  });

  it('points out an entry that customers now see as unknown', async () => {
    staffApi({ entries: [entry({ publicStatus: 'UNKNOWN', lastConfirmedAt: HOURS_AGO_100 })] });
    renderRoute(PATH, { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Panadol' });
    expect(within(item).getByText('Unknown')).toBeInTheDocument();
    expect(within(item).getByText(/Customers see this as unknown/)).toBeInTheDocument();
  });

  it('confirms the current status and refreshes the list', async () => {
    const { writes, lists } = staffApi();
    renderRoute(PATH, { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Panadol' });
    await userEvent.click(within(item).getByRole('button', { name: /^Confirm still available/ }));

    await waitFor(() => expect(writes).toHaveLength(1));
    expect(writes[0]).toEqual({ method: 'POST', path: '/api/v1/me/pharmacy/availability/m-1/confirm', body: null, token: 'Bearer token-123' });
    await waitFor(() => expect(lists.length).toBeGreaterThan(1));
  });

  it('offers the opposite status and sends it', async () => {
    const { writes } = staffApi({ entries: [entry({ status: 'UNAVAILABLE', publicStatus: 'UNAVAILABLE' })] });
    renderRoute(PATH, { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Panadol' });
    expect(within(item).getByRole('button', { name: /^Confirm still not available/ })).toBeInTheDocument();
    await userEvent.click(within(item).getByRole('button', { name: /^Mark available/ }));

    await waitFor(() => expect(writes).toHaveLength(1));
    expect(writes[0]).toMatchObject({ method: 'PUT', path: '/api/v1/me/pharmacy/availability/m-1', body: { status: 'AVAILABLE' } });
  });

  it('stops listing a medicine', async () => {
    const { writes } = staffApi();
    renderRoute(PATH, { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Panadol' });
    await userEvent.click(within(item).getByRole('button', { name: /^Remove/ }));

    await waitFor(() => expect(writes).toHaveLength(1));
    expect(writes[0]).toMatchObject({ method: 'DELETE', path: '/api/v1/me/pharmacy/availability/m-1', token: 'Bearer token-123' });
  });

  it('shows why a change was refused and reloads the list', async () => {
    const { lists } = staffApi({ write: () => jsonResponse({ status: 404, code: 'AVAILABILITY_NOT_FOUND' }, 404) });
    renderRoute(PATH, { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Panadol' });
    await userEvent.click(within(item).getByRole('button', { name: /^Confirm still available/ }));

    expect(await within(item).findByRole('alert')).toHaveTextContent('no longer on your list');
    await waitFor(() => expect(lists.length).toBeGreaterThan(1));
  });

  it('searches the catalogue and lists the chosen medicine as available', async () => {
    const { searches, writes, authHeaders } = staffApi();
    renderRoute(PATH, { auth: signedInManager() });
    await screen.findByRole('article', { name: 'Panadol' });
    await userEvent.type(screen.getByRole('searchbox', { name: 'Find a medicine to add' }), ' bruf ');
    await userEvent.click(screen.getByRole('button', { name: 'Search medicines' }));

    const results = await screen.findByRole('list', { name: 'Search results' });
    expect(searches[0]?.searchParams.get('query')).toBe('bruf');
    expect(authHeaders.length).toBeGreaterThan(0);
    expect(within(results).getByText('Brufen', { selector: 'p' })).toBeInTheDocument();
    expect(within(results).getByText('Ibuprofen, 400 mg, Tablet')).toBeInTheDocument();
    await userEvent.click(within(results).getByRole('button', { name: /^Mark available/ }));

    await waitFor(() => expect(writes).toHaveLength(1));
    expect(writes[0]).toMatchObject({ method: 'PUT', path: '/api/v1/me/pharmacy/availability/m-9', body: { status: 'AVAILABLE' } });
  });

  it('can list a searched medicine as not available', async () => {
    const { writes } = staffApi();
    renderRoute(PATH, { auth: signedInManager() });
    await screen.findByRole('article', { name: 'Panadol' });
    await userEvent.type(screen.getByRole('searchbox', { name: 'Find a medicine to add' }), 'bruf');
    await userEvent.click(screen.getByRole('button', { name: 'Search medicines' }));
    const results = await screen.findByRole('list', { name: 'Search results' });
    await userEvent.click(within(results).getByRole('button', { name: /^Mark not available/ }));

    await waitFor(() => expect(writes).toHaveLength(1));
    expect(writes[0]?.body).toEqual({ status: 'UNAVAILABLE' });
  });

  it('says when the search finds nothing', async () => {
    staffApi();
    renderRoute(PATH, { auth: signedInManager() });
    await screen.findByRole('article', { name: 'Panadol' });
    mockFetch((url) =>
      url.pathname === '/api/v1/medicines'
        ? jsonResponse({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 })
        : jsonResponse({ content: [entry()], page: 0, size: 20, totalElements: 1, totalPages: 1 }),
    );
    await userEvent.type(screen.getByRole('searchbox', { name: 'Find a medicine to add' }), 'zzz');
    await userEvent.click(screen.getByRole('button', { name: 'Search medicines' }));

    expect(await screen.findByText('No medicines match that search.')).toBeInTheDocument();
  });

  it('moves between pages of a long list', async () => {
    const { lists } = staffApi({ totalPages: 3 });
    renderRoute(PATH, { auth: signedInManager() });
    await screen.findByText('Page 1 of 3');
    await userEvent.click(screen.getByRole('button', { name: 'Next page' }));
    await waitFor(() => expect(lists.at(-1)?.searchParams.get('page')).toBe('1'));
  });

  it('lets the person retry when the list cannot be loaded', async () => {
    staffApi({ listFailure: { status: 500, code: 'INTERNAL_ERROR' } });
    renderRoute(PATH, { auth: signedInManager() });
    expect(await screen.findByText('Your medicines could not be loaded')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
  });
});
