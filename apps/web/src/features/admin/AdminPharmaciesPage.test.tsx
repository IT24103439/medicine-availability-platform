import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeAuthManager, signedInManager } from '../../test/fakeAuth';
import { jsonResponse, mockFetch, renderRoute } from '../../test/renderRoute';

interface Row {
  id: string;
  name: string;
  localityId: number;
  localityName: string;
  districtName: string;
  address: string;
  phone: string | null;
  status: string;
  rejectionReason: string | null;
  createdAt: string;
  reviewedAt: string | null;
}

function row(overrides: Partial<Row> = {}): Row {
  return {
    id: 'p-1',
    name: 'Hillside Chemists',
    localityId: 7,
    localityName: 'Gampola',
    districtName: 'Kandy',
    address: '12 Temple Road',
    phone: '0812345678',
    status: 'PENDING',
    rejectionReason: null,
    createdAt: '2026-12-10T08:00:00Z',
    reviewedAt: null,
    ...overrides,
  };
}

interface Options {
  role?: string | null;
  rows?: Row[];
  totalPages?: number;
  decision?: (action: string, id: string, body: unknown) => Response;
  listStatus?: number;
}

function adminApi({ role = 'ADMIN', rows = [row()], totalPages = 1, decision, listStatus = 200 }: Options = {}) {
  const lists: URL[] = [];
  const decisions: { path: string; body: unknown; token: string }[] = [];
  const authHeaders: string[] = [];
  let current = rows;
  mockFetch((url, init) => {
    const headers = (init?.headers ?? {}) as Record<string, string>;
    if (url.pathname === '/api/v1/me') {
      return jsonResponse(role ? { role } : {});
    }
    if (url.pathname === '/api/v1/admin/pharmacies' && (init?.method ?? 'GET') === 'GET') {
      lists.push(url);
      authHeaders.push(headers.Authorization ?? '');
      if (listStatus !== 200) {
        return jsonResponse({ status: listStatus, code: 'FORBIDDEN' }, listStatus);
      }
      return jsonResponse({ content: current, page: Number(url.searchParams.get('page') ?? 0), size: 20, totalElements: current.length, totalPages });
    }
    const match = /^\/api\/v1\/admin\/pharmacies\/([^/]+)\/(approve|reject|suspend)$/.exec(url.pathname);
    if (match && init?.method === 'POST') {
      const body = init.body ? JSON.parse(String(init.body)) : null;
      decisions.push({ path: url.pathname, body, token: headers.Authorization ?? '' });
      if (decision) {
        return decision(match[2] ?? '', match[1] ?? '', body);
      }
      current = current.filter((item) => item.id !== match[1]);
      return jsonResponse(row({ status: 'APPROVED' }));
    }
    return jsonResponse({ status: 404, code: 'NOT_FOUND' }, 404);
  });
  return { lists, decisions, authHeaders };
}

