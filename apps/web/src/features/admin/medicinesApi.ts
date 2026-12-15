import { apiGet, apiPostJson, apiPutJson } from '../../shared/api/client';
import type { Page } from '../../shared/api/client';

export const MEDICINE_PAGE_SIZE = 20;
export const NAME_MAX_LENGTH = 150;
export const STRENGTH_MAX_LENGTH = 50;
export const FORM_MAX_LENGTH = 50;

export interface Medicine {
  id: string;
  name: string;
  genericName: string | null;
  strength: string | null;
  dosageForm: string | null;
  active: boolean;
  createdAt: string;
}

export interface MedicineInput {
  name: string;
  genericName?: string;
  strength?: string;
  dosageForm?: string;
}

/** {@code active} null lists both active and inactive entries. */
export function listMedicines(
  accessToken: string,
  query: string,
  active: boolean | null,
  page: number,
  signal?: AbortSignal,
): Promise<Page<Medicine>> {
  return apiGet<Page<Medicine>>(
    '/api/v1/admin/medicines',
    { query, active: active === null ? null : String(active), page, size: MEDICINE_PAGE_SIZE },
    signal,
    accessToken,
  );
}

export function createMedicine(accessToken: string, input: MedicineInput): Promise<Medicine> {
  return apiPostJson<Medicine>('/api/v1/admin/medicines', input, accessToken);
}

export function updateMedicine(accessToken: string, id: string, input: MedicineInput): Promise<Medicine> {
  return apiPutJson<Medicine>(`/api/v1/admin/medicines/${encodeURIComponent(id)}`, input, accessToken);
}

export function setMedicineActive(accessToken: string, id: string, active: boolean): Promise<Medicine> {
  const action = active ? 'activate' : 'deactivate';
  return apiPostJson<Medicine>(`/api/v1/admin/medicines/${encodeURIComponent(id)}/${action}`, undefined, accessToken);
}
