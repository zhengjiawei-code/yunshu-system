<template>
  <div class="verification-panel">
    <div class="panel-bar">
      <div class="panel-left">
        <span class="panel-hint">{{ hint }}</span>
        <span v-if="selectedRows.length" class="panel-selected">
          已选 <strong>{{ selectedRows.length }}</strong> 单 · 可核 {{ formatMoney(selectedRemaining) }}
        </span>
      </div>
      <div class="panel-right">
        <el-button
          v-if="canStart"
          type="primary"
          :disabled="!selectedRows.length"
          @click="emit('start', selectedRows)"
        >
          发起核销{{ selectedRows.length ? `（${selectedRows.length}）` : '' }}
        </el-button>
        <el-button class="tool-reset" @click="resetFilters">重置</el-button>
        <el-button v-if="canExport" :icon="Download" :loading="exporting" @click="handleExport">导出</el-button>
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
        :persist-key="`finance:verification:${tab.key}`"
        :column-order="columnOrder"
        :column-hidden="hiddenKeys"
        :column-sortable="sortableMap"
        class="verification-table"
        empty-text="暂无匹配的核销单据"
        @sort-change="handleSortChange"
        @selection-change="onSelectionChange"
      >
        <el-table-column type="selection" width="46" fixed="left" reserve-selection :selectable="isSelectable" />
        <el-table-column type="index" label="序号" width="60" align="center" fixed="left" :index="indexMethod" />

        <el-table-column
          v-for="def in visibleColumns"
          :key="def.key"
          :prop="def.key"
          :label="def.label"
          :width="def.width"
          :min-width="def.width ? undefined : 120"
          :align="def.align"
          :fixed="def.key === 'sourceNo' ? 'left' : undefined"
        >
          <template #header>
            <div class="col-head">
              <span class="col-head__label">{{ def.label }}</span>
              <column-filter
                v-if="col(def.key).filterType !== 'none'"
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
          </template>
          <template #default="{ row }">
            <span v-if="def.key === 'sourceNo' && row.relatedNo">{{ row.relatedNo }} / {{ row.sourceNo }}</span>
            <span v-else-if="def.key === 'statusCode'">{{ docStatusText(tab.entity, row.statusCode) }}</span>
            <span v-else-if="def.key === 'verifyStatus'" :class="['verify-badge', verifyClass(row.verifyStatus)]">
              {{ VERIFY_STATUS_TEXT[row.verifyStatus] || '—' }}
            </span>
            <span v-else-if="def.key === 'amount'">{{ formatMoney(row.amount) }}</span>
            <span v-else-if="def.key === 'remaining'">{{ formatMoney(row.remaining) }}</span>
            <span v-else-if="def.key === 'pending'">{{ formatMoney(row.pending) }}</span>
            <span v-else-if="def.key === 'verified'">{{ formatMoney(row.verified) }}</span>
            <span v-else-if="isFeeKey(def.key)">{{ feeValue(row, def.key) }}</span>
            <span v-else>{{ plainValue(row, def.key) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="86" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="canStart"
              link
              type="primary"
              :disabled="!row.selectable"
              @click="emit('start', [row])"
            >
              核销
            </el-button>
          </template>
        </el-table-column>
      </smart-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Download } from '@element-plus/icons-vue'
import SmartTable from '@/components/base/SmartTable.vue'
import ColumnFilter from '@/components/base/ColumnFilter.vue'
import ColumnSettingTrigger from '@/components/base/ColumnSettingTrigger.vue'
import type { ColumnDef, ColumnItemState, ColumnOption } from '@/composables/useColumnConfig'
import { useColumnConfig } from '@/composables/useColumnConfig'
import type { TextMatchMode } from '@/utils/textFilter'
import { exportVerification, getVerificationPage } from '@/api/finance'
import type { VerificationRow } from '@/types/finance'
import { getDeptOptions } from '@/api/system/dept'
import {
  VERIFY_STATUS_OPTIONS,
  VERIFY_STATUS_TEXT,
  docStatusText,
  downloadCsv,
  type VerifyTabDef
} from '@/utils/financeDict'
import { formatMoney } from '@/utils/operationDict'
import { useUserStore } from '@/stores/user'

defineOptions({ name: 'VerificationTable' })

const props = defineProps<{ tab: VerifyTabDef }>()
const emit = defineEmits<{ start: [rows: VerificationRow[]] }>()

const userStore = useUserStore()
const canStart = computed(() => userStore.hasPerm('finance:verification:start'))
const canExport = computed(() => userStore.hasPerm('finance:verification:export'))

const tableRef = ref<InstanceType<typeof SmartTable>>()
const loading = ref(false)
const exporting = ref(false)
const rows = ref<VerificationRow[]>([])
const selectedRows = ref<VerificationRow[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const summary = ref<Record<string, number>>({})
const sortState = reactive<{ sortBy?: string; sortOrder?: 'asc' | 'desc' }>({})
const filters = reactive<Record<string, any>>({})
const textModes = reactive<Record<string, TextMatchMode>>({})

const tab = computed(() => props.tab)

const noLabel = computed(() => (tab.value.entity === 'waybill' ? '运单号' : tab.value.entity === 'trip' ? '车次号' : '车次 / 子车次'))
const nameLabel = computed(() => (tab.value.entity === 'waybill' ? '客户' : tab.value.entity === 'trip' ? '车次名称' : '目的网点'))
const timeLabel = computed(() => (tab.value.entity === 'waybill' ? '开单时间' : tab.value.entity === 'trip' ? '发车时间' : '到站时间'))

const hint = computed(() => {
  if (tab.value.key === 'TRANSPORT') return '按车次核销：现付运输费、回付运输费、现付油卡费均为车次级费用，到站运输费在落货费 Tab 按子车次核销。'
  if (tab.value.key === 'LANDING') return '按子车次核销：到站运输费、到站卸车费、到站其他费落到具体目的网点，同一车次不同子车次可分别核销。'
  if (tab.value.key === 'ALL') return '净额口径：核销金额 = 现付 + 到付 + 回付 + 月结 − 现返 − 欠返；净额为负禁止提交。'
  return '收入按支付方式拆分：同一运单多笔付时四个 Tab 分别核销，与返款 Tab 共用同一费用余额。'
})

const schema = reactive<ColumnDef[]>(buildSchema())

function buildSchema(): ColumnDef[] {
  const current = props.tab
  const list: ColumnDef[] = []
  list.push({ key: 'sourceNo', label: noLabel.value, width: 190, filterType: 'text', locked: true })
  list.push({ key: 'sourceName', label: nameLabel.value, width: 170, filterType: 'text' })
  list.push({ key: 'statusCode', label: '单据状态', width: 110, filterType: 'select', filterOptions: statusOptions() })
  if (current.entity !== 'waybill') {
    list.push({ key: 'deptName', label: '归属机构', width: 130, filterType: 'select', filterOptions: [] })
  }
  list.push({ key: 'createTime', label: timeLabel.value, width: 170, filterType: 'daterange' })
  list.push({ key: 'verifyStatus', label: '核销状态', width: 100, filterType: 'select', filterOptions: VERIFY_STATUS_OPTIONS, sortable: false })
  list.push({ key: 'amount', label: '核销金额', width: 120, filterType: 'numberrange', align: 'right' })
  list.push({ key: 'remaining', label: '未核金额', width: 120, filterType: 'numberrange', align: 'right' })
  list.push({ key: 'pending', label: '核销中金额', width: 120, filterType: 'numberrange', align: 'right' })
  list.push({ key: 'verified', label: '已核金额', width: 120, filterType: 'numberrange', align: 'right' })
  current.columns.forEach((column) => {
    list.push({
      key: `fee_${column.code}`,
      label: column.name,
      width: 120,
      filterType: 'numberrange',
      align: 'right'
    })
  })
  return list
}

function statusOptions(): ColumnOption[] {
  const current = props.tab
  if (current.entity === 'trip') {
    return ['车次计划', '装车配载', '车辆在途', '车辆部分到站', '车辆到站', '完成卸车', '已关闭'].map((label, index) => ({
      label, value: [10, 20, 30, 40, 50, 60, 90][index]
    }))
  }
  if (current.entity === 'dest') {
    return ['待发车', '在途', '已到站', '完成卸车'].map((label, index) => ({ label, value: [10, 20, 30, 40][index] }))
  }
  return ['待揽收', '已揽收', '已拆单', '已装车', '运输中', '已到达', '部分到达', '已签收', '异常', '已作废'].map(
    (label, index) => ({ label, value: [10, 20, 25, 30, 40, 50, 55, 60, 70, 90][index] })
  )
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
} = useColumnConfig(`finance:verification:${props.tab.key}`, schema)

const visibleColumns = computed(() => schema.filter((item) => item.key !== 'operation' && isVisible(item.key)))
const selectedRemaining = computed(() => selectedRows.value.reduce((sum, row) => sum + Math.max(0, row.remaining), 0))

function isSelectable(row: VerificationRow): boolean {
  return !!row.selectable
}

function isFeeKey(key: string): boolean {
  return key.startsWith('fee_')
}

function plainValue(row: VerificationRow, key: string): string {
  const value = (row as unknown as Record<string, unknown>)[key]
  return value === undefined || value === null || value === '' ? '—' : String(value)
}

function feeValue(row: VerificationRow, key: string): string {
  const code = key.substring(4)
  const fee = row.fees.find((item) => item.code === code)
  return fee ? formatMoney(fee.amount) : '—'
}

function verifyClass(status: number): string {
  if (status === 5) return 'is-success'
  if (status === 3) return 'is-info'
  if (status === 4) return 'is-warning'
  return 'is-muted'
}

function initFilters() {
  schema.forEach((item) => {
    if (item.key === 'operation') return
    if (item.filterType === 'numberrange' || item.filterType === 'daterange') filters[item.key] = []
    else if (item.filterType === 'select' && item.selectMultiple) filters[item.key] = []
    else filters[item.key] = undefined
  })
}

function buildParams(): Record<string, unknown> {
  const params: Record<string, unknown> = { tab: props.tab.key, page: page.value, pageSize: pageSize.value }
  if (sortState.sortBy) {
    params.sortBy = sortState.sortBy
    params.sortOrder = sortState.sortOrder
  }
  schema.forEach((item) => {
    if (item.key === 'operation' || !isVisible(item.key)) return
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

async function loadPage() {
  loading.value = true
  try {
    const result = await getVerificationPage(buildParams())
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

function summaryMethod({ columns }: { columns: Array<{ label: string }> }) {
  return columns.map((column, index) => {
    if (index === 0) return `合计（共 ${total.value} 条）`
    const def = schema.find((item) => item.label === column.label)
    if (!def) return '—'
    const map: Record<string, string> = {
      amount: 'amount', remaining: 'remaining', pending: 'pending', verified: 'verified'
    }
    const key = map[def.key]
    if (!key) return '—'
    const value = summary.value[key]
    return value === undefined || value === null ? '—' : formatMoney(value)
  })
}

function onSelectionChange(selection: VerificationRow[]) {
  selectedRows.value = selection
}

async function handleExport() {
  exporting.value = true
  try {
    const blob = await exportVerification(buildParams())
    downloadCsv(blob, `核销管理_${props.tab.label}.csv`)
  } finally {
    exporting.value = false
  }
}

/* ------------------------------ 列配置 ------------------------------ */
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

async function loadDeptOptions() {
  const deptDef = schema.find((item) => item.key === 'deptName')
  if (!deptDef) return
  try {
    const tree = await getDeptOptions()
    const list: ColumnOption[] = []
    const walk = (nodes: Array<{ deptName?: string; children?: unknown[] }>) => {
      nodes.forEach((node) => {
        if (node.deptName) list.push({ label: node.deptName, value: node.deptName })
        if (Array.isArray(node.children)) walk(node.children as Array<{ deptName?: string; children?: unknown[] }>)
      })
    }
    walk(tree as unknown as Array<{ deptName?: string; children?: unknown[] }>)
    deptDef.filterOptions = list
  } catch {
    // 机构下拉失败不阻断列表
  }
}

onMounted(async () => {
  initFilters()
  await loadDeptOptions()
  await loadColumnConfig()
  await loadPage()
})

defineExpose({ loadPage })
</script>

<style scoped>
.verification-panel {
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
  padding: 8px 0 10px;
  flex-wrap: wrap;
}

.panel-left {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.panel-hint {
  font-size: var(--font-size-extra-small);
  color: var(--color-text-secondary);
}

.panel-selected {
  font-size: var(--font-size-extra-small);
  color: var(--color-primary);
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

.verification-table {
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

.verify-badge {
  display: inline-block;
  padding: 0 6px;
  border-radius: 10px;
  font-size: var(--font-size-extra-small);
  line-height: 18px;
}

.verify-badge.is-success { background: var(--color-success-light-9, #e8f7ee); color: var(--color-success, #18a058); }
.verify-badge.is-info { background: var(--color-info-light-9, #eef3ff); color: var(--color-info, #2f6bff); }
.verify-badge.is-warning { background: var(--color-warning-light-9, #fff7e6); color: var(--color-warning, #d98f00); }
.verify-badge.is-muted { background: var(--color-fill-light, #f2f3f5); color: var(--color-text-secondary, #666); }
</style>
