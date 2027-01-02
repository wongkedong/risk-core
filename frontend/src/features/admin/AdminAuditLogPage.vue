<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { fetchAdminAuditLogs } from './api';
import {
  AUDIT_CATEGORY_OPTIONS,
  auditCategoryLabel,
  formatAuditDuration,
  formatAuditTime,
  isSlowAudit,
} from './userAuthGuard';
import type { AdminAuditLogDto, AuditLogQueryParams } from './types';

const PAGE_SIZES = [20, 50, 100];
const logs = ref<AdminAuditLogDto[]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(20);
const loading = ref(false);
const timeRange = ref<[string, string] | null>(null);
const username = ref('');
const category = ref('');
const onlySlow = ref(false);
const onlyFailed = ref(false);

function onTimeRangeChange(value: unknown): void {
  if (
    Array.isArray(value)
    && value.length === 2
    && typeof value[0] === 'string'
    && typeof value[1] === 'string'
  ) {
    timeRange.value = [value[0], value[1]];
  } else {
    timeRange.value = null;
  }
}

function buildQuery(): AuditLogQueryParams {
  return {
    startTime: timeRange.value?.[0] || undefined,
    endTime: timeRange.value?.[1] || undefined,
    username: username.value.trim() || undefined,
    category: category.value || undefined,
    onlySlow: onlySlow.value,
    onlyFailed: onlyFailed.value,
    page: page.value,
    size: size.value,
  };
}

async function loadLogs(): Promise<void> {
  loading.value = true;
  try {
    const data = await fetchAdminAuditLogs(buildQuery());
    logs.value = data?.items ?? [];
    total.value = data?.total ?? 0;
  } catch {
    logs.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

function handleSearch(): void {
  page.value = 1;
  void loadLogs();
}

function handleReset(): void {
  timeRange.value = null;
  username.value = '';
  category.value = '';
  onlySlow.value = false;
  onlyFailed.value = false;
  page.value = 1;
  void loadLogs();
}

function handlePageChange(nextPage: number): void {
  page.value = nextPage;
  void loadLogs();
}

function handleSizeChange(nextSize: number): void {
  size.value = nextSize;
  page.value = 1;
  void loadLogs();
}

function auditRowClass({ row }: { row: AdminAuditLogDto }): string {
  return isSlowAudit(row.durationMs) ? 'audit-row-slow' : '';
}

onMounted(() => {
  void loadLogs();
});
</script>

<template>
  <div class="admin-page">
    <div class="admin-page-header">
      <h2 class="admin-page-title">操作审计日志</h2>
      <span class="admin-page-hint">
        只读查询异步落盘的操作与查询审计记录（慢查询阈值 ≥ 3 秒），不提供修改或删除
      </span>
    </div>

    <div class="audit-filter-panel">
      <div class="filter-row">
        <span class="filter-label">时间范围</span>
        <el-date-picker
          :model-value="timeRange"
          type="datetimerange"
          size="small"
          value-format="YYYY-MM-DD HH:mm:ss"
          format="YYYY-MM-DD HH:mm:ss"
          range-separator="至"
          start-placeholder="开始时间"
          end-placeholder="结束时间"
          unlink-panels
          class="range-picker"
          @update:model-value="onTimeRangeChange"
        />
        <span class="filter-label">操作人</span>
        <el-input v-model="username" size="small" clearable placeholder="用户名" class="name-input" />
        <span class="filter-label">动作分类</span>
        <el-select v-model="category" size="small" class="category-select">
          <el-option
            v-for="option in AUDIT_CATEGORY_OPTIONS"
            :key="option.value"
            :value="option.value"
            :label="option.label"
          />
        </el-select>
      </div>
      <div class="filter-row">
        <label class="switch-label">
          <el-switch v-model="onlySlow" size="small" />
          <span>仅看慢查询（≥3s）</span>
        </label>
        <label class="switch-label">
          <el-switch v-model="onlyFailed" size="small" />
          <span>仅看失败</span>
        </label>
        <el-button size="small" type="primary" @click="handleSearch">查询</el-button>
        <el-button size="small" @click="handleReset">重置</el-button>
      </div>
    </div>

    <div class="admin-table-panel">
      <el-table
        v-loading="loading"
        :data="logs"
        border
        stripe
        size="small"
        empty-text="暂无审计日志"
        :row-class-name="auditRowClass"
      >
        <el-table-column label="时间" width="170">
          <template #default="{ row }">{{ formatAuditTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作人" width="110">
          <template #default="{ row }">{{ row.username || '--' }}</template>
        </el-table-column>
        <el-table-column label="动作分类" width="110">
          <template #default="{ row }">{{ auditCategoryLabel(row.category) }}</template>
        </el-table-column>
        <el-table-column label="动作名称" min-width="140">
          <template #default="{ row }">{{ row.action || '--' }}</template>
        </el-table-column>
        <el-table-column label="耗时" width="130" align="right">
          <template #default="{ row }">
            <el-tag :type="isSlowAudit(row.durationMs) ? 'danger' : 'info'" size="small" effect="light">
              {{ formatAuditDuration(row.durationMs) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="80" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 'FAILED' ? 'danger' : 'success'" size="small">
              {{ row.status === 'FAILED' ? '失败' : '成功' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="参数摘要" min-width="220">
          <template #default="{ row }">
            <el-tooltip :content="row.paramsSummary || '--'" placement="top" :disabled="!row.paramsSummary">
              <span class="cell-ellipsis">{{ row.paramsSummary || '--' }}</span>
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column label="错误摘要" min-width="220">
          <template #default="{ row }">
            <el-tooltip :content="row.errorSummary || '--'" placement="top" :disabled="!row.errorSummary">
              <span class="cell-ellipsis error-text">{{ row.errorSummary || '--' }}</span>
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
  </div>
</template>

<style scoped>
.admin-page { display: flex; flex-direction: column; gap: 12px; }
.admin-page-header { padding: 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.admin-page-title { margin: 0; font-size: 16px; font-weight: 600; color: var(--color-ink); }
.admin-page-hint { display: block; margin-top: 4px; font-size: 12px; color: var(--color-muted); }
.audit-filter-panel { display: flex; flex-direction: column; gap: 10px; padding: 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.filter-row { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
.filter-label { font-size: 13px; color: var(--color-muted); }
.range-picker { width: 380px; }
.name-input { width: 140px; }
.category-select { width: 130px; }
.switch-label { display: inline-flex; align-items: center; gap: 6px; font-size: 13px; color: var(--color-ink); }
.admin-table-panel { padding: 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.cell-ellipsis { display: inline-block; max-width: 100%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; vertical-align: bottom; }
.error-text { color: var(--color-danger); }
.pagination-wrap { display: flex; justify-content: flex-end; margin-top: 10px; }
:deep(.audit-row-slow) { background-color: var(--color-danger-row); }
</style>
