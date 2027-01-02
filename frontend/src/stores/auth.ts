import { defineStore } from 'pinia';
import { computed, ref } from 'vue';
import { configureHttpAuth } from '@/core/http';
import type { LoginResponse, UserPrincipal } from '@/core/types';

const TOKEN_KEY = 'risk_access_token';
const NAV_LAYOUT_KEY = 'risk-nav-layout';

export type NavLayout = 'left' | 'top';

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

function readStoredNavLayout(): NavLayout {
  try {
    return localStorage.getItem(NAV_LAYOUT_KEY) === 'top' ? 'top' : 'left';
  } catch {
    return 'left';
  }
}

function writeStoredNavLayout(layout: NavLayout): void {
  try {
    localStorage.setItem(NAV_LAYOUT_KEY, layout);
  } catch {
    // localStorage 不可用时仅保留本次会话的切换结果
  }
}

export const useAuthStore = defineStore('auth', () => {
  const accessToken = ref<string>(readStoredToken());
  const user = ref<UserPrincipal | null>(null);
  const navLayout = ref<NavLayout>(readStoredNavLayout());

  const isAuthenticated = (): boolean => accessToken.value.length > 0;

  /** 管理员判定：roleCode === 'ADMIN'，驱动「系统管理」菜单显隐与管理路由守卫。 */
  const isAdmin = computed<boolean>(() => user.value?.roleCode === 'ADMIN');

  function setSession(response: LoginResponse): void {
    accessToken.value = response.accessToken;
    user.value = response.user;
    writeStoredToken(response.accessToken);
  }

  function setUser(principal: UserPrincipal): void {
    user.value = principal;
  }

  function setNavLayout(layout: NavLayout): void {
    navLayout.value = layout;
    writeStoredNavLayout(layout);
  }

  function toggleNavLayout(): void {
    setNavLayout(navLayout.value === 'left' ? 'top' : 'left');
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
    navLayout,
    isAdmin,
    isAuthenticated,
    setSession,
    setUser,
    setNavLayout,
    toggleNavLayout,
    logout,
    installHttpAuth,
  };
});
