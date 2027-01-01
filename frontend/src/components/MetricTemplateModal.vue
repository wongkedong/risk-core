<script setup lang="ts">
import { computed } from 'vue';
import { isTrendSelectionAllowed, type MetricDefDto, type MetricTemplateDto, type SaveMetricTemplatePayload } from '@/core/metricGrouping';
import { useMetricTemplateDraft } from './useMetricTemplateDraft';

const props = withDefaults(defineProps<{
  visible: boolean;
  catalog: MetricDefDto[];
  templates: MetricTemplateDto[];
  activeTemplateId: number | null;
  saving?: boolean;
  moduleKey?: string;
}>(), { saving: false, moduleKey: '' });

const emit = defineEmits<{
  'update:visible': [value: boolean];
  create: [payload: SaveMetricTemplatePayload];
  update: [id: number, payload: SaveMetricTemplatePayload];
  delete: [id: number];
  copy: [id: number, templateName: string];
  setDefault: [id: number];
}>();

const visibleProxy = computed({
  get: () => props.visible,
  set: (value: boolean) => emit('update:visible', value),
});

const {
  selectedId, isCreating, draftName, draftMetricCodes, draftTrendCodes, keyword,
  selectedTemplate, isReadOnly, categories, selectedSet, trendSet, trendLimitReached,
  canSave, showCopyInput, copyName, selectTemplate, startCreate, toggleMetric, toggleTrend,
  moveMetric, isCollapsed, toggleCollapse, selectCategory, clearCategory, handleSave, handleCopy,
} = useMetricTemplateDraft(props, {
  create: (payload) => emit('create', payload),
  update: (id, payload) => emit('update', id, payload),
  copy: (id, name) => emit('copy', id, name),
});
</script>

