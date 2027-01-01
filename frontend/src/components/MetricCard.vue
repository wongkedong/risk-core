<script setup lang="ts">
withDefaults(defineProps<{
  label: string;
  value?: string;
  hint?: string;
  tone?: 'default' | 'positive' | 'negative';
}>(), {
  value: '--',
  hint: '',
  tone: 'default',
});
</script>

<template>
  <div
    class="metric-card"
    :class="`metric-${tone}`"
  >
    <div class="metric-label">
      {{ label }}
    </div>
    <div class="metric-value tabular-nums">
      {{ value }}
    </div>
    <div
      v-if="hint"
      class="metric-hint"
    >
      {{ hint }}
    </div>
  </div>
</template>

<style scoped>
.metric-card {
  padding: 16px 18px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
  border-radius: 6px;
  min-width: 0;
}

.metric-label {
  font-size: 12px;
  color: var(--color-muted);
  margin-bottom: 8px;
}

.metric-value {
  font-size: 22px;
  font-weight: 600;
  color: var(--color-ink);
  line-height: 1.3;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.metric-positive .metric-value {
  color: #DC2626;
}

.metric-negative .metric-value {
  color: #16A34A;
}

.metric-hint {
  margin-top: 6px;
  font-size: 12px;
  color: var(--color-muted);
}
</style>
