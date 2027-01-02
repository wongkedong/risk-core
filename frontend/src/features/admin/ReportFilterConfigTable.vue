<script setup lang="ts">
import type { ReportFilterDef } from './reportTypes';

const filters = defineModel<ReportFilterDef[]>('filters', { required: true });
defineProps<{ dictTypes: string[] }>();

const FILTER_TYPES = ['TEXT', 'SELECT', 'BOOLEAN'];

function patchFilter(index: number, patch: Partial<ReportFilterDef>): void {
  filters.value = filters.value.map((filter, idx) =>
    (idx === index ? { ...filter, ...patch } : filter));
}

function onTextChange(index: number, field: 'filterKey' | 'label' | 'defaultValue',
  value: unknown): void {
  const text = typeof value === 'string' ? value : String(value ?? '');
  patchFilter(index, { [field]: text });
}

function onTypeChange(index: number, value: unknown): void {
  patchFilter(index, { filterType: typeof value === 'string' ? value : 'TEXT' });
}

function onDictChange(index: number, value: unknown): void {
  patchFilter(index, {
    dictType: typeof value === 'string' && value.trim() ? value.trim() : null,
  });
}

function onRequiredChange(index: number, value: unknown): void {
  patchFilter(index, { required: value === true });
}

function addFilter(): void {
  let suffix = filters.value.length + 1;
  const existing = new Set(filters.value.map((filter) => filter.filterKey.toLowerCase()));
  while (existing.has(`filter_${suffix}`.toLowerCase())) {
    suffix += 1;
  }
  filters.value = [...filters.value, {
    filterKey: `filter_${suffix}`,
    label: `筛选条件${suffix}`,
    filterType: 'TEXT',
    dictType: null,
    required: false,
    defaultValue: '',
  }];
}

function removeFilter(index: number): void {
  filters.value = filters.value.filter((_, idx) => idx !== index);
}
</script>

<template>
  <div class="filter-config">
    <div class="filter-config-head">
      <span class="filter-config-hint">筛选标识对应 SQL 模板中的命名占位符（如 :secKeyword）</span>
      <el-button size="small" @click="addFilter">新增筛选条件</el-button>
    </div>
    <el-table :data="filters" border size="small" empty-text="未配置筛选条件（可选）">
      <el-table-column label="筛选标识" min-width="130">
        <template #default="{ row, $index }">
          <el-input
            :model-value="row.filterKey"
            size="small"
            maxlength="64"
            @update:model-value="onTextChange($index, 'filterKey', $event)"
          />
        </template>
      </el-table-column>
      <el-table-column label="中文标签" min-width="130">
        <template #default="{ row, $index }">
          <el-input
            :model-value="row.label"
            size="small"
            maxlength="64"
            @update:model-value="onTextChange($index, 'label', $event)"
          />
        </template>
      </el-table-column>
      <el-table-column label="筛选类型" width="115">
        <template #default="{ row, $index }">
          <el-select
            :model-value="row.filterType"
            size="small"
            class="cell-select"
            @update:model-value="onTypeChange($index, $event)"
          >
            <el-option v-for="type in FILTER_TYPES" :key="type" :label="type" :value="type" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="字典类型" width="145">
        <template #default="{ row, $index }">
          <el-select
            :model-value="row.dictType ?? ''"
            size="small"
            clearable
            filterable
            placeholder="无"
            class="cell-select"
            @update:model-value="onDictChange($index, $event)"
          >
            <el-option v-for="dictType in dictTypes" :key="dictType" :label="dictType" :value="dictType" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="必填" width="65" align="center">
        <template #default="{ row, $index }">
          <el-switch
            :model-value="row.required"
            size="small"
            @update:model-value="onRequiredChange($index, $event)"
          />
        </template>
      </el-table-column>
      <el-table-column label="默认值" min-width="120">
        <template #default="{ row, $index }">
          <el-input
            :model-value="row.defaultValue"
            size="small"
            @update:model-value="onTextChange($index, 'defaultValue', $event)"
          />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="70" align="center">
        <template #default="{ $index }">
          <el-button link type="danger" size="small" @click="removeFilter($index)">移除</el-button>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<style scoped>
.filter-config { display: flex; flex-direction: column; gap: 8px; }
.filter-config-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.filter-config-hint { font-size: 12px; color: var(--color-muted); }
.cell-select { width: 100%; }
</style>
