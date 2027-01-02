<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import { ElMessage } from 'element-plus';
import {
  INVESTMENT_SECTION_LEDGER,
  getMenuGroups,
} from '@/core/navigation';
import { useDictStore } from '@/stores/dict';
import ReportColumnConfigTable from './ReportColumnConfigTable.vue';
import ReportFilterConfigTable from './ReportFilterConfigTable.vue';
import ReportSqlEditorSection from './ReportSqlEditorSection.vue';
import {
  buildReportPayload,
  createEmptyEditorForm,
  toEditorForm,
  type ReportEditorForm,
} from './reportEditorModel';
import { createAdminReport, dryRunAdminReport, updateAdminReport } from './reportApi';
import { mergeColumnsFromDryRun } from './reportColumnSync';
import type { AdminReportDto, DryRunResultDto, ReportMenuConfig } from './reportTypes';

const props = defineProps<{
  visible: boolean;
  report: AdminReportDto | null;
}>();
const emit = defineEmits<{
  'update:visible': [value: boolean];
  saved: [];
}>();

const visibleProxy = computed({
  get: () => props.visible,
  set: (value: boolean) => emit('update:visible', value),
});

const dictStore = useDictStore();
const form = reactive<ReportEditorForm>(createEmptyEditorForm());
const originalMenu = ref<ReportMenuConfig | null>(null);
const savedOnce = ref(false);
const saving = ref(false);
const dryRunning = ref(false);
const dryRun = ref<DryRunResultDto | null>(null);
const dryErrors = ref<string[]>([]);
const syncMessage = ref('');

const dictTypes = computed(() => dictStore.groups.map((group) => group.dictType));
const isEdit = computed(() => props.report !== null || savedOnce.value);
const mountOptions = computed(() => {
  const invest = getMenuGroups().find((group) => group.key === 'invest');
  const sections = invest?.sections ?? [];
  return [...sections]
    .sort((left, right) => {
      if (left.key === INVESTMENT_SECTION_LEDGER) return -1;
      if (right.key === INVESTMENT_SECTION_LEDGER) return 1;
      return 0;
    })
    .map((section) => ({ label: section.label, value: section.key }));
});
const permissionPreview = computed(() => originalMenu.value?.permissionCode
  || `menu:report:${form.reportCode.trim() || '<reportCode>'}`);
const routePreview = computed(() => originalMenu.value?.routePath
  || `/reports/${form.reportCode.trim() || '<reportCode>'}`);

watch(() => props.visible, (visible) => {
  if (!visible) return;
  Object.assign(form, toEditorForm(props.report));
  originalMenu.value = props.report?.menuConfig ? { ...props.report.menuConfig } : null;
  savedOnce.value = false;
  dryRun.value = null;
  dryErrors.value = [];
  syncMessage.value = '';
  void dictStore.ensureLoaded().catch(() => {
    // core/http.ts 已统一提示错误
  });
});

async function saveDraft(showSuccess = true): Promise<AdminReportDto | null> {
  if (saving.value) return null;
  const payload = buildReportPayload(form, originalMenu.value);
  if (!payload.reportCode || !payload.reportName || !payload.sqlTemplate) {
    ElMessage.warning('台账编码、名称与 SQL 模板不能为空');
    return null;
  }
  saving.value = true;
  try {
    const updating = isEdit.value;
    const saved = updating
      ? await updateAdminReport(payload.reportCode, payload)
      : await createAdminReport(payload);
    if (!saved) return null;
    savedOnce.value = true;
    if (saved.menuConfig) {
      originalMenu.value = { ...saved.menuConfig };
    }
    emit('saved');
    if (showSuccess) {
      ElMessage.success(updating ? '台账草稿已保存' : '台账草稿已创建');
    }
    return saved;
  } catch {
    return null;
  } finally {
    saving.value = false;
  }
}

async function handleDryRun(): Promise<void> {
  if (dryRunning.value || saving.value) return;
  dryErrors.value = [];
  syncMessage.value = '';
  const saved = await saveDraft(false);
  if (!saved) return;
  dryRunning.value = true;
  try {
    const result = await dryRunAdminReport(saved.reportCode);
    dryRun.value = result;
    if (!result) {
      dryErrors.value = ['试运行未返回结果'];
    }
  } catch (error) {
    dryRun.value = null;
    dryErrors.value = [error instanceof Error ? error.message : '试运行校验失败'];
  } finally {
    dryRunning.value = false;
  }
}

async function handleSyncColumns(): Promise<void> {
  const inferred = dryRun.value?.columns ?? [];
  if (inferred.length === 0) {
    ElMessage.warning('请先执行试运行校验获取推演列');
    return;
  }
  const result = mergeColumnsFromDryRun(form.columns, inferred);
  form.columns = result.columns;
  const parts: string[] = [];
  if (result.addedKeys.length > 0) parts.push(`新增 ${result.addedKeys.length} 列`);
  if (result.removedKeys.length > 0) {
    parts.push(`移除 ${result.removedKeys.length} 列（${result.removedKeys.join('、')}）`);
  }
  syncMessage.value = parts.length > 0 ? `列配置已同步：${parts.join('；')}` : '列配置已与试运行结果一致';
  const saved = await saveDraft(false);
  ElMessage.success(saved ? `${syncMessage.value}，草稿已保存` : syncMessage.value);
}

