<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import { ElMessage } from 'element-plus';
import { useDictStore } from '@/stores/dict';
import { createAdminMetric, fetchCkTableColumns, fetchCkTables, updateAdminMetric } from './api';
import {
  FORMAT_TYPE_OPTIONS, GRAIN_OPTIONS, MODULE_OPTIONS, VALUE_TYPE_OPTIONS,
  allowedModulesForGrain, pruneModuleKeys, suggestFromColumn, validateMetricForm,
} from './adminValidation';
import type { AdminMetricDto, CkColumnInfoDto, CkTableInfoDto, SaveAdminMetricPayload } from './types';

const props = defineProps<{ visible: boolean; editing: AdminMetricDto | null }>();
const emit = defineEmits<{ 'update:visible': [value: boolean]; saved: [] }>();

const dictStore = useDictStore();
const tables = ref<CkTableInfoDto[]>([]);
const columns = ref<CkColumnInfoDto[]>([]);
const loadingColumns = ref(false);
const saving = ref(false);

const isEdit = computed(() => props.editing !== null);
const isDirect = computed(() => form.metricKind === 'DIRECT_COLUMN');
const allowedModules = computed(() => allowedModulesForGrain(form.entityGrain));
const dictTypeOptions = computed(() => dictStore.groups.map((group) => group.dictType));

function emptyForm(): SaveAdminMetricPayload {
  return {
    metricCode: '', metricName: '', categoryCode: '', categoryName: '', sourceGroup: '',
    metricKind: 'DIRECT_COLUMN', sourceTable: '', sourceColumn: '', valueType: 'DECIMAL',
    entityGrain: 'PORTFOLIO', dictType: null, formatType: 'NUMBER', decimalPlaces: 2,
    unit: '', trendCapable: 0, description: '', status: 1, moduleKeys: [],
  };
}

const form = reactive<SaveAdminMetricPayload>(emptyForm());

watch(() => props.visible, (visible) => {
  if (!visible) return;
  Object.assign(form, props.editing ? { ...props.editing } : emptyForm());
  if (tables.value.length === 0) {
    void loadTables();
  }
  if (isDirect.value && form.sourceTable) {
    void loadColumns(form.sourceTable);
  }
});

async function loadTables(): Promise<void> {
  try {
    tables.value = await fetchCkTables();
  } catch {
    tables.value = [];
  }
}

async function loadColumns(tableName: string): Promise<void> {
  loadingColumns.value = true;
  try {
    columns.value = await fetchCkTableColumns(tableName);
  } catch {
    columns.value = [];
  } finally {
    loadingColumns.value = false;
  }
}

function handleTableChange(tableName: string): void {
  form.sourceColumn = '';
  columns.value = [];
  const table = tables.value.find((item) => item.tableName === tableName);
  if (!table) return;
  form.entityGrain = table.entityGrain;
  form.moduleKeys = pruneModuleKeys(form.moduleKeys, table.entityGrain);
  void loadColumns(tableName);
}

function handleColumnChange(columnName: string): void {
  const column = columns.value.find((item) => item.columnName === columnName);
  if (!column) return;
  const suggestion = suggestFromColumn(column);
  if (!form.metricName.trim()) form.metricName = suggestion.metricName;
  if (!form.categoryCode.trim() && suggestion.metricName) form.categoryCode = 'BASIC';
  if (!form.categoryName.trim() && suggestion.metricName) form.categoryName = '基础信息';
  form.formatType = suggestion.formatType;
  form.valueType = suggestion.valueType;
}

function handleKindChange(): void {
  if (!isDirect.value) {
    form.sourceTable = '';
    form.sourceColumn = '';
    columns.value = [];
    return;
  }
  form.entityGrain = 'PORTFOLIO';
  form.moduleKeys = pruneModuleKeys(form.moduleKeys, 'PORTFOLIO');
}

function toggleModuleKey(moduleKey: string, checked: boolean | string | number): void {
  const set = new Set(form.moduleKeys);
  if (checked) set.add(moduleKey); else set.delete(moduleKey);
  form.moduleKeys = [...set];
}

