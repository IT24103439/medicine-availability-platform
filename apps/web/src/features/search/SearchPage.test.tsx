import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { jsonResponse, mockFetch, page, renderRoute } from '../../test/renderRoute';

const recent = new Date(Date.now() - 2 * 60 * 60 * 1000).toISOString();

const result = {
  pharmacyId: 'p-1',
  pharmacyName: 'Lakeview Pharmacy',
  address: '14 Dalada Veediya',
  localityName: 'Kandy',
  districtName: 'Kandy',
  medicineId: 'm-1',
  medicineName: 'Paracetamol',
  strength: '500 mg',
  dosageForm: 'tablet',
  status: 'AVAILABLE',
  lastConfirmedAt: recent,
};

describe('SearchPage', () => {
  it('explains how to read results before the first search', () => {
    const fetchSpy = mockFetch(() => jsonResponse(page([])));
    renderRoute('/');

    expect(screen.getByRole('heading', { name: 'How to read a result' })).toBeInTheDocument();
    expect(fetchSpy).not.toHaveBeenCalled();
  });

  it('asks for a longer medicine name instead of searching', async () => {
    const fetchSpy = mockFetch(() => jsonResponse(page([])));
    renderRoute('/');

    await userEvent.type(screen.getByLabelText('Medicine'), 'p');
    await userEvent.click(screen.getByRole('button', { name: 'Search' }));

    expect(screen.getByText('Enter at least 2 letters of the medicine name.')).toBeInTheDocument();
    expect(screen.getByLabelText('Medicine')).toHaveAttribute('aria-invalid', 'true');
    expect(fetchSpy).not.toHaveBeenCalled();
  });

  it('sends the search and shows each pharmacy with its status and confirmation time', async () => {
    const fetchSpy = mockFetch(() => jsonResponse(page([result])));
    renderRoute('/');

    await userEvent.type(screen.getByLabelText('Medicine'), 'paracetamol');
    await userEvent.type(screen.getByLabelText('Town, city or district'), 'Kandy');
    await userEvent.click(screen.getByRole('button', { name: 'Search' }));

    const heading = await screen.findByRole('heading', { name: '1 pharmacy for paracetamol in Kandy' });
    expect(heading).toHaveFocus();
    const requestUrl = fetchSpy.mock.calls[0]?.[0];
    expect(String(requestUrl)).toContain('/api/v1/search?medicine=paracetamol&location=Kandy&page=0&size=20');

    const row = screen.getByRole('listitem');
    expect(within(row).getByRole('link', { name: 'Lakeview Pharmacy' })).toHaveAttribute('href', '/pharmacies/p-1');
    expect(within(row).getByText('Available')).toBeInTheDocument();
    expect(within(row).getByText('Confirmed 2 hours ago')).toBeInTheDocument();
    expect(within(row).getByText('Paracetamol 500 mg tablet')).toBeInTheDocument();
  });

  it('shows unknown status without claiming the medicine is unavailable', async () => {
    mockFetch(() =>
      jsonResponse(page([{ ...result, status: 'UNKNOWN', lastConfirmedAt: new Date(Date.now() - 100 * 3600_000).toISOString() }])),
    );
    renderRoute('/?medicine=paracetamol');

    const row = await screen.findByRole('listitem');
    expect(within(row).getByText('Unknown')).toBeInTheDocument();
    expect(within(row).queryByText('Not available')).not.toBeInTheDocument();
    expect(within(row).getByText('No confirmation in the last 72 hours')).toBeInTheDocument();
  });

  it('shows a helpful message when nothing matches', async () => {
    mockFetch(() => jsonResponse(page([])));
    renderRoute('/?medicine=rarecillin&location=Jaffna');

    expect(await screen.findByText('No pharmacy in Jaffna lists rarecillin')).toBeInTheDocument();
  });

  it('shows an error with a retry that searches again', async () => {
    let calls = 0;
    mockFetch(() => {
      calls += 1;
      return calls === 1
        ? jsonResponse({ title: 'Internal Server Error', status: 500, code: 'INTERNAL_ERROR' }, 500)
        : jsonResponse(page([result]));
    });
    renderRoute('/?medicine=paracetamol');

    expect(await screen.findByRole('alert')).toHaveTextContent('Search is not working right now');
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }));

    expect(await screen.findByRole('link', { name: 'Lakeview Pharmacy' })).toBeInTheDocument();
  });

  it('explains the rate limit instead of blaming the connection', async () => {
    mockFetch(() => jsonResponse({ status: 429, code: 'RATE_LIMITED' }, 429));
    renderRoute('/?medicine=paracetamol');

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Too many searches');
    expect(alert).toHaveTextContent('Wait a minute');
    expect(alert).not.toHaveTextContent('connection');
  });
});
