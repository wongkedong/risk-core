<script setup lang="ts">
import type { ReportColumnDef } from './reportTypes';

const columns = defineModel<ReportColumnDef[]>('columns', { required: true });
defineProps<{ dictTypes: string[] }>();

const FORMAT_OPTIONS = [
  'TEXT', 'DATE', 'NAV', 'AMOUNT', 'NUMBER', 'RATIO', 'PERCENT', 'PERCENT_VALUE',
];

function patchColumn(index: number, patch: Partial<ReportColumnDef>): void {
  columns.value = columns.value.map((column, idx) =>
    (idx === index ? { ...column, ...patch } : column));
}

function onTitleChange(index: number, value: unknown): void {
  patchColumn(index, { title: typeof value === 'string' ? value : String(value ?? '') });
}

function onFormatChange(index: number, value: unknown): void {
  patchColumn(index, { formatType: typeof value === 'string' ? value : 'TEXT' });
}

function onDecimalChange(index: number, value: unknown): void {
  const num = typeof value === 'number' ? value : Number(value);
  const safe = Number.isFinite(num) ? Math.max(0, Math.min(8, Math.round(num))) : 0;
  patchColumn(index, { decimalPlaces: safe });
}

function onDictChange(index: number, value: unknown): void {
  patchColumn(index, {
    dictType: typeof value === 'string' && value.trim() ? value.trim() : null,
  });
}

function onVisibleChange(index: number, value: unknown): void {
  patchColumn(index, { visible: value === true });
}

function removeColumn(index: number): void {
  columns.value = columns.value.filter((_, idx) => idx !== index);
}
</script>

<template>
  <el-table
    :data="columns"
    border
    size="small"
    empty-text="暂无列配置，可先试运行后点击「按试运行结果同步列配置」"
  >
    <el-table-column label="列名" prop="columnKey" min-width="130" fixed="left" />
    <el-table-column label="中文表头" min-width="150">
      <template #default="{ row, $index }">
        <el-input
          :model-value="row.title"
          size="small"
          maxlength="64"
          @update:model-value="onTitleChange($index, $event)"
        />
      </template>
    </el-table-column>
    <el-table-column label="格式类型" width="130">
      <template #default="{ row, $index }">
        <el-select
          :model-value="row.formatType"
          size="small"
          class="cell-select"
          @update:model-value="onFormatChange($index, $event)"
        >
          <el-option v-for="option in FORMAT_OPTIONS" :key="option" :label="option" :value="option" />
        </el-select>
      </template>
    </el-table-column>
    <el-table-column label="小数位" width="95">
      <template #default="{ row, $index }">
        <el-input-number
          :model-value="row.decimalPlaces"
          size="small"
          :min="0"
          :max="8"
          :controls="false"
          class="cell-number"
          @update:model-value="onDecimalChange($index, $event)"
        />
      </template>
    </el-table-column>
    <el-table-column label="字典类型" width="160">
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
    <el-table-column label="显隐" width="70" align="center">
      <template #default="{ row, $index }">
        <el-switch
          :model-value="row.visible"
          size="small"
          @update:model-value="onVisibleChange($index, $event)"
        />
      </template>
    </el-table-column>
    <el-table-column label="操作" width="70" align="center">
      <template #default="{ $index }">
        <el-button link type="danger" size="small" @click="removeColumn($index)">移除</el-button>
      </template>
    </el-table-column>
  </el-table>
</template>

<style scoped>
.cell-select { width: 100%; }
.cell-number { width: 100%; }
</style>
