<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import UserFormModal from './UserFormModal.vue';
import UserPortfolioDrawer from './UserPortfolioDrawer.vue';
import {
  fetchAdminUsers,
  resetAdminUserPassword,
  updateAdminUser,
} from './api';
import { canToggleUserEnabled } from './userAuthGuard';
import { useAuthStore } from '@/stores/auth';
import type { AdminUserDto, AdminUserQueryParams } from './types';
const PAGE_SIZES = [10, 20, 50];
const authStore = useAuthStore();
const currentUserId = computed<number | null>(() => authStore.user?.id ?? null);
const users = ref<AdminUserDto[]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(20);
const loading = ref(false);
const keyword = ref('');
const roleCodeFilter = ref('');
const enabledFilter = ref('');
const modalVisible = ref(false);
const editing = ref<AdminUserDto | null>(null);
const drawerVisible = ref(false);
const portfolioUser = ref<AdminUserDto | null>(null);
function buildQuery(): AdminUserQueryParams {
  return {
    keyword: keyword.value.trim() || undefined,
    roleCode: roleCodeFilter.value || undefined,
    enabled: enabledFilter.value === '' ? undefined : Number(enabledFilter.value),
    page: page.value,
    size: size.value,
  };
}
async function loadUsers(): Promise<void> {
  loading.value = true;
  try {
    const data = await fetchAdminUsers(buildQuery());
    users.value = data?.items ?? [];
    total.value = data?.total ?? 0;
  } catch {
    users.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}
function handleSearch(): void {
  page.value = 1;
  void loadUsers();
}
function handleReset(): void {
  keyword.value = '';
  roleCodeFilter.value = '';
  enabledFilter.value = '';
  page.value = 1;
  void loadUsers();
}
function handleSizeChange(nextSize: number): void {
  size.value = nextSize;
  page.value = 1;
  void loadUsers();
}
function handlePageChange(nextPage: number): void {
  page.value = nextPage;
  void loadUsers();
}
function openCreate(): void {
  editing.value = null;
  modalVisible.value = true;
}
function openEdit(row: AdminUserDto): void {
  editing.value = row;
  modalVisible.value = true;
}
function openPortfolios(row: AdminUserDto): void {
  portfolioUser.value = row;
  drawerVisible.value = true;
}
function handleSaved(): void {
  void loadUsers();
}
function scopeLabel(scope: string): string {
  return scope === 'ALL' ? '全部组合' : '指定组合';
}
async function toggleEnabled(row: AdminUserDto): Promise<void> {
  if (!canToggleUserEnabled(row, currentUserId.value)) {
    ElMessage.warning('不可禁用当前登录账号');
    return;
  }
  const nextEnabled = row.enabled === 1 ? 0 : 1;
  try {
    await updateAdminUser(row.id, {
      realName: row.realName,
      roleCode: row.roleCode,
      dataScope: row.dataScope,
      enabled: nextEnabled,
    });
    ElMessage.success(nextEnabled === 1 ? '账号已启用' : '账号已停用');
    await loadUsers();
  } catch {
    // core/http.ts 已统一提示错误（含末位管理员保护 400）
  }
}
async function resetPassword(row: AdminUserDto): Promise<void> {
  let password = '';
  try {
    const result = await ElMessageBox.prompt(
      `为用户「${row.username}」设置新密码（6~64 位）`,
      '重置密码',
      {
        inputType: 'password',
        confirmButtonText: '确认重置',
        cancelButtonText: '取消',
        inputValidator: (value: string) => {
          if (!value || value.length < 6 || value.length > 64) {
            return '密码长度需在 6 到 64 之间';
          }
          return true;
        },
      },
    );
    password = String(result.value ?? '').trim();
  } catch {
    return;
  }
  try {
    await resetAdminUserPassword(row.id, { password });
    ElMessage.success('密码已重置');
  } catch {
    // core/http.ts 已统一提示错误
  }
}
onMounted(() => {
  void loadUsers();
});
</script>
<template>
  <div class="admin-page">
    <div class="admin-page-header">
      <h2 class="admin-page-title">用户与组合授权</h2>
      <span class="admin-page-hint">
        管理账号、角色与数据范围（ALL 全部组合 / ASSIGNED 指定组合）；写后即时失效组合权限缓存
      </span>
    </div>
    <div class="admin-toolbar">
      <div class="toolbar-filters">
        <el-input v-model="keyword" size="small" clearable placeholder="用户名 / 姓名" class="filter-input" />
        <el-select v-model="roleCodeFilter" size="small" clearable placeholder="全部角色" class="filter-select">
          <el-option value="ADMIN" label="管理员 ADMIN" />
          <el-option value="USER" label="普通用户 USER" />
        </el-select>
        <el-select v-model="enabledFilter" size="small" clearable placeholder="全部状态" class="filter-select">
          <el-option value="1" label="启用" />
          <el-option value="0" label="停用" />
        </el-select>
        <el-button size="small" type="primary" @click="handleSearch">查询</el-button>
        <el-button size="small" @click="handleReset">重置</el-button>
      </div>
      <el-button size="small" type="primary" @click="openCreate">新增账号</el-button>
    </div>
    <div class="admin-table-panel">
      <el-table v-loading="loading" :data="users" border stripe size="small" empty-text="暂无用户">
        <el-table-column label="用户名" min-width="160">
          <template #default="{ row }">
            <span>{{ row.username }}</span>
            <el-tag v-if="row.id === currentUserId" size="small" type="info" class="self-tag">当前账号</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="姓名" min-width="120">
          <template #default="{ row }">{{ row.realName || '--' }}</template>
        </el-table-column>
        <el-table-column label="角色" width="120" align="center">
          <template #default="{ row }">
            <el-tag :type="row.roleCode === 'ADMIN' ? 'warning' : 'info'" size="small">
              {{ row.roleCode === 'ADMIN' ? '管理员' : '普通用户' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="数据范围" width="120" align="center">
          <template #default="{ row }">
            <el-tag :type="row.dataScope === 'ALL' ? 'success' : 'info'" size="small">
              {{ scopeLabel(row.dataScope) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.enabled === 1 ? 'success' : 'danger'" size="small">
              {{ row.enabled === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="290" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
            <el-button link type="primary" size="small" @click="openPortfolios(row)">组合授权</el-button>
            <el-button link size="small" @click="resetPassword(row)">重置密码</el-button>
            <el-tooltip
              :disabled="canToggleUserEnabled(row, currentUserId)"
              content="不可禁用当前登录账号"
              placement="top"
            >
              <span>
                <el-button
                  link
                  size="small"
                  :type="row.enabled === 1 ? 'warning' : 'success'"
                  :disabled="!canToggleUserEnabled(row, currentUserId)"
                  @click="toggleEnabled(row)"
                >
                  {{ row.enabled === 1 ? '停用' : '启用' }}
                </el-button>
              </span>
            </el-tooltip>
          </template>
        </el-table-column>
      </el-table>
      <div class="pagination-wrap">
        <el-pagination
          :current-page="page"
          :page-size="size"
          :page-sizes="PAGE_SIZES"
          :total="total"
          layout="total, sizes, prev, pager, next"
          @current-change="handlePageChange"
          @size-change="handleSizeChange"
        />
      </div>
    </div>
    <UserFormModal
      v-model:visible="modalVisible"
      :editing="editing"
      :current-user-id="currentUserId"
      @saved="handleSaved"
    />
    <UserPortfolioDrawer
      v-model:visible="drawerVisible"
      :user="portfolioUser"
      @saved="handleSaved"
    />
  </div>
</template>
<style scoped>
.admin-page { display: flex; flex-direction: column; gap: 12px; }
.admin-page-header { padding: 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.admin-page-title { margin: 0; font-size: 16px; font-weight: 600; color: var(--color-ink); }
.admin-page-hint { display: block; margin-top: 4px; font-size: 12px; color: var(--color-muted); }
.admin-toolbar { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 10px; padding: 10px 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.toolbar-filters { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
.filter-input { width: 180px; }
.filter-select { width: 140px; }
.admin-table-panel { padding: 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.self-tag { margin-left: 6px; }
.pagination-wrap { display: flex; justify-content: flex-end; margin-top: 10px; }
</style>
