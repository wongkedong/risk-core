<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { Close } from '@element-plus/icons-vue';
import type { SubMenuItem } from '@/core/navigation';
import { useNavigationStore } from '@/stores/navigation';

interface ContextMenuState {
  visible: boolean;
  x: number;
  y: number;
}

const route = useRoute();
const router = useRouter();
const navigationStore = useNavigationStore();
const openedPaths = ref<string[]>([]);
const contextMenu = ref<ContextMenuState>({ visible: false, x: 0, y: 0 });

function syncOpened(path: string): void {
  if (!navigationStore.findMenu(path) || openedPaths.value.includes(path)) {
    return;
  }
  openedPaths.value = [...openedPaths.value, path];
}

watch(
  [() => route.path, () => navigationStore.menuGroups],
  ([path]) => syncOpened(path),
  { immediate: true },
);

const activePath = computed(() => navigationStore.findMenu(route.path)?.item.path ?? route.path);
const activeIndex = computed(() => openedPaths.value.indexOf(activePath.value));
const tabs = computed<SubMenuItem[]>(() =>
  openedPaths.value
    .map((path) => navigationStore.findMenu(path)?.item)
    .filter((item): item is SubMenuItem => item !== undefined),
);

function switchTo(item: SubMenuItem): void {
  contextMenu.value.visible = false;
  if (item.path !== activePath.value) {
    void router.push(item.path);
  }
}

function closeTab(path: string): void {
  contextMenu.value.visible = false;
  const index = openedPaths.value.indexOf(path);
  if (index < 0 || openedPaths.value.length <= 1) {
    return;
  }
  const remaining = openedPaths.value.filter((item) => item !== path);
  openedPaths.value = remaining;
  if (path === activePath.value) {
    void router.push(remaining[Math.min(index, remaining.length - 1)]);
  }
}

function closeOthers(): void {
  openedPaths.value = [activePath.value];
  contextMenu.value.visible = false;
}

function closeLeft(): void {
  openedPaths.value = openedPaths.value.slice(activeIndex.value);
  contextMenu.value.visible = false;
}

function closeRight(): void {
  openedPaths.value = openedPaths.value.slice(0, activeIndex.value + 1);
  contextMenu.value.visible = false;
}

function openContextMenu(event: MouseEvent): void {
  contextMenu.value = {
    visible: true,
    x: Math.max(0, Math.min(event.clientX, window.innerWidth - 160)),
    y: Math.max(0, Math.min(event.clientY, window.innerHeight - 120)),
  };
}

function handlePointerDown(event: MouseEvent): void {
  const target = event.target as HTMLElement | null;
  if (!target?.closest('.tab-context-menu')) {
    contextMenu.value.visible = false;
  }
}

function handleKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape') {
    contextMenu.value.visible = false;
  }
}

window.addEventListener('pointerdown', handlePointerDown);
window.addEventListener('keydown', handleKeydown);
onBeforeUnmount(() => {
  window.removeEventListener('pointerdown', handlePointerDown);
  window.removeEventListener('keydown', handleKeydown);
});
</script>

<template>
  <nav
    class="sub-menu-tabs"
    aria-label="已打开页面"
    @contextmenu.prevent="openContextMenu"
  >
    <div
      v-for="item in tabs"
      :key="item.path"
      class="sub-menu-tab"
      :class="{ 'is-active': item.path === activePath }"
      @click="switchTo(item)"
    >
      <span class="tab-label">{{ item.label }}</span>
      <button
        v-if="tabs.length > 1"
        type="button"
        class="tab-close"
        :aria-label="`关闭 ${item.label}`"
        @click.stop="closeTab(item.path)"
      >
        <el-icon :size="12">
          <Close />
        </el-icon>
      </button>
    </div>

    <div
      v-if="contextMenu.visible"
      class="tab-context-menu"
      :style="{ left: `${contextMenu.x}px`, top: `${contextMenu.y}px` }"
      @contextmenu.prevent
    >
      <button
        type="button"
        :disabled="tabs.length <= 1"
        @click="closeOthers"
      >
        关闭其他
      </button>
      <button
        type="button"
        :disabled="activeIndex <= 0"
        @click="closeLeft"
      >
        关闭左侧
      </button>
      <button
        type="button"
        :disabled="activeIndex < 0 || activeIndex >= tabs.length - 1"
        @click="closeRight"
      >
        关闭右侧
      </button>
    </div>
  </nav>
</template>

<style scoped>
.sub-menu-tabs {
  height: 40px;
  padding: 0 16px;
  display: flex;
  align-items: stretch;
  gap: 4px;
  background: var(--color-surface);
  border-bottom: 1px solid var(--color-line);
}

.sub-menu-tab {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 0 10px 0 14px;
  color: var(--color-muted);
  font-size: 13px;
  font-weight: 500;
  white-space: nowrap;
  cursor: pointer;
  user-select: none;
}

.sub-menu-tab:hover {
  color: var(--color-ink);
}

.sub-menu-tab.is-active {
  position: relative;
  color: var(--color-ink);
  font-weight: 600;
}

.sub-menu-tab.is-active::after {
  content: '';
  position: absolute;
  right: 0;
  bottom: 0;
  left: 0;
  height: 2px;
  background: var(--color-primary);
}

.tab-close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 16px;
  height: 16px;
  padding: 0;
  border: none;
  border-radius: 3px;
  background: transparent;
  color: var(--color-muted);
  cursor: pointer;
}

.tab-close:hover {
  background: var(--color-line);
  color: var(--color-ink);
}

.tab-context-menu {
  position: fixed;
  z-index: 3000;
  min-width: 132px;
  padding: 4px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 4px;
  box-shadow: 0 4px 16px rgba(30, 41, 59, 0.12);
}

.tab-context-menu button {
  display: block;
  width: 100%;
  padding: 7px 12px;
  border: none;
  border-radius: 3px;
  background: transparent;
  color: var(--color-ink);
  font-size: 13px;
  text-align: left;
  cursor: pointer;
}

.tab-context-menu button:hover:not(:disabled) {
  background: var(--color-primary-soft);
  color: var(--color-primary);
}

.tab-context-menu button:disabled {
  color: var(--color-muted);
  opacity: 0.5;
  cursor: not-allowed;
}
</style>
