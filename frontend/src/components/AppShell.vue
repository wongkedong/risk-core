<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRouter } from 'vue-router';
import { Menu, SwitchButton } from '@element-plus/icons-vue';
import ContextBar from './ContextBar.vue';
import NavDrawer from './NavDrawer.vue';
import SubMenuTabs from './SubMenuTabs.vue';
import { useAuthStore } from '@/stores/auth';
import { useContextStore } from '@/stores/context';

type NavLayout = 'left' | 'top';
const NAV_LAYOUT_KEY = 'risk-nav-layout';

function loadNavLayout(): NavLayout {
  try {
    return window.localStorage.getItem(NAV_LAYOUT_KEY) === 'top' ? 'top' : 'left';
  } catch {
    return 'left';
  }
}

const router = useRouter();
const authStore = useAuthStore();
const contextStore = useContextStore();
const navLayout = ref<NavLayout>(loadNavLayout());
const platformDateUpdating = ref(false);

const displayName = computed(
  () => authStore.user?.realName || authStore.user?.username || '当前用户',
);

function toggleNavLayout(): void {
  navLayout.value = navLayout.value === 'left' ? 'top' : 'left';
  try {
    window.localStorage.setItem(NAV_LAYOUT_KEY, navLayout.value);
  } catch {
    // 本地存储不可用时仅保留本次会话的切换结果
  }
}

async function handlePlatformDateChange(value: unknown): Promise<void> {
  if (typeof value !== 'string' || !value || value === contextStore.platformDate) {
    return;
  }
  platformDateUpdating.value = true;
  try {
    await contextStore.updatePlatformDate(value);
  } catch {
    // core/http.ts 已统一提示错误，保留原平台日
  } finally {
    platformDateUpdating.value = false;
  }
}

async function handleLogout(): Promise<void> {
  authStore.logout();
  contextStore.reset();
  await router.replace('/login');
}
</script>

<template>
  <div class="app-shell">
    <header class="shell-header">
      <div class="header-left">
        <span class="header-title">风险绩效分析系统</span>
        <template v-if="navLayout === 'top'">
          <span class="header-divider" />
          <NavDrawer layout="top" />
        </template>
      </div>
      <div class="header-right">
        <div class="platform-date">
          <span class="platform-date-label">平台日</span>
          <el-date-picker
            :model-value="contextStore.platformDate"
            type="date"
            size="small"
            value-format="YYYY-MM-DD"
            :clearable="false"
            :disabled="contextStore.loading || platformDateUpdating"
            class="platform-date-picker"
            @update:model-value="handlePlatformDateChange"
          />
        </div>
        <el-button
          text
          class="layout-toggle"
          :title="navLayout === 'left' ? '切换为顶部常驻导航' : '切换为左侧常驻导航'"
          @click="toggleNavLayout"
        >
          <el-icon :size="18">
            <Menu />
          </el-icon>
          <span class="layout-toggle-label">{{ navLayout === 'left' ? '顶栏' : '侧栏' }}</span>
        </el-button>
        <span class="header-divider" />
        <span class="header-user">{{ displayName }}</span>
        <el-button
          text
          :icon="SwitchButton"
          @click="handleLogout"
        >
          退出
        </el-button>
      </div>
    </header>

    <div class="shell-body">
      <NavDrawer
        v-if="navLayout === 'left'"
        layout="left"
      />
      <div class="shell-main">
        <SubMenuTabs />
        <ContextBar />
        <main class="shell-content">
          <router-view />
        </main>
      </div>
    </div>
  </div>
</template>

<style scoped>
.app-shell {
  min-height: 100vh;
  background: var(--color-canvas);
}

.shell-header {
  height: 48px;
  padding: 0 16px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: var(--color-surface);
  border-bottom: 1px solid var(--color-line);
}

.header-left {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 12px;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.platform-date {
  display: flex;
  align-items: center;
  gap: 6px;
}

.platform-date-label {
  font-size: 12px;
  color: var(--color-muted);
  white-space: nowrap;
}

.platform-date-picker {
  width: 132px;
}

.layout-toggle {
  padding: 6px;
  gap: 4px;
  color: var(--color-ink);
}

.layout-toggle-label {
  font-size: 12px;
}

.header-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--color-ink);
  white-space: nowrap;
}

.header-divider {
  width: 1px;
  height: 16px;
  background: var(--color-line);
}

.header-user {
  font-size: 13px;
  color: var(--color-muted);
  white-space: nowrap;
}

.shell-body {
  display: flex;
  min-height: calc(100vh - 48px);
}

.shell-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.shell-content {
  flex: 1;
  padding: 12px 16px 24px;
  background: var(--color-canvas);
}
</style>
