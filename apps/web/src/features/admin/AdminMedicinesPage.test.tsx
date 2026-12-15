import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeAuthManager, signedInManager } from '../../test/fakeAuth';
import { jsonResponse, mockFetch, renderRoute } from '../../test/renderRoute';

interface Row {
  id: string;
  name: string;
  genericName: string | null;
  strength: string | null;
  dosageForm: string | null;
  active: boolean;
  createdAt: string;
}

function row(overrides: Partial<Row> = {}): Row {
  return {
    id: 'm-1',
    name: 'Panadol',
    genericName: 'Paracetamol',
    strength: '500 mg',
    dosageForm: 'Tablet',
    active: true,
    createdAt: '2026-12-10T08:00:00Z',
    ...overrides,
  };
}

interface Options {
  role?: string | null;
  rows?: Row[];
  totalPages?: number;
  listStatus?: number;
  write?: (method: string, path: string, body: unknown) => Response | undefined;
}

function catalogueApi({ role = 'ADMIN', rows = [row()], totalPages = 1, listStatus = 200, write }: Options = {}) {
  const lists: URL[] = [];
  const writes: { method: string; path: string; body: unknown; token: string }[] = [];
  const authHeaders: string[] = [];
  mockFetch((url, init) => {
    const method = init?.method ?? 'GET';
    const headers = (init?.headers ?? {}) as Record<string, string>;
    if (url.pathname === '/api/v1/me') {
      return jsonResponse(role ? { role } : {});
    }
    if (url.pathname === '/api/v1/admin/medicines' && method === 'GET') {
      lists.push(url);
      authHeaders.push(headers.Authorization ?? '');
      if (listStatus !== 200) {
        return jsonResponse({ status: listStatus, code: 'FORBIDDEN' }, listStatus);
      }
      return jsonResponse({ content: rows, page: Number(url.searchParams.get('page') ?? 0), size: 20, totalElements: rows.length, totalPages });
    }
    if (url.pathname.startsWith('/api/v1/admin/medicines') && method !== 'GET') {
      const body = init?.body ? JSON.parse(String(init.body)) : null;
      writes.push({ method, path: url.pathname, body, token: headers.Authorization ?? '' });
      return write?.(method, url.pathname, body) ?? jsonResponse(row(), method === 'POST' && url.pathname.endsWith('medicines') ? 201 : 200);
    }
    return jsonResponse({ status: 404, code: 'NOT_FOUND' }, 404);
  });
  return { lists, writes, authHeaders };
}

async function openAddForm() {
  await userEvent.click(await screen.findByRole('button', { name: 'Add a medicine' }));
  return screen.getByRole('form', { name: 'Add a medicine' });
}

