import { apiGet, apiPostJson, apiPutJson } from '../../shared/api/client';
import type { Page } from '../../shared/api/client';

export const NAME_MAX_LENGTH = 150;
export const ADDRESS_MAX_LENGTH = 255;
/** The same rule as the server: 9 to 19 digits and spaces, optionally starting with +. */
export const PHONE_PATTERN = /^\+?[0-9 ]{9,19}$/;

export type PharmacyReviewStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'SUSPENDED';

export interface MyPharmacy {
  id: string;
  name: string;
  localityId: number;
  localityName: string | null;
  districtName: string | null;
  address: string;
  phone: string | null;
  status: PharmacyReviewStatus;
  rejectionReason: string | null;
  createdAt: string;
}

export interface Locality {
  id: number;
  name: string;
  districtName: string;
}

export interface RegistrationRequest {
  name: string;
  localityId: number;
  address: string;
  phone: string | null;
}

export function getMyPharmacy(accessToken: string, signal?: AbortSignal): Promise<MyPharmacy> {
  return apiGet<MyPharmacy>('/api/v1/me/pharmacy', undefined, signal, accessToken);
}

export function registerPharmacy(accessToken: string, request: RegistrationRequest): Promise<MyPharmacy> {
  return apiPostJson<MyPharmacy>('/api/v1/pharmacies', request, accessToken);
}

export function updatePharmacy(accessToken: string, request: RegistrationRequest): Promise<MyPharmacy> {
  return apiPutJson<MyPharmacy>('/api/v1/me/pharmacy', request, accessToken);
}

/** Towns are public, so no token is sent. 100 is the most the server returns per page. */
export function getLocalities(district: string, signal?: AbortSignal): Promise<Page<Locality>> {
  return apiGet<Page<Locality>>('/api/v1/localities', { district, size: 100 }, signal);
}
