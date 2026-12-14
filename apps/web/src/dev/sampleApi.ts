/*
 * Development-only stand-in for the API, used by `npm run dev:sample` so the interface can be
 * reviewed without a running backend or database. All pharmacies and statuses are fictional.
 * It follows the API contract in the feature API modules and is never part of a production build.
 */
import type { PublicStatus } from '../shared/api/availability';

interface SamplePharmacy {
  id: string;
  name: string;
  address: string;
  phone: string | null;
  localityName: string;
  districtName: string;
}

interface SampleMedicine {
  id: string;
  name: string;
  strength: string | null;
  dosageForm: string | null;
}

interface SampleAvailability {
  pharmacyId: string;
  medicineId: string;
  status: Exclude<PublicStatus, 'UNKNOWN'>;
  hoursAgo: number;
}

const FRESHNESS_HOURS = 72;

const pharmacies: SamplePharmacy[] = [
  { id: 'a1f0c2d4-0001-4000-8000-000000000001', name: 'Lakeview Pharmacy', address: '14 Dalada Veediya', phone: '081 222 0101', localityName: 'Kandy', districtName: 'Kandy' },
  { id: 'a1f0c2d4-0001-4000-8000-000000000002', name: 'Hillside Chemists', address: '72 Peradeniya Road', phone: '081 222 0102', localityName: 'Kandy', districtName: 'Kandy' },
  { id: 'a1f0c2d4-0001-4000-8000-000000000003', name: 'Peradeniya Medical Stores', address: '3 Station Road', phone: '081 238 0103', localityName: 'Peradeniya', districtName: 'Kandy' },
  { id: 'a1f0c2d4-0001-4000-8000-000000000004', name: 'Katugastota Family Pharmacy', address: '210 Kurunegala Road', phone: null, localityName: 'Katugastota', districtName: 'Kandy' },
  { id: 'a1f0c2d4-0001-4000-8000-000000000005', name: 'Harbour Road Pharmacy', address: '9 Harbour Road', phone: '011 244 0105', localityName: 'Colombo 01', districtName: 'Colombo' },
  { id: 'a1f0c2d4-0001-4000-8000-000000000006', name: 'Bambalapitiya Drug House', address: '118 Galle Road', phone: '011 259 0106', localityName: 'Bambalapitiya', districtName: 'Colombo' },
  { id: 'a1f0c2d4-0001-4000-8000-000000000007', name: 'Fort Chemists', address: '41 Church Street', phone: '091 223 0107', localityName: 'Galle', districtName: 'Galle' },
  { id: 'a1f0c2d4-0001-4000-8000-000000000008', name: 'Northern Pharmacy', address: '55 Hospital Road', phone: '021 222 0108', localityName: 'Jaffna', districtName: 'Jaffna' },
];

const medicines: SampleMedicine[] = [
  { id: 'b2e1d3c5-0002-4000-8000-000000000001', name: 'Paracetamol', strength: '500 mg', dosageForm: 'tablet' },
  { id: 'b2e1d3c5-0002-4000-8000-000000000002', name: 'Paracetamol', strength: '120 mg/5 ml', dosageForm: 'syrup' },
  { id: 'b2e1d3c5-0002-4000-8000-000000000003', name: 'Amoxicillin', strength: '250 mg', dosageForm: 'capsule' },
  { id: 'b2e1d3c5-0002-4000-8000-000000000004', name: 'Metformin', strength: '500 mg', dosageForm: 'tablet' },
  { id: 'b2e1d3c5-0002-4000-8000-000000000005', name: 'Salbutamol', strength: '100 mcg', dosageForm: 'inhaler' },
  { id: 'b2e1d3c5-0002-4000-8000-000000000006', name: 'Losartan', strength: '50 mg', dosageForm: 'tablet' },
  { id: 'b2e1d3c5-0002-4000-8000-000000000007', name: 'Insulin glargine', strength: '100 units/ml', dosageForm: 'pen' },
];

// Deterministic spread of statuses and ages, including entries older than the 72 hour window.
const availability: SampleAvailability[] = pharmacies.flatMap((pharmacy, p) =>
  medicines
    .filter((_, m) => (p + m) % 4 !== 3)
    .map((medicine, m) => ({
      pharmacyId: pharmacy.id,
      medicineId: medicine.id,
      status: (p * 3 + m) % 5 === 0 ? 'UNAVAILABLE' : 'AVAILABLE',
      hoursAgo: [1.5, 5, 0.3, 30, 52, 80, 14, 110, 66, 3][(p * 7 + m * 3) % 10] ?? 10,
    })),
);

function confirmedAt(hoursAgo: number): string {
  return new Date(Date.now() - hoursAgo * 60 * 60 * 1000).toISOString();
}

