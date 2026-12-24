<template>
  <standard-list-page
    title="核销管理"
    :info="noticeInfo"
    :tabs="tabs"
    :active-tab="activeTab"
    :metrics="metrics"
    :schema="schema"
    :states="states"
    :column-loading="columnLoading"
    :column-saving="columnSaving"
    :data="rows"
    row-key="id"
    :loading="loading"
    :total="total"
    :page="page"
    :page-size="pageSize"
    :updated-at="updatedAt"
    empty-text="没有符合条件的记录"
    :persist-key="persistKey"
    show-summary
    :summary-method="summaryMethod"
    :show-export="canExport"
    :exporting="exporting"
    :selected-count="selectedRows.length"
    :refreshing="loading"
    action-width="100"
    show-selection
    :selectable="isSelectable"
    reserve-selection
    @selection-change="onSelectionChange"
    @tab-change="$emit('tab-change', $event)"
    @update:page="onPageChange"
    @update:page-size="onPageSizeChange"
    @sort-change="onSortChange"
    @filter-change="onFilterChange"
    @refresh="loadPage"
    @export-all="handleExport()"
    @export-selected="handleExport(selectedRows.map((row) => row.id))"
    @column-save="handleColumnSave"
    @column-reset="handleColumnReset"
    @update:states="onStatesUpdate"
  >
    <template #primaryAction>
      <el-button
        v-if="canStart"
        type="primary"
        :disabled="!selectedRows.length"
        @click="openSelected"
      >
        发起核销
      </el-button>
      <span v-if="selectedRows.length" class="standard-list__selected">
        已选 <strong>{{ selectedRows.length }}</strong> 单 / 可核 {{ formatMoney(selectedRemaining) }}
      </span>
    </template>

    <template #metrics-extra>当前机构：{{ orgName }}</template>

    <template #cell-sourceName="{ row }">{{ row.sourceName || '—' }}</template>
    <template #cell-statusCode="{ row }">{{ docStatusText(tab.entity, row.statusCode) }}</template>
    <template #cell-createTime="{ row }">{{ formatDateTime(row.createTime) }}</template>
    <template #cell-deptName="{ row }">{{ row.deptName || '—' }}</template>
    <template #cell-destHubName="{ row }">
      <span class="vf-ellipsis-cell" :title="row.destHubName || '—'">{{ row.destHubName || '—' }}</span>
    </template>
    <template #cell-originDeptName="{ row }">
      <span class="vf-ellipsis-cell" :title="row.originDeptName || '—'">{{ row.originDeptName || '—' }}</span>
    </template>
    <template #cell-destNames="{ row }">
      <span class="vf-ellipsis-cell" :title="row.destNames || '—'">{{ row.destNames || '—' }}</span>
    </template>
    <template #cell-verifyStatus="{ row }">
      <status-tag
        :type="verifyTagType(row.verifyStatus)"
        :text="VERIFY_STATUS_TEXT[row.verifyStatus] || '—'"
        dot
      />
    </template>
    <template #cell-amount="{ row }">
      <span class="list-amount list-amount--strong">{{ money(row.amount) }}</span>
    </template>
    <template #cell-remaining="{ row }">
      <span class="list-amount" :class="{ 'is-muted': !Number(row.remaining) }">{{ money(row.remaining) }}</span>
    </template>
    <template #cell-pending="{ row }">
      <span class="list-amount">{{ money(row.pending) }}</span>
    </template>
    <template #cell-verified="{ row }">
      <span class="list-amount">{{ money(row.verified) }}</span>
    </template>
    <template #cell="{ row, column }">
      <template v-if="isFeeKey(column.key)">
        <span v-if="feeValue(row, column.key) !== null" class="list-amount">{{ feeValue(row, column.key) }}</span>
        <span v-else class="list-amount is-muted">—</span>
      </template>
      <template v-else>{{ plainValue(row, column.key) }}</template>
    </template>

    <template #operation="{ row }">
      <el-button
        v-if="canStart"
        size="small"
        type="primary"
        plain
        class="list-action-btn"
        :disabled="!row.selectable"
        @click="startRow(row)"
      >
        核销
      </el-button>
    </template>
  </standard-list-page>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { ElMessageBox } from 'element-plus'
