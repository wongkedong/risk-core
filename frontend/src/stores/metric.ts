import { defineStore } from 'pinia';
import { ref } from 'vue';
import { http } from '@/core/http';
import type {
  MetricDefDto,
  MetricTemplateDto,
  SaveMetricTemplatePayload,
} from '@/core/metricGrouping';

/** 后端 trendCapable 为 0/1，前端归一化为 boolean。 */
interface MetricDefWire extends Omit<MetricDefDto, 'trendCapable'> {
  trendCapable: boolean | number;
}

export interface ModuleMetricBucket {
  catalog: MetricDefDto[];
  templates: MetricTemplateDto[];
  activeTemplateId: number | null;
  loading: boolean;
  loaded: boolean;
}

function emptyBucket(): ModuleMetricBucket {
  return {
    catalog: [],
    templates: [],
    activeTemplateId: null,
    loading: false,
    loaded: false,
  };
}

function normalizeCatalog(rows: MetricDefWire[] | null | undefined): MetricDefDto[] {
  return (rows ?? []).map((row) => ({
    ...row,
    trendCapable: row.trendCapable === true || row.trendCapable === 1,
  }));
}

/** 按 moduleKey 分桶管理指标目录与模板，全站唯一发起 /api/platform/metrics/* 请求。 */
export const useMetricStore = defineStore('metric', () => {
  const buckets = ref<Record<string, ModuleMetricBucket>>({});

  function bucket(moduleKey: string): ModuleMetricBucket {
    if (!buckets.value[moduleKey]) {
      buckets.value[moduleKey] = emptyBucket();
    }
    return buckets.value[moduleKey];
  }

  function resolveActiveTemplateId(moduleKey: string, templates: MetricTemplateDto[]): number | null {
    const current = bucket(moduleKey).activeTemplateId;
    if (current !== null && templates.some((item) => item.id === current)) {
      return current;
    }
    return templates.find((item) => item.isDefault)?.id ?? templates[0]?.id ?? null;
  }

  async function loadModule(moduleKey: string, force = false): Promise<void> {
    const state = bucket(moduleKey);
    if (state.loaded && !force) {
      return;
    }
    state.loading = true;
    try {
      const [catalog, templates] = await Promise.all([
        http.get<MetricDefWire[]>('/platform/metrics/catalog', { params: { moduleKey } }),
        http.get<MetricTemplateDto[]>('/platform/metrics/templates', { params: { moduleKey } }),
      ]);
      state.catalog = normalizeCatalog(catalog);
      state.templates = templates ?? [];
      state.activeTemplateId = resolveActiveTemplateId(moduleKey, state.templates);
      state.loaded = true;
    } finally {
      state.loading = false;
    }
  }

  async function refreshTemplates(moduleKey: string): Promise<void> {
    const state = bucket(moduleKey);
    const templates = await http.get<MetricTemplateDto[]>('/platform/metrics/templates', {
      params: { moduleKey },
    });
    state.templates = templates ?? [];
    state.activeTemplateId = resolveActiveTemplateId(moduleKey, state.templates);
  }

  function selectTemplate(moduleKey: string, templateId: number): void {
    bucket(moduleKey).activeTemplateId = templateId;
  }

  async function createTemplate(
    moduleKey: string,
    payload: SaveMetricTemplatePayload,
  ): Promise<MetricTemplateDto> {
    const created = await http.post<MetricTemplateDto>('/platform/metrics/templates', payload);
    await refreshTemplates(moduleKey);
    bucket(moduleKey).activeTemplateId = created.id;
    return created;
  }

  async function updateTemplate(
    moduleKey: string,
    id: number,
    payload: SaveMetricTemplatePayload,
  ): Promise<MetricTemplateDto> {
    const updated = await http.put<MetricTemplateDto>(`/platform/metrics/templates/${id}`, payload);
    await refreshTemplates(moduleKey);
    return updated;
  }

  async function deleteTemplate(moduleKey: string, id: number): Promise<void> {
    await http.delete<void>(`/platform/metrics/templates/${id}`);
    if (bucket(moduleKey).activeTemplateId === id) {
      bucket(moduleKey).activeTemplateId = null;
    }
    await refreshTemplates(moduleKey);
  }

  async function copyTemplate(
    moduleKey: string,
    id: number,
    templateName: string,
  ): Promise<MetricTemplateDto> {
    const copy = await http.post<MetricTemplateDto>(`/platform/metrics/templates/${id}/copy`, {
      templateName,
    });
    await refreshTemplates(moduleKey);
    bucket(moduleKey).activeTemplateId = copy.id;
    return copy;
  }

  async function setDefaultTemplate(moduleKey: string, id: number): Promise<void> {
    await http.put<void>(`/platform/metrics/templates/${id}/default`);
    await refreshTemplates(moduleKey);
    bucket(moduleKey).activeTemplateId = id;
  }

  /** 幂等加载入口（语义别名，供页面初始化调用）。 */
  async function ensureLoaded(moduleKey: string): Promise<void> {
    await loadModule(moduleKey);
  }

  /** 管理端写操作后失效全部模块指标缓存：下次 ensureLoaded 重新拉取。 */
  function invalidateAll(): void {
    for (const state of Object.values(buckets.value)) {
      state.loaded = false;
    }
  }

  /** 管理端写操作后失效单模块指标缓存。 */
  function invalidateModule(moduleKey: string): void {
    const state = buckets.value[moduleKey];
    if (state) {
      state.loaded = false;
    }
  }

  function getBucket(moduleKey: string): ModuleMetricBucket {
    return bucket(moduleKey);
  }

  function activeTemplate(moduleKey: string): MetricTemplateDto | null {
    const state = bucket(moduleKey);
    return state.templates.find((item) => item.id === state.activeTemplateId) ?? null;
  }

  function reset(): void {
    buckets.value = {};
  }

  return {
    buckets,
    loadModule,
    ensureLoaded,
    invalidateAll,
    invalidateModule,
    selectTemplate,
    createTemplate,
    updateTemplate,
    deleteTemplate,
    copyTemplate,
    setDefaultTemplate,
    getBucket,
    activeTemplate,
    reset,
  };
});