<template>
  <el-dialog
    v-model="visibleProxy"
    class="metric-template-dialog"
    title="指标库模板配置"
    width="920px"
    :close-on-click-modal="false"
  >
    <div class="modal-body">
      <aside class="template-list">
        <div class="pane-head">
          <span>模板列表</span>
          <el-button
            size="small"
            type="primary"
            plain
            @click="startCreate"
          >
            新建个人模板
          </el-button>
        </div>
        <div
          v-for="item in templates"
          :key="item.id"
          class="template-row"
          :class="{ active: !isCreating && item.id === selectedId }"
          @click="selectTemplate(item.id)"
        >
          <span class="scope-tag">{{ item.scope === 'SYSTEM' ? '[系统]' : '[个人]' }}</span>
          <span class="template-name">{{ item.templateName }}</span>
          <span
            v-if="item.isDefault"
            class="default-tag"
          >(默认)</span>
        </div>
        <div
          v-if="selectedTemplate && !isCreating"
          class="action-row"
        >
          <template v-if="selectedTemplate.scope === 'SYSTEM'">
            <el-button
              size="small"
              @click="showCopyInput = !showCopyInput"
            >
              另存为我的模板
            </el-button>
            <el-button
              size="small"
              @click="emit('setDefault', selectedTemplate.id)"
            >
              设为默认
            </el-button>
          </template>
          <el-button
            v-else
            size="small"
            type="danger"
            plain
            @click="emit('delete', selectedTemplate.id)"
          >
            删除模板
          </el-button>
        </div>
        <div
          v-if="showCopyInput"
          class="action-row"
        >
          <el-input
            v-model="copyName"
            size="small"
            placeholder="输入副本名称"
          />
          <el-button
            size="small"
            type="primary"
            @click="handleCopy"
          >
            确认
          </el-button>
        </div>
      </aside>

      <section class="template-editor">
        <div class="editor-head">
          <span class="editor-title">模板名称</span>
          <el-input
            v-model="draftName"
            size="small"
            :disabled="isReadOnly"
            class="name-input"
          />
          <span
            v-if="isReadOnly"
            class="hint"
          >系统预置模板为只读预览，可另存为副本后编辑</span>
        </div>
        <div class="metric-toolbar">
          <el-input
            v-model="keyword"
            size="small"
            clearable
            placeholder="搜索指标名称或编码"
            class="search-input"
          />
        </div>
        <div
          v-if="categories.length === 0"
          class="empty-hint"
        >
          未找到匹配指标
        </div>
        <div
          v-for="group in categories"
          :key="group.categoryCode"
          class="metric-group"
        >
          <div class="group-title">
            <el-button
              size="small"
              text
              @click="toggleCollapse(group.categoryCode)"
            >
              {{ isCollapsed(group.categoryCode) ? '展开' : '收起' }}
            </el-button>
            <span class="group-name">{{ group.categoryName }}</span>
            <span class="group-actions">
              <el-button
                size="small"
                text
                :disabled="isReadOnly"
                @click="selectCategory(group)"
              >
                全选
              </el-button>
              <el-button
                size="small"
                text
                :disabled="isReadOnly"
                @click="clearCategory(group)"
              >
                清空
              </el-button>
            </span>
          </div>
          <template v-if="!isCollapsed(group.categoryCode)">
            <div
              v-for="metric in group.metrics"
              :key="metric.metricCode"
              class="metric-row"
            >
              <el-checkbox
                :model-value="selectedSet.has(metric.metricCode)"
                :disabled="isReadOnly"
                @change="toggleMetric(metric.metricCode)"
              >
                {{ metric.metricName }}
              </el-checkbox>
              <el-checkbox
                v-if="metric.trendCapable && selectedSet.has(metric.metricCode)"
                :model-value="trendSet.has(metric.metricCode)"
                :disabled="isReadOnly || !isTrendSelectionAllowed(metric, draftMetricCodes, draftTrendCodes)"
                class="trend-check"
                @change="toggleTrend(metric)"
              >
                走势图
              </el-checkbox>
              <div
                v-if="selectedSet.has(metric.metricCode)"
                class="order-buttons"
              >
                <el-button
                  v-for="step in ([-1, 1] as const)"
                  :key="step"
                  size="small"
                  :disabled="isReadOnly || draftMetricCodes.indexOf(metric.metricCode) + step < 0 || draftMetricCodes.indexOf(metric.metricCode) + step >= draftMetricCodes.length"
                  @click="moveMetric(draftMetricCodes.indexOf(metric.metricCode), step)"
                >
                  {{ step < 0 ? '上移' : '下移' }}
                </el-button>
              </div>
            </div>
          </template>
        </div>
        <div
          v-if="trendLimitReached"
          class="hint"
        >
          最多选择 6 个走势指标
        </div>
      </section>
    </div>
    <template #footer>
      <el-button @click="visibleProxy = false">
        取消
      </el-button>
      <el-button
        v-if="!isReadOnly"
        type="primary"
        :loading="saving"
        :disabled="!canSave"
        @click="handleSave"
      >
        保存模板
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.modal-body { display: grid; grid-template-columns: 240px minmax(0, 1fr); gap: 16px; height: min(420px, 60vh); min-height: 0; overflow: hidden; }
.template-list, .template-editor { min-height: 0; overflow-y: auto; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 4px; padding: 12px; }
.pane-head, .editor-head, .action-row { display: flex; align-items: center; gap: 8px; margin-bottom: 12px; flex-wrap: wrap; }
.metric-toolbar { margin-bottom: 8px; }
.search-input { width: 100%; }
.template-row { display: flex; align-items: center; gap: 6px; padding: 8px; border-radius: 4px; cursor: pointer; font-size: 13px; }
.template-row.active { background: #EFF6FF; color: #1D4ED8; }
.scope-tag, .default-tag { font-size: 11px; color: var(--color-muted); white-space: nowrap; }
.template-name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.name-input { width: 240px; }
.hint, .empty-hint { font-size: 12px; color: #B45309; }
.editor-title { font-size: 13px; color: var(--color-muted); }
.group-title { display: flex; align-items: center; gap: 6px; margin: 10px 0 6px; }
.group-name { font-size: 13px; font-weight: 600; }
.group-actions { margin-left: auto; display: flex; gap: 4px; }
.metric-row { display: flex; align-items: center; gap: 12px; padding: 4px 0; }
.trend-check { margin-left: 8px; }
.order-buttons { margin-left: auto; display: flex; gap: 4px; }
</style>
