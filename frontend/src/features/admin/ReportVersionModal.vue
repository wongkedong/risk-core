<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { fetchReportVersions, rollbackAdminReport } from './reportApi';
import type { ReportVersionDto } from './reportTypes';

const props = defineProps<{
  visible: boolean;
  reportCode: string;
  reportName?: string;
}>();
const emit = defineEmits<{
  'update:visible': [value: boolean];
  rolledBack: [];
}>();

const visibleProxy = computed({
  get: () => props.visible,
  set: (value: boolean) => emit('update:visible', value),
});
const versions = ref<ReportVersionDto[]>([]);
const loading = ref(false);
const rollingVersion = ref<number | null>(null);

watch(() => props.visible, (visible) => {
  if (visible && props.reportCode) {
    void loadVersions();
  }
});

async function loadVersions(): Promise<void> {
  loading.value = true;
  try {
    versions.value = (await fetchReportVersions(props.reportCode)) ?? [];
  } catch {
    versions.value = [];
  } finally {
    loading.value = false;
  }
}

async function handleRollback(version: ReportVersionDto): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认回滚至版本 v${version.versionNo}？台账草稿与线上发布指针将同步恢复至该快照。`,
      '回滚确认',
      { type: 'warning', confirmButtonText: '回滚', cancelButtonText: '取消' },
    );
  } catch {
    return;
  }
  rollingVersion.value = version.versionNo;
  try {
    await rollbackAdminReport(props.reportCode, version.versionNo);
    ElMessage.success(`已回滚至版本 v${version.versionNo}，业务端菜单已热更新`);
    emit('rolledBack');
    visibleProxy.value = false;
  } catch {
    // core/http.ts 已统一提示错误
  } finally {
    rollingVersion.value = null;
  }
}

function formatTime(value: string | null): string {
  return value ? value.replace('T', ' ').slice(0, 19) : '--';
}

function dateModeLabel(mode: string): string {
  return mode === 'DATE_RANGE' ? '日期区间' : '截面日';
}
</script>

<template>
  <el-dialog
    v-model="visibleProxy"
    :title="`发布快照历史 - ${reportName || reportCode}`"
    width="880px"
    :close-on-click-modal="false"
  >
    <el-table v-loading="loading" :data="versions" border stripe size="small" empty-text="暂无发布快照">
      <el-table-column label="版本" width="80" align="center">
        <template #default="{ row }">
          <el-tag size="small" type="info">v{{ row.versionNo }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="台账名称" prop="reportName" min-width="150" />
      <el-table-column label="日期模式" width="100">
        <template #default="{ row }">{{ dateModeLabel(row.dateMode) }}</template>
      </el-table-column>
      <el-table-column label="列数" width="70" align="right">
        <template #default="{ row }">{{ row.columns?.length ?? 0 }}</template>
      </el-table-column>
      <el-table-column label="发布人" prop="publishedBy" width="100" />
      <el-table-column label="发布时间" width="170">
        <template #default="{ row }">{{ formatTime(row.publishedAt) }}</template>
      </el-table-column>
      <el-table-column label="备注" min-width="150">
        <template #default="{ row }">{{ row.remark || '--' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="130" align="center" fixed="right">
        <template #default="{ row }">
          <el-button
            link
            type="primary"
            size="small"
            :loading="rollingVersion === row.versionNo"
            @click="handleRollback(row)"
          >
            回滚至此版本
          </el-button>
        </template>
      </el-table-column>
    </el-table>
  </el-dialog>
</template>
