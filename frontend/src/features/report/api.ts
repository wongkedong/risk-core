import { http } from '@/core/http';
import { downloadBlobPostFile } from '@/core/fileDownload';
import type {
  ReportQueryRequest,
  TabularPageResponse,
  UnifiedReportMenuDto,
} from './types';

export function fetchReportMenus(): Promise<UnifiedReportMenuDto[] | null> {
  return http.get<UnifiedReportMenuDto[] | null>('/reports/menus');
}

export function queryReport(
  reportCode: string,
  payload: ReportQueryRequest,
): Promise<TabularPageResponse | null> {
  return http.post<TabularPageResponse | null>(
    `/reports/${encodeURIComponent(reportCode)}/query`,
    payload,
  );
}

export async function exportReportCsv(
  reportCode: string,
  payload: ReportQueryRequest,
): Promise<void> {
  await downloadBlobPostFile(
    `/api/reports/${encodeURIComponent(reportCode)}/export`,
    payload,
    `${reportCode}.csv`,
  );
}
