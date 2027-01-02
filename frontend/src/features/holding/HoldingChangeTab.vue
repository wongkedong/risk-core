<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { formatDate, formatMoney, formatNumber, formatRatio, formatText, type NumericInput } from '@/core/format';
import { fetchHoldingChangeTrades, fetchHoldingChanges } from './api';
import { useCategoryDict } from './categoryDict';
import type {
  AllocationDimension, HoldingChangeDto, HoldingChangeItemDto,
  HoldingChangeTradeRowDto, PenetrationMode,
} from './types';

const DIMENSION_OPTIONS: { label: string; value: AllocationDimension }[] = [
  { label: '金融产品大类', value: 'SEC_TYPE' },
  { label: '金融产品二级分类', value: 'SEC_TYPE2' },
  { label: '申万一级行业', value: 'INDUSTRY_SW' },
  { label: '会计分类', value: 'ACCOUNT_CLASS_TYPE' },
  { label: '币种', value: 'CURRENCY' },
];
const PAGE_SIZES = [20, 50, 100, 200];

const props = defineProps<{
  portIds: string[];
  dateRange: [string, string];
  penetrationMode: PenetrationMode;
  refreshTick: number;
}>();
const dimension = ref<AllocationDimension>('SEC_TYPE');
const changeData = ref<HoldingChangeDto | null>(null);
const loadingChanges = ref(false);
const selectedCategory = ref<string | null>(null);
const trades = ref<HoldingChangeTradeRowDto[]>([]);
const tradeTotal = ref(0);
const tradePage = ref(1);
const tradeSize = ref(20);
const tradeLoading = ref(false);
const { dictStore, displayCategory } = useCategoryDict(dimension);
let changeSeq = 0;
let tradeSeq = 0;

const changeItems = computed<HoldingChangeItemDto[]>(() => changeData.value?.items ?? []);
const rangeText = computed(() => {
  const start = changeData.value?.startDate || props.dateRange[0] || '--';
  const end = changeData.value?.endDate || props.dateRange[1] || '--';
  return `${start} -> ${end}`;
});

function displayTradeField(dictType: string, raw: string | null): string {
  return dictStore.translateDict(dictType, raw);
}

function toNumeric(value: NumericInput): number | null {
  if (value === null || value === undefined) return null;
  const num = typeof value === 'number' ? value : Number(value.trim());
  return Number.isFinite(num) ? num : null;
}
function changeClass(value: NumericInput): string {
  const num = toNumeric(value);
  if (num === null || num === 0) return '';
  return num > 0 ? 'is-up' : 'is-down';
}
function totalFee(row: HoldingChangeTradeRowDto): NumericInput {
  const fee = toNumeric(row.longTranFee);
  const commission = toNumeric(row.tranCommision);
  if (fee === null && commission === null) return null;
  return (fee ?? 0) + (commission ?? 0);
}
function changeRowClass({ row }: { row: HoldingChangeItemDto }): string {
  return selectedCategory.value === row.category ? 'is-selected-change' : '';
}
async function loadChanges(): Promise<void> {
  const [startDate, endDate] = props.dateRange;
  const seq = ++changeSeq;
  if (props.portIds.length === 0 || !startDate || !endDate) {
    changeData.value = null;
    loadingChanges.value = false;
    return;
  }
  loadingChanges.value = true;
  try {
    const data = await fetchHoldingChanges({
      portIds: [...props.portIds], startDate, endDate,
      penetrationMode: props.penetrationMode, dimension: dimension.value,
    });
    if (seq !== changeSeq) return;
    changeData.value = data;
  } catch {
    if (seq === changeSeq) changeData.value = null;
  } finally {
    if (seq === changeSeq) loadingChanges.value = false;
  }
}
async function loadTrades(): Promise<void> {
  const category = selectedCategory.value;
  if (!category) return;
  const [startDate, endDate] = props.dateRange;
  const seq = ++tradeSeq;
  if (props.portIds.length === 0 || !startDate || !endDate) {
    trades.value = [];
    tradeTotal.value = 0;
    tradeLoading.value = false;
    return;
  }
  tradeLoading.value = true;
  try {
    const result = await fetchHoldingChangeTrades({
      portIds: [...props.portIds], startDate, endDate, dimension: dimension.value,
      category, page: tradePage.value, size: tradeSize.value,
    });
    if (seq !== tradeSeq) return;
    trades.value = result?.items ?? [];
    tradeTotal.value = result?.total ?? 0;
  } catch {
    if (seq === tradeSeq) {
      trades.value = [];
      tradeTotal.value = 0;
    }
  } finally {
    if (seq === tradeSeq) tradeLoading.value = false;
  }
}
function handleSelectCategory(row: HoldingChangeItemDto): void {
  selectedCategory.value = row.category;
  tradePage.value = 1;
  void loadTrades();
}

