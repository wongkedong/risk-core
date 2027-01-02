<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import DictFormModal from './DictFormModal.vue';
import { deleteAdminDict, fetchAdminDicts, updateAdminDict } from './api';
import { useDictStore } from '@/stores/dict';
import type { AdminDictItemDto } from './types';

const PAGE_SIZE = 200;
const MAX_PAGES = 10;

const dictStore = useDictStore();
const items = ref<AdminDictItemDto[]>([]);
const loading = ref(false);
const typeKeyword = ref('');
const selectedType = ref('');
const modalVisible = ref(false);
const editing = ref<AdminDictItemDto | null>(null);

/** dictType -> 分组统计（类型搜索与左侧列表）。 */
interface TypeGroup {
  dictType: string;
  total: number;
  enabled: number;
}

const typeGroups = computed<TypeGroup[]>(() => {
  const map = new Map<string, TypeGroup>();
  for (const item of items.value) {
    const group = map.get(item.dictType) ?? { dictType: item.dictType, total: 0, enabled: 0 };
    group.total += 1;
    if (item.enabled === 1) group.enabled += 1;
    map.set(item.dictType, group);
  }
  const keyword = typeKeyword.value.trim().toLowerCase();
  return [...map.values()]
    .filter((group) => !keyword || group.dictType.toLowerCase().includes(keyword))
    .sort((a, b) => a.dictType.localeCompare(b.dictType));
});

const typeItems = computed<AdminDictItemDto[]>(() => items.value
  .filter((item) => item.dictType === selectedType.value)
  .sort((a, b) => a.sortOrder - b.sortOrder || a.dictCode.localeCompare(b.dictCode)));

const dictTypes = computed<string[]>(() => typeGroups.value.map((group) => group.dictType));

async function loadAllDicts(): Promise<void> {
  loading.value = true;
  try {
    const all: AdminDictItemDto[] = [];
    for (let page = 1; page <= MAX_PAGES; page += 1) {
      const result = await fetchAdminDicts(null, page, PAGE_SIZE);
      all.push(...(result?.items ?? []));
      if (all.length >= (result?.total ?? 0)) break;
    }
    items.value = all;
    if (!selectedType.value && typeGroups.value.length > 0) {
      selectedType.value = typeGroups.value[0].dictType;
    }
  } catch {
    items.value = [];
  } finally {
    loading.value = false;
  }
}

function openCreate(): void {
  editing.value = null;
  modalVisible.value = true;
}

function openEdit(item: AdminDictItemDto): void {
  editing.value = item;
  modalVisible.value = true;
}

/** 任意写操作成功后：并行刷新当前列表 + 重载全局字典，翻译即时生效。 */
async function refreshAfterWrite(): Promise<void> {
  await Promise.all([loadAllDicts(), dictStore.reload()]);
}

async function handleSaved(payload: { dictType: string }): Promise<void> {
  await refreshAfterWrite();
  selectedType.value = payload.dictType;
}

async function toggleEnabled(item: AdminDictItemDto): Promise<void> {
  try {
    await updateAdminDict(item.id, {
      dictType: item.dictType,
      dictCode: item.dictCode,
      dictLabel: item.dictLabel,
      sortOrder: item.sortOrder,
      enabled: item.enabled === 1 ? 0 : 1,
      remark: item.remark,
    });
    ElMessage.success(item.enabled === 1 ? '已停用' : '已启用');
    await refreshAfterWrite();
  } catch {
    // core/http.ts 已统一提示错误
  }
}

