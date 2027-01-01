<script setup lang="ts">
import { computed } from 'vue';
import type { MetricTemplateDto } from '@/core/metricGrouping';

const props = withDefaults(defineProps<{
  templates: MetricTemplateDto[];
  activeTemplateId: number | null;
  loading?: boolean;
}>(), {
  loading: false,
});

const emit = defineEmits<{
  select: [id: number];
  openModal: [];
}>();

const selectedId = computed({
  get: () => props.activeTemplateId ?? undefined,
  set: (value: number | undefined) => {
    if (value !== undefined) {
      emit('select', value);
    }
  },
});

function templateLabel(item: MetricTemplateDto): string {
  const scopeTag = item.scope === 'SYSTEM' ? '[系统]' : '[个人]';
  const defaultTag = item.isDefault ? ' (默认)' : '';
  return `${scopeTag} ${item.templateName}${defaultTag}`;
}
</script>

<template>
  <div class="template-bar">
    <span class="template-label">指标模板</span>
    <el-select
      v-model="selectedId"
      :loading="loading"
      placeholder="请选择模板"
      size="small"
      class="template-select"
    >
      <el-option
        v-for="item in templates"
        :key="item.id"
        :label="templateLabel(item)"
        :value="item.id"
      />
    </el-select>
    <el-button
      size="small"
      @click="emit('openModal')"
    >
      指标库模板
    </el-button>
  </div>
</template>

<style scoped>
.template-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.template-label {
  font-size: 12px;
  color: var(--color-muted);
}

.template-select {
  width: 260px;
}
</style>