async function handleSubmit(): Promise<void> {
  const error = validateMetricForm(form);
  if (error) {
    ElMessage.warning(error);
    return;
  }
  saving.value = true;
  try {
    if (isEdit.value && props.editing) {
      await updateAdminMetric(props.editing.metricCode, { ...form, metricCode: props.editing.metricCode });
      ElMessage.success('指标已更新');
    } else {
      await createAdminMetric({ ...form });
      ElMessage.success('指标已新增');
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
  <el-dialog v-model="visibleProxy" :title="isEdit ? '编辑指标' : '新增指标'" width="760px" :close-on-click-modal="false">
    <el-form label-width="110px" size="small">
      <div class="form-grid">
        <el-form-item label="指标编码"><el-input v-model="form.metricCode" :disabled="isEdit" placeholder="如 nav_new" /></el-form-item>
        <el-form-item label="指标名称"><el-input v-model="form.metricName" /></el-form-item>
        <el-form-item label="类别编码"><el-input v-model="form.categoryCode" /></el-form-item>
        <el-form-item label="类别名称"><el-input v-model="form.categoryName" /></el-form-item>
        <el-form-item label="来源分组"><el-input v-model="form.sourceGroup" /></el-form-item>
        <el-form-item label="指标类型">
          <el-radio-group v-model="form.metricKind" @change="handleKindChange">
            <el-radio-button value="DIRECT_COLUMN">直连列</el-radio-button>
            <el-radio-button value="COMPUTED">计算列</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="来源表">
          <el-select v-model="form.sourceTable" :disabled="!isDirect" filterable placeholder="选择已注册 CK 表" @change="handleTableChange">
            <el-option v-for="table in tables" :key="table.tableName" :value="table.tableName"
              :label="`${table.tableName}（${table.label} / ${table.entityGrain}）`" />
          </el-select>
        </el-form-item>
        <el-form-item label="实体粒度">
          <el-select v-model="form.entityGrain" :disabled="isDirect">
            <el-option v-for="grain in GRAIN_OPTIONS" :key="grain" :value="grain" :label="grain" />
          </el-select>
        </el-form-item>
        <el-form-item label="物理列">
          <el-select v-model="form.sourceColumn" :disabled="!isDirect || !form.sourceTable" filterable :loading="loadingColumns"
            placeholder="选择 system.columns 物理列" @change="handleColumnChange">
            <el-option v-for="column in columns" :key="column.columnName" :value="column.columnName"
              :label="`${column.columnName} · ${column.dataType}${column.registered ? ' · 已注册' : ''}`" />
          </el-select>
        </el-form-item>
        <el-form-item label="字典类型">
          <el-select v-model="form.dictType" clearable filterable placeholder="码值类指标可选">
            <el-option v-for="dictType in dictTypeOptions" :key="dictType" :value="dictType" :label="dictType" />
          </el-select>
        </el-form-item>
        <el-form-item label="展示格式">
          <el-select v-model="form.formatType">
            <el-option v-for="formatType in FORMAT_TYPE_OPTIONS" :key="formatType" :value="formatType" :label="formatType" />
          </el-select>
        </el-form-item>
        <el-form-item label="取值类型">
          <el-select v-model="form.valueType" :disabled="isDirect">
            <el-option v-for="valueType in VALUE_TYPE_OPTIONS" :key="valueType" :value="valueType" :label="valueType" />
          </el-select>
        </el-form-item>
        <el-form-item label="小数位"><el-input-number v-model="form.decimalPlaces" :min="0" :max="8" /></el-form-item>
        <el-form-item label="单位"><el-input v-model="form.unit" /></el-form-item>
        <el-form-item label="支持走势"><el-switch v-model="form.trendCapable" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="启用"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item>
      </div>
      <el-form-item label="归属模块">
        <el-checkbox-group :model-value="form.moduleKeys">
          <el-checkbox v-for="moduleOption in MODULE_OPTIONS" :key="moduleOption.key"
            :value="moduleOption.key" :disabled="!allowedModules.includes(moduleOption.key)"
            @change="(checked: boolean | string | number) => toggleModuleKey(moduleOption.key, checked)">
            {{ moduleOption.label }}
          </el-checkbox>
        </el-checkbox-group>
        <span class="grain-hint">粒度 {{ form.entityGrain }} 允许模块：{{ allowedModules.join('、') || '无' }}</span>
      </el-form-item>
      <el-form-item label="指标说明"><el-input v-model="form.description" type="textarea" :rows="2" maxlength="256" /></el-form-item>
    </el-form>
    <template #footer>
      <el-button size="small" @click="visibleProxy = false">取消</el-button>
      <el-button size="small" type="primary" :loading="saving" @click="handleSubmit">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.form-grid { display: grid; grid-template-columns: 1fr 1fr; column-gap: 12px; }
.form-grid :deep(.el-select), .form-grid :deep(.el-input) { width: 100%; }
.grain-hint { display: block; font-size: 12px; color: var(--color-muted); }
</style>
