<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import { ElMessage } from 'element-plus';
import type { MetricDefDto, MetricTemplateDto } from '@/core/metricGrouping';
import { createSystemTemplate, updateSystemTemplate } from './api';
import { validateSystemTemplateForm } from './adminValidation';

const props = defineProps<{
  visible: boolean;
  moduleKey: string;
  editing: MetricTemplateDto | null;
  catalog: MetricDefDto[];
}>();
const emit = defineEmits<{ 'update:visible': [value: boolean]; saved: [] }>();

const saving = ref(false);
const isEdit = computed(() => props.editing !== null);

const form = reactive({
  templateName: '',
  isSystemDefault: 0,
});

const metricCodes = ref<string[]>([]);
const trendMetricCodes = ref<string[]>([]);

const defByCode = computed<Map<string, MetricDefDto>>(() =>
  new Map(props.catalog.map((def) => [def.metricCode, def])));

const availableMetrics = computed<MetricDefDto[]>(() =>
  props.catalog.filter((def) => !metricCodes.value.includes(def.metricCode)));

const trendCandidates = computed<MetricDefDto[]>(() => metricCodes.value
  .map((code) => defByCode.value.get(code))
  .filter((def): def is MetricDefDto => def !== undefined && def.trendCapable));

watch(() => props.visible, (visible) => {
  if (!visible) return;
  const editing = props.editing;
  form.templateName = editing?.templateName ?? '';
  form.isSystemDefault = editing?.isDefault ? 1 : 0;
  metricCodes.value = [...(editing?.metricCodes ?? [])];
  trendMetricCodes.value = [...(editing?.trendMetricCodes ?? [])];
});

function addMetric(code: string): void {
  if (!metricCodes.value.includes(code)) {
    metricCodes.value = [...metricCodes.value, code];
  }
}

function removeMetric(code: string): void {
  metricCodes.value = metricCodes.value.filter((item) => item !== code);
  trendMetricCodes.value = trendMetricCodes.value.filter((item) => item !== code);
}

function moveMetric(code: string, offset: number): void {
  const codes = [...metricCodes.value];
  const index = codes.indexOf(code);
  const target = index + offset;
  if (index < 0 || target < 0 || target >= codes.length) return;
  [codes[index], codes[target]] = [codes[target], codes[index]];
  metricCodes.value = codes;
}

function handleMetricLabel(def: MetricDefDto): string {
  return `${def.metricName}（${def.metricCode}）`;
}

async function handleSubmit(): Promise<void> {
  const payload = {
    moduleKey: props.moduleKey,
    templateName: form.templateName,
    metricCodes: [...metricCodes.value],
    trendMetricCodes: [...trendMetricCodes.value],
    isSystemDefault: form.isSystemDefault,
  };
  const error = validateSystemTemplateForm(payload);
  if (error) {
    ElMessage.warning(error);
    return;
  }
  saving.value = true;
  try {
    if (isEdit.value && props.editing) {
      await updateSystemTemplate(props.editing.id, payload);
      ElMessage.success('系统模板已更新');
    } else {
      await createSystemTemplate(payload);
      ElMessage.success('系统模板已新增');
    }
    emit('saved');
    emit('update:visible', false);
  } catch {
    // core/http.ts 已统一提示错误
  } finally {
    saving.value = false;
  }
}

const visibleProxy = computed({
  get: () => props.visible,
  set: (value: boolean) => emit('update:visible', value),
});
</script>

<template>
  <el-dialog v-model="visibleProxy" :title="isEdit ? '编辑系统模板' : '新增系统模板'" width="860px" :close-on-click-modal="false">
    <el-form label-width="110px" size="small">
      <el-form-item label="模板名称"><el-input v-model="form.templateName" maxlength="64" /></el-form-item>
      <el-form-item label="设为默认"><el-switch v-model="form.isSystemDefault" :active-value="1" :inactive-value="0" /></el-form-item>
    </el-form>

    <div class="metric-picker">
      <div class="picker-pane">
        <div class="pane-head">可选指标（已分配给本模块）</div>
        <div class="pane-body">
          <el-button v-for="def in availableMetrics" :key="def.metricCode" size="small" class="metric-chip"
            @click="addMetric(def.metricCode)">
            {{ handleMetricLabel(def) }}
          </el-button>
          <span v-if="availableMetrics.length === 0" class="pane-empty">全部指标已加入展示列</span>
        </div>
      </div>
      <div class="picker-pane">
        <div class="pane-head">展示列（顺序即模板列顺序）</div>
        <div class="pane-body">
          <div v-for="(code, index) in metricCodes" :key="code" class="ordered-row">
            <span class="ordered-index">{{ index + 1 }}</span>
            <span class="ordered-name">{{ handleMetricLabel(defByCode.get(code) ?? ({ metricCode: code, metricName: code } as MetricDefDto)) }}</span>
            <el-button link size="small" :disabled="index === 0" @click="moveMetric(code, -1)">上移</el-button>
            <el-button link size="small" :disabled="index === metricCodes.length - 1" @click="moveMetric(code, 1)">下移</el-button>
            <el-button link type="danger" size="small" @click="removeMetric(code)">移除</el-button>
          </div>
          <span v-if="metricCodes.length === 0" class="pane-empty">请从左侧点选展示列</span>
        </div>
      </div>
    </div>

    <div class="trend-panel">
      <span class="pane-head">默认走势列（仅限已选且支持走势的指标）</span>
      <el-checkbox-group v-model="trendMetricCodes" class="trend-group">
        <el-checkbox v-for="def in trendCandidates" :key="def.metricCode" :value="def.metricCode">
          {{ handleMetricLabel(def) }}
        </el-checkbox>
      </el-checkbox-group>
    </div>

    <template #footer>
      <el-button size="small" @click="visibleProxy = false">取消</el-button>
      <el-button size="small" type="primary" :loading="saving" @click="handleSubmit">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.metric-picker { display: grid; grid-template-columns: 1fr 1.2fr; gap: 12px; margin-bottom: 12px; }
.picker-pane { display: flex; flex-direction: column; gap: 8px; padding: 10px; background: var(--color-canvas); border: 1px solid var(--color-line); border-radius: 6px; }
.pane-head { font-size: 12px; font-weight: 600; color: var(--color-ink); }
.pane-body { display: flex; flex-wrap: wrap; align-items: flex-start; gap: 6px; min-height: 120px; max-height: 220px; overflow: auto; }
.pane-empty { font-size: 12px; color: var(--color-muted); }
.metric-chip { margin: 0; }
.ordered-row { display: flex; align-items: center; gap: 4px; width: 100%; }
.ordered-index { width: 20px; font-size: 12px; color: var(--color-muted); text-align: right; }
.ordered-name { flex: 1; min-width: 0; font-size: 13px; color: var(--color-ink); }
.trend-panel { padding: 10px; background: var(--color-canvas); border: 1px solid var(--color-line); border-radius: 6px; }
.trend-group { margin-top: 8px; }
</style>
