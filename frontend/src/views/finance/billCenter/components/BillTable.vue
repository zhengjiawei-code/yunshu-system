<template>
  <div class="bill-panel">
    <div class="panel-bar">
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
          @update:states="onStatesUpdate"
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
        :persist-key="`finance:bill:${tab}`"
        :column-order="columnOrder"
        :column-hidden="hiddenKeys"
        :column-sortable="sortableMap"
        :column-flex="flexColumns"
        :column-max-width="maxWidthColumns"
        class="bill-table"
        empty-text="暂无账单"
        @sort-change="handleSortChange"
      >
        <el-table-column type="index" label="序号" width="60" align="center" fixed="left" :index="indexMethod" />
        <el-table-column
          v-for="def in visibleColumns"
          :key="def.key"
          :prop="def.key"
          :label="def.label"
          :width="def.width"
          :min-width="def.width ? undefined : (def.minWidth || 120)"
          :align="def.align"
          :fixed="def.key === 'billNo' ? 'left' : undefined"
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
              v-if="def.key === 'billNo'"
              type="button"
              class="bill-no bill-no--link"
              @click.stop="emit('detail', row.id)"
            >
              {{ row.billNo }}
            </button>
            <span v-else-if="def.key === 'billType'">{{ BILL_TYPE_TEXT[row.billType] || '—' }}</span>
            <span v-else-if="def.key === 'businessType'">{{ BUSINESS_TEXT[row.businessType] || '—' }}</span>
            <span v-else-if="def.key === 'payDirection'">{{ DIRECTION_TEXT[row.payDirection] || '—' }}</span>
            <span v-else-if="def.key === 'amount'" class="money" :class="{ negative: row.totalAmount < 0 }">
              {{ formatMoney(row.totalAmount) }}
            </span>
            <span v-else-if="def.key === 'auditStatus'" :class="['status-badge', auditClass(row.auditStatus)]">
              {{ AUDIT_TEXT[row.auditStatus] || '—' }}
            </span>
            <span v-else-if="def.key === 'settleStatus'" :class="['status-badge', row.settleStatus === 1 ? 'is-success' : 'is-muted']">
              {{ SETTLE_TEXT[row.settleStatus] || '—' }}
            </span>
            <span v-else-if="def.key === 'payChannelName'">{{ row.payChannelName || '—' }}</span>
            <span v-else-if="def.key === 'counterpartyName'">{{ row.counterpartyName || '—' }}</span>
            <span v-else-if="def.key === 'verifyByName'">{{ row.verifyByName || '—' }}</span>
            <span v-else-if="def.key === 'verifyTime'">{{ formatDateTime(row.verifyTime) }}</span>
            <span v-else-if="def.key === 'settleNo'">{{ row.settleNo || '—' }}</span>
            <span v-else>{{ plainValue(row, def.key) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <div class="row-actions">
              <el-button link type="primary" @click="emit('detail', row.id)">详情</el-button>
              <template v-if="row.auditStatus === 0">
                <el-button v-if="canAudit" link type="primary" @click="emit('action', { kind: 'audit', row })">审核</el-button>
                <el-button v-if="canRevoke" link type="danger" @click="emit('action', { kind: 'revoke', row })">撤销</el-button>
              </template>
              <template v-else-if="row.auditStatus === 1 && row.settleStatus === 0">
                <el-button v-if="!isSettleTab && canUnaudit" link type="warning" @click="emit('action', { kind: 'cancel-audit', row })">取消审核</el-button>
                <el-button v-if="isSettleTab && canSettle" link type="primary" @click="emit('action', { kind: 'settle', row })">结算</el-button>
              </template>
              <template v-else-if="row.auditStatus === 1 && row.settleStatus === 1">
                <el-button v-if="isSettleTab && canUnsettle" link type="warning" @click="emit('action', { kind: 'cancel-settle', row })">取消结算</el-button>
              </template>
              <template v-else-if="row.auditStatus === 2">
                <el-button v-if="canRevoke" link type="danger" @click="emit('action', { kind: 'revoke', row })">撤销</el-button>
              </template>
            </div>
          </template>
        </el-table-column>
      </smart-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import SmartTable from '@/components/base/SmartTable.vue'
import ExportActions from '@/components/base/ExportActions.vue'
import ColumnFilter from '@/components/base/ColumnFilter.vue'
import ColumnSettingTrigger from '@/components/base/ColumnSettingTrigger.vue'
import type { ColumnDef, ColumnItemState } from '@/composables/useColumnConfig'
import { useColumnConfig } from '@/composables/useColumnConfig'
import type { TextMatchMode } from '@/utils/textFilter'
import { exportBills, getBillPage } from '@/api/finance'
import type { BillRecord } from '@/types/finance'
import {
  AUDIT_TEXT,
  BILL_TYPE_TEXT,
  BUSINESS_TEXT,
  DIRECTION_TEXT,
  SETTLE_TEXT,
  optionsOf
} from '@/utils/financeDict'
import { downloadCsv } from '@/utils/download'
import { formatDateTime, formatMoney } from '@/utils/operationDict'
import { SUMMARY_EMPTY, summaryLabel, summaryLabelIndex, summaryMoney } from '@/utils/listSummary'
import { useUserStore } from '@/stores/user'

defineOptions({ name: 'BillTable' })

const props = defineProps<{ tab: 'audit' | 'settle' }>()
const emit = defineEmits<{
  detail: [id: number]
  action: [payload: { kind: string; row: BillRecord }]
}>()

const route = useRoute()
const userStore = useUserStore()
const isSettleTab = computed(() => props.tab === 'settle')
const canAudit = computed(() => userStore.hasPerm('finance:bill:audit'))
const canUnaudit = computed(() => userStore.hasPerm('finance:bill:unaudit'))
const canSettle = computed(() => userStore.hasPerm('finance:bill:settle'))
const canUnsettle = computed(() => userStore.hasPerm('finance:bill:unsettle'))
const canRevoke = computed(() => userStore.hasPerm('finance:bill:revoke'))
const canExport = computed(() => userStore.hasPerm('finance:bill:export'))

const tableRef = ref<InstanceType<typeof SmartTable>>()
const loading = ref(false)
const exporting = ref(false)
const selectedIds = ref<number[]>([])

function onSelectionChange(rows: Array<{ id: number }>) {
  selectedIds.value = (rows || []).map((row) => row.id)
}
const rows = ref<BillRecord[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const summary = ref<Record<string, number>>({})
const sortState = reactive<{ sortBy?: string; sortOrder?: 'asc' | 'desc' }>({})
const filters = reactive<Record<string, any>>({})
const textModes = reactive<Record<string, TextMatchMode>>({})

const schema = reactive<ColumnDef[]>(buildSchema())

function buildSchema(): ColumnDef[] {
  return [
    { key: 'billNo', label: '账单号', minWidth: 200, maxWidth: 280, flex: 1, filterType: 'text' },
    { key: 'summary', label: '摘要', minWidth: 220, maxWidth: 320, flex: 2, filterType: 'text' },
    { key: 'billType', label: '账单类型', width: 120, filterType: 'select', filterOptions: optionsOf(BILL_TYPE_TEXT) },
    { key: 'businessType', label: '业务类型', width: 110, filterType: 'select', filterOptions: optionsOf(BUSINESS_TEXT) },
    { key: 'payDirection', label: '收付方向', width: 100, filterType: 'select', filterOptions: optionsOf(DIRECTION_TEXT) },
    { key: 'amount', label: '账单金额', width: 130, filterType: 'numberrange', align: 'right' },
    { key: 'auditStatus', label: '审核状态', width: 100, filterType: 'select', filterOptions: optionsOf(AUDIT_TEXT) },
    { key: 'settleStatus', label: '结算状态', width: 100, filterType: 'select', filterOptions: optionsOf(SETTLE_TEXT) },
    { key: 'payChannelName', label: '收支方式', width: 150, filterType: 'text' },
    { key: 'counterpartyName', label: '对手方', width: 150, filterType: 'text' },
    { key: 'verifyByName', label: '发起人', width: 110, filterType: 'text' },
    { key: 'verifyTime', label: '发起时间', width: 170, filterType: 'daterange' },
    { key: 'settleNo', label: '结算单号', width: 170, filterType: 'text' }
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
} = useColumnConfig(`finance:bill:${props.tab}`, schema, {
  moveAfter: { summary: 'billNo' }
})

const visibleColumns = computed(() => schema.filter((item) => isVisible(item.key)))
const flexColumns = Object.fromEntries(
  schema.filter((item) => item.flex).map((item) => [item.key, item.flex as number])
)
const maxWidthColumns = Object.fromEntries(
  schema.filter((item) => item.maxWidth).map((item) => [item.key, item.maxWidth as number])
)

function initFilters() {
  schema.forEach((item) => {
    if (item.filterType === 'numberrange' || item.filterType === 'daterange') filters[item.key] = []
    else if (item.filterType === 'select' && item.selectMultiple) filters[item.key] = []
    else filters[item.key] = undefined
  })
}

function buildParams(): Record<string, unknown> {
  const params: Record<string, unknown> = { tab: props.tab, page: page.value, pageSize: pageSize.value }
  if (sortState.sortBy) {
    params.sortBy = sortState.sortBy
    params.sortOrder = sortState.sortOrder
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

function plainValue(row: BillRecord, key: string): string {
  const value = (row as unknown as Record<string, unknown>)[key]
  return value === undefined || value === null || value === '' ? '—' : String(value)
}

function auditClass(status: number): string {
  if (status === 1) return 'is-success'
  if (status === 2) return 'is-danger'
  return 'is-warning'
}

async function loadPage() {
  loading.value = true
  try {
    const result = await getBillPage(buildParams())
    rows.value = result.records || []
    total.value = result.total || 0
    summary.value = result.summary || {}
  } catch {
    rows.value = []
    total.value = 0
    summary.value = {}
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

function resetFilters() {
  initFilters()
  Object.keys(textModes).forEach((key) => delete textModes[key])
  page.value = 1
  loadPage()
}

function summaryMethod({ columns }: { columns: Array<{ label: string; property?: string }> }) {
  const labelIndex = summaryLabelIndex(columns)
  return columns.map((column, index) => {
    if (index === labelIndex) return summaryLabel(total.value)
    if (!column.label) return ''
    if (column.label === '账单金额') return summaryMoney(summary.value.totalAmount)
    return SUMMARY_EMPTY
  })
}

async function handleExport(ids?: number[]) {
  exporting.value = true
  try {
    const params = buildParams()
    if (ids && ids.length) {
      params.ids = ids.join(',')
    }
    const blob = await exportBills(params)
    downloadCsv(blob, `账单中心_${props.tab === 'audit' ? '审核' : '结算'}.csv`)
  } finally {
    exporting.value = false
  }
}

function onStatesUpdate(next: ColumnItemState[]) {
  states.value = next
}

async function handleColumnSave() {
  await saveColumnConfig()
}

async function handleColumnReset() {
  await resetColumnConfig()
  tableRef.value?.resetColumnWidths()
  page.value = 1
  loadPage()
}

onMounted(async () => {
  initFilters()
  // 运单核销信息点击账单号深链：预填账单号筛选并加载
  const initialBillNo = typeof route.query.billNo === 'string' ? route.query.billNo : ''
  if (initialBillNo) filters.billNo = initialBillNo
  await loadColumnConfig()
  await loadPage()
})

defineExpose({ loadPage })
</script>

<style scoped>
.bill-panel {
  display: flex;
  flex-direction: column;
  min-height: 0;
  flex: 1;
}

.panel-bar {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
  padding: 4px 0 10px;
  flex-wrap: wrap;
}

.panel-right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.table-wrap {
  flex: 1;
  min-height: 0;
}

.bill-table {
  height: 100%;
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

.bill-no {
  font-weight: 600;
  color: var(--color-primary);
}

.bill-no--link {
  padding: 0;
  border: 0;
  background: transparent;
  font: inherit;
  font-weight: 600;
  color: var(--color-primary);
  text-align: left;
  cursor: pointer;
}

.bill-no--link:hover {
  text-decoration: underline;
  text-underline-offset: 3px;
}

.money {
  font-variant-numeric: tabular-nums;
}

.money.negative {
  color: var(--color-danger);
}

.row-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 2px 8px;
}

.status-badge {
  display: inline-block;
  padding: 0 8px;
  border-radius: 10px;
  font-size: var(--font-size-extra-small);
  line-height: 20px;
}

.status-badge.is-success { background: #e8f7ee; color: #18a058; }
.status-badge.is-warning { background: #fff7e6; color: #d98f00; }
.status-badge.is-danger { background: #fdecec; color: #f56c6c; }
.status-badge.is-muted { background: #f2f3f5; color: #909399; }
</style>