async function handleDelete(item: AdminDictItemDto): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认删除字典项「${item.dictLabel}（${item.dictType}/${item.dictCode}）」？`,
      '删除确认',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    );
  } catch {
    return;
  }
  try {
    await deleteAdminDict(item.id);
    ElMessage.success('字典项已删除');
    await refreshAfterWrite();
  } catch {
    // core/http.ts 已统一提示错误
  }
}

onMounted(() => {
  void loadAllDicts();
});
</script>

<template>
  <div class="admin-page">
    <div class="admin-page-header">
      <h2 class="admin-page-title">数据字典管理</h2>
      <span class="admin-page-hint">维护 sys_dict 码值中文标签；保存后全局渲染层翻译即时生效，无需刷新浏览器</span>
    </div>

    <div class="dict-layout">
      <aside class="type-panel">
        <div class="panel-head">
          <span class="panel-title">字典类型</span>
          <el-button size="small" type="primary" plain @click="openCreate">新增</el-button>
        </div>
        <el-input v-model="typeKeyword" size="small" clearable placeholder="按 dictType 搜索" class="type-search" />
        <div class="type-list">
          <div v-for="group in typeGroups" :key="group.dictType" class="type-row"
            :class="{ active: group.dictType === selectedType }" @click="selectedType = group.dictType">
            <span class="type-name">{{ group.dictType }}</span>
            <span class="type-count">{{ group.enabled }}/{{ group.total }}</span>
          </div>
          <div v-if="typeGroups.length === 0" class="type-empty">暂无字典类型</div>
        </div>
      </aside>

      <div class="item-panel">
        <div class="panel-head">
          <span class="panel-title">{{ selectedType || '未选择字典类型' }} 码值明细</span>
          <el-button
            size="small"
            type="primary"
            :disabled="!selectedType"
            @click="openCreate"
          >
            新增码值
          </el-button>
        </div>
        <el-table v-loading="loading" :data="typeItems" border stripe size="small" empty-text="该类型暂无码值">
          <el-table-column label="字典编码" prop="dictCode" min-width="110" />
          <el-table-column label="中文标签" prop="dictLabel" min-width="160" />
          <el-table-column label="排序" prop="sortOrder" width="70" align="right" />
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="row.enabled === 1 ? 'success' : 'info'" size="small">
                {{ row.enabled === 1 ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="备注" min-width="140">
            <template #default="{ row }">{{ row.remark || '--' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="190" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
              <el-button link size="small" :type="row.enabled === 1 ? 'warning' : 'success'" @click="toggleEnabled(row)">
                {{ row.enabled === 1 ? '停用' : '启用' }}
              </el-button>
              <el-button link type="danger" size="small" @click="handleDelete(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <DictFormModal v-model:visible="modalVisible" :editing="editing" :dict-types="dictTypes"
      :default-dict-type="selectedType" @saved="handleSaved" />
  </div>
</template>

<style scoped>
.admin-page { display: flex; flex-direction: column; gap: 12px; }
.admin-page-header { padding: 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.admin-page-title { margin: 0; font-size: 16px; font-weight: 600; color: var(--color-ink); }
.admin-page-hint { display: block; margin-top: 4px; font-size: 12px; color: var(--color-muted); }
.dict-layout { display: grid; grid-template-columns: 240px minmax(0, 1fr); gap: 12px; align-items: start; }
.type-panel, .item-panel { padding: 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; display: flex; flex-direction: column; gap: 10px; }
.panel-head { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px; }
.panel-title { font-size: 14px; font-weight: 600; color: var(--color-ink); }
.type-search { width: 100%; }
.type-list { display: flex; flex-direction: column; gap: 2px; max-height: 520px; overflow: auto; }
.type-row { display: flex; align-items: center; justify-content: space-between; gap: 8px; padding: 7px 10px; border-radius: 4px; font-size: 13px; color: var(--color-ink); cursor: pointer; }
.type-row:hover { background: var(--color-primary-soft); }
.type-row.active { background: var(--color-primary-soft); color: var(--color-primary); font-weight: 600; }
.type-count { font-size: 12px; color: var(--color-muted); }
.type-empty { padding: 12px 0; text-align: center; font-size: 12px; color: var(--color-muted); }
@media (max-width: 960px) { .dict-layout { grid-template-columns: minmax(0, 1fr); } }
</style>
