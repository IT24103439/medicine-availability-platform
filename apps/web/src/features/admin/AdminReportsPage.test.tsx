import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeAuthManager, signedInManager } from '../../test/fakeAuth';
import { jsonResponse, mockFetch, renderRoute } from '../../test/renderRoute';

interface Row {
  id: string;
  pharmacyId: string;
  pharmacyName: string | null;
  medicineId: string | null;
  medicineName: string | null;
  strength: string | null;
  dosageForm: string | null;
  reportType: string;
  description: string;
  status: string;
  createdAt: string;
  resolvedAt: string | null;
}

function row(overrides: Partial<Row> = {}): Row {
  return {
    id: 'r-1',
    pharmacyId: 'ph-1',
    pharmacyName: 'Hillside Chemists',
    medicineId: 'm-1',
    medicineName: 'Panadol',
    strength: '500 mg',
    dosageForm: 'Tablet',
    reportType: 'INCORRECT_AVAILABILITY',
    description: 'Listed as available but the shelf was empty.',
    status: 'OPEN',
    createdAt: '2026-12-10T08:00:00Z',
    resolvedAt: null,
    ...overrides,
  };
}

interface Options {
  role?: string | null;
  rows?: Row[];
  totalPages?: number;
  listStatus?: number;
  decision?: (action: string, id: string) => Response | undefined;
}

function reportsApi({ role = 'ADMIN', rows = [row()], totalPages = 1, listStatus = 200, decision }: Options = {}) {
  const lists: URL[] = [];
  const decisions: { path: string; token: string }[] = [];
  const authHeaders: string[] = [];
  let current = rows;
  mockFetch((url, init) => {
    const method = init?.method ?? 'GET';
    const headers = (init?.headers ?? {}) as Record<string, string>;
    if (url.pathname === '/api/v1/me') {
      return jsonResponse(role ? { role } : {});
    }
    if (url.pathname === '/api/v1/admin/reports' && method === 'GET') {
      lists.push(url);
      authHeaders.push(headers.Authorization ?? '');
      if (listStatus !== 200) {
        return jsonResponse({ status: listStatus, code: 'FORBIDDEN' }, listStatus);
      }
      return jsonResponse({ content: current, page: Number(url.searchParams.get('page') ?? 0), size: 20, totalElements: current.length, totalPages });
    }
    const match = /^\/api\/v1\/admin\/reports\/([^/]+)\/(resolve|dismiss)$/.exec(url.pathname);
    if (match && method === 'POST') {
      decisions.push({ path: url.pathname, token: headers.Authorization ?? '' });
      const custom = decision?.(match[2] ?? '', match[1] ?? '');
      if (custom) {
        return custom;
      }
      current = current.filter((item) => item.id !== match[1]);
      return jsonResponse(row({ status: match[2] === 'resolve' ? 'RESOLVED' : 'DISMISSED' }));
    }
    return jsonResponse({ status: 404, code: 'NOT_FOUND' }, 404);
  });
  return { lists, decisions, authHeaders };
}

