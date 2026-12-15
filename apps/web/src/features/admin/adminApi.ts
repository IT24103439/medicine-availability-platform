import { apiGet, apiPostJson } from '../../shared/api/client';
import type { Page } from '../../shared/api/client';

export const REASON_MIN_LENGTH = 3;
export const REASON_MAX_LENGTH = 500;
export const PAGE_SIZE = 20;

export type ReviewStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'SUSPENDED';

export interface AdminPharmacy {
  id: string;
  name: string;
  localityId: number;
  localityName: string | null;
  districtName: string | null;
  address: string;
  phone: string | null;
  status: ReviewStatus;
  rejectionReason: string | null;
  createdAt: string;
  reviewedAt: string | null;
}

export function listPharmacies(
  accessToken: string,
  status: ReviewStatus | null,
  page: number,
  signal?: AbortSignal,
): Promise<Page<AdminPharmacy>> {
  return apiGet<Page<AdminPharmacy>>('/api/v1/admin/pharmacies', { status, page, size: PAGE_SIZE }, signal, accessToken);
}

export function approvePharmacy(accessToken: string, id: string): Promise<AdminPharmacy> {
  return apiPostJson<AdminPharmacy>(`/api/v1/admin/pharmacies/${encodeURIComponent(id)}/approve`, undefined, accessToken);
}

export function suspendPharmacy(accessToken: string, id: string): Promise<AdminPharmacy> {
  return apiPostJson<AdminPharmacy>(`/api/v1/admin/pharmacies/${encodeURIComponent(id)}/suspend`, undefined, accessToken);
}

export function rejectPharmacy(accessToken: string, id: string, reason: string): Promise<AdminPharmacy> {
  return apiPostJson<AdminPharmacy>(`/api/v1/admin/pharmacies/${encodeURIComponent(id)}/reject`, { reason }, accessToken);
}
