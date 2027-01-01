<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { groupMetricsByCategory, isTrendSelectionAllowed, MAX_TREND_METRICS, MIN_VISIBLE_METRICS, type MetricDefDto, type MetricTemplateDto, type SaveMetricTemplatePayload } from '@/core/metricGrouping';
const props = withDefaults(defineProps<{
  visible: boolean;
  catalog: MetricDefDto[];
  templates: MetricTemplateDto[];
  activeTemplateId: number | null;
  saving?: boolean;
  moduleKey?: string;
}>(), { saving: false, moduleKey: '' });
const emit = defineEmits<{
  'update:visible': [value: boolean];
  create: [payload: SaveMetricTemplatePayload];
  update: [id: number, payload: SaveMetricTemplatePayload];
  delete: [id: number];
  copy: [id: number, templateName: string];
  setDefault: [id: number];
}>();
const visibleProxy = computed({
  get: () => props.visible,
  set: (value: boolean) => emit('update:visible', value),
});
const selectedId = ref<number | null>(props.activeTemplateId);
const isCreating = ref(false);
const draftName = ref('');
const draftMetricCodes = ref<string[]>([]);
const draftTrendCodes = ref<string[]>([]);
const showCopyInput = ref(false);
const copyName = ref('');
const selectedTemplate = computed<MetricTemplateDto | null>(
  () => props.templates.find((item) => item.id === selectedId.value) ?? null,
);
const isReadOnly = computed(() => !isCreating.value && selectedTemplate.value?.scope === 'SYSTEM');
const categories = computed(() =>
  groupMetricsByCategory(props.catalog, props.catalog.map((item) => item.metricCode)));
const selectedSet = computed(() => new Set(draftMetricCodes.value));
const trendSet = computed(() => new Set(draftTrendCodes.value));
const trendLimitReached = computed(() => draftTrendCodes.value.length >= MAX_TREND_METRICS);
const canSave = computed(() => draftName.value.trim().length > 0
  && draftMetricCodes.value.length >= MIN_VISIBLE_METRICS
  && !props.saving);
function syncDraftFromTemplate(): void {
  const tpl = selectedTemplate.value;
  isCreating.value = false;
  showCopyInput.value = false;
  copyName.value = '';
  draftName.value = tpl?.templateName ?? '';
  draftMetricCodes.value = [...(tpl?.metricCodes ?? [])];
  draftTrendCodes.value = [...(tpl?.trendMetricCodes ?? [])];
}
watch(() => props.visible, (visible) => {
  if (!visible) return;
  selectedId.value = props.activeTemplateId ?? props.templates[0]?.id ?? null;
  syncDraftFromTemplate();
});
function selectTemplate(id: number): void {
  selectedId.value = id;
  syncDraftFromTemplate();
}
function startCreate(): void {
  isCreating.value = true;
  selectedId.value = null;
  showCopyInput.value = false;
  draftName.value = '我的指标模板';
  draftMetricCodes.value = props.catalog.map((item) => item.metricCode);
  draftTrendCodes.value = [];
}
function toggleMetric(code: string): void {
  if (isReadOnly.value) return;
  if (selectedSet.value.has(code)) {
    draftMetricCodes.value = draftMetricCodes.value.filter((item) => item !== code);
    draftTrendCodes.value = draftTrendCodes.value.filter((item) => item !== code);
  } else {
    draftMetricCodes.value = [...draftMetricCodes.value, code];
  }
}
function toggleTrend(metric: MetricDefDto): void {
  if (isReadOnly.value) return;
  if (!isTrendSelectionAllowed(metric, draftMetricCodes.value, draftTrendCodes.value)) return;
  if (trendSet.value.has(metric.metricCode)) {
    draftTrendCodes.value = draftTrendCodes.value.filter((item) => item !== metric.metricCode);
  } else {
    draftTrendCodes.value = [...draftTrendCodes.value, metric.metricCode];
  }
}
function moveMetric(index: number, delta: -1 | 1): void {
  if (isReadOnly.value) return;
  const target = index + delta;
  const codes = [...draftMetricCodes.value];
  if (target < 0 || target >= codes.length) return;
  [codes[index], codes[target]] = [codes[target], codes[index]];
  draftMetricCodes.value = codes;
}
function buildPayload(): SaveMetricTemplatePayload {
  return {
    moduleKey: props.moduleKey || selectedTemplate.value?.moduleKey || '',
    templateName: draftName.value.trim(),
    metricCodes: [...draftMetricCodes.value],
    trendMetricCodes: [...draftTrendCodes.value],
  };
}
function handleSave(): void {
  if (!canSave.value) return;
  if (isCreating.value) emit('create', buildPayload());
  else if (selectedId.value !== null) emit('update', selectedId.value, buildPayload());
}
function handleCopy(): void {
  if (selectedId.value === null || !copyName.value.trim()) return;
  emit('copy', selectedId.value, copyName.value.trim());
  showCopyInput.value = false;
  copyName.value = '';
}
</script>

