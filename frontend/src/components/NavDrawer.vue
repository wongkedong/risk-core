<script setup lang="ts">
import { computed } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { filterVisibleMenuGroups } from '@/core/navigation';
import { useAuthStore } from '@/stores/auth';
import { useNavigationStore } from '@/stores/navigation';

defineProps<{ layout: 'left' | 'top' }>();

const route = useRoute();
const router = useRouter();
const authStore = useAuthStore();
const navigationStore = useNavigationStore();

const groups = computed(() => filterVisibleMenuGroups(navigationStore.menuGroups, authStore.isAdmin));
const defaultOpeneds = computed<string[]>(() => {
  const keys: string[] = [];
  for (const group of groups.value) {
    keys.push(group.key);
    for (const section of group.sections ?? []) {
      keys.push(`${group.key}:${section.key}`);
    }
  }
  return keys;
});
const activePath = computed(() => navigationStore.findMenu(route.path)?.item.path ?? route.path);

function navigate(path: string): void {
  if (path !== activePath.value) {
    void router.push(path);
  }
}
</script>

<template>
  <aside
    v-if="layout === 'left'"
    class="nav-drawer nav-drawer--left"
    aria-label="主导航"
  >
    <el-menu
      :default-active="activePath"
      :default-openeds="defaultOpeneds"
      class="nav-menu"
      @select="navigate"
    >
      <el-sub-menu
        v-for="group in groups"
        :key="group.key"
        :index="group.key"
      >
        <template #title>
          <span class="group-title">{{ group.label }}</span>
          <span v-if="!group.sections || group.sections.length === 0" class="group-subtitle">
            {{ group.subTitle }}
          </span>
        </template>
        <template v-if="group.sections && group.sections.length > 0">
          <el-sub-menu
            v-for="section in group.sections"
            :key="`${group.key}:${section.key}`"
            :index="`${group.key}:${section.key}`"
          >
            <template #title>
              <span class="section-title">{{ section.label }}</span>
            </template>
            <el-menu-item
              v-for="item in section.children"
              :key="item.path"
              :index="item.path"
            >
              {{ item.label }}
            </el-menu-item>
          </el-sub-menu>
        </template>
        <template v-else>
          <el-menu-item
            v-for="item in group.children"
            :key="item.path"
            :index="item.path"
          >
            {{ item.label }}
          </el-menu-item>
        </template>
      </el-sub-menu>
    </el-menu>
  </aside>

  <el-menu
    v-else
    mode="horizontal"
    menu-trigger="hover"
    :default-active="activePath"
    class="top-nav-menu"
    aria-label="主导航"
    @select="navigate"
  >
    <el-sub-menu
      v-for="group in groups"
      :key="group.key"
      :index="group.key"
      popper-class="nav-popup-menu"
    >
      <template #title>
        <span class="group-title">{{ group.label }}</span>
        <span v-if="!group.sections || group.sections.length === 0" class="group-subtitle">
          {{ group.subTitle }}
        </span>
      </template>
      <template v-if="group.sections && group.sections.length > 0">
        <el-sub-menu
          v-for="section in group.sections"
          :key="`${group.key}:${section.key}`"
          :index="`${group.key}:${section.key}`"
          popper-class="nav-popup-menu"
        >
          <template #title>
            <span class="section-title">{{ section.label }}</span>
          </template>
          <el-menu-item
            v-for="item in section.children"
            :key="item.path"
            :index="item.path"
          >
            {{ item.label }}
          </el-menu-item>
        </el-sub-menu>
      </template>
      <template v-else>
        <el-menu-item
          v-for="item in group.children"
          :key="item.path"
          :index="item.path"
        >
          {{ item.label }}
        </el-menu-item>
      </template>
    </el-sub-menu>
  </el-menu>
</template>

<style scoped>
.group-title {
  font-weight: 600;
}

.group-subtitle {
  margin-left: 6px;
  font-size: 12px;
  font-weight: 400;
  color: var(--color-muted);
}

.section-title {
  font-size: 13px;
}

.nav-menu {
  border-right: none;
}
</style>
