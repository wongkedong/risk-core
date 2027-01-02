<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { useNavigationStore } from '@/stores/navigation';
import ReportEditorDrawer from './ReportEditorDrawer.vue';
import ReportSyncImportModal from './ReportSyncImportModal.vue';
import ReportVersionModal from './ReportVersionModal.vue';
import {
  disableAdminReport,
  exportReportSync,
  fetchAdminReports,
  publishAdminReport,
} from './reportApi';
import { buildConfigExportFileName, downloadJsonFile } from './reportSyncFile';
import type { AdminReportDto } from './reportTypes';

const STATUS_LABELS: Record<string, string> = {
  DRAFT: '草稿',
  PUBLISHED: '已发布',
  DISABLED: '已下线',
};
const STATUS_TAGS: Record<string, 'info' | 'success' | 'warning'> = {
  DRAFT: 'info',
  PUBLISHED: 'success',
  DISABLED: 'warning',
};
const DATE_MODE_LABELS: Record<string, string> = {
  AS_OF_DATE: '截面日',
  DATE_RANGE: '日期区间',
};
const PARENT_LABELS: Record<string, string> = {
  'ledger-reports': '台账报表',
  'portfolio-analysis': '组合分析',
};

const navigationStore = useNavigationStore();
const reports = ref<AdminReportDto[]>([]);
const loading = ref(false);
const selectedCodes = ref<string[]>([]);
const drawerVisible = ref(false);
const editingReport = ref<AdminReportDto | null>(null);
const versionVisible = ref(false);
const versionReport = ref<AdminReportDto | null>(null);
const syncModalVisible = ref(false);
const exporting = ref(false);
const actionCode = ref('');

async function loadReports(): Promise<void> {
  loading.value = true;
  try {
    reports.value = (await fetchAdminReports()) ?? [];
    const validCodes = new Set(reports.value.map((report) => report.reportCode));
    selectedCodes.value = selectedCodes.value.filter((code) => validCodes.has(code));
  } catch {
    reports.value = [];
  } finally {
    loading.value = false;
  }
}

function openCreate(): void {
  editingReport.value = null;
  drawerVisible.value = true;
}

function openEdit(report: AdminReportDto): void {
  editingReport.value = report;
  drawerVisible.value = true;
}

function openVersions(report: AdminReportDto): void {
  versionReport.value = report;
  versionVisible.value = true;
}

function handleSelectionChange(rows: AdminReportDto[]): void {
  selectedCodes.value = rows.map((row) => row.reportCode);
}

function statusLabel(status: string): string {
  return STATUS_LABELS[status] ?? status;
}

function statusTag(status: string): 'info' | 'success' | 'warning' {
  return STATUS_TAGS[status] ?? 'info';
}

function dateModeLabel(mode: string): string {
  return DATE_MODE_LABELS[mode] ?? mode;
}

function mountLabel(report: AdminReportDto): string {
  const parent = report.menuConfig?.parentMenuKey ?? '';
  const parentLabel = PARENT_LABELS[parent] ?? (parent || '--');
  const menuName = report.menuConfig?.menuName || report.reportName;
  return `${parentLabel} / ${menuName}`;
}

function formatTime(value: string | null): string {
  return value ? value.replace('T', ' ').slice(0, 19) : '--';
}

async function refreshAfterWrite(): Promise<void> {
  try {
    await navigationStore.reloadDynamicMenus();
  } catch {
    // core/http.ts 已统一提示错误
  }
  await loadReports();
}

async function handlePublish(report: AdminReportDto): Promise<void> {
  if (actionCode.value) return;
  actionCode.value = report.reportCode;
  try {
    await publishAdminReport(report.reportCode);
    ElMessage.success('台账已发布，业务端菜单已热更新');
    await refreshAfterWrite();
  } catch {
    // core/http.ts 已统一提示错误
  } finally {
    actionCode.value = '';
  }
}

async function handleDisable(report: AdminReportDto): Promise<void> {
  if (actionCode.value) return;
  try {
    await ElMessageBox.confirm(
      `确认下线台账「${report.reportName}（${report.reportCode}）」？保留草稿与历史快照。`,
      '下线确认',
      { type: 'warning', confirmButtonText: '下线', cancelButtonText: '取消' },
    );
  } catch {
    return;
  }
  actionCode.value = report.reportCode;
  try {
    await disableAdminReport(report.reportCode);
    ElMessage.success('台账已下线，业务端菜单已热更新');
    await refreshAfterWrite();
  } catch {
    // core/http.ts 已统一提示错误
  } finally {
    actionCode.value = '';
  }
}

