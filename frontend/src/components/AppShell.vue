<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { Menu, SwitchButton } from '@element-plus/icons-vue';
import ContextBar from './ContextBar.vue';
import NavDrawer from './NavDrawer.vue';
import SubMenuTabs from './SubMenuTabs.vue';
import { useAuthStore } from '@/stores/auth';
import { useContextStore } from '@/stores/context';
import { useDictStore } from '@/stores/dict';
import { useNavigationStore } from '@/stores/navigation';

const router = useRouter();
const authStore = useAuthStore();
const contextStore = useContextStore();
const dictStore = useDictStore();
const navigationStore = useNavigationStore();
const navLayout = computed(() => authStore.navLayout);
const isAdmin = computed(() => authStore.isAdmin);
const platformDateUpdating = ref(false);

const displayName = computed(
  () => authStore.user?.realName || authStore.user?.username || '当前用户',
);

function toggleNavLayout(): void {
  authStore.toggleNavLayout();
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
  dictStore.reset();
  navigationStore.reset();
  await router.replace('/login');
}

// 登录进入主框架后加载全量启用字典与已发布 SQL 台账统一菜单
onMounted(() => {
  void dictStore.ensureLoaded();
  void navigationStore.ensureLoaded().catch(() => {
    // core/http.ts 已统一提示错误
  });
});

// 会话恢复/切换账号后确保字典、动态菜单与当前用户匹配
watch(() => authStore.isAuthenticated(), (authenticated) => {
  if (authenticated) {
    void dictStore.ensureLoaded();
    void navigationStore.ensureLoaded().catch(() => {
      // core/http.ts 已统一提示错误
    });
  } else {
    navigationStore.reset();
  }
});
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
            v-if="isAdmin"
            :model-value="contextStore.platformDate"
            type="date"
            size="small"
            value-format="YYYY-MM-DD"
            :clearable="false"
            :disabled="contextStore.loading || platformDateUpdating"
            class="platform-date-picker"
            @update:model-value="handlePlatformDateChange"
          />
          <span v-else class="platform-date-readonly">
            {{ contextStore.platformDate || '--' }}
          </span>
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

.platform-date-readonly {
  font-size: 13px;
  color: var(--color-ink);
  white-space: nowrap;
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
