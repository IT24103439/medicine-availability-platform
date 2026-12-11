import type { Page } from '../../shared/api/client';
import { apiGet } from '../../shared/api/client';
import type { PublicStatus } from '../../shared/api/availability';

export const AVAILABILITY_PAGE_SIZE = 20;

export interface PharmacyDetails {
  id: string;
  name: string;
  address: string;
  phone: string | null;
  localityName: string;
  districtName: string;
}

export interface PharmacyAvailability {
  medicineId: string;
  medicineName: string;
  strength: string | null;
  dosageForm: string | null;
  status: PublicStatus;
  lastConfirmedAt: string | null;
}

export function getPharmacy(pharmacyId: string, signal?: AbortSignal): Promise<PharmacyDetails> {
  return apiGet<PharmacyDetails>(`/api/v1/pharmacies/${encodeURIComponent(pharmacyId)}`, undefined, signal);
}

export function getPharmacyAvailability(
  pharmacyId: string,
  page: number,
  signal?: AbortSignal,
): Promise<Page<PharmacyAvailability>> {
  return apiGet<Page<PharmacyAvailability>>(
    `/api/v1/pharmacies/${encodeURIComponent(pharmacyId)}/availability`,
    { page, size: AVAILABILITY_PAGE_SIZE },
    signal,
  );
}
