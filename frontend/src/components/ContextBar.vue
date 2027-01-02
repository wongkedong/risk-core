<script setup lang="ts">
import { computed } from 'vue';
import { useRoute } from 'vue-router';
import { Refresh } from '@element-plus/icons-vue';
import type { ContextMode } from '@/core/navigation';
import { shiftIsoDate, useContextStore } from '@/stores/context';
import { useNavigationStore } from '@/stores/navigation';

interface RangeShortcut {
  text: string;
  value: () => [Date, Date];
}

const route = useRoute();
const context = useContextStore();
const navigationStore = useNavigationStore();

const contextMode = computed<ContextMode>(
  () => navigationStore.findMenu(route.path)?.item.contextMode ?? 'none',
);

function isoToDate(isoDate: string): Date {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(isoDate);
  if (!match) {
    return new Date();
  }
  return new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3]));
}

function buildShortcut(text: string, start: string, end: string): RangeShortcut {
  return {
    text,
    value: () => [isoToDate(start), isoToDate(end)],
  };
}

const rangeShortcuts = computed<RangeShortcut[]>(() => {
  const anchor = context.platformDate || context.dateRange[1];
  if (!anchor) {
    return [];
  }
  const yearStart = `${anchor.slice(0, 4)}-01-01`;
  return [
    buildShortcut('当日', anchor, anchor),
    buildShortcut('近7日', shiftIsoDate(anchor, -6), anchor),
    buildShortcut('近1月', shiftIsoDate(anchor, -30), anchor),
    buildShortcut('近3月', shiftIsoDate(anchor, -90), anchor),
    buildShortcut('今年以来', yearStart, anchor),
  ];
});

function onPortsChange(value: unknown): void {
  if (Array.isArray(value) && value.every((item) => typeof item === 'string')) {
    context.setSelectedPortIds(value as string[]);
  }
}

function onRangeChange(value: unknown): void {
  if (
    Array.isArray(value)
    && value.length === 2
    && typeof value[0] === 'string'
    && typeof value[1] === 'string'
  ) {
    context.setDateRange([value[0], value[1]]);
  }
}

async function handleRefresh(): Promise<void> {
  await context.bootstrapContext({ resetDates: false });
}
</script>

<template>
  <div
    v-if="contextMode !== 'none'"
    class="context-bar"
  >
    <div class="context-field">
      <span class="context-label">组合</span>
      <el-select
        :model-value="context.selectedPortIds"
        multiple
        filterable
        collapse-tags
        collapse-tags-tooltip
        :multiple-limit="20"
        size="small"
        placeholder="选择组合（最多 20 个）"
        class="context-portfolio"
        @update:model-value="onPortsChange"
      >
        <el-option
          v-for="item in context.portfolios"
          :key="item.portId"
          :label="`${item.portName} (${item.portId})`"
          :value="item.portId"
        />
      </el-select>
    </div>

    <div class="context-field">
      <span class="context-label">时间段</span>
      <el-date-picker
        :model-value="context.dateRange"
        type="daterange"
        size="small"
        value-format="YYYY-MM-DD"
        range-separator="至"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        unlink-panels
        :shortcuts="rangeShortcuts"
        class="context-range"
        @update:model-value="onRangeChange"
      />
    </div>

    <el-button
      :icon="Refresh"
      size="small"
      :loading="context.loading"
      @click="handleRefresh"
    >
      刷新
    </el-button>
  </div>
</template>

<style scoped>
.context-bar {
  min-height: 48px;
  padding: 8px 16px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 16px;
  background: var(--color-surface);
  border-bottom: 1px solid var(--color-line);
}

.context-field {
  display: flex;
  align-items: center;
  gap: 8px;
}

.context-label {
  font-size: 13px;
  color: var(--color-muted);
  white-space: nowrap;
}

.context-portfolio {
  width: 320px;
}

.context-range {
  width: 260px;
}
</style>