describe('AdminMedicinesPage', () => {
  it('says sign-in is not available when it is not configured', async () => {
    renderRoute('/admin/medicines');
    expect(await screen.findByText('Administrator sign-in is not available yet')).toBeInTheDocument();
  });

  it('asks a visitor to sign in and returns them to this page', async () => {
    const auth = fakeAuthManager();
    renderRoute('/admin/medicines', { auth });
    await userEvent.click(await screen.findByRole('button', { name: 'Sign in to continue' }));
    expect(auth.signinRedirect).toHaveBeenCalledWith({ state: '/admin/medicines' });
  });

  it('keeps pharmacy staff out and never asks for the catalogue', async () => {
    const { lists } = catalogueApi({ role: 'PHARMACY_STAFF' });
    renderRoute('/admin/medicines', { auth: signedInManager() });
    expect(await screen.findByText('This page is for administrators')).toBeInTheDocument();
    expect(lists).toHaveLength(0);
  });

  it('also keeps out someone the server refuses, whatever the page believed', async () => {
    catalogueApi({ listStatus: 403 });
    renderRoute('/admin/medicines', { auth: signedInManager() });
    expect(await screen.findByText('This page is for administrators')).toBeInTheDocument();
  });

  it('lists active medicines first, asking with the token', async () => {
    const { lists, authHeaders } = catalogueApi();
    renderRoute('/admin/medicines', { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Panadol' });
    expect(within(item).getByText('Paracetamol')).toBeInTheDocument();
    expect(within(item).getByText('500 mg, Tablet')).toBeInTheDocument();
    expect(lists[0]?.searchParams.get('active')).toBe('true');
    expect(authHeaders[0]).toBe('Bearer token-123');
  });

  it('links the two administration pages', async () => {
    catalogueApi();
    renderRoute('/admin/medicines', { auth: signedInManager() });
    const nav = await screen.findByRole('navigation', { name: 'Administration' });
    expect(within(nav).getByRole('link', { name: 'Pharmacies' })).toHaveAttribute('href', '/admin/pharmacies');
    expect(within(nav).getByRole('link', { name: 'Medicines' })).toHaveAttribute('aria-current', 'page');
  });

  it('searches by name and starts again from the first page', async () => {
    const { lists } = catalogueApi();
    renderRoute('/admin/medicines', { auth: signedInManager() });
    await screen.findByRole('article', { name: 'Panadol' });
    await userEvent.type(screen.getByRole('searchbox', { name: 'Search the catalogue' }), '  para ');
    await userEvent.click(screen.getByRole('button', { name: 'Search' }));

    await waitFor(() => expect(lists.at(-1)?.searchParams.get('query')).toBe('para'));
    expect(lists.at(-1)?.searchParams.get('page')).toBe('0');
  });

  it('shows another state when the filter changes', async () => {
    const { lists } = catalogueApi();
    renderRoute('/admin/medicines', { auth: signedInManager() });
    await screen.findByRole('article', { name: 'Panadol' });
    await userEvent.selectOptions(screen.getByLabelText('Show'), 'Inactive');
    await waitFor(() => expect(lists.at(-1)?.searchParams.get('active')).toBe('false'));
    await userEvent.selectOptions(screen.getByLabelText('Show'), 'All');
    await waitFor(() => expect(lists.at(-1)?.searchParams.has('active')).toBe(false));
  });

  it('moves between pages of a long list', async () => {
    const { lists } = catalogueApi({ totalPages: 3 });
    renderRoute('/admin/medicines', { auth: signedInManager() });
    await screen.findByText('Page 1 of 3');
    await userEvent.click(screen.getByRole('button', { name: 'Next page' }));
    await waitFor(() => expect(lists.at(-1)?.searchParams.get('page')).toBe('1'));
  });

  it('shows an empty message when nothing matches', async () => {
    catalogueApi({ rows: [] });
    renderRoute('/admin/medicines', { auth: signedInManager() });
    expect(await screen.findByText('No medicines to show.')).toBeInTheDocument();
  });

  it('adds a medicine with trimmed text and refreshes the list', async () => {
    const { writes, lists } = catalogueApi();
    renderRoute('/admin/medicines', { auth: signedInManager() });
    const form = await openAddForm();
    await userEvent.type(within(form).getByLabelText('Name'), '  Brufen ');
    await userEvent.type(within(form).getByLabelText('Generic name (optional)'), 'Ibuprofen');
    await userEvent.type(within(form).getByLabelText('Strength (optional)'), '400 mg');
    await userEvent.click(within(form).getByRole('button', { name: 'Add medicine' }));

    await waitFor(() => expect(writes).toHaveLength(1));
    expect(writes[0]).toEqual({
      method: 'POST',
      path: '/api/v1/admin/medicines',
      body: { name: 'Brufen', genericName: 'Ibuprofen', strength: '400 mg' },
      token: 'Bearer token-123',
    });
    await waitFor(() => expect(screen.queryByRole('form', { name: 'Add a medicine' })).not.toBeInTheDocument());
    expect(lists.length).toBeGreaterThan(1);
  });

  it('asks for a name before sending anything', async () => {
    const { writes } = catalogueApi();
    renderRoute('/admin/medicines', { auth: signedInManager() });
    const form = await openAddForm();
    await userEvent.type(within(form).getByLabelText('Name'), '   ');
    await userEvent.click(within(form).getByRole('button', { name: 'Add medicine' }));

    expect(await within(form).findByText('Enter the medicine name.')).toBeInTheDocument();
    expect(writes).toHaveLength(0);
  });

  it('explains a duplicate and keeps what was typed', async () => {
    catalogueApi({
      write: () => jsonResponse({ status: 409, code: 'MEDICINE_ALREADY_EXISTS' }, 409),
    });
    renderRoute('/admin/medicines', { auth: signedInManager() });
    const form = await openAddForm();
    await userEvent.type(within(form).getByLabelText('Name'), 'Panadol');
    await userEvent.click(within(form).getByRole('button', { name: 'Add medicine' }));

    expect(await within(form).findByRole('alert')).toHaveTextContent('already in the catalogue');
    expect(within(form).getByLabelText('Name')).toHaveValue('Panadol');
  });

  it('shows a retryable message when saving fails for another reason', async () => {
    catalogueApi({ write: () => jsonResponse({ status: 503, code: 'UNAVAILABLE' }, 503) });
    renderRoute('/admin/medicines', { auth: signedInManager() });
    const form = await openAddForm();
    await userEvent.type(within(form).getByLabelText('Name'), 'Panadol');
    await userEvent.click(within(form).getByRole('button', { name: 'Add medicine' }));

    expect(await within(form).findByRole('alert')).toHaveTextContent('could not be reached');
  });

  it('edits a medicine, starting from its current details', async () => {
    const { writes } = catalogueApi();
    renderRoute('/admin/medicines', { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Panadol' });
    await userEvent.click(within(item).getByRole('button', { name: /^Edit/ }));

    const form = screen.getByRole('form', { name: 'Edit Panadol' });
    expect(within(form).getByLabelText('Name')).toHaveValue('Panadol');
    expect(within(form).getByLabelText('Strength (optional)')).toHaveValue('500 mg');
    await userEvent.clear(within(form).getByLabelText('Strength (optional)'));
    await userEvent.type(within(form).getByLabelText('Strength (optional)'), '1 g');
    await userEvent.click(within(form).getByRole('button', { name: 'Save changes' }));

    await waitFor(() => expect(writes).toHaveLength(1));
    expect(writes[0]).toEqual({
      method: 'PUT',
      path: '/api/v1/admin/medicines/m-1',
      body: { name: 'Panadol', genericName: 'Paracetamol', strength: '1 g', dosageForm: 'Tablet' },
      token: 'Bearer token-123',
    });
    await waitFor(() => expect(screen.queryByRole('form', { name: 'Edit Panadol' })).not.toBeInTheDocument());
  });

  it('can back out of an edit without sending anything', async () => {
    const { writes } = catalogueApi();
    renderRoute('/admin/medicines', { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Panadol' });
    await userEvent.click(within(item).getByRole('button', { name: /^Edit/ }));
    await userEvent.click(screen.getByRole('button', { name: 'Cancel' }));

    expect(screen.queryByRole('form', { name: 'Edit Panadol' })).not.toBeInTheDocument();
    expect(writes).toHaveLength(0);
  });

  it('deactivates an active medicine and activates an inactive one', async () => {
    const { writes } = catalogueApi({
      rows: [row(), row({ id: 'm-2', name: 'Brufen', active: false })],
    });
    renderRoute('/admin/medicines', { auth: signedInManager() });
    const active = await screen.findByRole('article', { name: 'Panadol' });
    expect(within(active).queryByRole('button', { name: /^Activate/ })).not.toBeInTheDocument();
    await userEvent.click(within(active).getByRole('button', { name: /^Deactivate/ }));
    await waitFor(() => expect(writes).toHaveLength(1));

    const inactive = screen.getByRole('article', { name: 'Brufen' });
    expect(within(inactive).getByText('Inactive')).toBeInTheDocument();
    await userEvent.click(within(inactive).getByRole('button', { name: /^Activate/ }));
    await waitFor(() => expect(writes).toHaveLength(2));

    expect(writes.map((entry) => entry.path)).toEqual([
      '/api/v1/admin/medicines/m-1/deactivate',
      '/api/v1/admin/medicines/m-2/activate',
    ]);
    expect(writes.every((entry) => entry.method === 'POST' && entry.token === 'Bearer token-123')).toBe(true);
  });

  it('shows a retryable error when the list cannot be loaded', async () => {
    catalogueApi({ listStatus: 500 });
    renderRoute('/admin/medicines', { auth: signedInManager() });
    expect(await screen.findByText('The medicines could not be loaded')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
  });
});