describe('AdminReportsPage', () => {
  it('says sign-in is not available when it is not configured', async () => {
    renderRoute('/admin/reports');
    expect(await screen.findByText('Administrator sign-in is not available yet')).toBeInTheDocument();
  });

  it('asks a visitor to sign in and returns them to this page', async () => {
    const auth = fakeAuthManager();
    renderRoute('/admin/reports', { auth });
    await userEvent.click(await screen.findByRole('button', { name: 'Sign in to continue' }));
    expect(auth.signinRedirect).toHaveBeenCalledWith({ state: '/admin/reports' });
  });

  it('keeps pharmacy staff out and never asks for the reports', async () => {
    const { lists } = reportsApi({ role: 'PHARMACY_STAFF' });
    renderRoute('/admin/reports', { auth: signedInManager() });
    expect(await screen.findByText('This page is for administrators')).toBeInTheDocument();
    expect(lists).toHaveLength(0);
  });

  it('also keeps out someone the server refuses, whatever the page believed', async () => {
    reportsApi({ listStatus: 403 });
    renderRoute('/admin/reports', { auth: signedInManager() });
    expect(await screen.findByText('This page is for administrators')).toBeInTheDocument();
  });

  it('is linked from the other administration pages', async () => {
    reportsApi();
    renderRoute('/admin/reports', { auth: signedInManager() });
    const nav = await screen.findByRole('navigation', { name: 'Administration' });
    expect(within(nav).getByRole('link', { name: 'Reports' })).toHaveAttribute('aria-current', 'page');
    expect(within(nav).getByRole('link', { name: 'Pharmacies' })).toHaveAttribute('href', '/admin/pharmacies');
  });

  it('lists open reports first, asking with the token', async () => {
    const { lists, authHeaders } = reportsApi();
    renderRoute('/admin/reports', { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Hillside Chemists' });
    expect(within(item).getByText('Availability is wrong')).toBeInTheDocument();
    expect(within(item).getByText('Panadol, 500 mg, Tablet')).toBeInTheDocument();
    expect(within(item).getByText('Listed as available but the shelf was empty.')).toBeInTheDocument();
    expect(within(item).getByText(/Reported 10 Dec 2026/)).toBeInTheDocument();
    expect(within(item).getByRole('link', { name: /^View pharmacy page/ })).toHaveAttribute('href', '/pharmacies/ph-1');
    expect(lists[0]?.searchParams.get('status')).toBe('OPEN');
    expect(authHeaders[0]).toBe('Bearer token-123');
  });

  it('describes a report about the pharmacy rather than a medicine', async () => {
    reportsApi({ rows: [row({ reportType: 'INCORRECT_PHARMACY_INFORMATION', medicineId: null, medicineName: null, strength: null, dosageForm: null })] });
    renderRoute('/admin/reports', { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Hillside Chemists' });
    expect(within(item).getByText('Pharmacy information is wrong')).toBeInTheDocument();
    expect(within(item).queryByText(/Panadol/)).not.toBeInTheDocument();
  });

  it('resolves a report and refreshes the list', async () => {
    const { decisions, lists } = reportsApi();
    renderRoute('/admin/reports', { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Hillside Chemists' });
    await userEvent.click(within(item).getByRole('button', { name: /^Mark resolved/ }));

    await waitFor(() => expect(screen.queryByRole('article', { name: 'Hillside Chemists' })).not.toBeInTheDocument());
    expect(decisions).toEqual([{ path: '/api/v1/admin/reports/r-1/resolve', token: 'Bearer token-123' }]);
    expect(lists.length).toBeGreaterThan(1);
    expect(screen.getByText('No open reports.')).toBeInTheDocument();
  });

  it('dismisses a report', async () => {
    const { decisions } = reportsApi();
    renderRoute('/admin/reports', { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Hillside Chemists' });
    await userEvent.click(within(item).getByRole('button', { name: /^Dismiss/ }));

    await waitFor(() => expect(decisions).toHaveLength(1));
    expect(decisions[0]?.path).toBe('/api/v1/admin/reports/r-1/dismiss');
  });

  it('offers no decision on a closed report', async () => {
    reportsApi({ rows: [row({ status: 'RESOLVED', resolvedAt: '2026-12-11T09:00:00Z' })] });
    renderRoute('/admin/reports', { auth: signedInManager() });
    await userEvent.selectOptions(await screen.findByLabelText('Show'), 'Resolved');
    const item = await screen.findByRole('article', { name: 'Hillside Chemists' });
    expect(within(item).getByText('Resolved')).toBeInTheDocument();
    expect(within(item).getByText(/Closed 11 Dec 2026/)).toBeInTheDocument();
    expect(within(item).queryByRole('button')).not.toBeInTheDocument();
  });

  it('shows another status when the filter changes', async () => {
    const { lists } = reportsApi();
    renderRoute('/admin/reports', { auth: signedInManager() });
    await screen.findByRole('article', { name: 'Hillside Chemists' });
    await userEvent.selectOptions(screen.getByLabelText('Show'), 'Dismissed');
    await waitFor(() => expect(lists.at(-1)?.searchParams.get('status')).toBe('DISMISSED'));
    await userEvent.selectOptions(screen.getByLabelText('Show'), 'All');
    await waitFor(() => expect(lists.at(-1)?.searchParams.has('status')).toBe(false));
  });

  it('explains a report that someone else already closed and reloads the list', async () => {
    const { lists } = reportsApi({ decision: () => jsonResponse({ status: 409, code: 'REPORT_ALREADY_CLOSED' }, 409) });
    renderRoute('/admin/reports', { auth: signedInManager() });
    const item = await screen.findByRole('article', { name: 'Hillside Chemists' });
    await userEvent.click(within(item).getByRole('button', { name: /^Dismiss/ }));

    expect(await within(item).findByRole('alert')).toHaveTextContent('already been closed');
    await waitFor(() => expect(lists.length).toBeGreaterThan(1));
  });

  it('moves between pages of a long list', async () => {
    const { lists } = reportsApi({ totalPages: 3 });
    renderRoute('/admin/reports', { auth: signedInManager() });
    await screen.findByText('Page 1 of 3');
    await userEvent.click(screen.getByRole('button', { name: 'Next page' }));
    await waitFor(() => expect(lists.at(-1)?.searchParams.get('page')).toBe('1'));
  });

  it('shows a retryable error when the list cannot be loaded', async () => {
    reportsApi({ listStatus: 500 });
    renderRoute('/admin/reports', { auth: signedInManager() });
    expect(await screen.findByText('The reports could not be loaded')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
  });
});
