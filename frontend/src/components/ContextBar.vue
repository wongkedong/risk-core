<script setup lang="ts">
import { computed } from 'vue';
import { useRoute } from 'vue-router';
import { Refresh } from '@element-plus/icons-vue';
import { findMenuByPath, type ContextMode } from '@/core/navigation';
import { useContextStore } from '@/stores/context';

const route = useRoute();
const context = useContextStore();

const contextMode = computed<ContextMode>(
  () => findMenuByPath(route.path)?.item.contextMode ?? 'none',
);

function onSingleDateChange(value: unknown): void {
  if (typeof value === 'string') {
    context.setBizDate(value);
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
        v-model="context.selectedPortId"
        filterable
        size="small"
        placeholder="选择组合"
        class="context-portfolio"
      >
        <el-option
          v-for="item in context.portfolios"
          :key="item.portId"
          :label="`${item.portName} (${item.portId})`"
          :value="item.portId"
        />
      </el-select>
    </div>

    <div
      v-if="contextMode === 'portfolio-date'"
      class="context-field"
    >
      <span class="context-label">业务日</span>
      <el-date-picker
        :model-value="context.bizDate"
        type="date"
        size="small"
        value-format="YYYY-MM-DD"
        placeholder="选择业务日"
        class="context-date"
        @update:model-value="onSingleDateChange"
      />
    </div>

    <div
      v-else-if="contextMode === 'portfolio-range'"
      class="context-field"
    >
      <span class="context-label">交易区间</span>
      <el-date-picker
        :model-value="context.dateRange"
        type="daterange"
        size="small"
        value-format="YYYY-MM-DD"
        range-separator="至"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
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
  width: 240px;
}

.context-date {
  width: 160px;
}

.context-range {
  width: 240px;
}
</style>
