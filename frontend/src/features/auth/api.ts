import { http } from '@/core/http';
import type { LoginRequest, LoginResponse, UserPrincipal } from './types';

export function loginApi(payload: LoginRequest): Promise<LoginResponse> {
  return http.post<LoginResponse>('/auth/login', payload);
}

export function fetchMeApi(): Promise<UserPrincipal> {
  return http.get<UserPrincipal>('/auth/me');
}