describe('AdminPharmaciesPage', () => {
  it('says sign-in is not available when it is not configured', async () => {
    renderRoute('/admin/pharmacies');
    expect(await screen.findByText('Administrator sign-in is not available yet')).toBeInTheDocument();
  });

  it('asks a visitor to sign in and returns them to this page', async () => {
    const auth = fakeAuthManager();
    renderRoute('/admin/pharmacies', { auth });
    await userEvent.click(await screen.findByRole('button', { name: 'Sign in to continue' }));
    expect(auth.signinRedirect).toHaveBeenCalledWith({ state: '/admin/pharmacies' });
  });

  it('keeps pharmacy staff out and never asks for the review list', async () => {
    const { lists } = adminApi({ role: 'PHARMACY_STAFF' });
    renderRoute('/admin/pharmacies', { auth: signedInManager() });
    expect(await screen.findByText('This page is for administrators')).toBeInTheDocument();
    expect(lists).toHaveLength(0);
  });

  it('also keeps out someone the server refuses, whatever the page believed', async () => {
    adminApi({ listStatus: 403 });
    renderRoute('/admin/pharmacies', { auth: signedInManager() });
    expect(await screen.findByText('This page is for administrators')).toBeInTheDocument();
  });

  it('lists the pending registrations first, asking with the token', async () => {
    const { lists, authHeaders } = adminApi();
    renderRoute('/admin/pharmacies', { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Hillside Chemists' });
    expect(within(item).getByText('Gampola, Kandy')).toBeInTheDocument();
    expect(within(item).getByText('12 Temple Road')).toBeInTheDocument();
    expect(within(item).getByText('0812345678')).toBeInTheDocument();
    expect(within(item).getByText(/Registered 10 Dec 2026/)).toBeInTheDocument();
    expect(lists[0]?.searchParams.get('status')).toBe('PENDING');
    expect(authHeaders[0]).toBe('Bearer token-123');
  });

  it('approves a registration and refreshes the list', async () => {
    const { decisions, lists } = adminApi();
    renderRoute('/admin/pharmacies', { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Hillside Chemists' });
    await userEvent.click(within(item).getByRole('button', { name: /^Approve/ }));

    await waitFor(() => expect(screen.queryByRole('article', { name: 'Hillside Chemists' })).not.toBeInTheDocument());
    expect(decisions).toEqual([{ path: '/api/v1/admin/pharmacies/p-1/approve', body: null, token: 'Bearer token-123' }]);
    expect(lists.length).toBeGreaterThan(1);
    expect(screen.getByText('No pharmacies are waiting for review.')).toBeInTheDocument();
  });

  it('asks for a reason before rejecting and sends it trimmed', async () => {
    const { decisions } = adminApi();
    renderRoute('/admin/pharmacies', { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Hillside Chemists' });
    const user = userEvent.setup();
    await user.click(within(item).getByRole('button', { name: /^Reject/ }));

    await user.click(within(item).getByRole('button', { name: /^Send rejection/ }));
    expect(within(item).getByText('Give a reason of at least 3 characters.')).toBeInTheDocument();
    expect(decisions).toHaveLength(0);

    await user.type(within(item).getByLabelText(/Reason for rejecting/), '  Licence not shown  ');
    await user.click(within(item).getByRole('button', { name: /^Send rejection/ }));
    await waitFor(() => expect(decisions).toHaveLength(1));
    expect(decisions[0]).toMatchObject({ path: '/api/v1/admin/pharmacies/p-1/reject', body: { reason: 'Licence not shown' } });
  });

  it('can back out of a rejection without sending anything', async () => {
    const { decisions } = adminApi();
    renderRoute('/admin/pharmacies', { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Hillside Chemists' });
    const user = userEvent.setup();
    await user.click(within(item).getByRole('button', { name: /^Reject/ }));
    await user.click(within(item).getByRole('button', { name: /^Cancel/ }));
    expect(within(item).queryByLabelText(/Reason for rejecting/)).not.toBeInTheDocument();
    expect(decisions).toHaveLength(0);
  });

  it('offers only the decisions that the status allows', async () => {
    adminApi({
      rows: [
        row({ id: 'a', name: 'Approved One', status: 'APPROVED' }),
        row({ id: 's', name: 'Suspended One', status: 'SUSPENDED' }),
        row({ id: 'r', name: 'Rejected One', status: 'REJECTED', rejectionReason: 'Licence not shown' }),
      ],
    });
    renderRoute('/admin/pharmacies', { auth: signedInManager() });
    const approved = await screen.findByRole('article', { name: 'Approved One' });
    expect(within(approved).getByRole('button', { name: /^Suspend/ })).toBeInTheDocument();
    expect(within(approved).queryByRole('button', { name: /^Approve/ })).not.toBeInTheDocument();
    expect(within(approved).queryByRole('button', { name: /^Reject/ })).not.toBeInTheDocument();

    const suspended = screen.getByRole('article', { name: 'Suspended One' });
    expect(within(suspended).getByRole('button', { name: /^Reinstate/ })).toBeInTheDocument();

    const rejected = screen.getByRole('article', { name: 'Rejected One' });
    expect(within(rejected).getByText(/Licence not shown/)).toBeInTheDocument();
    expect(within(rejected).getByRole('button', { name: /^Approve on appeal/ })).toBeInTheDocument();
    expect(within(rejected).queryByRole('button', { name: /^Suspend/ })).not.toBeInTheDocument();
  });

  it('shows another status when the filter changes', async () => {
    const { lists } = adminApi();
    renderRoute('/admin/pharmacies', { auth: signedInManager() });
    await screen.findByRole('article', { name: 'Hillside Chemists' });
    await userEvent.selectOptions(screen.getByLabelText('Show'), 'Approved');
    await waitFor(() => expect(lists.at(-1)?.searchParams.get('status')).toBe('APPROVED'));
    await userEvent.selectOptions(screen.getByLabelText('Show'), 'All');
    await waitFor(() => expect(lists.at(-1)?.searchParams.has('status')).toBe(false));
  });

  it('moves between pages of a long list', async () => {
    const { lists } = adminApi({ totalPages: 2 });
    renderRoute('/admin/pharmacies', { auth: signedInManager() });
    await screen.findByRole('article', { name: 'Hillside Chemists' });
    expect(screen.getByRole('button', { name: 'Previous page' })).toBeDisabled();
    await userEvent.click(screen.getByRole('button', { name: 'Next page' }));
    await waitFor(() => expect(lists.at(-1)?.searchParams.get('page')).toBe('1'));
  });

  it('explains a conflict and reloads the list', async () => {
    const { lists } = adminApi({
      decision: () => jsonResponse({ status: 409, code: 'INVALID_STATUS_TRANSITION', detail: 'x' }, 409),
    });
    renderRoute('/admin/pharmacies', { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Hillside Chemists' });
    const before = lists.length;
    await userEvent.click(within(item).getByRole('button', { name: /^Approve/ }));
    expect(await screen.findByRole('alert')).toHaveTextContent('someone else');
    await waitFor(() => expect(lists.length).toBeGreaterThan(before));
  });

  it('shows a retryable error when the list cannot be loaded', async () => {
    adminApi({ listStatus: 500 });
    renderRoute('/admin/pharmacies', { auth: signedInManager() });
    expect(await screen.findByText('The pharmacies could not be loaded')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
  });
});
