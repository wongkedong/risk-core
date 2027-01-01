import type { LoginResponse, UserPrincipal } from '@/core/types';

export type { LoginResponse, UserPrincipal };

/** 登录请求入参（对齐 LoginRequest）。 */
export interface LoginRequest {
  username: string;
  password: string;
}
