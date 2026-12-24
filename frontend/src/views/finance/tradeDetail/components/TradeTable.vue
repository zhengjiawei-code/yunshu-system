<template>
  <div class="trade-panel">
    <div class="panel-bar">
      <div class="panel-left">
        <el-select v-model="quickRange" class="quick-range" @change="onQuickRangeChange">
          <el-option label="本月" value="month" />
          <el-option label="今日" value="today" />
          <el-option label="近 7 天" value="week" />
          <el-option label="上月" value="lastMonth" />
          <el-option label="自定义" value="custom" :disabled="true" />
        </el-select>
        <el-input
          v-model="keyword"
          class="keyword-input"
          clearable
          placeholder="流水号 / 交易单号 / 结算编号"
          @keyup.enter="searchKeyword"
          @clear="searchKeyword"
        />
      </div>
      <div class="panel-right">
        <el-button class="tool-reset" @click="resetFilters">重置</el-button>
        <ExportActions
          v-if="canExport"
          :selected-count="selectedIds.length"
          :exporting="exporting"
          @export-all="handleExport()"
          @export-selected="handleExport(selectedIds)"
        />
        <column-setting-trigger
          :schema="schema"
          :states="states"
          :loading="columnLoading"
          :saving="columnSaving"
          :auto-hidden-keys="responsiveHiddenKeys"
          :forced-visible-keys="forcedVisibleKeys"
          @update:states="onStatesUpdate"
          @force-visible="onForceColumnVisible"
          @unforce-visible="onUnforceColumnVisible"
          @save="handleColumnSave"
          @reset="handleColumnReset"
        />
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          class="table-pager"
          size="small"
          background
          :total="total"
          :page-sizes="[20, 50, 100]"
          layout="total, sizes, prev, pager, next"
          @current-change="loadPage"
          @size-change="handleSizeChange"
        />
      </div>
    </div>

    <div class="table-wrap">
      <smart-table
        @selection-change="onSelectionChange"
        ref="tableRef"
        v-loading="loading"
        :data="rows"
        row-key="id"
        height="100%"
        border
        scrollbar-always-on
        show-overflow-tooltip
        show-summary
        :summary-method="summaryMethod"
        persist-key="finance:trade:list"
        :column-order="columnOrder"
        :column-hidden="hiddenKeys"
        :column-sortable="sortableMap"
        :column-responsive="responsiveColumns"
        :column-force-visible="forcedVisibleKeys"
        :column-flex="flexColumns"
        :column-max-width="maxWidthColumns"
        class="trade-table"
        empty-text="暂无交易流水"
        @responsive-hidden-change="onResponsiveHiddenChange"
        @sort-change="handleSortChange"
        @row-click="onRowClick"
      >
        <el-table-column type="index" label="序号" width="44" align="center" fixed="left" :index="indexMethod" />
        <el-table-column
          v-for="def in visibleColumns"
          :key="def.key"
          :prop="def.key"
          :label="def.label"
          :width="def.width"
          :min-width="def.width ? undefined : (def.minWidth || 120)"
          :align="def.align"
          :fixed="def.key === 'tradeNo' ? 'left' : undefined"
        >
          <template #header>
            <div class="col-head">
              <span class="col-head__label">{{ def.label }}</span>
              <div v-if="col(def.key).filterType !== 'none'" class="col-head__filter" @click.stop>
                <column-filter
                  v-model="filters[def.key]"
                  :type="col(def.key).filterType"
                  :filter-mode="col(def.key).filterMode"
                  :select-multiple="col(def.key).selectMultiple ?? false"
                  :number-min="col(def.key).numberMin"
                  :text-mode="textModes[def.key]"
                  :options="col(def.key).filterOptions"
                  @update:mode="(mode: TextMatchMode) => (textModes[def.key] = mode)"
                  @change="onFilterChange(def)"
                />
              </div>
            </div>
          </template>
          <template #default="{ row }">
            <button
              v-if="def.key === 'tradeNo'"
              type="button"
              class="trade-no trade-no--link"
              @click.stop="emit('detail', row.id)"
            >
              {{ row.tradeNo }}
            </button>
            <span v-else-if="def.key === 'tradeTime'" class="time-text">{{ formatDateTime(row.tradeTime) }}</span>
            <span v-else-if="def.key === 'tradeType'" :class="['status-badge', row.tradeType === 1 ? 'is-success' : 'is-danger']">
              {{ TRADE_TYPE_TEXT[row.tradeType] || '—' }}
            </span>
            <span v-else-if="def.key === 'tradeMode'" :class="['status-badge', row.tradeMode === 2 ? 'is-outline' : 'is-success']">
              {{ TRADE_MODE_TEXT[row.tradeMode] || '—' }}
            </span>
            <span v-else-if="def.key === 'amount'" :class="['money', amountClass(row)]">{{ signedMoney(row.amount) }}</span>
            <span v-else-if="def.key === 'feeName'">{{ row.feeName || '—' }}</span>
            <span v-else-if="def.key === 'sourceNo'" class="mono">{{ row.sourceNo || '—' }}</span>
            <span v-else-if="def.key === 'settleNo'" class="mono">{{ row.settleNo || '—' }}</span>
            <span v-else-if="def.key === 'billType'">{{ BILL_TYPE_TEXT[row.billType] || '—' }}</span>
            <span v-else-if="def.key === 'channelScene'">{{ CHANNEL_SCENE_TEXT[row.channelScene] || '—' }}</span>
            <span v-else-if="def.key === 'payChannelName'">{{ row.payChannelName || '—' }}</span>
            <span v-else-if="def.key === 'counterpartyName'">{{ row.counterpartyName || '—' }}</span>
            <span v-else-if="def.key === 'tradeStatus'" :class="['status-badge', statusClass(row.tradeStatus)]">
              {{ TRADE_STATUS_TEXT[row.tradeStatus] || '—' }}
            </span>
            <span v-else-if="def.key === 'businessType'">{{ BUSINESS_TEXT[row.businessType] || '—' }}</span>
            <span v-else-if="def.key === 'bizDeptId'">{{ row.bizDeptName || '—' }}</span>
            <span v-else-if="def.key === 'accountingDate'">{{ row.accountingDate || '—' }}</span>
            <span v-else-if="def.key === 'balanceAfter'" class="money">{{ formatMoney(row.balanceAfter) }}</span>
            <span v-else-if="def.key === 'thirdTradeNo'" class="mono">{{ row.thirdTradeNo || '—' }}</span>
            <span v-else-if="def.key === 'remark'">{{ row.remark || '—' }}</span>
            <span v-else>{{ plainValue(row, def.key) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="92" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click.stop="emit('detail', row.id)">详情</el-button>
          </template>
        </el-table-column>
      </smart-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import SmartTable from '@/components/base/SmartTable.vue'
import ExportActions from '@/components/base/ExportActions.vue'
import ColumnFilter from '@/components/base/ColumnFilter.vue'
import ColumnSettingTrigger from '@/components/base/ColumnSettingTrigger.vue'
import type { ColumnDef, ColumnItemState } from '@/composables/useColumnConfig'
import { useColumnConfig } from '@/composables/useColumnConfig'
import type { TextMatchMode } from '@/utils/textFilter'
import { exportTrades, getTradePage } from '@/api/finance'
import type { FinanceTradeRecord } from '@/types/finance'
import {
  BILL_TYPE_TEXT,
  BUSINESS_TEXT,
  CHANNEL_SCENE_TEXT,
  TRADE_MODE_TEXT,
  TRADE_STATUS_TEXT,
  TRADE_TYPE_TEXT,
  optionsOf
} from '@/utils/financeDict'
import { downloadCsv } from '@/utils/download'
import { formatDateTime, formatMoney } from '@/utils/operationDict'
import { SUMMARY_EMPTY, summaryLabel, summaryLabelIndex } from '@/utils/listSummary'
import { useUserStore } from '@/stores/user'

defineOptions({ name: 'TradeTable' })

const emit = defineEmits<{
  detail: [id: number]
  'summary-change': [summary: Record<string, number>]
}>()

const userStore = useUserStore()
const canExport = computed(() => userStore.hasPerm('finance:trade:export'))

const tableRef = ref<InstanceType<typeof SmartTable>>()
const loading = ref(false)
const exporting = ref(false)
const selectedIds = ref<number[]>([])

function onSelectionChange(rows: FinanceTradeRecord[]) {
  selectedIds.value = (rows || []).map((row) => row.id)
}
const rows = ref<FinanceTradeRecord[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const summary = ref<Record<string, number>>({})
const sortState = reactive<{ sortBy?: string; sortOrder?: 'asc' | 'desc' }>({})
const filters = reactive<Record<string, any>>({})
const textModes = reactive<Record<string, TextMatchMode>>({})
const keyword = ref('')
const quickRange = ref<'today' | 'week' | 'month' | 'lastMonth' | 'custom'>('month')

const schema = reactive<ColumnDef[]>(buildSchema())

function buildSchema(): ColumnDef[] {
  return [
    { key: 'tradeNo', label: '交易流水号', width: 182, filterType: 'text', priority: 100 },
    { key: 'tradeTime', label: '交易时间', width: 188, filterType: 'daterange', priority: 95 },
    {
      key: 'tradeType',
      label: '收支类型',
      width: 106,
      filterType: 'select',
      filterOptions: optionsOf(TRADE_TYPE_TEXT),
      priority: 55,
      hideBelow: 1700
    },
    {
      key: 'tradeMode',
      label: '交易模式',
      width: 106,
      filterType: 'select',
      filterOptions: optionsOf(TRADE_MODE_TEXT),
      priority: 55,
      hideBelow: 1700
    },
    { key: 'amount', label: '交易金额', width: 110, filterType: 'numberrange', numberMin: -999999999, align: 'right', priority: 95 },
    { key: 'feeName', label: '费用名称', minWidth: 120, flex: 1, filterType: 'text', priority: 92 },
    { key: 'sourceNo', label: '交易单号', width: 156, filterType: 'text', priority: 95 },
    { key: 'settleNo', label: '结算编号', width: 152, filterType: 'text', priority: 90, hideBelow: 1360 },
    {
      key: 'billType',
      label: '交易类型',
      width: 130,
      filterType: 'select',
      filterOptions: optionsOf(BILL_TYPE_TEXT),
      priority: 30,
      hideBelow: 2150
    },
    {
      key: 'channelScene',
      label: '交易渠道',
      width: 116,
      filterType: 'select',
      filterOptions: optionsOf(CHANNEL_SCENE_TEXT),
      priority: 30,
      hideBelow: 2150
    },
    {
      key: 'payChannelName',
      label: '收支方式',
      width: 130,
      filterType: 'text',
      priority: 30,
      hideBelow: 2150
    },
    {
      key: 'counterpartyName',
      label: '往来单位',
      width: 120,
      filterType: 'text',
      priority: 50,
      hideBelow: 1850
    },
    {
      key: 'tradeStatus',
      label: '交易状态',
      width: 120,
      filterType: 'select',
      filterOptions: optionsOf(TRADE_STATUS_TEXT),
      priority: 90
    },
    {
      key: 'businessType',
      label: '业务类型',
      width: 100,
      filterType: 'select',
      filterOptions: optionsOf(BUSINESS_TEXT),
      defaultHidden: true,
      priority: 20,
      hideBelow: 1600
    },
    {
      key: 'bizDeptId',
      label: '归属机构',
      minWidth: 120,
      maxWidth: 160,
      flex: 0.8,
      filterType: 'text',
      defaultHidden: true,
      priority: 20,
      hideBelow: 1600
    },
    { key: 'accountingDate', label: '记账日期', width: 110, filterType: 'daterange', defaultHidden: true, priority: 20, hideBelow: 1600 },
    {
      key: 'balanceAfter',
      label: '交易后余额',
      width: 126,
      filterType: 'numberrange',
      numberMin: -999999999,
      align: 'right',
      defaultHidden: true,
      priority: 20,
      hideBelow: 1600
    },
    {
      key: 'thirdTradeNo',
      label: '三方交易编号',
      minWidth: 150,
      maxWidth: 200,
      flex: 1,
      filterType: 'text',
      defaultHidden: true,
      priority: 20,
      hideBelow: 1600
    },
    {
      key: 'remark',
      label: '摘要',
      minWidth: 200,
      maxWidth: 320,
      flex: 2,
      filterType: 'text',
      defaultHidden: true,
      priority: 10,
      hideBelow: 1600
    }
  ]
}

const {
  states,
  loading: columnLoading,
  saving: columnSaving,
  col,
  isVisible,
  columnOrder,
  hiddenKeys,
  sortableMap,
  load: loadColumnConfig,
  save: saveColumnConfig,
  reset: resetColumnConfig
} = useColumnConfig('finance:trade:list', schema)

const visibleColumns = computed(() => schema.filter((item) => isVisible(item.key)))
const flexColumns = Object.fromEntries(
  schema.filter((item) => item.flex).map((item) => [item.key, item.flex as number])
)
const maxWidthColumns = Object.fromEntries(
  schema.filter((item) => item.maxWidth).map((item) => [item.key, item.maxWidth as number])
)
const responsiveColumns = Object.fromEntries(
  schema.map((item) => [item.key, { priority: item.priority, hideBelow: item.hideBelow }])
)
const responsiveHiddenKeys = ref<string[]>([])
const forcedVisibleKeys = ref<string[]>([])

function initFilters() {
  schema.forEach((item) => {
    if (item.filterType === 'numberrange' || item.filterType === 'daterange') filters[item.key] = []
    else if (item.filterType === 'select' && item.selectMultiple) filters[item.key] = []
    else filters[item.key] = undefined
  })
}

function pad(value: number): string {
  return String(value).padStart(2, '0')
}

function dayText(date: Date): string {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

function quickRangeValue(kind: 'today' | 'week' | 'month' | 'lastMonth'): [string, string] {
  const now = new Date()
  if (kind === 'today') {
    const today = dayText(now)
    return [today, today]
  }
  if (kind === 'week') {
    const start = new Date(now)
    start.setDate(start.getDate() - 6)
    return [dayText(start), dayText(now)]
  }
  if (kind === 'lastMonth') {
    const start = new Date(now.getFullYear(), now.getMonth() - 1, 1)
    const end = new Date(now.getFullYear(), now.getMonth(), 0)
    return [dayText(start), dayText(end)]
  }
  const start = new Date(now.getFullYear(), now.getMonth(), 1)
  return [dayText(start), dayText(now)]
}

function onQuickRangeChange(value: 'today' | 'week' | 'month' | 'lastMonth' | 'custom') {
  if (value === 'custom') return
  filters.tradeTime = quickRangeValue(value)
  page.value = 1
  loadPage()
}

function buildParams(): Record<string, unknown> {
  const params: Record<string, unknown> = { page: page.value, pageSize: pageSize.value }
  if (sortState.sortBy) {
    params.sortBy = sortState.sortBy
    params.sortOrder = sortState.sortOrder
  }
  if (keyword.value.trim()) {
    params.keyword = keyword.value.trim()
  }
  schema.forEach((item) => {
    if (!isVisible(item.key)) return
    const value = filters[item.key]
    if (item.filterType === 'numberrange' || item.filterType === 'daterange') {
      const [min, max] = Array.isArray(value) ? value : []
      if ((min !== undefined && min !== null && min !== '') || (max !== undefined && max !== null && max !== '')) {
        params[`f_${item.key}`] = `${min ?? ''}~${max ?? ''}`
      }
      return
    }
    if (Array.isArray(value)) {
      if (value.length) params[`f_${item.key}`] = value.join(',')
      return
    }
    if (value !== undefined && value !== null && String(value).trim() !== '') {
      params[`f_${item.key}`] = String(value).trim()
    }
  })
  return params
}

function indexMethod(index: number): number {
  return (page.value - 1) * pageSize.value + index + 1
}

function plainValue(row: FinanceTradeRecord, key: string): string {
  const value = (row as unknown as Record<string, unknown>)[key]
  return value === undefined || value === null || value === '' ? '—' : String(value)
}

function signedMoney(value?: number | null): string {
  const num = Number(value) || 0
  const text = formatMoney(Math.abs(num))
  return num >= 0 ? `+${text}` : `-${text}`
}

function amountClass(row: FinanceTradeRecord): string {
  if (row.tradeMode === 2) return 'is-refund'
  return Number(row.amount) >= 0 ? 'is-income' : 'is-expense'
}

function statusClass(status: number): string {
  if (status === 2) return 'is-success'
  if (status === 3) return 'is-danger'
  return 'is-warning'
}

async function loadPage() {
  loading.value = true
  try {
    const result = await getTradePage(buildParams())
    rows.value = result.records || []
    total.value = result.total || 0
    summary.value = (result.summary || {}) as Record<string, number>
    emit('summary-change', summary.value)
  } catch {
    rows.value = []
    total.value = 0
    summary.value = {}
    emit('summary-change', {})
  } finally {
    loading.value = false
  }
}

function handleSizeChange() {
  page.value = 1
  loadPage()
}

function handleSortChange({ prop, order }: { prop?: string; order?: 'ascending' | 'descending' | null }) {
  if (!order || !prop) {
    sortState.sortBy = undefined
    sortState.sortOrder = undefined
  } else {
    sortState.sortBy = prop
    sortState.sortOrder = order === 'ascending' ? 'asc' : 'desc'
  }
  page.value = 1
  loadPage()
}

let textTimer: ReturnType<typeof setTimeout> | undefined

function onFilterChange(def: ColumnDef) {
  if (def.key === 'tradeTime') {
    quickRange.value = 'custom'
  }
  if (def.filterType === 'text') {
    if (textTimer) clearTimeout(textTimer)
    textTimer = setTimeout(() => {
      page.value = 1
      loadPage()
    }, 300)
    return
  }
  page.value = 1
  loadPage()
}

function searchKeyword() {
  page.value = 1
  loadPage()
}

function resetFilters() {
  initFilters()
  Object.keys(textModes).forEach((key) => delete textModes[key])
  keyword.value = ''
  quickRange.value = 'month'
  filters.tradeTime = quickRangeValue('month')
  page.value = 1
  loadPage()
}

function summaryMethod({ columns }: { columns: Array<{ label: string; property?: string }> }) {
  const labelIndex = summaryLabelIndex(columns)
  return columns.map((column, index) => {
    if (index === labelIndex) return summaryLabel(total.value)
    if (!column.label) return ''
    if (column.label === '交易金额') {
      const value = summary.value.netAmount
      return value === undefined || value === null ? SUMMARY_EMPTY : signedMoney(value)
    }
    return SUMMARY_EMPTY
  })
}

async function handleExport(ids?: number[]) {
  exporting.value = true
  try {
    const params = buildParams()
    delete params.page
    delete params.pageSize
    if (ids && ids.length) {
      params.ids = ids.join(',')
    }
    const blob = await exportTrades(params)
    const now = new Date()
    const stamp = `${now.getFullYear()}${pad(now.getMonth() + 1)}${pad(now.getDate())}${pad(now.getHours())}${pad(now.getMinutes())}`
    downloadCsv(blob, `收支交易明细_${stamp}.csv`)
  } finally {
    exporting.value = false
  }
}

function onRowClick(row: FinanceTradeRecord) {
  emit('detail', row.id)
}

function onStatesUpdate(next: ColumnItemState[]) {
  states.value = next
}

function onResponsiveHiddenChange(keys: string[]) {
  responsiveHiddenKeys.value = keys
}

function onForceColumnVisible(key: string) {
  if (!forcedVisibleKeys.value.includes(key)) {
    forcedVisibleKeys.value = [...forcedVisibleKeys.value, key]
  }
}

function onUnforceColumnVisible(key: string) {
  forcedVisibleKeys.value = forcedVisibleKeys.value.filter((item) => item !== key)
}

async function handleColumnSave() {
  await saveColumnConfig()
}

async function handleColumnReset() {
  await resetColumnConfig()
  forcedVisibleKeys.value = []
  tableRef.value?.resetColumnWidths()
  page.value = 1
  loadPage()
}

onMounted(async () => {
  initFilters()
  filters.tradeTime = quickRangeValue('month')
  await loadColumnConfig()
  await loadPage()
})

defineExpose({ loadPage })
</script>

<style scoped>
.trade-panel {
  display: flex;
  flex-direction: column;
  min-height: 0;
  flex: 1;
}

.panel-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 4px 0 10px;
  flex-wrap: wrap;
}

.panel-left {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.panel-right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.quick-range {
  width: 108px;
}

.keyword-input {
  width: 280px;
}

.table-wrap {
  flex: 1;
  min-height: 0;
}

.trade-table {
  height: 100%;
}

.trade-table :deep(.el-table) {
  font-size: 13px;
}

.time-text {
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

.col-head {
  display: flex;
  align-items: center;
  gap: 4px;
  width: 100%;
}

.col-head__label {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.trade-no {
  padding: 0;
  border: 0;
  background: transparent;
  font: inherit;
  font-size: 12px;
  font-weight: 600;
  color: var(--color-primary);
  text-align: left;
  cursor: pointer;
}

.trade-no--link:hover {
  text-decoration: underline;
  text-underline-offset: 3px;
}

.mono {
  font-family: var(--font-family-number);
  font-size: 12px;
}

.money {
  font-variant-numeric: tabular-nums;
}

.money.is-income {
  color: var(--color-success-text);
}

.money.is-expense {
  color: var(--color-danger-text);
}

.money.is-refund {
  color: var(--color-text-secondary);
}

.status-badge {
  display: inline-block;
  padding: 0 8px;
  border-radius: var(--radius-pill);
  font-size: var(--font-size-extra-small);
  line-height: 20px;
  white-space: nowrap;
}

.status-badge.is-success {
  background: var(--color-success-light-5);
  color: var(--color-success-text);
}

.status-badge.is-warning {
  background: var(--color-warning-light-5);
  color: var(--color-warning-text);
}

.status-badge.is-danger {
  background: var(--color-danger-light-5);
  color: var(--color-danger-text);
}

.status-badge.is-outline {
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-base);
  color: var(--color-text-secondary);
}
</style>