async function handleExportConfig(): Promise<void> {
  if (selectedCodes.value.length === 0) {
    ElMessage.warning('请先勾选要导出的台账');
    return;
  }
  if (exporting.value) return;
  exporting.value = true;
  try {
    const pkg = await exportReportSync([...selectedCodes.value]);
    if (!pkg) return;
    downloadJsonFile(buildConfigExportFileName(), pkg);
    ElMessage.success(`已导出 ${pkg.reports?.length ?? selectedCodes.value.length} 项台账配置`);
  } catch {
    // core/http.ts 已统一提示错误
  } finally {
    exporting.value = false;
  }
}

async function handleImported(): Promise<void> {
  await loadReports();
}

onMounted(() => {
  void loadReports();
});
</script>

<template>
  <div class="admin-page">
    <div class="admin-page-header">
      <h2 class="admin-page-title">台账报表管理</h2>
      <span class="admin-page-hint">
        双态隔离：草稿支持受控 SQL 编排与 LIMIT 5 试运行推演列，发布后生成不可变快照并即时热更新业务端菜单
      </span>
    </div>

    <div class="admin-toolbar">
      <span class="toolbar-total">共 {{ reports.length }} 个台账，已选 {{ selectedCodes.length }} 项（可多选导出配置）</span>
      <el-button size="small" :loading="exporting" @click="handleExportConfig">导出选中配置</el-button>
      <el-button size="small" @click="syncModalVisible = true">导入同步配置</el-button>
      <el-button size="small" type="primary" @click="openCreate">新建台账草稿</el-button>
    </div>

    <div class="admin-table-panel">
      <el-table
        v-loading="loading"
        :data="reports"
        row-key="reportCode"
        border
        stripe
        size="small"
        empty-text="暂无台账报表"
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="44" />
        <el-table-column label="台账编码" prop="reportCode" min-width="190" fixed="left" />
        <el-table-column label="台账名称" prop="reportName" min-width="150" />
        <el-table-column label="日期模式" width="95">
          <template #default="{ row }">{{ dateModeLabel(row.dateMode) }}</template>
        </el-table-column>
        <el-table-column label="挂载位置" min-width="190">
          <template #default="{ row }">{{ mountLabel(row) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="85" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)" size="small" effect="light">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="发布版本" width="90" align="center">
          <template #default="{ row }">
            {{ row.publishedVersionNo ? `v${row.publishedVersionNo}` : '--' }}
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="170">
          <template #default="{ row }">{{ formatTime(row.updatedAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="250" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
            <el-button
              link
              type="primary"
              size="small"
              :loading="actionCode === row.reportCode"
              :disabled="actionCode.length > 0 && actionCode !== row.reportCode"
              @click="handlePublish(row)"
            >
              发布
            </el-button>
            <el-button
              link
              type="warning"
              size="small"
              :disabled="row.status !== 'PUBLISHED' || actionCode.length > 0"
              @click="handleDisable(row)"
            >
              下线
            </el-button>
            <el-button link type="info" size="small" @click="openVersions(row)">历史版本</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <ReportEditorDrawer
      v-model:visible="drawerVisible"
      :report="editingReport"
      @saved="loadReports"
    />

    <ReportVersionModal
      v-model:visible="versionVisible"
      :report-code="versionReport?.reportCode ?? ''"
      :report-name="versionReport?.reportName"
      @rolled-back="refreshAfterWrite"
    />

    <ReportSyncImportModal
      v-model:visible="syncModalVisible"
      @imported="handleImported"
    />
  </div>
</template>

<style scoped>
.admin-page { display: flex; flex-direction: column; gap: 12px; }
.admin-page-header { padding: 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.admin-page-title { margin: 0; font-size: 16px; font-weight: 600; color: var(--color-ink); }
.admin-page-hint { display: block; margin-top: 4px; font-size: 12px; color: var(--color-muted); }
.admin-toolbar { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; padding: 10px 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.toolbar-total { margin-right: auto; font-size: 12px; color: var(--color-muted); }
.admin-table-panel { padding: 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
</style>