<template>
  <el-dialog
    v-model="visibleProxy"
    class="metric-template-dialog"
    title="指标库模板配置"
    width="920px"
    :close-on-click-modal="false"
  >
    <div class="modal-body">
      <aside class="template-list">
        <div class="pane-head">
          <span>模板列表</span>
          <el-button
            size="small"
            type="primary"
            plain
            @click="startCreate"
          >
            新建个人模板
          </el-button>
        </div>
        <div
          v-for="item in templates"
          :key="item.id"
          class="template-row"
          :class="{ active: !isCreating && item.id === selectedId }"
          @click="selectTemplate(item.id)"
        >
          <span class="scope-tag">{{ item.scope === 'SYSTEM' ? '[系统]' : '[个人]' }}</span>
          <span class="template-name">{{ item.templateName }}</span>
          <span
            v-if="item.isDefault"
            class="default-tag"
          >(默认)</span>
        </div>
        <div
          v-if="selectedTemplate && !isCreating"
          class="action-row"
        >
          <template v-if="selectedTemplate.scope === 'SYSTEM'">
            <el-button
              size="small"
              @click="showCopyInput = !showCopyInput"
            >
              另存为我的模板
            </el-button>
            <el-button
              size="small"
              @click="emit('setDefault', selectedTemplate.id)"
            >
              设为默认
            </el-button>
          </template>
          <el-button
            v-else
            size="small"
            type="danger"
            plain
            @click="emit('delete', selectedTemplate.id)"
          >
            删除模板
          </el-button>
        </div>
        <div
          v-if="showCopyInput"
          class="action-row"
        >
          <el-input
            v-model="copyName"
            size="small"
            placeholder="输入副本名称"
          />
          <el-button
            size="small"
            type="primary"
            @click="handleCopy"
          >
            确认
          </el-button>
        </div>
      </aside>

      <section class="template-editor">
        <div class="editor-head">
          <span class="editor-title">模板名称</span>
          <el-input
            v-model="draftName"
            size="small"
            :disabled="isReadOnly"
            class="name-input"
          />
          <span
            v-if="isReadOnly"
            class="hint"
          >系统预置模板为只读预览，可另存为副本后编辑</span>
        </div>
        <div
          v-for="group in categories"
          :key="group.categoryCode"
          class="metric-group"
        >
          <div class="group-title">
            {{ group.categoryName }}
          </div>
          <div
            v-for="metric in group.metrics"
            :key="metric.metricCode"
            class="metric-row"
          >
            <el-checkbox
              :model-value="selectedSet.has(metric.metricCode)"
              :disabled="isReadOnly"
              @change="toggleMetric(metric.metricCode)"
            >
              {{ metric.metricName }}
            </el-checkbox>
            <el-checkbox
              v-if="metric.trendCapable && selectedSet.has(metric.metricCode)"
              :model-value="trendSet.has(metric.metricCode)"
              :disabled="isReadOnly || !isTrendSelectionAllowed(metric, draftMetricCodes, draftTrendCodes)"
              class="trend-check"
              @change="toggleTrend(metric)"
            >
              走势图
            </el-checkbox>
            <div
              v-if="selectedSet.has(metric.metricCode)"
              class="order-buttons"
            >
              <el-button
                v-for="step in ([-1, 1] as const)"
                :key="step"
                size="small"
                :disabled="isReadOnly || draftMetricCodes.indexOf(metric.metricCode) + step < 0 || draftMetricCodes.indexOf(metric.metricCode) + step >= draftMetricCodes.length"
                @click="moveMetric(draftMetricCodes.indexOf(metric.metricCode), step)"
              >
                {{ step < 0 ? '上移' : '下移' }}
              </el-button>
            </div>
          </div>
        </div>
        <div
          v-if="trendLimitReached"
          class="hint"
        >
          最多选择 6 个走势指标
        </div>
      </section>
    </div>
    <template #footer>
      <el-button @click="visibleProxy = false">
        取消
      </el-button>
      <el-button
        v-if="!isReadOnly"
        type="primary"
        :loading="saving"
        :disabled="!canSave"
        @click="handleSave"
      >
        保存模板
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.modal-body { display: grid; grid-template-columns: 240px minmax(0, 1fr); gap: 16px; height: min(420px, 60vh); min-height: 0; overflow: hidden; }
.template-list, .template-editor { min-height: 0; overflow-y: auto; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 4px; padding: 12px; }
.pane-head, .editor-head, .action-row { display: flex; align-items: center; gap: 8px; margin-bottom: 12px; flex-wrap: wrap; }
.template-row { display: flex; align-items: center; gap: 6px; padding: 8px; border-radius: 4px; cursor: pointer; font-size: 13px; }
.template-row.active { background: #EFF6FF; color: #1D4ED8; }
.scope-tag, .default-tag { font-size: 11px; color: var(--color-muted); white-space: nowrap; }
.template-name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.name-input { width: 240px; }
.hint { font-size: 12px; color: #B45309; }
.editor-title { font-size: 13px; color: var(--color-muted); }
.group-title { font-size: 13px; font-weight: 600; margin: 10px 0 6px; }
.metric-row { display: flex; align-items: center; gap: 12px; padding: 4px 0; }
.trend-check { margin-left: 8px; }
.order-buttons { margin-left: auto; display: flex; gap: 4px; }
</style>
