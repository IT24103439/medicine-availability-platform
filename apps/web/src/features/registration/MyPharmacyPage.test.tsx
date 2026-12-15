import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeAuthManager, signedInManager } from '../../test/fakeAuth';
import { jsonResponse, mockFetch, renderRoute } from '../../test/renderRoute';

const MINE = {
  id: 'ph-1',
  name: 'Hillside Chemists',
  localityId: 7,
  localityName: 'Gampola',
  districtName: 'Kandy',
  address: '12 Temple Road',
  phone: '0812345678',
  status: 'PENDING',
  rejectionReason: null,
  createdAt: '2026-12-14T10:00:00Z',
};

const KANDY_TOWNS = {
  content: [
    { id: 7, name: 'Gampola', districtName: 'Kandy' },
    { id: 8, name: 'Kandy', districtName: 'Kandy' },
  ],
  page: 0,
  size: 50,
  totalElements: 2,
  totalPages: 1,
};

interface Api {
  mine?: () => Response;
  register?: (body: Record<string, unknown>) => Response;
  update?: (body: Record<string, unknown>) => Response;
  localities?: () => Response;
}

function problem(status: number, code: string) {
  return jsonResponse({ status, code, detail: 'detail' }, status);
}

/** Records every request so tests can check what was sent and with which credentials. */
function api({ mine = () => problem(404, 'PHARMACY_NOT_REGISTERED'), register, update, localities }: Api = {}) {
  const posted: Record<string, unknown>[] = [];
  const updated: Record<string, unknown>[] = [];
  const headers: Record<string, string[]> = {};
  const spy = mockFetch((url, init) => {
    const sent = (init?.headers ?? {}) as Record<string, string>;
    (headers[url.pathname] ??= []).push(sent.Authorization ?? '');
    if (url.pathname === '/api/v1/me/pharmacy' && init?.method === 'PUT') {
      const body = JSON.parse(String(init.body)) as Record<string, unknown>;
      updated.push(body);
      return update ? update(body) : jsonResponse({ ...MINE, ...body, status: 'PENDING', rejectionReason: null });
    }
    if (url.pathname === '/api/v1/me/pharmacy') {
      return mine();
    }
    if (url.pathname === '/api/v1/localities') {
      return localities ? localities() : jsonResponse(KANDY_TOWNS);
    }
    if (url.pathname === '/api/v1/pharmacies' && init?.method === 'POST') {
      const body = JSON.parse(String(init.body)) as Record<string, unknown>;
      posted.push(body);
      return register ? register(body) : jsonResponse(MINE, 201);
    }
    return problem(404, 'NOT_FOUND');
  });
  return { spy, posted, updated, headers };
}

async function fillForm(user: ReturnType<typeof userEvent.setup>, overrides: { name?: string; address?: string; phone?: string } = {}) {
  await user.type(await screen.findByLabelText('Pharmacy name'), overrides.name ?? '  Hillside Chemists ');
  await user.selectOptions(screen.getByLabelText('District'), 'Kandy');
  await user.selectOptions(await screen.findByLabelText('Town or city'), 'Gampola');
  await user.type(screen.getByLabelText('Address'), overrides.address ?? '12 Temple Road');
  if (overrides.phone) {
    await user.type(screen.getByLabelText(/Phone/), overrides.phone);
  }
}

