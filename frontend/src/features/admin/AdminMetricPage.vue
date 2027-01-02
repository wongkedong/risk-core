<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import MetricFormModal from './MetricFormModal.vue';
import { deleteAdminMetric, fetchAdminMetrics } from './api';
import { allowedModulesForGrain, MODULE_OPTIONS } from './adminValidation';
import { useMetricStore } from '@/stores/metric';
import type { AdminMetricDto } from './types';

const GRAIN_FILTERS = ['PORTFOLIO', 'HOLDING', 'TRADE', 'ASSET'];

const metricStore = useMetricStore();
const metrics = ref<AdminMetricDto[]>([]);
const loading = ref(false);
const keyword = ref('');
const grainFilter = ref('');
const moduleFilter = ref('');
const modalVisible = ref(false);
const editing = ref<AdminMetricDto | null>(null);

const filteredMetrics = computed(() => {
  const normalized = keyword.value.trim().toLowerCase();
  return metrics.value.filter((metric) => {
    if (grainFilter.value && metric.entityGrain !== grainFilter.value) return false;
    if (moduleFilter.value && !metric.moduleKeys.includes(moduleFilter.value)) return false;
    if (!normalized) return true;
    return metric.metricCode.toLowerCase().includes(normalized)
      || metric.metricName.toLowerCase().includes(normalized);
  });
});

function moduleLabels(moduleKeys: string[]): string {
  const labels = new Map<string, string>(
    MODULE_OPTIONS.map((option) => [option.key as string, option.label]),
  );
  return moduleKeys.map((moduleKey) => labels.get(moduleKey) ?? moduleKey).join('、') || '--';
}

async function loadMetrics(): Promise<void> {
  loading.value = true;
  try {
    metrics.value = await fetchAdminMetrics();
  } catch {
    metrics.value = [];
  } finally {
    loading.value = false;
  }
}

function openCreate(): void {
  editing.value = null;
  modalVisible.value = true;
}

function openEdit(metric: AdminMetricDto): void {
  editing.value = metric;
  modalVisible.value = true;
}

/** 保存成功后失效前端指标缓存，切回投研页即时生效。 */
function handleSaved(): void {
  metricStore.invalidateAll();
  void loadMetrics();
}

async function handleDelete(metric: AdminMetricDto): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认删除指标「${metric.metricName}（${metric.metricCode}）」？删除后不可恢复。`,
      '删除确认',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    );
  } catch {
    return;
  }
  try {
    await deleteAdminMetric(metric.metricCode);
    ElMessage.success('指标已删除');
    metricStore.invalidateAll();
    await loadMetrics();
  } catch {
    // core/http.ts 已统一提示错误
  }
}

onMounted(() => {
  void loadMetrics();
});
</script>

<template>
  <div class="admin-page">
    <div class="admin-page-header">
      <h2 class="admin-page-title">指标库管理</h2>
      <span class="admin-page-hint">探查已注册 ClickHouse 表与物理列，维护指标定义与模块分配；保存后自动热刷新</span>
    </div>

    <div class="admin-toolbar">
      <el-input v-model="keyword" size="small" clearable placeholder="指标编码/名称关键字" class="filter-input" />
      <el-select v-model="grainFilter" size="small" clearable placeholder="实体粒度" class="filter-select">
        <el-option v-for="grain in GRAIN_FILTERS" :key="grain" :value="grain" :label="grain" />
      </el-select>
      <el-select v-model="moduleFilter" size="small" clearable placeholder="归属模块" class="filter-select">
        <el-option v-for="option in MODULE_OPTIONS" :key="option.key" :value="option.key" :label="option.label" />
      </el-select>
      <span class="toolbar-total">共 {{ filteredMetrics.length }} 个指标</span>
      <el-button size="small" type="primary" @click="openCreate">新增指标</el-button>
    </div>

    <div class="admin-table-panel">
      <el-table v-loading="loading" :data="filteredMetrics" border stripe size="small" empty-text="暂无指标">
        <el-table-column label="指标编码" prop="metricCode" min-width="130" fixed="left" />
        <el-table-column label="指标名称" prop="metricName" min-width="130" fixed="left" />
        <el-table-column label="粒度" prop="entityGrain" width="100" />
        <el-table-column label="来源表.列" min-width="200">
          <template #default="{ row }">
            {{ row.metricKind === 'COMPUTED' ? '(计算列)' : `${row.sourceTable}.${row.sourceColumn}` }}
          </template>
        </el-table-column>
        <el-table-column label="格式" prop="formatType" width="90" />
        <el-table-column label="字典" width="120">
          <template #default="{ row }">{{ row.dictType || '--' }}</template>
        </el-table-column>
        <el-table-column label="走势" width="70" align="center">
          <template #default="{ row }">{{ row.trendCapable === 1 ? '是' : '否' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="70" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="归属模块" min-width="140">
          <template #default="{ row }">{{ moduleLabels(row.moduleKeys) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" size="small" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <MetricFormModal v-model:visible="modalVisible" :editing="editing" @saved="handleSaved" />

    <div class="admin-footnote">
      粒度允许模块：PORTFOLIO → {{ allowedModulesForGrain('PORTFOLIO').join('、') }}；
      HOLDING → {{ allowedModulesForGrain('HOLDING').join('、') }}；
      TRADE → {{ allowedModulesForGrain('TRADE').join('、') }}；
      ASSET → {{ allowedModulesForGrain('ASSET').join('、') }}
    </div>
  </div>
</template>

<style scoped>
.admin-page { display: flex; flex-direction: column; gap: 12px; }
.admin-page-header { padding: 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.admin-page-title { margin: 0; font-size: 16px; font-weight: 600; color: var(--color-ink); }
.admin-page-hint { display: block; margin-top: 4px; font-size: 12px; color: var(--color-muted); }
.admin-toolbar { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; padding: 10px 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.filter-input { width: 220px; }
.filter-select { width: 150px; }
.toolbar-total { margin-left: auto; font-size: 12px; color: var(--color-muted); }
.admin-table-panel { padding: 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.admin-footnote { font-size: 12px; color: var(--color-muted); }
</style>