import StandardListPage from '@/components/base/StandardListPage.vue'
import StatusTag from '@/components/base/StatusTag.vue'
import {
  useColumnConfig,
  type ColumnDef,
  type ColumnItemState,
  type ColumnOption
} from '@/composables/useColumnConfig'
import { exportVerification, getVerificationPage } from '@/api/finance'
import { getDeptOptions } from '@/api/system/dept'
import type { VerificationRow } from '@/types/finance'
import {
  VERIFY_STATUS_OPTIONS,
  VERIFY_STATUS_TEXT,
  docStatusText,
  type VerifyTabDef
} from '@/utils/financeDict'
import { downloadCsv } from '@/utils/download'
import { WAYBILL_STATUS_OPTIONS, formatMoney } from '@/utils/operationDict'
import { SUMMARY_EMPTY, summaryLabel, summaryLabelIndex, summaryMoney } from '@/utils/listSummary'
import { useUserStore } from '@/stores/user'

defineOptions({ name: 'VerificationTable' })

interface ListTab {
  label: string
  value: string
  count?: number
  group?: string
}

interface ListMetric {
  label: string
  value: string | number
  tone?: 'default' | 'primary' | 'success' | 'warning' | 'danger'
  text?: boolean
}

const props = defineProps<{
  tab: VerifyTabDef
  tabs: ListTab[]
  activeTab: string
}>()

const emit = defineEmits<{
  'tab-change': [value: string]
  start: [rows: VerificationRow[]]
}>()

const userStore = useUserStore()
const canStart = computed(() => userStore.hasPerm('finance:verification:start'))
const canExport = computed(() => userStore.hasPerm('finance:verification:export'))
const orgName = computed(() => userStore.currentOrgName || '—')

