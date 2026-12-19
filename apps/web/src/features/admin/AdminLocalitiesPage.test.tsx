import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { signedInManager } from '../../test/fakeAuth';
import { jsonResponse, mockFetch, renderRoute } from '../../test/renderRoute';

interface Row {
  id: number;
  name: string;
  districtName: string;
}

const KANDY: Row = { id: 7, name: 'Teldeniya', districtName: 'Kandy' };

interface Options {
  role?: string;
  rows?: Row[];
  totalPages?: number;
  listStatus?: number;
  write?: (method: string, path: string) => Response | undefined;
}

function localityApi({ role = 'ADMIN', rows = [KANDY], totalPages = 1, listStatus = 200, write }: Options = {}) {
  const lists: URL[] = [];
  const writes: { method: string; path: string; body: unknown; token: string }[] = [];
  mockFetch((url, init) => {
    const method = init?.method ?? 'GET';
    const headers = (init?.headers ?? {}) as Record<string, string>;
    if (url.pathname === '/api/v1/me') {
      return jsonResponse({ role });
    }
    if (url.pathname === '/api/v1/admin/localities' && method === 'GET') {
      lists.push(url);
      if (listStatus !== 200) {
        return jsonResponse({ status: listStatus, code: 'FORBIDDEN' }, listStatus);
      }
      return jsonResponse({ content: rows, page: 0, size: 20, totalElements: rows.length, totalPages });
    }
    if (url.pathname.startsWith('/api/v1/admin/localities')) {
      const body = init?.body ? JSON.parse(String(init.body)) : null;
      writes.push({ method, path: url.pathname, body, token: headers.Authorization ?? '' });
      return write?.(method, url.pathname) ?? jsonResponse(KANDY, method === 'POST' ? 201 : 200);
    }
    return jsonResponse({ status: 404, code: 'NOT_FOUND' }, 404);
  });
  return { lists, writes };
}

describe('AdminLocalitiesPage', () => {
  it('keeps pharmacy staff out and never asks for localities', async () => {
    const { lists } = localityApi({ role: 'PHARMACY_STAFF' });
    renderRoute('/admin/localities', { auth: signedInManager() });
    expect(await screen.findByText('This page is for administrators')).toBeInTheDocument();
    expect(lists).toHaveLength(0);
  });

  it('also keeps out someone the server refuses', async () => {
    localityApi({ listStatus: 403 });
    renderRoute('/admin/localities', { auth: signedInManager() });
    expect(await screen.findByText('This page is for administrators')).toBeInTheDocument();
  });

  it('lists localities with their district and links the admin pages', async () => {
    localityApi();
    renderRoute('/admin/localities', { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Teldeniya' });
    expect(within(item).getByText('Kandy')).toBeInTheDocument();
    const nav = screen.getByRole('navigation', { name: 'Administration' });
    expect(within(nav).getByRole('link', { name: 'Localities' })).toHaveAttribute('aria-current', 'page');
  });

  it('filters by district and starts again from the first page', async () => {
    const { lists } = localityApi({ totalPages: 3 });
    renderRoute('/admin/localities', { auth: signedInManager() });
    await screen.findByText('Page 1 of 3');
    expect(lists[0]?.searchParams.has('district')).toBe(false);
    await userEvent.click(screen.getByRole('button', { name: 'Next page' }));
    await waitFor(() => expect(lists.at(-1)?.searchParams.get('page')).toBe('1'));
    await userEvent.selectOptions(screen.getByLabelText('District'), 'Kandy');
    await waitFor(() => expect(lists.at(-1)?.searchParams.get('district')).toBe('Kandy'));
    expect(lists.at(-1)?.searchParams.get('page')).toBe('0');
  });

  it('shows an empty message when there are none', async () => {
    localityApi({ rows: [] });
    renderRoute('/admin/localities', { auth: signedInManager() });
    expect(await screen.findByText('No localities to show.')).toBeInTheDocument();
  });

  it('adds a locality with trimmed text and refreshes the list', async () => {
    const { lists, writes } = localityApi();
    renderRoute('/admin/localities', { auth: signedInManager() });
    await userEvent.click(await screen.findByRole('button', { name: 'Add a locality' }));
    const form = screen.getByRole('form', { name: 'Add a locality' });
    await userEvent.selectOptions(within(form).getByLabelText('District'), 'Kandy');
    await userEvent.type(within(form).getByLabelText('Name'), '  Pilimatalawa ');
    await userEvent.click(within(form).getByRole('button', { name: 'Add locality' }));

    await waitFor(() => expect(writes).toHaveLength(1));
    expect(writes[0]).toMatchObject({
      method: 'POST',
      path: '/api/v1/admin/localities',
      body: { districtName: 'Kandy', name: 'Pilimatalawa' },
      token: 'Bearer token-123',
    });
    await waitFor(() => expect(lists.length).toBeGreaterThan(1));
    expect(screen.queryByRole('form', { name: 'Add a locality' })).not.toBeInTheDocument();
  });

  it('asks for a district and a name before sending anything', async () => {
    const { writes } = localityApi();
    renderRoute('/admin/localities', { auth: signedInManager() });
    await userEvent.click(await screen.findByRole('button', { name: 'Add a locality' }));
    await userEvent.click(screen.getByRole('button', { name: 'Add locality' }));
    expect(screen.getByText('Choose the district.')).toBeInTheDocument();
    expect(screen.getByText('Enter the locality name.')).toBeInTheDocument();
    expect(writes).toHaveLength(0);
  });

  it('explains a duplicate name and keeps the form open', async () => {
    localityApi({ write: () => jsonResponse({ status: 409, code: 'LOCALITY_ALREADY_EXISTS' }, 409) });
    renderRoute('/admin/localities', { auth: signedInManager() });
    await userEvent.click(await screen.findByRole('button', { name: 'Add a locality' }));
    const form = screen.getByRole('form', { name: 'Add a locality' });
    await userEvent.selectOptions(within(form).getByLabelText('District'), 'Kandy');
    await userEvent.type(within(form).getByLabelText('Name'), 'Teldeniya');
    await userEvent.click(within(form).getByRole('button', { name: 'Add locality' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('already has a locality with that name');
    expect(screen.getByRole('form', { name: 'Add a locality' })).toBeInTheDocument();
  });

  it('renames a locality, sending only the new name', async () => {
    const { writes } = localityApi();
    renderRoute('/admin/localities', { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Teldeniya' });
    await userEvent.click(within(item).getByRole('button', { name: /^Rename/ }));
    const form = screen.getByRole('form', { name: 'Rename Teldeniya' });
    const field = within(form).getByLabelText('Name');
    expect(field).toHaveValue('Teldeniya');
    await userEvent.clear(field);
    await userEvent.type(field, 'Teldeniya Town');
    await userEvent.click(within(form).getByRole('button', { name: 'Save name' }));

    await waitFor(() => expect(writes).toHaveLength(1));
    expect(writes[0]).toMatchObject({ method: 'PUT', path: '/api/v1/admin/localities/7', body: { name: 'Teldeniya Town' } });
  });

  it('cancels a rename without sending anything', async () => {
    const { writes } = localityApi();
    renderRoute('/admin/localities', { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Teldeniya' });
    await userEvent.click(within(item).getByRole('button', { name: /^Rename/ }));
    await userEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    expect(screen.queryByRole('form', { name: 'Rename Teldeniya' })).not.toBeInTheDocument();
    expect(writes).toHaveLength(0);
  });
});
