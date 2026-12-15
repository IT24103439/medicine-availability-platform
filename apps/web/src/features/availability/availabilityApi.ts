import { apiDelete, apiGet, apiPostJson, apiPutJson } from '../../shared/api/client';
import type { Page } from '../../shared/api/client';
import type { PublicStatus } from '../../shared/api/availability';

export const PAGE_SIZE = 20;

export type StatedStatus = 'AVAILABLE' | 'UNAVAILABLE';

/** One medicine the pharmacy lists. `publicStatus` is what customers see; it is UNKNOWN once outdated. */
export interface ListedMedicine {
  medicineId: string;
  medicineName: string;
  genericName: string | null;
  strength: string | null;
  dosageForm: string | null;
  medicineActive: boolean;
  status: StatedStatus;
  publicStatus: PublicStatus;
  lastConfirmedAt: string;
}

export interface CatalogueMedicine {
  id: string;
  name: string;
  genericName: string | null;
  strength: string | null;
  dosageForm: string | null;
}

const BASE = '/api/v1/me/pharmacy/availability';

function itemPath(medicineId: string): string {
  return `${BASE}/${encodeURIComponent(medicineId)}`;
}

export function listMyMedicines(accessToken: string, page: number, signal?: AbortSignal): Promise<Page<ListedMedicine>> {
  return apiGet<Page<ListedMedicine>>(BASE, { page, size: PAGE_SIZE }, signal, accessToken);
}

export function setStatus(accessToken: string, medicineId: string, status: StatedStatus): Promise<ListedMedicine> {
  return apiPutJson<ListedMedicine>(itemPath(medicineId), { status }, accessToken);
}

export function confirmStatus(accessToken: string, medicineId: string): Promise<ListedMedicine> {
  return apiPostJson<ListedMedicine>(`${itemPath(medicineId)}/confirm`, undefined, accessToken);
}

export function stopListing(accessToken: string, medicineId: string): Promise<void> {
  return apiDelete(itemPath(medicineId), accessToken);
}

export function searchCatalogue(accessToken: string, query: string, signal?: AbortSignal): Promise<Page<CatalogueMedicine>> {
  return apiGet<Page<CatalogueMedicine>>('/api/v1/medicines', { query, page: 0, size: PAGE_SIZE }, signal, accessToken);
}
