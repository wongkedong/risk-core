<script setup lang="ts">
import { computed } from 'vue';
import { formatMetricValue } from '@/core/format';
import {
  groupMetricsByCategory,
  type MetricDefDto,
  type MetricValueItem,
} from '@/core/metricGrouping';

const props = withDefaults(defineProps<{
  catalog: MetricDefDto[];
  selectedCodes: string[];
  values: MetricValueItem[];
  loading?: boolean;
}>(), {
  loading: false,
});

const groups = computed(() => groupMetricsByCategory(props.catalog, props.selectedCodes));
const valueMap = computed(() => new Map(props.values.map((item) => [item.metricCode, item])));

function formatted(def: MetricDefDto): string {
  const item = valueMap.value.get(def.metricCode);
  return formatMetricValue(
    item?.numericValue ?? null,
    item?.textValue ?? null,
    def.formatType,
    def.decimalPlaces,
    def.unit,
  );
}
</script>

<template>
  <div
    v-if="groups.length > 0"
    v-loading="loading"
    class="section-grid"
  >
    <section
      v-for="group in groups"
      :key="group.categoryCode"
      class="section-card"
    >
      <div class="section-title">
        {{ group.categoryName }}
      </div>
      <div class="metric-grid">
        <div
          v-for="metric in group.metrics"
          :key="metric.metricCode"
          class="metric-item"
        >
          <div class="metric-name">
            {{ metric.metricName }}
          </div>
          <div class="metric-value tabular-nums">
            {{ formatted(metric) }}
          </div>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.section-grid {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.section-card {
  padding: 16px 18px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 6px;
}

.section-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--color-ink);
  margin-bottom: 12px;
}

.metric-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.metric-item {
  min-width: 0;
  padding: 10px 12px;
  border: 1px solid var(--color-line);
  border-radius: 4px;
}

.metric-name {
  font-size: 12px;
  color: var(--color-muted);
  margin-bottom: 6px;
}

.metric-value {
  font-size: 18px;
  font-weight: 600;
  color: var(--color-ink);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

@media (max-width: 960px) {
  .metric-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
