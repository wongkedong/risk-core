import { computed, ref, watch } from 'vue';
import {
  filterMetricCategoryGroups,
  isTrendSelectionAllowed,
  MAX_TREND_METRICS,
  MIN_VISIBLE_METRICS,
  type MetricCategoryGroup,
  type MetricDefDto,
  type MetricTemplateDto,
  type SaveMetricTemplatePayload,
} from '@/core/metricGrouping';

interface DraftProps {
  visible: boolean;
  catalog: MetricDefDto[];
  templates: MetricTemplateDto[];
  activeTemplateId: number | null;
  saving?: boolean;
  moduleKey?: string;
}

interface DraftEmitter {
  create: (payload: SaveMetricTemplatePayload) => void;
  update: (id: number, payload: SaveMetricTemplatePayload) => void;
  copy: (id: number, templateName: string) => void;
}

export function useMetricTemplateDraft(props: DraftProps, emitter: DraftEmitter) {
  const selectedId = ref<number | null>(props.activeTemplateId);
  const isCreating = ref(false);
  const draftName = ref('');
  const draftMetricCodes = ref<string[]>([]);
  const draftTrendCodes = ref<string[]>([]);
  const keyword = ref('');
  const collapsedCodes = ref<string[]>([]);
  const showCopyInput = ref(false);
  const copyName = ref('');

  const selectedTemplate = computed<MetricTemplateDto | null>(
    () => props.templates.find((item) => item.id === selectedId.value) ?? null,
  );
  const isReadOnly = computed(() => !isCreating.value && selectedTemplate.value?.scope === 'SYSTEM');
  const categories = computed(() => filterMetricCategoryGroups(props.catalog, keyword.value));
  const selectedSet = computed(() => new Set(draftMetricCodes.value));
  const trendSet = computed(() => new Set(draftTrendCodes.value));
  const trendLimitReached = computed(() => draftTrendCodes.value.length >= MAX_TREND_METRICS);
  const canSave = computed(() => draftName.value.trim().length > 0
    && draftMetricCodes.value.length >= MIN_VISIBLE_METRICS && !props.saving);

  function syncDraftFromTemplate(): void {
    const tpl = selectedTemplate.value;
    isCreating.value = false;
    showCopyInput.value = false;
    copyName.value = '';
    draftName.value = tpl?.templateName ?? '';
    draftMetricCodes.value = [...(tpl?.metricCodes ?? [])];
    draftTrendCodes.value = [...(tpl?.trendMetricCodes ?? [])];
  }

  watch(() => props.visible, (visible) => {
    if (!visible) return;
    keyword.value = '';
    collapsedCodes.value = [];
    selectedId.value = props.activeTemplateId ?? props.templates[0]?.id ?? null;
    syncDraftFromTemplate();
  });

  function selectTemplate(id: number): void {
    selectedId.value = id;
    syncDraftFromTemplate();
  }

  function startCreate(): void {
    isCreating.value = true;
    selectedId.value = null;
    showCopyInput.value = false;
    draftName.value = '我的指标模板';
    draftMetricCodes.value = props.catalog.map((item) => item.metricCode);
    draftTrendCodes.value = [];
  }

  function toggleMetric(code: string): void {
    if (isReadOnly.value) return;
    if (selectedSet.value.has(code)) {
      draftMetricCodes.value = draftMetricCodes.value.filter((item) => item !== code);
      draftTrendCodes.value = draftTrendCodes.value.filter((item) => item !== code);
    } else {
      draftMetricCodes.value = [...draftMetricCodes.value, code];
    }
  }

  function toggleTrend(metric: MetricDefDto): void {
    if (isReadOnly.value) return;
    if (!isTrendSelectionAllowed(metric, draftMetricCodes.value, draftTrendCodes.value)) return;
    if (trendSet.value.has(metric.metricCode)) {
      draftTrendCodes.value = draftTrendCodes.value.filter((item) => item !== metric.metricCode);
    } else {
      draftTrendCodes.value = [...draftTrendCodes.value, metric.metricCode];
    }
  }

  function moveMetric(index: number, delta: -1 | 1): void {
    if (isReadOnly.value) return;
    const target = index + delta;
    const codes = [...draftMetricCodes.value];
    if (target < 0 || target >= codes.length) return;
    [codes[index], codes[target]] = [codes[target], codes[index]];
    draftMetricCodes.value = codes;
  }

  function isCollapsed(code: string): boolean {
    return collapsedCodes.value.includes(code);
  }

  function toggleCollapse(code: string): void {
    collapsedCodes.value = isCollapsed(code)
      ? collapsedCodes.value.filter((item) => item !== code)
      : [...collapsedCodes.value, code];
  }

  function selectCategory(group: MetricCategoryGroup): void {
    if (isReadOnly.value) return;
    const additions = group.metrics.map((item) => item.metricCode)
      .filter((code) => !selectedSet.value.has(code));
    if (additions.length > 0) {
      draftMetricCodes.value = [...draftMetricCodes.value, ...additions];
    }
  }

  function clearCategory(group: MetricCategoryGroup): void {
    if (isReadOnly.value) return;
    const visibleCodes = new Set(group.metrics.map((item) => item.metricCode));
    draftMetricCodes.value = draftMetricCodes.value.filter((code) => !visibleCodes.has(code));
    draftTrendCodes.value = draftTrendCodes.value.filter((code) => !visibleCodes.has(code));
  }

  function buildPayload(): SaveMetricTemplatePayload {
    return {
      moduleKey: props.moduleKey || selectedTemplate.value?.moduleKey || '',
      templateName: draftName.value.trim(),
      metricCodes: [...draftMetricCodes.value],
      trendMetricCodes: [...draftTrendCodes.value],
    };
  }

  function handleSave(): void {
    if (!canSave.value) return;
    if (isCreating.value) emitter.create(buildPayload());
    else if (selectedId.value !== null) emitter.update(selectedId.value, buildPayload());
  }

  function handleCopy(): void {
    if (selectedId.value === null || !copyName.value.trim()) return;
    emitter.copy(selectedId.value, copyName.value.trim());
    showCopyInput.value = false;
    copyName.value = '';
  }

  return {
    selectedId, isCreating, draftName, draftMetricCodes, draftTrendCodes, keyword,
    selectedTemplate, isReadOnly, categories, selectedSet, trendSet, trendLimitReached,
    canSave, showCopyInput, copyName, selectTemplate, startCreate, toggleMetric, toggleTrend,
    moveMetric, isCollapsed, toggleCollapse, selectCategory, clearCategory, handleSave, handleCopy,
  };
}
