<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { ElMessage } from 'element-plus';
import { fetchPortfolioOptions, fetchUserPortfolios, saveUserPortfolios } from './api';
import type { AdminUserDto, PortfolioOptionDto } from './types';

const props = defineProps<{
  visible: boolean;
  user: AdminUserDto | null;
}>();
const emit = defineEmits<{ 'update:visible': [value: boolean]; saved: [] }>();

const loading = ref(false);
const saving = ref(false);
const dataScope = ref<'ALL' | 'ASSIGNED'>('ASSIGNED');
const portIds = ref<string[]>([]);
const keyword = ref('');
const portfolios = ref<PortfolioOptionDto[]>([]);

const visibleProxy = computed({
  get: () => props.visible,
  set: (value: boolean) => emit('update:visible', value),
});

const filteredPortfolios = computed<PortfolioOptionDto[]>(() => {
  const normalized = keyword.value.trim().toLowerCase();
  if (!normalized) {
    return portfolios.value;
  }
  return portfolios.value.filter((item) => item.portId.toLowerCase().includes(normalized)
    || (item.portName ?? '').toLowerCase().includes(normalized));
});

watch(() => props.visible, (visible) => {
  if (visible && props.user) {
    void loadAuthorization();
  }
});

async function loadAuthorization(): Promise<void> {
  const user = props.user;
  if (!user) return;
  loading.value = true;
  keyword.value = '';
  try {
    const [auth, options] = await Promise.all([
      fetchUserPortfolios(user.id),
      fetchPortfolioOptions(),
    ]);
    dataScope.value = auth?.dataScope === 'ALL' ? 'ALL' : 'ASSIGNED';
    portIds.value = [...(auth?.portIds ?? [])];
    portfolios.value = options ?? [];
  } catch {
    dataScope.value = 'ASSIGNED';
    portIds.value = [];
    portfolios.value = [];
  } finally {
    loading.value = false;
  }
}

async function handleSave(): Promise<void> {
  const user = props.user;
  if (!user) return;
  saving.value = true;
  try {
    await saveUserPortfolios(user.id, {
      dataScope: dataScope.value,
      portIds: portIds.value,
    });
    ElMessage.success('组合授权已保存，权限即时生效');
    emit('saved');
    visibleProxy.value = false;
  } catch {
    // core/http.ts 已统一提示错误
  } finally {
    saving.value = false;
  }
}
</script>

<template>
  <el-drawer v-model="visibleProxy" :title="`组合授权 - ${user?.username ?? ''}`" size="520px">
    <div v-loading="loading" class="portfolio-drawer">
      <div class="scope-row">
        <span class="row-label">数据范围</span>
        <el-radio-group v-model="dataScope" size="small">
          <el-radio-button value="ALL">全部组合（ALL）</el-radio-button>
          <el-radio-button value="ASSIGNED">指定组合（ASSIGNED）</el-radio-button>
        </el-radio-group>
      </div>
      <div v-if="dataScope === 'ALL'" class="all-hint">
        该账号可查看全部组合，无需逐项授权组合列表。
      </div>
      <template v-else>
        <el-input
          v-model="keyword"
          size="small"
          clearable
          placeholder="按组合代码或名称搜索"
        />
        <div class="selected-summary">
          已选 {{ portIds.length }} 个组合（共 {{ portfolios.length }} 个可选）
        </div>
        <div class="portfolio-list">
          <el-checkbox-group v-model="portIds">
            <div v-for="item in filteredPortfolios" :key="item.portId" class="portfolio-row">
              <el-checkbox :value="item.portId">
                <span class="portfolio-name">{{ item.portName || item.portId }}</span>
                <span class="portfolio-code">{{ item.portId }}</span>
              </el-checkbox>
            </div>
          </el-checkbox-group>
          <div v-if="filteredPortfolios.length === 0" class="empty-text">未匹配到组合</div>
        </div>
      </template>
    </div>
    <template #footer>
      <el-button size="small" @click="visibleProxy = false">取消</el-button>
      <el-button size="small" type="primary" :loading="saving" @click="handleSave">
        保存授权
      </el-button>
    </template>
  </el-drawer>
</template>

<style scoped>
.portfolio-drawer { display: flex; flex-direction: column; gap: 12px; }
.scope-row { display: flex; align-items: center; gap: 10px; }
.row-label { font-size: 13px; font-weight: 600; color: var(--color-ink); }
.all-hint { padding: 12px; border: 1px solid var(--color-line); border-radius: 6px; background: var(--color-primary-soft); font-size: 13px; color: var(--color-ink); }
.selected-summary { font-size: 12px; color: var(--color-muted); }
.portfolio-list { max-height: calc(100vh - 280px); overflow: auto; border: 1px solid var(--color-line); border-radius: 6px; padding: 6px 10px; }
.portfolio-row { padding: 4px 0; }
.portfolio-name { color: var(--color-ink); }
.portfolio-code { margin-left: 8px; font-size: 12px; color: var(--color-muted); }
.empty-text { padding: 16px 0; text-align: center; font-size: 12px; color: var(--color-muted); }
</style>
