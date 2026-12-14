import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { jsonResponse, mockFetch, page, renderRoute } from '../../test/renderRoute';

const pharmacy = {
  id: 'p-1',
  name: 'Lakeview Pharmacy',
  address: '14 Dalada Veediya',
  phone: '081 222 0101',
  localityName: 'Kandy',
  districtName: 'Kandy',
};

const medicine = {
  medicineId: 'm-1',
  medicineName: 'Paracetamol',
  strength: '500 mg',
  dosageForm: 'tablet',
  status: 'UNAVAILABLE',
  lastConfirmedAt: new Date().toISOString(),
};

function pharmacyApi(reportResponse: () => Response = () => new Response(null, { status: 201 })) {
  return mockFetch((url, init) => {
    if (url.pathname === '/api/v1/pharmacies/p-1') {
      return jsonResponse(pharmacy);
    }
    if (url.pathname === '/api/v1/pharmacies/p-1/availability') {
      return jsonResponse(page([medicine]));
    }
    if (url.pathname === '/api/v1/reports' && init?.method === 'POST') {
      return reportResponse();
    }
    return jsonResponse({ status: 404, code: 'PHARMACY_NOT_FOUND' }, 404);
  });
}

describe('PharmacyPage', () => {
  it('shows the pharmacy, a call link and its medicines', async () => {
    pharmacyApi();
    renderRoute('/pharmacies/p-1');

    expect(await screen.findByRole('heading', { level: 1, name: 'Lakeview Pharmacy' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Call 081 222 0101' })).toHaveAttribute('href', 'tel:0812220101');
    const list = await screen.findByRole('list');
    expect(within(list).getByText('Paracetamol 500 mg tablet')).toBeInTheDocument();
    expect(within(list).getByText('Not available')).toBeInTheDocument();
  });

  it('tells the user when the pharmacy is not listed', async () => {
    pharmacyApi();
    renderRoute('/pharmacies/unknown-id');

    expect(await screen.findByText('This pharmacy is not listed')).toBeInTheDocument();
  });

  it('treats an address the API rejects as malformed as not listed, without offering a retry', async () => {
    mockFetch(() => jsonResponse({ status: 400, code: 'BAD_REQUEST' }, 400));
    renderRoute('/pharmacies/not-a-uuid');

    expect(await screen.findByText('This pharmacy is not listed')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument();
  });

  it('explains the rate limit when the pharmacy page is requested too often', async () => {
    mockFetch(() => jsonResponse({ status: 429, code: 'RATE_LIMITED' }, 429));
    renderRoute('/pharmacies/p-1');

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Too many requests');
    expect(alert).toHaveTextContent('Wait a minute');
  });

  it('sends an anonymous report about a medicine chosen from the list', async () => {
    const fetchSpy = pharmacyApi();
    renderRoute('/pharmacies/p-1');

    await userEvent.click(await screen.findByRole('button', { name: /Report a mistake about Paracetamol/ }));
    expect(screen.getByText('Paracetamol 500 mg tablet', { selector: 'strong' })).toBeInTheDocument();
    await userEvent.type(screen.getByLabelText('Details'), 'They said it arrived this morning.');
    await userEvent.click(screen.getByRole('button', { name: 'Send report' }));

    expect(await screen.findByText('Report sent. Thank you.')).toBeInTheDocument();
    const reportCall = fetchSpy.mock.calls.find(([input]) => String(input).endsWith('/api/v1/reports'));
    expect(JSON.parse(String(reportCall?.[1]?.body))).toEqual({
      pharmacyId: 'p-1',
      medicineId: 'm-1',
      reportType: 'INCORRECT_AVAILABILITY',
      description: 'They said it arrived this morning.',
    });
  });

  it('does not send a report without enough detail', async () => {
    const fetchSpy = pharmacyApi();
    renderRoute('/pharmacies/p-1');

    await userEvent.type(await screen.findByLabelText('Details'), 'wrong');
    await userEvent.click(screen.getByRole('button', { name: 'Send report' }));

    expect(screen.getByText('Describe the problem in at least 10 characters.')).toBeInTheDocument();
    expect(fetchSpy.mock.calls.some(([input]) => String(input).endsWith('/api/v1/reports'))).toBe(false);
  });

  it('explains the rate limit when too many reports are sent', async () => {
    pharmacyApi(() => jsonResponse({ status: 429, code: 'RATE_LIMITED' }, 429));
    renderRoute('/pharmacies/p-1');

    await userEvent.click(await screen.findByLabelText('The address, phone or other details'));
    await userEvent.type(screen.getByLabelText('Details'), 'The phone number is out of service.');
    await userEvent.click(screen.getByRole('button', { name: 'Send report' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Too many reports have been sent from this connection');
  });
});
