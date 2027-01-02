<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { ElMessage } from 'element-plus';
import { applyReportSync, previewReportSync } from './reportApi';
import ReportSyncDiffDetail from './ReportSyncDiffDetail.vue';
import { parseReportSyncPackage } from './reportSyncFile';
import type {
  ReportSyncApplyRequest,
  ReportSyncDiffItemDto,
  ReportSyncPackageDto,
  ReportSyncStatus,
} from './reportTypes';

const props = defineProps<{ visible: boolean }>();
const emit = defineEmits<{
  'update:visible': [value: boolean];
  imported: [];
}>();

const STATUS_LABELS: Record<ReportSyncStatus, string> = {
  NEW: '新增 NEW',
  CHANGED: '有变更 CHANGED',
  UNCHANGED: '无变更 UNCHANGED',
  INVALID: '校验失败 INVALID',
};
const STATUS_TAGS: Record<ReportSyncStatus, 'success' | 'warning' | 'info' | 'danger'> = {
  NEW: 'success', CHANGED: 'warning', UNCHANGED: 'info', INVALID: 'danger',
};

const visibleProxy = computed({
  get: () => props.visible,
  set: (value: boolean) => emit('update:visible', value),
});

const fileInput = ref<HTMLInputElement | null>(null);
const importPackage = ref<ReportSyncPackageDto | null>(null);
const diffItems = ref<ReportSyncDiffItemDto[]>([]);
const selectedCodes = ref<string[]>([]);
const activeCode = ref('');
const fileName = ref('');
const parseError = ref('');
const loading = ref(false);
const applying = ref(false);

function sortForDisplay(items: readonly ReportSyncDiffItemDto[]): ReportSyncDiffItemDto[] {
  return [...items].sort((left, right) =>
    (left.status === 'INVALID' ? 0 : 1) - (right.status === 'INVALID' ? 0 : 1));
}

const sortedItems = computed<ReportSyncDiffItemDto[]>(() => sortForDisplay(diffItems.value));
const selectedItem = computed<ReportSyncDiffItemDto | null>(() =>
  sortedItems.value.find((item) => item.reportCode === activeCode.value)
  ?? sortedItems.value[0] ?? null);
const invalidCount = computed(() =>
  diffItems.value.filter((item) => item.status === 'INVALID').length);
const validSelectedCodes = computed(() => selectedCodes.value.filter((code) =>
  diffItems.value.some((item) => item.reportCode === code && item.status !== 'INVALID')));
const canApply = computed(() => Boolean(importPackage.value)
  && validSelectedCodes.value.length > 0 && !applying.value && !loading.value);
const selectionSummary = computed(() => {
  const parts = [`已选 ${validSelectedCodes.value.length} 项导入草稿`];
  if (invalidCount.value > 0) parts.push(`${invalidCount.value} 项校验失败不可选`);
  const unchanged = diffItems.value.filter((item) => item.status === 'UNCHANGED').length;
  if (unchanged > 0) parts.push(`${unchanged} 项无变更默认不勾`);
  return parts.join('，');
});

watch(() => props.visible, (visible) => {
  if (visible) {
    importPackage.value = null;
    diffItems.value = [];
    selectedCodes.value = [];
    activeCode.value = '';
    fileName.value = '';
    parseError.value = '';
    loading.value = false;
    applying.value = false;
  }
});

function statusLabel(status: ReportSyncStatus): string {
  return STATUS_LABELS[status] ?? status;
}

function statusTagType(status: ReportSyncStatus): 'success' | 'warning' | 'info' | 'danger' {
  return STATUS_TAGS[status] ?? 'info';
}

function triggerSelect(): void {
  fileInput.value?.click();
}

async function handleFileChange(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement | null;
  const file = input?.files?.[0];
  if (!file) return;
  fileName.value = file.name;
  parseError.value = '';
  importPackage.value = null;
  diffItems.value = [];
  selectedCodes.value = [];
  activeCode.value = '';
  loading.value = true;
  try {
    const text = await file.text();
    let raw: unknown;
    try {
      raw = JSON.parse(text);
    } catch {
      throw new Error('JSON 解析失败，请检查配置文件格式');
    }
    const parsed = parseReportSyncPackage(raw);
    if (!parsed) {
      throw new Error('配置文件缺少 schemaVersion 或 reports 字段');
    }
    const items = (await previewReportSync(parsed)) ?? [];
    importPackage.value = parsed;
    diffItems.value = items;
    selectedCodes.value = items
      .filter((item) => item.status === 'NEW' || item.status === 'CHANGED')
      .map((item) => item.reportCode);
    activeCode.value = sortForDisplay(items)[0]?.reportCode ?? '';
  } catch (error) {
    parseError.value = error instanceof Error ? error.message : '读取配置文件失败';
  } finally {
    loading.value = false;
    if (input) input.value = '';
  }
}