const loading = ref(false)
const exporting = ref(false)
const rows = ref<VerificationRow[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const summary = ref<Record<string, number>>({})
const selectableCount = ref(0)
const updatedAt = ref('')
const filters = ref<Record<string, any>>({})
const sortBy = ref('')
const sortOrder = ref<'asc' | 'desc' | ''>('')

const noLabel = computed(() =>
  props.tab.entity === 'waybill' ? '运单号' : props.tab.entity === 'trip' ? '车次号' : '子车次号'
)
const nameLabel = computed(() =>
  props.tab.entity === 'waybill' ? '客户' : props.tab.entity === 'trip' ? '车次名称' : '目的网点'
)
const statusLabel = computed(() => (props.tab.entity === 'waybill' ? '单据状态' : '状态'))

const metrics = computed<ListMetric[]>(() => [
  { label: '可核行数', value: selectableCount.value, tone: 'primary' },
  { label: '核销金额合计', value: money(summary.value.amount) },
  { label: '未核金额合计', value: money(summary.value.remaining), tone: 'warning' },
  { label: '核销中金额合计', value: money(summary.value.pending), tone: 'success' }
])

const selectedRows = ref<VerificationRow[]>([])
const selectedRemaining = computed(() =>
  selectedRows.value.reduce((sum, row) => sum + (Number(row.remaining) || 0), 0)
)

/** 跨机构锁定：以已选集合中的首个机构为准，其他机构单据禁止勾选，与后端“不支持跨机构混选”一致 */
const lockedDeptId = computed<number | null>(() => {
  const first = selectedRows.value.find((row) => row.deptId !== null && row.deptId !== undefined)
  return first?.deptId ?? null
})
const lockedDeptName = computed(() => {
  const first = selectedRows.value.find((row) => row.deptId !== null && row.deptId !== undefined)
  return first?.deptName || '当前机构'
})
const entityWord = computed(() =>
  props.tab.entity === 'waybill' ? '运单' : props.tab.entity === 'trip' ? '车次' : '子车次'
)

function isSelectable(row: VerificationRow) {
  if (!row.selectable) return false
  if (lockedDeptId.value === null) return true
  return row.deptId === lockedDeptId.value
}

function onSelectionChange(rows: VerificationRow[]) {
  selectedRows.value = rows
}

/**
 * el-table 的 selectable 只控制禁用态，原生不提供禁用原因提示。
 * 行渲染完成后给被禁用的勾选框补 title，悬停即可看到跨机构原因。
 */
async function decorateSelectionTooltip() {
  await nextTick()
  const root = document.querySelector('.standard-list__table')
  if (!root) return
  const bodyRows = root.querySelectorAll<HTMLTableRowElement>('.el-table__body-wrapper tbody tr')
  bodyRows.forEach((tr, index) => {
    const row = rows.value[index]
    const checkbox = tr.querySelector<HTMLElement>('.el-checkbox')
    if (!row || !checkbox) return
    if (lockedDeptId.value !== null && row.selectable && row.deptId !== lockedDeptId.value) {
      checkbox.title = `跨机构${entityWord.value}不可核销：本次已锁定「${lockedDeptName.value}」，请取消已选或改选同机构单据`
    } else {
      checkbox.removeAttribute('title')
    }
  })
}

watch([rows, selectedRows], decorateSelectionTooltip, { flush: 'post' })

const noticeTitle = computed(() => {
  if (props.tab.key === 'TRANSPORT') return '按车次核销'
  if (props.tab.key === 'LANDING') return '按子车次核销'
  if (props.tab.key === 'ALL') return '净额口径'
  return '收入按支付方式拆分'
})
const noticeBody = computed(() => {
  if (props.tab.key === 'TRANSPORT') {
    return '现付运输费、回付运输费、现付油卡费均为车次级费用；到站运输费已移到落货费 Tab，按子车次核销。'
  }
  if (props.tab.key === 'LANDING') {
    return '到站运输费、到站卸车费、到站其他费落到具体目的网点；同一车次不同子车次可分别核销。'
  }
  if (props.tab.key === 'ALL') {
    return '核销金额 = 现付 + 到付 + 回付 + 月结 − 现返 − 欠返；返款明细按减项计入账单，净额为负时禁止提交。'
  }
  return '同一运单多笔付时，现付/到付/回付/月结可分别核销；与返款 Tab 共用同一费用余额。'
})
const noticeInfo = computed(() => `${noticeTitle.value}：${noticeBody.value}`)

const persistKey = computed(() => `finance:verification:${props.tab.key}`)
const schema = reactive<ColumnDef[]>(buildSchema())

function buildSchema(): ColumnDef[] {
  const entity = props.tab.entity
  const list: ColumnDef[] = []
  if (entity === 'waybill') {
    list.push({ key: 'sourceNo', prop: 'sourceNo', label: noLabel.value, minWidth: 210, filterType: 'text', locked: true })
    list.push({ key: 'sourceName', prop: 'sourceName', label: nameLabel.value, minWidth: 140, filterType: 'text' })
    list.push({
      key: 'statusCode',
      prop: 'statusCode',
      label: statusLabel.value,
      width: 110,
      filterType: 'select',
      filterOptions: statusOptions()
    })
    list.push({ key: 'deptName', prop: 'deptName', label: '开单网点', minWidth: 160, filterType: 'select', filterOptions: [] })
    list.push({ key: 'destHubName', prop: 'destHubName', label: '运达网点', minWidth: 160 })
    list.push({ key: 'createTime', prop: 'createTime', label: '到车时间', width: 190, filterType: 'daterange' })
  } else if (entity === 'trip') {
    list.push({ key: 'sourceNo', prop: 'sourceNo', label: noLabel.value, minWidth: 180, filterType: 'text', locked: true })
    list.push({ key: 'sourceName', prop: 'sourceName', label: nameLabel.value, minWidth: 150, filterType: 'text' })
    list.push({
      key: 'statusCode',
      prop: 'statusCode',
      label: statusLabel.value,
      width: 110,
      filterType: 'select',
      filterOptions: statusOptions()
    })
    list.push({ key: 'originDeptName', prop: 'originDeptName', label: '始发网点', minWidth: 160 })
    list.push({ key: 'destNames', prop: 'destNames', label: '目的网点', minWidth: 200 })
    list.push({
      key: 'deptName',
      prop: 'deptName',
      label: '归属机构',
      minWidth: 140,
      filterType: 'select',
      filterOptions: []
    })
  } else {
    // 子车次来源有两级单号：所属车次号（relatedNo）与子车次号（sourceNo），按规范各占一列，不拼不叠
    list.push({ key: 'relatedNo', prop: 'relatedNo', label: '车次号', minWidth: 150, filterType: 'text', locked: true })
    list.push({ key: 'sourceNo', prop: 'sourceNo', label: noLabel.value, minWidth: 170, filterType: 'text', locked: true })
    list.push({ key: 'sourceName', prop: 'sourceName', label: nameLabel.value, minWidth: 130, filterType: 'text' })
    list.push({
      key: 'statusCode',
      prop: 'statusCode',
      label: statusLabel.value,
      width: 110,
      filterType: 'select',
      filterOptions: statusOptions()
    })
    list.push({
      key: 'deptName',
      prop: 'deptName',
      label: '归属机构',
      minWidth: 140,
      filterType: 'select',
      filterOptions: []
    })
  }
  list.push({
    key: 'verifyStatus',
    prop: 'verifyStatus',
    label: '核销状态',
    width: 110,
    filterType: 'select',
    filterOptions: VERIFY_STATUS_OPTIONS,
    locked: true
  })
  list.push({ key: 'amount', prop: 'amount', label: '核销金额', width: 108, align: 'right', filterType: 'numberrange' })
  list.push({ key: 'remaining', prop: 'remaining', label: '未核金额', width: 108, align: 'right', filterType: 'numberrange' })
  list.push({ key: 'pending', prop: 'pending', label: '核销中金额', width: 120, align: 'right', filterType: 'numberrange' })
  list.push({ key: 'verified', prop: 'verified', label: '已核金额', width: 108, align: 'right', filterType: 'numberrange' })
  props.tab.columns.forEach((column) => {
    list.push({
      key: `fee_${column.code}`,
      prop: `fee_${column.code}`,
      label: column.name,
      width: 100,
      align: 'right',
      filterType: 'numberrange'
    })
  })
  return list
}

function statusOptions(): ColumnOption[] {
  if (props.tab.entity === 'trip') {
    return ['车次计划', '装车配载', '车辆在途', '车辆部分到站', '车辆到站', '完成卸车', '已关闭'].map((label, index) => ({
      label,
      value: [10, 20, 30, 40, 50, 60, 90][index]
    }))
  }
  if (props.tab.entity === 'dest') {
    return ['待发车', '在途', '已到站', '完成卸车'].map((label, index) => ({
      label,
      value: [10, 20, 30, 40][index]
    }))
  }
  // 运单状态统一取自运单模块字典；作废单已从列表排除，筛选项同步剔除，避免出现永远为空的选项
  return WAYBILL_STATUS_OPTIONS.filter((item) => item.value !== 900)
}

const {
  states,
  loading: columnLoading,
  saving: columnSaving,
  col,
  load: loadColumnConfig,
  save: saveColumnConfig,
  reset: resetColumnConfig
} = useColumnConfig(`finance:verification:${props.tab.key}`, schema, {
  // 子车次 Tab 的两级单号固定排在最前：存量列配置里只有 sourceNo，新增的 relatedNo 需紧跟其在同一级
  leadingKeys: props.tab.entity === 'dest' ? ['relatedNo', 'sourceNo'] : []
})

function money(value?: number | string | null) {
  return formatMoney(value)
}

function isFeeKey(key: string) {
  return key.startsWith('fee_')
}

function feeValue(row: VerificationRow, key: string): string | null {
  const code = key.slice(4)
  const fee = row.fees.find((item) => item.code === code)
  if (!fee || !Number(fee.amount)) return null
  return formatMoney(fee.amount)
}

function plainValue(row: VerificationRow, key: string): string {
  const value = (row as unknown as Record<string, unknown>)[key]
  return value === undefined || value === null || value === '' ? '—' : String(value)
}

function formatDateTime(value?: string | Date | null): string {
  if (!value) return '—'
  if (value instanceof Date) return nowText(value)
  return String(value).replace('T', ' ').slice(0, 16)
}

function nowText(date = new Date()) {
  const pad = (value: number) => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

function verifyTagType(status: number): 'primary' | 'success' | 'info' | 'warning' | 'danger' {
  if (status === 5) return 'success'
  if (status === 4) return 'warning'
  if (status === 3) return 'primary'
  return 'info'
}

function serializeFilter(key: string, value: any): string | null {
  const type = col(key).filterType
  if (type === 'numberrange') {
    const list = Array.isArray(value) ? value : []
    const min = list[0] === undefined || list[0] === null || list[0] === '' ? '' : String(list[0]).trim()
    const max = list[1] === undefined || list[1] === null || list[1] === '' ? '' : String(list[1]).trim()
    if (!min && !max) return null
    return `${min}~${max}`
  }
  if (type === 'daterange') {
    const list = Array.isArray(value) ? value : []
    const from = list[0] || ''
    const to = list[1] || ''
    if (!from && !to) return null
    return `${from}~${to}`
  }
  if (type === 'multiselect') {
    const list = Array.isArray(value) ? value : []
    return list.length ? list.join(',') : null
  }
  if (value === undefined || value === null) return null
  const text = String(value).trim()
  return text || null
}

function filterParams(): Record<string, string> {
  const params: Record<string, string> = {}
  Object.entries(filters.value).forEach(([key, value]) => {
    const serialized = serializeFilter(key, value)
    if (serialized) params[key] = serialized
  })
  return params
}

function buildParams(includePage: boolean): Record<string, unknown> {
  const params: Record<string, unknown> = { tab: props.tab.key }
  if (sortBy.value) {
    params.sortBy = sortBy.value
    params.sortOrder = sortOrder.value
  }
  Object.entries(filterParams()).forEach(([key, value]) => {
    params[`f_${key}`] = value
  })
  if (includePage) {
    params.page = page.value
    params.pageSize = pageSize.value
  }
  return params
}

async function loadPage() {
  loading.value = true
  try {
    const result = await getVerificationPage(buildParams(true))
    rows.value = result.records || []
    total.value = result.total || 0
    summary.value = result.summary || {}
    updatedAt.value = nowText()
  } catch {
    rows.value = []
    total.value = 0
    summary.value = {}
  } finally {
    loading.value = false
  }
  await loadSelectableCount()
}

async function loadSelectableCount() {
  const params = buildParams(false)
  const remaining = params.f_remaining
  if (remaining === undefined || remaining === null || remaining === '') {
    params.f_remaining = '0.0001~'
  } else {
    const [min, max] = String(remaining).split('~')
    const nextMin = min && Number(min) > 0.0001 ? min : '0.0001'
    params.f_remaining = `${nextMin}~${max || ''}`
  }
  params.page = 1
  params.pageSize = 1
  try {
    const result = await getVerificationPage(params)
    selectableCount.value = Number(result.total) || 0
  } catch {
    selectableCount.value = rows.value.filter((row) => row.selectable).length
  }
}

function onFilterChange(next: Record<string, any>) {
  filters.value = next
  page.value = 1
  loadPage()
}

function onPageChange(next: number) {
  page.value = next
  loadPage()
}

function onPageSizeChange(next: number) {
  pageSize.value = next
  page.value = 1
  loadPage()
}

function onSortChange(payload: { prop?: string; order?: string | null }) {
  sortBy.value = payload.prop || ''
  sortOrder.value = payload.order === 'ascending' ? 'asc' : payload.order === 'descending' ? 'desc' : ''
  page.value = 1
  loadPage()
}

function summaryMethod({ columns }: { columns: any[]; data: any[] }) {
  const labelIndex = summaryLabelIndex(columns)
  return columns.map((column, index) => {
    if (index === labelIndex) return summaryLabel(total.value)
    if (!column.property) return ''
    if (column.property === 'amount') return summaryMoney(summary.value.amount)
    if (column.property === 'remaining') return summaryMoney(summary.value.remaining)
    if (column.property === 'pending') return summaryMoney(summary.value.pending)
    return SUMMARY_EMPTY
  })
}

async function openSelected() {
  if (!canStart.value || !selectedRows.value.length) return
  const depts = new Set(
    selectedRows.value.map((row) => (row.deptId === null || row.deptId === undefined ? 'unknown' : row.deptId))
  )
  if (depts.size > 1) {
    const lines = selectedRows.value.map((row) => `${row.sourceNo}（${row.deptName || '未知机构'}）`)
    await ElMessageBox.alert(
      `已选 ${selectedRows.value.length} 张单据分属 ${depts.size} 个机构，不能在同一张账单内核销：\n${lines.join('\n')}\n\n请按机构分别发起核销，或取消本次已选后重新勾选同一机构的单据。`,
      '跨机构不可混选',
      {
        confirmButtonText: '我知道了',
        customClass: 'vf-org-conflict-box'
      }
    )
    return
  }
  emit('start', [...selectedRows.value])
}

function startRow(row: VerificationRow) {
  if (!canStart.value || !row.selectable) return
  emit('start', [row])
}

async function handleExport(ids?: number[]) {
  exporting.value = true
  try {
    const params = buildParams(false)
    if (ids && ids.length) {
      params.ids = ids.join(',')
    }
    const blob = await exportVerification(params)
    downloadCsv(blob, `核销管理_${props.tab.label}.csv`)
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
        if (Array.isArray(node.children)) {
          walk(node.children as Array<{ deptName?: string; children?: unknown[] }>)
        }
      })
    }
    walk(tree as unknown as Array<{ deptName?: string; children?: unknown[] }>)
    deptDef.filterOptions = list
  } catch {
    // 机构下拉失败不阻断列表
  }
}

defineExpose({ refresh: loadPage })

onMounted(async () => {
  await loadDeptOptions()
  await loadColumnConfig()
  await loadPage()
})
</script>

<style scoped>
.vf-ellipsis-cell {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>

