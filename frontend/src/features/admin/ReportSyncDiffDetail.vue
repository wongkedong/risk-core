<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { diffSqlLines, summarizeSqlDiff, type SqlDiffMarker } from './reportDiffHelper';
import type { ReportSyncDiffItemDto, ReportSyncStatus } from './reportTypes';

const props = defineProps<{ item: ReportSyncDiffItemDto | null }>();
const activeTab = ref<'sql' | 'config'>('sql');

const STATUS_LABELS: Record<ReportSyncStatus, string> = {
  NEW: '新增 NEW',
  CHANGED: '有变更 CHANGED',
  UNCHANGED: '无变更 UNCHANGED',
  INVALID: '校验失败 INVALID',
};
const STATUS_TAGS: Record<ReportSyncStatus, 'success' | 'warning' | 'info' | 'danger'> = {
  NEW: 'success', CHANGED: 'warning', UNCHANGED: 'info', INVALID: 'danger',
};

watch(() => props.item?.reportCode, () => {
  activeTab.value = 'sql';
});

const sqlDiff = computed(() => props.item
  ? diffSqlLines(props.item.oldSql, props.item.newSql) : []);
const sqlSummary = computed(() => summarizeSqlDiff(sqlDiff.value));

function statusLabel(status: ReportSyncStatus): string {
  return STATUS_LABELS[status] ?? status;
}

function statusTagType(status: ReportSyncStatus): 'success' | 'warning' | 'info' | 'danger' {
  return STATUS_TAGS[status] ?? 'info';
}

function markerSymbol(marker: SqlDiffMarker): string {
  if (marker === 'ADDED') return '+';
  if (marker === 'REMOVED') return '-';
  return ' ';
}

function formatDiffValue(value: string | null): string {
  return value === null || value === undefined || value.trim() === '' ? '--' : value;
}
</script>

<template>
  <div class="sync-detail">
    <template v-if="item">
      <div class="detail-head">
        <span class="detail-title">{{ item.reportName || item.reportCode }}</span>
        <el-tag :type="statusTagType(item.status)" size="small">
          {{ statusLabel(item.status) }}
        </el-tag>
      </div>
      <div v-if="item.validationErrors.length > 0" class="invalid-panel">
        <div class="invalid-title">目标环境校验拦截原因</div>
        <div
          v-for="(error, idx) in item.validationErrors"
          :key="idx"
          class="invalid-line"
        >
          {{ error }}
        </div>
      </div>
      <el-tabs v-model="activeTab">
        <el-tab-pane label="SQL 行级差异" name="sql">
          <div class="sql-summary">
            新增 {{ sqlSummary.added }} 行 · 删除 {{ sqlSummary.removed }} 行 · 相同 {{ sqlSummary.same }} 行
          </div>
          <div class="sql-diff">
            <div
              v-for="(line, idx) in sqlDiff"
              :key="idx"
              class="diff-line"
              :class="`diff-${line.marker.toLowerCase()}`"
            >
              <span class="diff-marker">{{ markerSymbol(line.marker) }}</span>
              <span class="diff-no">{{ line.oldLineNo ?? '' }}</span>
              <span class="diff-no">{{ line.newLineNo ?? '' }}</span>
              <span class="diff-text">{{ line.text }}</span>
            </div>
            <div v-if="sqlDiff.length === 0" class="empty-text">无 SQL 内容</div>
          </div>
        </el-tab-pane>
        <el-tab-pane label="配置差异" name="config">
          <el-table
            :data="item.fieldDiffs"
            border
            size="small"
            empty-text="配置字段无差异"
          >
            <el-table-column label="配置项" prop="fieldLabel" width="120" />
            <el-table-column label="目标环境旧值" min-width="230">
              <template #default="{ row }">
                <span class="value-old">{{ formatDiffValue(row.oldValue) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="导入新值" min-width="230">
              <template #default="{ row }">
                <span class="value-new">{{ formatDiffValue(row.newValue) }}</span>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </template>
  </div>
</template>

<style scoped>
.sync-detail { min-width: 0; padding: 10px; border: 1px solid var(--color-line); border-radius: 6px; background: var(--color-surface); }
.detail-head { display: flex; align-items: center; gap: 8px; margin-bottom: 8px; }
.detail-title { font-size: 14px; font-weight: 600; color: var(--color-ink); }
.invalid-panel { margin-bottom: 8px; padding: 8px 10px; border: 1px solid #f5c2c7; border-radius: 4px; background: #fff5f5; }
.invalid-title { font-size: 12px; font-weight: 600; color: #b42318; }
.invalid-line { margin-top: 4px; font-size: 12px; color: #b42318; }
.sql-summary { margin-bottom: 6px; font-size: 12px; color: var(--color-muted); }
.sql-diff { max-height: 340px; overflow: auto; border: 1px solid var(--color-line); border-radius: 4px; background: var(--color-canvas); font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 12px; }
.diff-line { display: flex; align-items: flex-start; gap: 6px; padding: 2px 6px; white-space: pre-wrap; word-break: break-all; }
.diff-marker { width: 12px; flex-shrink: 0; font-weight: 600; }
.diff-no { width: 26px; flex-shrink: 0; color: var(--color-muted); text-align: right; }
.diff-text { flex: 1; min-width: 0; }
.diff-added { background: #e8f7ee; color: #17663a; }
.diff-removed { background: #fdecec; color: #b42318; }
.diff-same { color: var(--color-ink); }
.empty-text { padding: 20px; text-align: center; font-size: 12px; color: var(--color-muted); }
.value-old, .value-new { font-size: 12px; word-break: break-all; }
.value-old { color: #b42318; }
.value-new { color: #17663a; }
</style>