function handleTradePageChange(nextPage: number): void {
  tradePage.value = nextPage;
  void loadTrades();
}

function handleTradeSizeChange(nextSize: number): void {
  tradeSize.value = nextSize;
  tradePage.value = 1;
  void loadTrades();
}

watch(
  [() => props.portIds.join(','), () => props.dateRange.join(','), () => props.penetrationMode,
    dimension, () => props.refreshTick],
  () => {
    selectedCategory.value = null;
    trades.value = [];
    tradeTotal.value = 0;
    tradePage.value = 1;
    tradeSeq++;
    void loadChanges();
  },
  { immediate: true },
);
</script>

<template>
  <div class="change-tab">
    <div class="change-toolbar">
      <div class="toolbar-left">
        <el-select v-model="dimension" size="small" class="dimension-select">
          <el-option v-for="item in DIMENSION_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <span class="range-hint">
          区间 {{ rangeText }} · 总期初 {{ formatMoney(changeData?.totalStartMv) }}
          -> 总期末 {{ formatMoney(changeData?.totalEndMv) }} · 总变动
          <span :class="changeClass(changeData?.totalMvChange)">{{ formatMoney(changeData?.totalMvChange) }}</span>
        </span>
      </div>
    </div>

    <div class="change-panel">
      <div class="panel-head">
        <span class="panel-title">双截面变动汇总</span>
        <span class="panel-hint">点击任意分类查看区间直投交易明细</span>
      </div>
      <el-table v-loading="loadingChanges" :data="changeItems" border stripe size="small"
        empty-text="暂无持仓变动数据" row-key="category" :row-class-name="changeRowClass"
        @row-click="handleSelectCategory">
        <el-table-column label="分类名称" min-width="140">
          <template #default="{ row }">{{ displayCategory(row.category) }}</template>
        </el-table-column>
        <el-table-column label="期初市值" align="right" min-width="130">
          <template #default="{ row }">{{ formatMoney(row.startMv) }}</template>
        </el-table-column>
        <el-table-column label="期初占比" align="right" min-width="100">
          <template #default="{ row }">{{ formatRatio(row.startRatio, true) }}</template>
        </el-table-column>
        <el-table-column label="期末市值" align="right" min-width="130">
          <template #default="{ row }">{{ formatMoney(row.endMv) }}</template>
        </el-table-column>
        <el-table-column label="期末占比" align="right" min-width="100">
          <template #default="{ row }">{{ formatRatio(row.endRatio, true) }}</template>
        </el-table-column>
        <el-table-column label="市值变动" align="right" min-width="130">
          <template #default="{ row }">
            <span :class="changeClass(row.mvChange)">{{ formatMoney(row.mvChange) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="变动幅度" align="right" min-width="110">
          <template #default="{ row }">{{ formatRatio(row.mvChangePct, true) }}</template>
        </el-table-column>
        <el-table-column label="占比变动" align="right" min-width="110">
          <template #default="{ row }">
            <span :class="changeClass(row.ratioChange)">{{ formatRatio(row.ratioChange, true) }}</span>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <div class="trade-panel">
      <div class="panel-head">
        <div class="trade-title-line">
          <span class="panel-title">直投交易明细</span>
          <span v-if="selectedCategory" class="selected-tag">已选分类：{{ displayCategory(selectedCategory) }}</span>
          <span v-if="penetrationMode !== 'DIRECT'" class="penetration-hint">
            交易明细仅含组合直投资产交易，不含专户穿透底层交易
          </span>
        </div>
      </div>
      <div v-if="!selectedCategory" class="trade-placeholder">请点击上方任意资产分类查看区间直投交易明细</div>
      <template v-else>
        <el-table v-loading="tradeLoading" :data="trades" border stripe size="small" empty-text="暂无直投交易明细">
          <el-table-column prop="tradeId" label="交易号" min-width="130" />
          <el-table-column label="组合名称" min-width="130">
            <template #default="{ row }">{{ formatText(row.portName || row.portId) }}</template>
          </el-table-column>
          <el-table-column label="证券名称" min-width="170">
            <template #default="{ row }">
              <div class="sec-cell">
                <span>{{ formatText(row.secName || row.secId) }}</span>
                <span class="sec-code">{{ formatText(row.secId) }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="交易日期" min-width="110">
            <template #default="{ row }">{{ formatDate(row.tranDate) }}</template>
          </el-table-column>
          <el-table-column label="交易方向" min-width="90">
            <template #default="{ row }">{{ displayTradeField('TRAN_SIDE', row.tranSide) }}</template>
          </el-table-column>
          <el-table-column label="交易市场" min-width="90">
            <template #default="{ row }">{{ displayTradeField('TRADE_MARKET', row.tradeMarket) }}</template>
          </el-table-column>
          <el-table-column label="币种" min-width="70">
            <template #default="{ row }">{{ displayTradeField('CUR_CODE', row.curCode) }}</template>
          </el-table-column>
          <el-table-column label="成交数量" align="right" min-width="110">
            <template #default="{ row }">{{ formatNumber(row.longQuantity, 2) }}</template>
          </el-table-column>
          <el-table-column label="全价" align="right" min-width="100">
            <template #default="{ row }">{{ formatNumber(row.fullPrice, 4) }}</template>
          </el-table-column>
          <el-table-column label="成交金额" align="right" min-width="130">
            <template #default="{ row }">{{ formatMoney(row.longAmount) }}</template>
          </el-table-column>
          <el-table-column label="交易费用" align="right" min-width="110">
            <template #default="{ row }">{{ formatMoney(totalFee(row)) }}</template>
          </el-table-column>
          <el-table-column label="交易对手" min-width="130">
            <template #default="{ row }">{{ formatText(row.counterParty) }}</template>
          </el-table-column>
        </el-table>
        <div class="pagination-wrap">
          <el-pagination :current-page="tradePage" :page-size="tradeSize" :page-sizes="PAGE_SIZES"
            :total="tradeTotal" layout="total, sizes, prev, pager, next, jumper"
            @current-change="handleTradePageChange" @size-change="handleTradeSizeChange" />
        </div>
      </template>
    </div>
  </div>
</template>

<style scoped>
.change-tab { display: flex; flex-direction: column; gap: 12px; }
.change-toolbar, .change-panel, .trade-panel { padding: 12px; background: var(--color-surface); border: 1px solid var(--color-line); border-radius: 6px; }
.change-toolbar { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 10px; }
.toolbar-left, .trade-title-line { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
.dimension-select { width: 170px; }
.range-hint, .panel-hint, .penetration-hint, .selected-tag { font-size: 12px; color: var(--color-muted); }
.panel-head { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 8px; }
.panel-title { font-size: 14px; font-weight: 600; color: var(--color-ink); }
.selected-tag { color: var(--color-primary); }
.penetration-hint { padding: 2px 8px; background: var(--color-primary-soft); border-radius: 4px; color: var(--color-primary); }
.trade-placeholder { padding: 24px 12px; text-align: center; font-size: 12px; color: var(--color-muted); }
.sec-cell { display: flex; flex-direction: column; line-height: 1.35; }
.sec-code { font-size: 12px; color: var(--color-muted); }
.pagination-wrap { display: flex; justify-content: flex-end; margin-top: 8px; }
.is-up { color: #DC2626; }
.is-down { color: #16A34A; }
:deep(.is-selected-change) td { background: var(--color-primary-soft) !important; }
</style>