async function handleSaveAndClose(): Promise<void> {
  const saved = await saveDraft(true);
  if (saved) {
    visibleProxy.value = false;
  }
}
</script>

<template>
  <el-drawer
    v-model="visibleProxy"
    :title="isEdit ? '编辑台账草稿' : '新建台账草稿'"
    size="82%"
    :close-on-click-modal="false"
  >
    <div class="report-editor">
      <section class="editor-section">
        <div class="section-head">基础与菜单挂载</div>
        <div class="form-grid">
          <label class="field">
            <span class="field-label">台账编码</span>
            <el-input v-model="form.reportCode" size="small" :disabled="isEdit" placeholder="如 holding_valuation_ledger" />
          </label>
          <label class="field">
            <span class="field-label">台账名称</span>
            <el-input v-model="form.reportName" size="small" maxlength="128" />
          </label>
          <label class="field">
            <span class="field-label">日期模式</span>
            <el-select v-model="form.dateMode" size="small">
              <el-option label="截面日（AS_OF_DATE）" value="AS_OF_DATE" />
              <el-option label="日期区间（DATE_RANGE）" value="DATE_RANGE" />
            </el-select>
          </label>
          <div class="field">
            <span class="field-label">内存补齐</span>
            <el-checkbox-group v-model="form.enrichmentTypes">
              <el-checkbox value="PORTFOLIO_NAME">组合名称</el-checkbox>
              <el-checkbox value="ASSET_BASIC">证券基础属性</el-checkbox>
            </el-checkbox-group>
          </div>
          <label class="field">
            <span class="field-label">挂载主菜单</span>
            <el-select v-model="form.menuParentKey" size="small">
              <el-option v-for="option in mountOptions" :key="option.value" :label="option.label" :value="option.value" />
            </el-select>
          </label>
          <label class="field">
            <span class="field-label">菜单名称</span>
            <el-input v-model="form.menuName" size="small" :placeholder="form.reportName || '默认同台账名称'" maxlength="128" />
          </label>
          <label class="field">
            <span class="field-label">同级排序</span>
            <el-input-number v-model="form.sortOrder" size="small" :min="0" :max="9999" controls-position="right" />
          </label>
          <div class="field">
            <span class="field-label">权限码预览</span>
            <div class="preview-line">
              <span>{{ permissionPreview }}</span>
              <span class="preview-muted">{{ routePreview }}</span>
            </div>
          </div>
          <label class="field field-wide">
            <span class="field-label">备注</span>
            <el-input v-model="form.remark" size="small" maxlength="512" />
          </label>
        </div>
      </section>

      <ReportSqlEditorSection
        v-model:sql-template="form.sqlTemplate"
        :dry-run="dryRun"
        :dry-errors="dryErrors"
        :dry-running="dryRunning"
        :saving="saving"
        @dry-run="handleDryRun"
      />

      <section class="editor-section">
        <div class="section-head">
          列配置
          <span class="section-hint">{{ syncMessage }}</span>
        </div>
        <div class="toolbar-row">
          <span class="section-hint">配置中文表头、格式类型、小数位、字典类型与显隐；新列按推演格式追加，残留列自动清理</span>
          <el-button size="small" :disabled="!dryRun || dryRun.columns.length === 0" @click="handleSyncColumns">
            按试运行结果同步列配置
          </el-button>
        </div>
        <ReportColumnConfigTable v-model:columns="form.columns" :dict-types="dictTypes" />
      </section>

      <section class="editor-section">
        <div class="section-head">筛选配置</div>
        <ReportFilterConfigTable v-model:filters="form.filters" :dict-types="dictTypes" />
      </section>
    </div>
    <template #footer>
      <el-button size="small" @click="visibleProxy = false">取消</el-button>
      <el-button size="small" :loading="saving" @click="saveDraft(true)">保存草稿</el-button>
      <el-button size="small" type="primary" :loading="saving" @click="handleSaveAndClose">保存并关闭</el-button>
    </template>
  </el-drawer>
</template>

<style scoped>
.report-editor { display: flex; flex-direction: column; gap: 12px; }
.editor-section { padding: 10px; border: 1px solid var(--color-line); border-radius: 6px; background: var(--color-surface); }
.section-head { margin-bottom: 8px; font-size: 13px; font-weight: 600; color: var(--color-ink); }
.section-hint { margin-left: 8px; font-size: 12px; font-weight: 400; color: var(--color-muted); }
.form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px 14px; }
.field { display: flex; align-items: center; gap: 8px; }
.field-wide { grid-column: 1 / -1; }
.field-label { width: 82px; flex-shrink: 0; font-size: 12px; color: var(--color-muted); }
.field :deep(.el-input), .field :deep(.el-select) { flex: 1; }
.preview-line { display: flex; flex-direction: column; font-size: 12px; color: var(--color-ink); word-break: break-all; }
.preview-muted { color: var(--color-muted); }
.toolbar-row { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 8px; }
</style>
