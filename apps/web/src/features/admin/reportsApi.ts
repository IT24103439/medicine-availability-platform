import { apiGet, apiPostJson } from '../../shared/api/client';
import type { Page } from '../../shared/api/client';

export const REPORT_PAGE_SIZE = 20;

export type ReportStatus = 'OPEN' | 'RESOLVED' | 'DISMISSED';
export type ReportType = 'INCORRECT_AVAILABILITY' | 'INCORRECT_PHARMACY_INFORMATION';

/** A report as an administrator reads it. It carries nothing about who sent it. */
export interface AdminReport {
  id: string;
  pharmacyId: string;
  pharmacyName: string | null;
  medicineId: string | null;
  medicineName: string | null;
  strength: string | null;
  dosageForm: string | null;
  reportType: ReportType;
  description: string;
  status: ReportStatus;
  createdAt: string;
  resolvedAt: string | null;
}

export function listReports(
  accessToken: string,
  status: ReportStatus | null,
  page: number,
  signal?: AbortSignal,
): Promise<Page<AdminReport>> {
  return apiGet<Page<AdminReport>>('/api/v1/admin/reports', { status, page, size: REPORT_PAGE_SIZE }, signal, accessToken);
}

export function closeReport(accessToken: string, id: string, outcome: 'resolve' | 'dismiss'): Promise<AdminReport> {
  return apiPostJson<AdminReport>(`/api/v1/admin/reports/${encodeURIComponent(id)}/${outcome}`, undefined, accessToken);
}
