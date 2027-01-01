/** 后端统一响应码（与 com.risk.common.ErrorCode 对齐）。 */
export type ResultCode =
  | 'OK'
  | 'BAD_REQUEST'
  | 'UNAUTHORIZED'
  | 'FORBIDDEN'
  | 'NOT_FOUND'
  | 'QUERY_TIMEOUT'
  | 'INTERNAL_ERROR';

/** 后端 Result<T> 响应包。 */
export interface Result<T> {
  code: ResultCode | string;
  message: string;
  data: T;
  timestamp?: string;
}

/** 后端 PageResult<T> 分页结构。 */
export interface PageResult<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
}

/** 当前登录用户（对齐 UserPrincipal）。 */
export interface UserPrincipal {
  id: number;
  username: string;
  realName: string;
  roleCode: string;
  dataScope: string;
}

/** 登录响应（对齐 LoginResponse）。 */
export interface LoginResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  user: UserPrincipal;
}

/** 统一接口错误对象。 */
export class ApiError extends Error {
  readonly code: string;
  readonly httpStatus: number;

  constructor(message: string, code = 'INTERNAL_ERROR', httpStatus = 500) {
    super(message);
    this.name = 'ApiError';
    this.code = code;
    this.httpStatus = httpStatus;
  }
}
