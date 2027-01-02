<script setup lang="ts">
import { computed } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { findMenuByPath, getVisibleMenuGroups } from '@/core/navigation';
import { useAuthStore } from '@/stores/auth';

defineProps<{ layout: 'left' | 'top' }>();

const route = useRoute();
const router = useRouter();
const authStore = useAuthStore();

const groups = computed(() => getVisibleMenuGroups(authStore.isAdmin));
const groupKeys = computed<string[]>(() => groups.value.map((group) => group.key));
const activePath = computed(() => findMenuByPath(route.path)?.item.path ?? route.path);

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
      :default-openeds="groupKeys"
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
          <span class="group-subtitle">{{ group.subTitle }}</span>
        </template>
        <el-menu-item
          v-for="item in group.children"
          :key="item.path"
          :index="item.path"
        >
          {{ item.label }}
        </el-menu-item>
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
        <span class="group-subtitle">{{ group.subTitle }}</span>
      </template>
      <el-menu-item
        v-for="item in group.children"
        :key="item.path"
        :index="item.path"
      >
        {{ item.label }}
      </el-menu-item>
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

.nav-menu {
  border-right: none;
}
</style>
