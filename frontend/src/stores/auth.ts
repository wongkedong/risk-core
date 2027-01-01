import { defineStore } from 'pinia';
import { ref } from 'vue';
import { configureHttpAuth } from '@/core/http';
import type { LoginResponse, UserPrincipal } from '@/features/auth/types';

const TOKEN_KEY = 'risk_access_token';

function readStoredToken(): string {
  try {
    return localStorage.getItem(TOKEN_KEY) ?? '';
  } catch {
    return '';
  }
}

function writeStoredToken(token: string): void {
  try {
    if (token) {
      localStorage.setItem(TOKEN_KEY, token);
    } else {
      localStorage.removeItem(TOKEN_KEY);
    }
  } catch {
    // localStorage 不可用时仅保留内存态
  }
}

export const useAuthStore = defineStore('auth', () => {
  const accessToken = ref<string>(readStoredToken());
  const user = ref<UserPrincipal | null>(null);

  const isAuthenticated = (): boolean => accessToken.value.length > 0;

  function setSession(response: LoginResponse): void {
    accessToken.value = response.accessToken;
    user.value = response.user;
    writeStoredToken(response.accessToken);
  }

  function setUser(principal: UserPrincipal): void {
    user.value = principal;
  }

  function logout(): void {
    accessToken.value = '';
    user.value = null;
    writeStoredToken('');
  }

  /** 将 Token 读取与 401 清理回调注册到 core/http.ts。 */
  function installHttpAuth(onUnauthorized: () => void): void {
    configureHttpAuth({
      getToken: () => accessToken.value,
      onUnauthorized: () => {
        logout();
        onUnauthorized();
      },
    });
  }

  return {
    accessToken,
    user,
    isAuthenticated,
    setSession,
    setUser,
    logout,
    installHttpAuth,
  };
});
