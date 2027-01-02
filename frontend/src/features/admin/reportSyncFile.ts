import type { ReportSyncPackageDto } from './reportTypes';

function pad2(value: number): string {
  return String(value).padStart(2, '0');
}

/** 导出 JSON 文件名：report-configs-YYYYMMDD-HHmmss.json。 */
export function buildConfigExportFileName(now: Date = new Date()): string {
  const datePart = `${now.getFullYear()}${pad2(now.getMonth() + 1)}${pad2(now.getDate())}`;
  const timePart = `${pad2(now.getHours())}${pad2(now.getMinutes())}${pad2(now.getSeconds())}`;
  return `report-configs-${datePart}-${timePart}.json`;
}

/** 浏览器端下载 JSON 文件（UTF-8）。 */
export function downloadJsonFile(fileName: string, data: unknown): void {
  const blob = new Blob([JSON.stringify(data, null, 2)], {
    type: 'application/json;charset=utf-8',
  });
  const objectUrl = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = objectUrl;
  link.download = fileName;
  link.style.display = 'none';
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  URL.revokeObjectURL(objectUrl);
}

/** 解析并校验导入 JSON：仅做顶层结构守卫，详细合法性由目标环境 /preview 与 /apply 返回。 */
export function parseReportSyncPackage(raw: unknown): ReportSyncPackageDto | null {
  if (typeof raw !== 'object' || raw === null) {
    return null;
  }
  const record = raw as Record<string, unknown>;
  if (typeof record.schemaVersion !== 'string' || !Array.isArray(record.reports)) {
    return null;
  }
  const reports = record.reports as unknown[];
  return {
    schemaVersion: record.schemaVersion,
    exportedAt: typeof record.exportedAt === 'string' ? record.exportedAt : '',
    reports: reports as ReportSyncPackageDto['reports'],
  };
}
