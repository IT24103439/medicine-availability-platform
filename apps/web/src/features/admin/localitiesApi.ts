import { apiGet, apiPostJson, apiPutJson } from '../../shared/api/client';
import type { Page } from '../../shared/api/client';

export const LOCALITY_PAGE_SIZE = 20;
export const LOCALITY_NAME_MAX_LENGTH = 100;

export interface Locality {
  id: number;
  name: string;
  districtName: string;
}

/** An empty district lists the localities of every district. */
export function listLocalities(
  accessToken: string,
  district: string,
  page: number,
  signal?: AbortSignal,
): Promise<Page<Locality>> {
  return apiGet<Page<Locality>>(
    '/api/v1/admin/localities',
    { district, page, size: LOCALITY_PAGE_SIZE },
    signal,
    accessToken,
  );
}

export function createLocality(accessToken: string, districtName: string, name: string): Promise<Locality> {
  return apiPostJson<Locality>('/api/v1/admin/localities', { districtName, name }, accessToken);
}

export function renameLocality(accessToken: string, id: number, name: string): Promise<Locality> {
  return apiPutJson<Locality>(`/api/v1/admin/localities/${id}`, { name }, accessToken);
}