function publicStatus(entry: SampleAvailability): PublicStatus {
  return entry.hoursAgo > FRESHNESS_HOURS ? 'UNKNOWN' : entry.status;
}

const STATUS_ORDER: Record<PublicStatus, number> = { AVAILABLE: 0, UNAVAILABLE: 1, UNKNOWN: 2 };

function paginate<T>(items: T[], url: URL) {
  const size = Math.min(Number(url.searchParams.get('size') ?? 20), 50);
  const page = Number(url.searchParams.get('page') ?? 0);
  return {
    content: items.slice(page * size, page * size + size),
    page,
    size,
    totalElements: items.length,
    totalPages: Math.ceil(items.length / size),
  };
}

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': status >= 400 ? 'application/problem+json' : 'application/json' },
  });
}

function includes(value: string, query: string): boolean {
  return value.toLowerCase().includes(query.toLowerCase());
}

function search(url: URL): Response {
  const medicineQuery = (url.searchParams.get('medicine') ?? '').trim();
  const locationQuery = (url.searchParams.get('location') ?? '').trim();
  const rows = availability
    .map((entry) => ({
      entry,
      pharmacy: pharmacies.find((item) => item.id === entry.pharmacyId),
      medicine: medicines.find((item) => item.id === entry.medicineId),
    }))
    .filter(({ pharmacy, medicine }) => pharmacy && medicine)
    .filter(({ medicine }) => includes(medicine?.name ?? '', medicineQuery))
    .filter(
      ({ pharmacy }) =>
        !locationQuery ||
        includes(pharmacy?.localityName ?? '', locationQuery) ||
        includes(pharmacy?.districtName ?? '', locationQuery),
    )
    .sort(
      (a, b) =>
        STATUS_ORDER[publicStatus(a.entry)] - STATUS_ORDER[publicStatus(b.entry)] || a.entry.hoursAgo - b.entry.hoursAgo,
    )
    .map(({ entry, pharmacy, medicine }) => ({
      pharmacyId: entry.pharmacyId,
      pharmacyName: pharmacy?.name ?? '',
      address: pharmacy?.address ?? '',
      localityName: pharmacy?.localityName ?? '',
      districtName: pharmacy?.districtName ?? '',
      medicineId: entry.medicineId,
      medicineName: medicine?.name ?? '',
      strength: medicine?.strength ?? null,
      dosageForm: medicine?.dosageForm ?? null,
      status: publicStatus(entry),
      lastConfirmedAt: confirmedAt(entry.hoursAgo),
    }));
  return json(paginate(rows, url));
}

function notFound(): Response {
  return json({ title: 'Not Found', status: 404, code: 'PHARMACY_NOT_FOUND', detail: 'Pharmacy not found.' }, 404);
}

function pharmacyRoutes(url: URL): Response {
  const match = url.pathname.match(/^\/api\/v1\/pharmacies\/([^/]+)(\/availability)?$/);
  const pharmacy = pharmacies.find((item) => item.id === decodeURIComponent(match?.[1] ?? ''));
  if (!match || !pharmacy) {
    return notFound();
  }
  if (!match[2]) {
    return json(pharmacy);
  }
  const rows = availability
    .filter((entry) => entry.pharmacyId === pharmacy.id)
    .map((entry) => {
      const medicine = medicines.find((item) => item.id === entry.medicineId);
      return {
        medicineId: entry.medicineId,
        medicineName: medicine?.name ?? '',
        strength: medicine?.strength ?? null,
        dosageForm: medicine?.dosageForm ?? null,
        status: publicStatus(entry),
        lastConfirmedAt: confirmedAt(entry.hoursAgo),
      };
    })
    .sort((a, b) => a.medicineName.localeCompare(b.medicineName));
  return json(paginate(rows, url));
}

function delay(ms: number): Promise<void> {
  return new Promise((resolve) => window.setTimeout(resolve, ms));
}

export function installSampleApi(): void {
  const realFetch = window.fetch.bind(window);
  // Add `?coldstart` to the page address to simulate a server waking from idle.
  let coldStart = new URLSearchParams(window.location.search).has('coldstart');

  window.fetch = async (input, init) => {
    const url = new URL(input instanceof Request ? input.url : String(input), window.location.origin);
    if (!url.pathname.startsWith('/api/v1/')) {
      return realFetch(input, init);
    }
    await delay(coldStart ? 8000 : 350);
    coldStart = false;

    if (url.pathname === '/api/v1/search') {
      return search(url);
    }
    if (url.pathname.startsWith('/api/v1/pharmacies/')) {
      return pharmacyRoutes(url);
    }
    if (url.pathname === '/api/v1/reports' && init?.method === 'POST') {
      return new Response(null, { status: 201 });
    }
    return json({ title: 'Not Found', status: 404, code: 'NOT_FOUND' }, 404);
  };
}
