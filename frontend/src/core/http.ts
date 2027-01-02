import axios, { type AxiosRequestConfig, type AxiosResponse } from 'axios';
import { notifyError, notifyWarning } from './notify';
import { ApiError, type Result } from './types';

interface HttpAuthConfig {
  getToken?: () => string | null | undefined;
  onUnauthorized?: () => void;
}

let authConfig: HttpAuthConfig = {};

/** 由 stores/auth.ts 注册 Token 读取与 401 回调，避免 core 反向依赖上层。 */
export function configureHttpAuth(config: HttpAuthConfig): void {
  authConfig = config;
}

/** 供 core/fileDownload.ts 读取当前 Bearer Token（不暴露原始存储读写）。 */
export function getHttpAuthToken(): string | null | undefined {
  return authConfig.getToken?.();
}

const client = axios.create({ baseURL: '/api', timeout: 20000 });

function isResultEnvelope(value: unknown): value is Result<unknown> {
  if (typeof value !== 'object' || value === null) {
    return false;
  }
  const candidate = value as Record<string, unknown>;
  return typeof candidate.code === 'string' && 'data' in candidate;
}

function extractError(error: unknown): { code: string; message: string; httpStatus: number } {
  if (axios.isAxiosError(error)) {
    const httpStatus = error.response?.status ?? 500;
    const body: unknown = error.response?.data;
    if (isResultEnvelope(body)) {
      return {
        code: body.code,
        message: body.message || error.message,
        httpStatus,
      };
    }
    return {
      code: httpStatus === 401 ? 'UNAUTHORIZED' : 'INTERNAL_ERROR',
      message: error.message,
      httpStatus,
    };
  }
  return {
    code: 'INTERNAL_ERROR',
    message: error instanceof Error ? error.message : '请求失败',
    httpStatus: 500,
  };
}

function rejectError(
  message: string,
  code: string,
  httpStatus: number,
  unauthorized: boolean,
): Promise<never> {
  if (unauthorized) {
    authConfig.onUnauthorized?.();
  } else if (httpStatus === 403 || code === 'FORBIDDEN') {
    // 越权访问统一轻提示，绝不跳转孤立 403 报错页
    notifyWarning('权限不足');
  } else {
    notifyError(message);
  }
  return Promise.reject(new ApiError(message, code, httpStatus));
}

client.interceptors.request.use((config) => {
  const token = authConfig.getToken?.();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  } else {
    delete config.headers.Authorization;
  }
  return config;
});

client.interceptors.response.use(
  (response: AxiosResponse) => {
    const body: unknown = response.data;
    if (!isResultEnvelope(body)) {
      return rejectError('响应格式异常', 'INTERNAL_ERROR', response.status, false);
    }
    if (body.code === 'OK') {
      // 响应拦截器统一解包 Result<T>.data，调用方直接获得业务数据。
      return body.data as AxiosResponse;
    }
    const unauthorized = body.code === 'UNAUTHORIZED';
    return rejectError(
      body.message || '请求失败',
      body.code,
      unauthorized ? 401 : response.status,
      unauthorized,
    );
  },
  (error: unknown) => {
    const { code, message, httpStatus } = extractError(error);
    const unauthorized = httpStatus === 401 || code === 'UNAUTHORIZED';
    return rejectError(message, code, unauthorized ? 401 : httpStatus, unauthorized);
  },
);

/** 统一 HTTP 门面：返回解包后的业务数据 T。 */
export interface Http {
  get<T>(url: string, config?: AxiosRequestConfig): Promise<T>;
  post<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T>;
  put<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T>;
  delete<T>(url: string, config?: AxiosRequestConfig): Promise<T>;
  request<T>(config: AxiosRequestConfig): Promise<T>;
}

export const http: Http = {
  get<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
    return client.request<T>({ ...config, url, method: 'GET' }) as unknown as Promise<T>;
  },
  post<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
    return client.request<T>({ ...config, url, method: 'POST', data }) as unknown as Promise<T>;
  },
  put<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
    return client.request<T>({ ...config, url, method: 'PUT', data }) as unknown as Promise<T>;
  },
  delete<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
    return client.request<T>({ ...config, url, method: 'DELETE' }) as unknown as Promise<T>;
  },
  request<T>(config: AxiosRequestConfig): Promise<T> {
    return client.request<T>(config) as unknown as Promise<T>;
  },
};
