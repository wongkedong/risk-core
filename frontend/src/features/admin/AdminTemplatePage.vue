<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import SystemTemplateModal from './SystemTemplateModal.vue';
import { deleteSystemTemplate, fetchSystemTemplates } from './api';
import { MODULE_OPTIONS } from './adminValidation';
import { useMetricStore } from '@/stores/metric';
import type { MetricTemplateDto } from '@/core/metricGrouping';

const metricStore = useMetricStore();
const moduleKey = ref<string>('overview');
const templates = ref<MetricTemplateDto[]>([]);
const loading = ref(false);
const modalVisible = ref(false);
const editing = ref<MetricTemplateDto | null>(null);

const moduleCatalog = computed(() => metricStore.getBucket(moduleKey.value).catalog);

async function loadTemplates(): Promise<void> {
  loading.value = true;
  try {
    templates.value = await fetchSystemTemplates(moduleKey.value);
  } catch {
    templates.value = [];
  } finally {
    loading.value = false;
  }
}

async function loadCatalog(): Promise<void> {
  try {
    await metricStore.loadModule(moduleKey.value, true);
  } catch {
    // core/http.ts 已统一提示错误，弹窗内提示可用指标为空
  }
}

function openCreate(): void {
  editing.value = null;
  modalVisible.value = true;
}

function openEdit(template: MetricTemplateDto): void {
  editing.value = template;
  modalVisible.value = true;
}

/** 保存成功后失效该模块指标缓存，切回投研页即时按新模板渲染。 */
function handleSaved(): void {
  metricStore.invalidateModule(moduleKey.value);
  void Promise.all([loadTemplates(), loadCatalog()]);
}

function canDelete(): boolean {
  return templates.value.length > 1;
}

async function handleDelete(template: MetricTemplateDto): Promise<void> {
  if (!canDelete()) {
    ElMessage.warning('模块至少保留一套 SYSTEM 预置模板，禁止删除');
    return;
  }
  try {
    await ElMessageBox.confirm(
      `确认删除系统模板「${template.templateName}」？`,
      '删除确认',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    );
  } catch {
    return;
  }
  try {
    await deleteSystemTemplate(template.id);
    ElMessage.success('系统模板已删除');
    metricStore.invalidateModule(moduleKey.value);
    await Promise.all([loadTemplates(), loadCatalog()]);
  } catch {
    // core/http.ts 已统一提示错误
  }
}

watch(moduleKey, () => {
  void loadTemplates();
  void loadCatalog();
});

onMounted(() => {
  void loadTemplates();
  void loadCatalog();
});
</script>

<template>
  <div class="admin-page">
    <div class="admin-page-header">
      <h2 class="admin-page-title">系统模板管理</h2>
      <span class="admin-page-hint">按模块维护 SYSTEM 预置模板的展示列顺序、默认走势列与默认模板；保存后自动热刷新</span>
    </div>

    <div class="admin-toolbar">
      <el-radio-group v-model="moduleKey" size="small">
        <el-radio-button v-for="option in MODULE_OPTIONS" :key="option.key" :value="option.key">
          {{ option.label }}
        </el-radio-button>
      </el-radio-group>
      <span class="toolbar-total">共 {{ templates.length }} 套 SYSTEM 模板</span>
      <el-button size="small" type="primary" @click="openCreate">新增模板</el-button>
    </div>

    <div class="admin-table-panel">
      <el-table v-loading="loading" :data="templates" border stripe size="small" empty-text="暂无系统模板">
        <el-table-column label="模板名称" prop="templateName" min-width="180" fixed="left" />
        <el-table-column label="默认模板" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="row.isDefault ? 'success' : 'info'" size="small">
              {{ row.isDefault ? '默认' : '普通' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="展示列" min-width="260">
          <template #default="{ row }">{{ row.metricCodes.length }} 列 · {{ row.metricCodes.join('、') }}</template>
        </el-table-column>
        <el-table-column label="默认走势列" min-width="180">
          <template #default="{ row }">{{ row.trendMetricCodes.length > 0 ? row.trendMetricCodes.join('、') : '--' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
            <el-tooltip :disabled="canDelete()" content="模块至少保留一套 SYSTEM 预置模板" placement="top">
              <span>
                <el-button link type="danger" size="small" :disabled="!canDelete()" @click="handleDelete(row)">
                  删除
                </el-button>
              </span>
            </el-tooltip>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <SystemTemplateModal
      v-model:visible="modalVisible"
      :module-key="moduleKey"
      :editing="editing"
      :catalog="moduleCatalog"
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
.toolbar-total { font-size: 12px; color: var(--color-muted); }
.admin-table-panel { padding: 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
</style>
