import type { Page } from '../../shared/api/client';
import { apiGet } from '../../shared/api/client';
import type { PublicStatus } from '../../shared/api/availability';

export const PAGE_SIZE = 20;
export const MEDICINE_MIN_LENGTH = 2;
export const TEXT_MAX_LENGTH = 100;

export interface SearchCriteria {
  medicine: string;
  location: string;
  page: number;
}

export interface SearchResult {
  pharmacyId: string;
  pharmacyName: string;
  address: string;
  localityName: string;
  districtName: string;
  medicineId: string;
  medicineName: string;
  strength: string | null;
  dosageForm: string | null;
  status: PublicStatus;
  lastConfirmedAt: string | null;
}

export function searchAvailability(criteria: SearchCriteria, signal?: AbortSignal): Promise<Page<SearchResult>> {
  return apiGet<Page<SearchResult>>(
    '/api/v1/search',
    { medicine: criteria.medicine, location: criteria.location, page: criteria.page, size: PAGE_SIZE },
    signal,
  );
}