async function handleApply(): Promise<void> {
  if (!importPackage.value || validSelectedCodes.value.length === 0 || applying.value) return;
  applying.value = true;
  try {
    const request: ReportSyncApplyRequest = {
      selectedReportCodes: [...validSelectedCodes.value],
      reportPackage: importPackage.value,
    };
    const result = await applyReportSync(request);
    const count = result?.appliedCount ?? validSelectedCodes.value.length;
    ElMessage.success(`已导入工作草稿，请试运行验证后发布（共 ${count} 项）`);
    emit('imported');
    visibleProxy.value = false;
  } catch {
    // core/http.ts 已统一提示错误
  } finally {
    applying.value = false;
  }
}
</script>

<template>
  <el-dialog
    v-model="visibleProxy"
    title="导入同步配置"
    width="1120px"
    :close-on-click-modal="false"
  >
    <div class="sync-import">
      <div class="sync-step">
        <div class="step-title">步骤 1：选择本地 JSON 配置文件并执行目标环境无副作用预检</div>
        <div class="file-row">
          <input
            ref="fileInput"
            type="file"
            accept=".json,application/json"
            class="hidden-input"
            @change="handleFileChange"
          >
          <el-button size="small" type="primary" :loading="loading" @click="triggerSelect">
            选择 JSON 文件
          </el-button>
          <span class="file-name">{{ fileName || '尚未选择文件' }}</span>
          <span class="step-hint">预检只读无副作用，不会修改目标环境配置</span>
        </div>
        <div v-if="parseError" class="parse-error">{{ parseError }}</div>
      </div>

      <div v-if="sortedItems.length > 0" class="sync-body">
        <div class="sync-list">
          <div class="list-summary">{{ selectionSummary }}</div>
          <el-checkbox-group v-model="selectedCodes" class="sync-items">
            <div
              v-for="item in sortedItems"
              :key="item.reportCode"
              class="sync-item"
              :class="{
                'is-active': selectedItem?.reportCode === item.reportCode,
                'is-invalid': item.status === 'INVALID',
              }"
              @click="activeCode = item.reportCode"
            >
              <el-checkbox
                :value="item.reportCode"
                :disabled="item.status === 'INVALID'"
                @click.stop
              />
              <div class="sync-item-main">
                <div class="item-title">{{ item.reportName || item.reportCode }}</div>
                <div class="item-code">{{ item.reportCode }}</div>
                <el-tag :type="statusTagType(item.status)" size="small" effect="light">
                  {{ statusLabel(item.status) }}
                </el-tag>
                <div
                  v-if="item.status === 'INVALID' && item.validationErrors.length > 0"
                  class="item-error"
                >
                  {{ item.validationErrors[0] }}
                </div>
              </div>
            </div>
          </el-checkbox-group>
        </div>

        <ReportSyncDiffDetail :item="selectedItem" />
      </div>
      <div v-else-if="!loading && fileName && !parseError" class="empty-text">
        目标环境未返回可对比的配置项
      </div>
    </div>

    <template #footer>
      <span class="footer-summary">{{ selectionSummary }}</span>
      <el-button size="small" @click="visibleProxy = false">取消</el-button>
      <el-button
        size="small"
        type="primary"
        :loading="applying"
        :disabled="!canApply"
        @click="handleApply"
      >
        导入选中项至草稿
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.sync-import { display: flex; flex-direction: column; gap: 12px; }
.sync-step { padding: 10px; border: 1px solid var(--color-line); border-radius: 6px; background: var(--color-surface); }
.step-title { margin-bottom: 8px; font-size: 13px; font-weight: 600; color: var(--color-ink); }
.file-row { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
.hidden-input { display: none; }
.file-name { font-size: 12px; color: var(--color-ink); word-break: break-all; }
.step-hint { font-size: 12px; color: var(--color-muted); }
.parse-error { margin-top: 8px; padding: 6px 8px; border: 1px solid #f5c2c7; border-radius: 4px; background: #fff5f5; font-size: 12px; color: #b42318; }
.sync-body { display: grid; grid-template-columns: 320px minmax(0, 1fr); gap: 12px; min-height: 420px; }
.sync-list { display: flex; flex-direction: column; gap: 6px; padding: 8px; border: 1px solid var(--color-line); border-radius: 6px; background: var(--color-surface); max-height: 520px; overflow: auto; }
.list-summary { font-size: 12px; font-weight: 600; color: var(--color-ink); }
.sync-items { display: flex; flex-direction: column; gap: 4px; }
.sync-item { display: flex; align-items: flex-start; gap: 6px; padding: 8px; border: 1px solid transparent; border-radius: 4px; cursor: pointer; }
.sync-item:hover { background: var(--color-canvas); }
.sync-item.is-active { border-color: var(--color-primary); background: var(--color-primary-soft); }
.sync-item.is-invalid { background: #fff8f8; }
.sync-item-main { display: flex; flex-direction: column; gap: 3px; min-width: 0; }
.item-title { font-size: 13px; font-weight: 600; color: var(--color-ink); }
.item-code { font-size: 12px; color: var(--color-muted); word-break: break-all; }
.item-error { font-size: 12px; color: #b42318; }
.empty-text { padding: 20px; text-align: center; font-size: 12px; color: var(--color-muted); }
.footer-summary { margin-right: auto; font-size: 12px; color: var(--color-muted); }
</style>
