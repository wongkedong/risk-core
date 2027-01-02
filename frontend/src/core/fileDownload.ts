import { getHttpAuthToken } from './http';
import { notifyWarning } from './notify';

export type DownloadParamValue =
  | string
  | number
  | boolean
  | null
  | undefined
  | string[];

export type DownloadParams = Record<string, DownloadParamValue>;

/** 解析 Content-Disposition 文件名：优先 RFC 5987 filename*，兼容引号与裸文件名。 */
export function parseContentDispositionFilename(header: string | null | undefined): string | null {
  if (!header) {
    return null;
  }
  const encoded = /filename\*\s*=\s*UTF-8''([^;]+)/i.exec(header);
  if (encoded) {
    const raw = encoded[1].trim().replace(/^"|"$/g, '');
    try {
      return decodeURIComponent(raw);
    } catch {
      return raw;
    }
  }
  const quoted = /filename\s*=\s*"([^"]+)"/i.exec(header);
  if (quoted) {
    return quoted[1].trim();
  }
  const plain = /filename\s*=\s*([^;]+)/i.exec(header);
  return plain ? plain[1].trim() : null;
}

/** 统一导出错误提示：429 固定友好文案，其余优先展示后端 message。 */
export function resolveDownloadErrorMessage(
  status: number,
  serverMessage?: string | null,
): string {
  if (status === 429) {
    return '当前导出任务较多，请稍后再试';
  }
  const message = serverMessage?.trim();
  if (message) {
    return message;
  }
  if (status === 403) {
    return '权限不足';
  }
  if (status === 400) {
    return '请求参数错误';
  }
  return '导出失败，请稍后重试';
}

function buildUrl(baseUrl: string, params: DownloadParams): string {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value === null || value === undefined || value === '') {
      continue;
    }
    if (Array.isArray(value)) {
      for (const item of value) {
        if (item !== null && item !== undefined && item !== '') {
          search.append(key, item);
        }
      }
    } else {
      search.append(key, String(value));
    }
  }
  const query = search.toString();
  if (!query) {
    return baseUrl;
  }
  return `${baseUrl}${baseUrl.includes('?') ? '&' : '?'}${query}`;
}

async function readErrorMessage(blob: Blob): Promise<string | null> {
  try {
    const text = await blob.text();
    if (!text) {
      return null;
    }
    const parsed: unknown = JSON.parse(text);
    if (typeof parsed === 'object' && parsed !== null && 'message' in parsed) {
      const message = (parsed as { message?: unknown }).message;
      return typeof message === 'string' ? message : null;
    }
  } catch {
    return null;
  }
  return null;
}

function triggerBrowserDownload(blob: Blob, filename: string): void {
  const objectUrl = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = objectUrl;
  link.download = filename;
  link.style.display = 'none';
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  URL.revokeObjectURL(objectUrl);
}

function authHeaders(extra: Record<string, string> = {}): Record<string, string> {
  const headers: Record<string, string> = { ...extra };
  const token = getHttpAuthToken();
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }
  return headers;
}

async function handleDownloadResponse(
  response: Response,
  blob: Blob,
  fallbackFileName: string,
): Promise<void> {
  const contentType = (response.headers.get('content-type') ?? '').toLowerCase();
  const isJson = contentType.includes('application/json');
  if (!response.ok || isJson) {
    const serverMessage = await readErrorMessage(blob);
    notifyWarning(resolveDownloadErrorMessage(response.status, serverMessage));
    return;
  }
  const filename = parseContentDispositionFilename(response.headers.get('content-disposition'))
    ?? fallbackFileName;
  triggerBrowserDownload(blob, filename);
}

/**
 * 受控全量导出下载：携带鉴权 Header，非 2xx 或 JSON 响应先读 message 轻提示，绝不下载错误文件。
 */
export async function downloadBlobFile(
  url: string,
  params: DownloadParams = {},
  fallbackFileName = 'export.csv',
): Promise<void> {
  let response: Response;
  let blob: Blob;
  try {
    response = await fetch(buildUrl(url, params), { method: 'GET', headers: authHeaders() });
    blob = await response.blob();
  } catch {
    notifyWarning('导出下载失败，请稍后重试');
    return;
  }
  await handleDownloadResponse(response, blob, fallbackFileName);
}

/** POST JSON 触发的流式导出下载（台账报表导出接口，错误处理与 GET 导出完全一致）。 */
export async function downloadBlobPostFile(
  url: string,
  body: unknown,
  fallbackFileName = 'export.csv',
): Promise<void> {
  let response: Response;
  let blob: Blob;
  try {
    response = await fetch(url, {
      method: 'POST',
      headers: authHeaders({ 'Content-Type': 'application/json' }),
      body: JSON.stringify(body ?? {}),
    });
    blob = await response.blob();
  } catch {
    notifyWarning('导出下载失败，请稍后重试');
    return;
  }
  await handleDownloadResponse(response, blob, fallbackFileName);
}