describe('MyPharmacyPage', () => {
  it('explains that sign-in is not available when it is not configured', async () => {
    const { spy } = api();
    renderRoute('/my-pharmacy');
    expect(await screen.findByText('Pharmacy sign-in is not available yet')).toBeInTheDocument();
    expect(spy).not.toHaveBeenCalled();
  });

  it('asks a visitor to sign in and brings them back to this page', async () => {
    const { spy } = api();
    const auth = fakeAuthManager();
    renderRoute('/my-pharmacy', { auth });
    await userEvent.click(await screen.findByRole('button', { name: 'Sign in to continue' }));
    expect(auth.signinRedirect).toHaveBeenCalledWith({ state: '/my-pharmacy' });
    expect(spy).not.toHaveBeenCalled();
  });

  it('shows the registration form to a signed-in person without a pharmacy, asking with their token', async () => {
    const { headers } = api();
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    expect(await screen.findByRole('heading', { name: 'Register your pharmacy' })).toBeInTheDocument();
    expect(headers['/api/v1/me/pharmacy']).toEqual(['Bearer token-123']);
  });

  it('loads the towns of the chosen district without sending the token', async () => {
    const { headers } = api();
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    const user = userEvent.setup();
    expect(await screen.findByLabelText('Town or city')).toBeDisabled();

    await user.selectOptions(screen.getByLabelText('District'), 'Kandy');

    const towns = await screen.findByLabelText('Town or city');
    await waitFor(() => expect(within(towns).getByRole('option', { name: 'Gampola' })).toBeInTheDocument());
    expect(towns).toBeEnabled();
    expect(headers['/api/v1/localities']).toEqual(['']);
  });

  it('sends trimmed details, leaves the phone out when blank, and then shows the pending state', async () => {
    const { posted, headers } = api({ mine: () => problem(404, 'PHARMACY_NOT_REGISTERED') });
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    const user = userEvent.setup();
    await fillForm(user);

    await user.click(screen.getByRole('button', { name: 'Register pharmacy' }));

    expect(await screen.findByText('Waiting for approval')).toBeInTheDocument();
    expect(posted).toEqual([{ name: 'Hillside Chemists', localityId: 7, address: '12 Temple Road', phone: null }]);
    expect(headers['/api/v1/pharmacies']).toEqual(['Bearer token-123']);
    expect(screen.getByText('Hillside Chemists')).toBeInTheDocument();
  });

  it('sends the phone number when one is given', async () => {
    const { posted } = api();
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    const user = userEvent.setup();
    await fillForm(user, { phone: '+94 81 234 5678' });
    await user.click(screen.getByRole('button', { name: 'Register pharmacy' }));
    await screen.findByText('Waiting for approval');
    expect(posted[0]).toMatchObject({ phone: '+94 81 234 5678' });
  });

  it('checks the form before sending and names every problem', async () => {
    const { posted } = api();
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Register pharmacy' }));

    expect(screen.getByText('Enter the pharmacy name.')).toBeInTheDocument();
    expect(screen.getByText('Choose a district.')).toBeInTheDocument();
    expect(screen.getByText('Enter the street address.')).toBeInTheDocument();
    expect(screen.getByLabelText('Pharmacy name')).toHaveAttribute('aria-invalid', 'true');
    expect(posted).toHaveLength(0);
  });

  it('asks for a town once the district is chosen', async () => {
    api();
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    const user = userEvent.setup();
    await user.type(await screen.findByLabelText('Pharmacy name'), 'Hillside');
    await user.selectOptions(screen.getByLabelText('District'), 'Kandy');
    await screen.findByRole('option', { name: 'Gampola' });
    await user.type(screen.getByLabelText('Address'), '12 Temple Road');
    await user.click(screen.getByRole('button', { name: 'Register pharmacy' }));
    expect(screen.getByText('Choose a town or city.')).toBeInTheDocument();
  });

  it('rejects a phone number that the server would refuse', async () => {
    const { posted } = api();
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    const user = userEvent.setup();
    await fillForm(user, { phone: 'call me' });
    await user.click(screen.getByRole('button', { name: 'Register pharmacy' }));
    expect(screen.getByText(/Enter 9 to 19 digits/)).toBeInTheDocument();
    expect(posted).toHaveLength(0);
  });

  it.each([
    ['PENDING', 'Waiting for approval'],
    ['APPROVED', 'Approved and listed'],
    ['REJECTED', 'Not approved'],
    ['SUSPENDED', 'Suspended'],
  ])('shows a %s pharmacy as "%s"', async (status, heading) => {
    api({ mine: () => jsonResponse({ ...MINE, status, rejectionReason: status === 'REJECTED' ? 'Licence not shown' : null }) });
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    expect(await screen.findByRole('heading', { name: heading })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Register your pharmacy' })).not.toBeInTheDocument();
  });

  it('gives the reason when a pharmacy was not approved', async () => {
    api({ mine: () => jsonResponse({ ...MINE, status: 'REJECTED', rejectionReason: 'Licence not shown' }) });
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    expect(await screen.findByText('Licence not shown')).toBeInTheDocument();
  });

  it('says so when this person already registered a pharmacy elsewhere', async () => {
    api({ register: () => problem(409, 'PHARMACY_ALREADY_REGISTERED') });
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    const user = userEvent.setup();
    await fillForm(user);
    await user.click(screen.getByRole('button', { name: 'Register pharmacy' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('already registered a pharmacy');
  });

  it('says administrators cannot register a pharmacy', async () => {
    api({ register: () => problem(403, 'FORBIDDEN') });
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    const user = userEvent.setup();
    await fillForm(user);
    await user.click(screen.getByRole('button', { name: 'Register pharmacy' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Administrator accounts cannot register a pharmacy');
  });

  it('keeps what was typed and shows the server message when the server refuses a field', async () => {
    api({
      register: () =>
        jsonResponse({ status: 400, code: 'VALIDATION_FAILED', detail: 'x', errors: [{ field: 'name', message: 'must be at least 2 characters' }] }, 400),
    });
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    const user = userEvent.setup();
    await fillForm(user);
    await user.click(screen.getByRole('button', { name: 'Register pharmacy' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('must be at least 2 characters');
    expect(screen.getByLabelText('Address')).toHaveValue('12 Temple Road');
  });

  it('asks to sign in again when the server no longer accepts the token', async () => {
    api({ mine: () => problem(401, 'UNAUTHENTICATED') });
    const auth = signedInManager();
    renderRoute('/my-pharmacy', { auth });
    expect(await screen.findByText('Your sign-in has expired')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Sign in again' }));
    expect(auth.signinRedirect).toHaveBeenCalledWith({ state: '/my-pharmacy' });
  });

  it('lets the person retry when their pharmacy cannot be loaded', async () => {
    let attempts = 0;
    api({ mine: () => (++attempts === 1 ? problem(503, 'HTTP_503') : jsonResponse(MINE)) });
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    await userEvent.click(await screen.findByRole('button', { name: 'Try again' }));
    expect(await screen.findByRole('heading', { name: 'Waiting for approval' })).toBeInTheDocument();
  });

  it('says when a district has no towns yet', async () => {
    api({ localities: () => jsonResponse({ content: [], page: 0, size: 50, totalElements: 0, totalPages: 0 }) });
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    const user = userEvent.setup();
    await user.selectOptions(await screen.findByLabelText('District'), 'Kandy');
    expect(await screen.findByText(/No towns are listed for this district yet/)).toBeInTheDocument();
  });

  it('is reachable from the information page for pharmacies', async () => {
    renderRoute('/for-pharmacies');
    const link = await screen.findByRole('link', { name: 'Register or check your pharmacy' });
    expect(link).toHaveAttribute('href', '/my-pharmacy');
  });

  it('shows the town on the status card', async () => {
    api({ mine: () => jsonResponse(MINE) });
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    expect(await screen.findByText('Gampola, Kandy')).toBeInTheDocument();
  });

  it('offers no edit once the pharmacy is approved or suspended', async () => {
    api({ mine: () => jsonResponse({ ...MINE, status: 'APPROVED' }) });
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    await screen.findByRole('heading', { name: 'Approved and listed' });
    expect(screen.queryByRole('button', { name: /Edit|resubmit/i })).not.toBeInTheDocument();
  });

  it('links an approved pharmacy to its medicines, and no other state', async () => {
    api({ mine: () => jsonResponse({ ...MINE, status: 'APPROVED' }) });
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    expect(await screen.findByRole('link', { name: 'Manage my medicines' })).toHaveAttribute('href', '/my-pharmacy/medicines');
  });

  it('does not offer medicines before the pharmacy is approved', async () => {
    api({ mine: () => jsonResponse({ ...MINE, status: 'PENDING' }) });
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    await screen.findByRole('heading', { name: 'Waiting for approval' });
    expect(screen.queryByRole('link', { name: 'Manage my medicines' })).not.toBeInTheDocument();
  });

  it('lets a rejected pharmacy be corrected and sent for review again', async () => {
    const { updated, headers } = api({
      mine: () => jsonResponse({ ...MINE, status: 'REJECTED', rejectionReason: 'Address incomplete' }),
    });
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Edit and resubmit' }));

    expect(screen.getByRole('heading', { name: 'Edit your pharmacy' })).toBeInTheDocument();
    expect(screen.getByLabelText('Pharmacy name')).toHaveValue('Hillside Chemists');
    expect(screen.getByLabelText('District')).toHaveValue('Kandy');
    await waitFor(() => expect(screen.getByLabelText('Town or city')).toHaveValue('7'));
    expect(screen.getByLabelText('Address')).toHaveValue('12 Temple Road');
    expect(screen.getByLabelText(/Phone/)).toHaveValue('0812345678');

    const address = screen.getByLabelText('Address');
    await user.clear(address);
    await user.type(address, '14 Temple Road, Gampola');
    await user.click(screen.getByRole('button', { name: 'Resubmit for review' }));

    expect(await screen.findByRole('heading', { name: 'Waiting for approval' })).toBeInTheDocument();
    expect(updated).toEqual([{ name: 'Hillside Chemists', localityId: 7, address: '14 Temple Road, Gampola', phone: '0812345678' }]);
    expect(headers['/api/v1/me/pharmacy']).toContain('Bearer token-123');
  });

  it('lets the person leave the edit form without changing anything', async () => {
    const { updated } = api({ mine: () => jsonResponse(MINE) });
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Edit details' }));
    await user.click(screen.getByRole('button', { name: 'Cancel' }));
    expect(await screen.findByRole('heading', { name: 'Waiting for approval' })).toBeInTheDocument();
    expect(updated).toHaveLength(0);
  });

  it('explains when the pharmacy can no longer be edited', async () => {
    api({ mine: () => jsonResponse(MINE), update: () => problem(409, 'PHARMACY_NOT_EDITABLE') });
    renderRoute('/my-pharmacy', { auth: signedInManager() });
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Edit details' }));
    await user.click(screen.getByRole('button', { name: 'Save changes' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('can no longer be changed');
  });
});
