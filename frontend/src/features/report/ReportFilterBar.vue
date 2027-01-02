<script setup lang="ts">
import { Download, RefreshLeft, Search } from '@element-plus/icons-vue';
import { useDictStore } from '@/stores/dict';
import type { ReportFilterDef } from './types';

const props = withDefaults(defineProps<{
  filters: ReportFilterDef[];
  modelValue: Record<string, string>;
  loading?: boolean;
  exporting?: boolean;
}>(), {
  loading: false,
  exporting: false,
});

const emit = defineEmits<{
  'update:modelValue': [value: Record<string, string>];
  search: [];
  reset: [];
  export: [];
}>();

const dictStore = useDictStore();

function optionsOf(filter: ReportFilterDef): { label: string; value: string }[] {
  if (!filter.dictType) {
    return [];
  }
  const group = dictStore.groups.find((item) => item.dictType === filter.dictType);
  return (group?.items ?? []).map((item) => ({
    label: item.dictLabel,
    value: item.dictCode,
  }));
}

function currentValue(key: string): string {
  return props.modelValue[key] ?? '';
}

function isBooleanOn(key: string): boolean {
  return currentValue(key) === 'true';
}

function updateField(key: string, value: string): void {
  emit('update:modelValue', { ...props.modelValue, [key]: value });
}

function onValueChange(key: string, value: unknown): void {
  if (typeof value === 'string') {
    updateField(key, value);
    return;
  }
  if (value === null || value === undefined) {
    updateField(key, '');
    return;
  }
  updateField(key, String(value));
}

function onBooleanChange(key: string, value: unknown): void {
  updateField(key, value === true ? 'true' : 'false');
}
</script>

<template>
  <div class="report-filter-bar">
    <template v-if="filters.length > 0">
      <div
        v-for="filter in filters"
        :key="filter.filterKey"
        class="filter-field"
      >
        <span class="filter-label">
          {{ filter.label }}{{ filter.required ? ' *' : '' }}
        </span>
        <el-input
          v-if="filter.filterType === 'TEXT' || !filter.filterType"
          :model-value="currentValue(filter.filterKey)"
          size="small"
          clearable
          placeholder="请输入"
          class="filter-text"
          @update:model-value="onValueChange(filter.filterKey, $event)"
        />
        <el-select
          v-else-if="filter.filterType === 'SELECT'"
          :model-value="currentValue(filter.filterKey)"
          size="small"
          filterable
          clearable
          placeholder="请选择"
          class="filter-select"
          @update:model-value="onValueChange(filter.filterKey, $event)"
        >
          <el-option
            v-for="option in optionsOf(filter)"
            :key="option.value"
            :label="option.label"
            :value="option.value"
          />
        </el-select>
        <el-switch
          v-else-if="filter.filterType === 'BOOLEAN'"
          :model-value="isBooleanOn(filter.filterKey)"
          size="small"
          @update:model-value="onBooleanChange(filter.filterKey, $event)"
        />
        <el-input
          v-else
          :model-value="currentValue(filter.filterKey)"
          size="small"
          clearable
          placeholder="请输入"
          class="filter-text"
          @update:model-value="onValueChange(filter.filterKey, $event)"
        />
      </div>
    </template>
    <span v-else class="filter-empty">当前台账无筛选条件</span>
    <div class="filter-actions">
      <el-button
        size="small"
        type="primary"
        :icon="Search"
        :loading="loading"
        @click="emit('search')"
      >
        查询
      </el-button>
      <el-button
        size="small"
        :icon="RefreshLeft"
        @click="emit('reset')"
      >
        重置
      </el-button>
      <el-button
        size="small"
        :icon="Download"
        :loading="exporting"
        @click="emit('export')"
      >
        全量导出
      </el-button>
    </div>
  </div>
</template>

<style scoped>
.report-filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 6px;
}

.filter-field {
  display: flex;
  align-items: center;
  gap: 8px;
}

.filter-label {
  font-size: 12px;
  color: var(--color-muted);
  white-space: nowrap;
}

.filter-text {
  width: 180px;
}

.filter-select {
  width: 180px;
}

.filter-empty {
  font-size: 12px;
  color: var(--color-muted);
}

.filter-actions {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
