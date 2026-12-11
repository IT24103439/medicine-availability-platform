import { apiPost } from '../../shared/api/client';

export const DESCRIPTION_MIN_LENGTH = 10;
export const DESCRIPTION_MAX_LENGTH = 1000;

export type ReportType = 'INCORRECT_AVAILABILITY' | 'INCORRECT_PHARMACY_INFORMATION';

export interface ReportRequest {
  pharmacyId: string;
  medicineId: string | null;
  reportType: ReportType;
  description: string;
}

export function submitReport(request: ReportRequest): Promise<void> {
  return apiPost('/api/v1/reports', request);
}
