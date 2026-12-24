<template>
  <div class="br-page">
    <standard-list-page
      ref="tripListRef"
      class="br-trip-list"
      title="网点对账"
      :info="notice"
      :schema="tripSchema"
      :states="tripStates"
      :column-loading="tripColumnLoading"
      :column-saving="tripColumnSaving"
      :data="rows"
      row-key="tripDestId"
      :loading="loading"
      :total="total"
      :page="page"
      :page-size="pageSize"
      empty-text="没有符合条件的车次行"
      persist-key="finance:branchRecon:trip"
      show-selection
      reserve-selection
      show-index
      show-summary
      :summary-method="tripSummary"
      :selectable="tripSelectable"
      :show-export="canExport"
      :exporting="exporting"
      :selected-count="selectedRows.length"
      :refreshing="loading"
      action-width="110"
      @selection-change="onTripSelectionChange"
      @row-click="onTripRowClick"
      @filter-change="onTripFilterChange"
      @update:page="onPageChange"
      @update:page-size="onPageSizeChange"
      @refresh="refresh"
      @export-all="exportTrips()"
      @export-selected="exportTrips(selectedRows)"
      @column-save="saveTripColumns"
      @column-reset="resetTripColumns"
      @update:states="tripStates = $event"
    >
      <template #primaryAction>
        <el-button
          v-if="canCreate && !readOnly"
          type="primary"
          :disabled="!totalTickets"
          @click="openStart"
        >
          发起对账
        </el-button>
        <span v-if="selectedRows.length" class="standard-list__selected">
          已选 <strong>{{ selectedRows.length }}</strong> 行 / <strong>{{ totalTickets }}</strong> 票
        </span>
        <span class="br-quick-meta">
          当前机构：{{ orgName }}<span v-if="settleText"> · 结算方式：{{ settleText }}</span>
        </span>
      </template>

      <template #cell-subTripNo="{ row }">
        <el-button link type="primary" size="small" class="list-link" @click="toggleTrip(row)">
          {{ row.subTripNo || '—' }}
        </el-button>
      </template>
      <template #cell-arriveTime="{ row }">{{ formatDateTime(row.arriveTime) }}</template>
      <template #cell-unloadTime="{ row }">
        <span :class="{ 'is-muted': !row.unloadTime }">
          {{ row.unloadTime ? formatDateTime(row.unloadTime) : '—' }}
        </span>
      </template>
      <template #cell-reconStatusName="{ row }">
        <status-tag :type="reconTag(row.reconStatus)" :text="row.reconStatusName || '—'" />
      </template>
      <template #cell-billNo="{ row }">
        <el-button
          v-if="row.billNo"
          link
          type="primary"
          size="small"
          class="list-link"
          @click="openBill(row.billId)"
        >
          {{ row.billNo }}
        </el-button>
        <span v-else class="is-muted">—</span>
      </template>
      <template #cell="{ row, column }">
        <span
          v-if="MONEY_KEYS.has(column.key)"
          :class="['list-amount', reconToneClass(column.key), { 'is-muted': !Number(row[column.key]) && !reconToneClass(column.key) }]"
        >
          {{ money(row[column.key]) }}
        </span>
        <span v-else>{{ plainText(row[column.key]) }}</span>
      </template>

      <template #operation="{ row }">
        <el-button
          size="small"
          type="primary"
          plain
          class="list-action-btn"
          :disabled="!row.billId"
          @click="openBill(row.billId)"
        >
          查看账单
        </el-button>
      </template>
    </standard-list-page>

    <standard-list-page
      ref="waybillListRef"
      title="运单明细"
      :info="waybillNotice"
      :schema="waybillSchema"
      :states="waybillStates"
      :column-loading="waybillColumnLoading"
      :column-saving="waybillColumnSaving"
      :data="pagedWaybills"
      row-key="waybillId"
      :loading="loadingWaybills"
      :total="filteredWaybills.length"
      :page="waybillPage"
      :page-size="waybillPageSize"
      empty-text="勾选上方车次行后自动显示该车次运单明细"
      persist-key="finance:branchRecon:waybill"
      show-selection
      reserve-selection
      :selectable="waybillSelectable"
      show-index
      show-summary
      :summary-method="waybillSummary"
      :show-export="canExport && !!activeWaybills.length"
      :exporting="exportingWaybills"
      :selected-count="activePicked.length"
      action-width="110"
      @selection-change="onWaybillSelectionChange"
      @filter-change="onWaybillFilterChange"
      @update:page="onWaybillPageChange"
      @update:page-size="onWaybillPageSizeChange"
      @refresh="reloadWaybills"
      @export-all="exportWaybills()"
      @export-selected="exportWaybills(activePicked)"
      @column-save="saveWaybillColumns"
      @column-reset="resetWaybillColumns"
      @update:states="waybillStates = $event"
    >
      <template #primaryAction>
        <div v-if="waybillStats" class="br-amount-bar">
          <div class="br-amount-group">
            <span class="br-amount-group__label">已选运单</span>
            <span class="br-amount-item">
              <i>应收</i><b class="is-receivable">{{ money(waybillStats.picked.receivable) }}</b>
            </span>
            <span class="br-amount-item">
              <i>应付</i><b class="is-payable">{{ money(waybillStats.picked.payable) }}</b>
            </span>
            <span class="br-amount-item">
              <i>对账金额</i><b class="is-net">{{ money(waybillStats.picked.net) }}</b>
            </span>
          </div>
          <div class="br-amount-group is-rest">
            <span class="br-amount-group__label">剩余</span>
            <span class="br-amount-item">
              <i>剩余应收</i><b class="is-receivable">{{ money(waybillStats.rest.receivable) }}</b>
            </span>
            <span class="br-amount-item">
              <i>剩余应付</i><b class="is-payable">{{ money(waybillStats.rest.payable) }}</b>
            </span>
            <span class="br-amount-item">
              <i>剩余对账金额</i><b class="is-net">{{ money(waybillStats.rest.net) }}</b>
            </span>
          </div>
        </div>
      </template>
      <template #cell-reconStatusName="{ row }">
        <status-tag :type="reconTag(row.reconStatus)" :text="row.reconStatusName || '—'" />
      </template>
      <template #cell-billNo="{ row }">
        <span :class="{ 'is-muted': !row.billNo }">{{ row.billNo || '—' }}</span>
      </template>
      <template #cell="{ row, column }">
        <span
          v-if="MONEY_KEYS.has(column.key)"
          :class="['list-amount', reconToneClass(column.key), { 'is-muted': !Number(cellValue(row, column.key)) && !reconToneClass(column.key) }]"
        >
          {{ Number(cellValue(row, column.key)) ? money(cellValue(row, column.key)) : '—' }}
        </span>
        <span v-else>{{ plainText(rawCell(row, column.key)) }}</span>
      </template>

      <template #operation="{ row }">
        <el-button
          size="small"
          type="primary"
          plain
          class="list-action-btn"
          :disabled="!billIdOf(row)"
          @click="openBill(billIdOf(row))"
        >
          查看账单
        </el-button>
      </template>
    </standard-list-page>

    <start-recon-drawer
      v-model="startVisible"
      :trip-dest-ids="startTripIds"
      :included-waybill-ids="startIncluded"
      @done="onStarted"
    />
    <recon-detail-drawer v-model="detailVisible" :bill-id="detailBillId" @changed="refresh" />
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import StandardListPage from '@/components/base/StandardListPage.vue'
import StatusTag from '@/components/base/StatusTag.vue'
import StartReconDrawer from './components/StartReconDrawer.vue'
import ReconDetailDrawer from './components/ReconDetailDrawer.vue'
import {
  getBranchReconDestDepts,
  getBranchReconPage,
  getBranchReconReadMode,
  getBranchReconWaybills
} from '@/api/finance'
import type {
  BranchReconDestDept,
  BranchReconTripRow,
  BranchReconWaybillRow
} from '@/types/finance'
import {
  useColumnConfig,
  type ColumnDef,
  type ColumnOption
} from '@/composables/useColumnConfig'
import { downloadCsv, exportStamp } from '@/utils/download'
import { isToasted } from '@/utils/request'
import { formatDateTime, formatMoney } from '@/utils/operationDict'
import { SUMMARY_EMPTY, summaryLabel, summaryLabelIndex, summaryMoney } from '@/utils/listSummary'
import { useUserStore } from '@/stores/user'
import './branchRecon.css'

defineOptions({ name: 'FinanceBranchRecon' })

const RECON_OPTIONS: ColumnOption[] = [
  { label: '未对账', value: 1 },
  { label: '对账中', value: 2 },
  { label: '已对账', value: 3 }
]

/** 运单明细的派生列用文本筛选：选项与单元格展示文案保持一致 */
const RECON_TEXT_OPTIONS: ColumnOption[] = [
  { label: '未对账', value: '未对账' },
  { label: '对账中', value: '对账中' },
  { label: '已对账', value: '已对账' }
]

const MONEY_KEYS = new Set([
  'collect',
  'cod',
  'landingShare',
  'arriveTransport',
  'arriveUnload',
  'arriveOther',
  'dispatch',
  'transfer',
  'reconAmount',
  'done',
  'inProgress',
  'unreconciled',
  'dispatchOther',
  'transferDelivery'
])

const userStore = useUserStore()
const canCreate = computed(() => userStore.hasPerm('finance:branch_recon:create'))
const canExport = computed(() => userStore.hasPerm('finance:branch_recon:export'))
const orgName = computed(() => userStore.currentOrgName || '—')

interface TripRowView extends BranchReconTripRow {
  reconAmount: number
  done: number
  inProgress: number
  unreconciled: number
  allocTicketCount: number
  billId: number | null
  billNo: string
  reconTime: string
}

interface WaybillRowView extends BranchReconWaybillRow {
  reconStatus: number
  reconStatusName: string
  reconAmount: number
  done: number
  inProgress: number
  unreconciled: number
  collect: number
  cod: number
  landingShare: number
  arriveTransport: number
  arriveUnload: number
  arriveOther: number
  dispatch: number
  dispatchOther: number
  transfer: number
  transferDelivery: number
}

/* ------------------------------ 状态 ------------------------------ */

const loading = ref(false)
const rows = ref<TripRowView[]>([])
const destDepts = ref<BranchReconDestDept[]>([])
const total = ref(0)
const tripTotals = ref<Record<string, number>>({})
const page = ref(1)
const pageSize = ref(20)
const readOnly = ref(false)
const exporting = ref(false)
const tripFilters = ref<Record<string, any>>({})
const tripListRef = ref<InstanceType<typeof StandardListPage>>()

const selectedRows = ref<TripRowView[]>([])
const activeTripId = ref<number | null>(null)
const waybillsMap = reactive<Record<number, WaybillRowView[]>>({})
const includedMap = reactive<Record<number, number[]>>({})
const loadingWaybills = ref(false)
const waybillPage = ref(1)
const waybillPageSize = ref(20)
const waybillListRef = ref<InstanceType<typeof StandardListPage>>()
const waybillFilters = ref<Record<string, any>>({})
const exportingWaybills = ref(false)
/** 程序化回填勾选时屏蔽 selection-change，避免把默认勾选当成用户操作写回 */
let syncingTripSelection = false
let syncingWaybillSelection = false

const startVisible = ref(false)
const detailVisible = ref(false)
const detailBillId = ref<number | null>(null)

const notice = computed(
  () =>
    '① 同一张对账单只能对账一个运达网点，勾选某网点后其余网点行置灰；' +
    '② 到站三项费用按子车次统一规则（默认重泡比）分摊到该子车次全部可对账运单，先分摊后筛选；' +
    '③ 落货分成按票计算，仅「按比例」网点产生；' +
    '④ 已被核销或其他对账单占用的费用，按科目扣减剩余额后参与对账。'
)
const waybillNotice = '勾选运单行控制本票是否参与本次对账；取消勾选则该票整票不进账单。'

/* ------------------------------ 列定义 ------------------------------ */

const tripSchema = reactive<ColumnDef[]>([
  { key: 'tripNo', prop: 'tripNo', label: '车次号', minWidth: 168, filterType: 'text', locked: true, sortable: false },
  { key: 'subTripNo', prop: 'subTripNo', label: '子车次号', minWidth: 168, locked: true, sortable: false },
  { key: 'tripName', prop: 'tripName', label: '车次名称', minWidth: 170, locked: true, sortable: false },
  { key: 'destDeptName', prop: 'destDeptName', label: '运达网点', minWidth: 150, filterType: 'select', filterOptions: [], sortable: false },
  { key: 'arriveTime', prop: 'arriveTime', label: '到车时间', width: 168, filterType: 'daterange', sortable: false },
  { key: 'unloadTime', prop: 'unloadTime', label: '卸车时间', width: 168, sortable: false },
  { key: 'reconStatusName', prop: 'reconStatusName', label: '对账状态', width: 104, filterType: 'select', filterOptions: RECON_OPTIONS, sortable: false, locked: true },
  { key: 'reconAmount', prop: 'reconAmount', label: '对账金额', width: 116, align: 'right', sortable: false, locked: true },
  { key: 'done', prop: 'done', label: '已对账金额', width: 116, align: 'right', sortable: false },
  { key: 'inProgress', prop: 'inProgress', label: '对账中金额', width: 116, align: 'right', sortable: false },
  { key: 'unreconciled', prop: 'unreconciled', label: '未对账金额', width: 116, align: 'right', sortable: false },
  { key: 'waybillCount', prop: 'waybillCount', label: '票数', width: 76, align: 'right', sortable: false },
  { key: 'collect', prop: 'collect', label: '到付', width: 108, align: 'right', sortable: false },
  { key: 'cod', prop: 'cod', label: '代收款', width: 108, align: 'right', sortable: false },
  { key: 'landingShare', prop: 'landingShare', label: '落货分成', width: 112, align: 'right', sortable: false },
  { key: 'arriveTransport', prop: 'arriveTransport', label: '到站付运输费', width: 124, align: 'right', sortable: false },
  { key: 'arriveUnload', prop: 'arriveUnload', label: '到站卸车费', width: 118, align: 'right', sortable: false },
  { key: 'arriveOther', prop: 'arriveOther', label: '到站其他费', width: 118, align: 'right', sortable: false },
  { key: 'dispatch', prop: 'dispatch', label: '派送费', width: 100, align: 'right', sortable: false },
  { key: 'transfer', prop: 'transfer', label: '外转费', width: 100, align: 'right', sortable: false },
  { key: 'allocTicketCount', prop: 'allocTicketCount', label: '分摊票数', width: 96, align: 'right', sortable: false },
  { key: 'billNo', prop: 'billNo', label: '账单号', width: 176, sortable: false },
  { key: 'reconTime', prop: 'reconTime', label: '对账时间', width: 168, sortable: false, defaultHidden: true }
])

const waybillSchema = reactive<ColumnDef[]>([
  { key: 'waybillNo', prop: 'waybillNo', label: '运单号', minWidth: 172, filterType: 'text', locked: true, sortable: false },
  { key: 'customerName', prop: 'customerName', label: '客户', minWidth: 140, filterType: 'text', sortable: false },
  { key: 'statusName', prop: 'statusName', label: '运单状态', width: 100, filterType: 'text', sortable: false },
  { key: 'reconStatusName', prop: 'reconStatusName', label: '对账状态', width: 104, filterType: 'select', filterOptions: RECON_TEXT_OPTIONS, sortable: false, locked: true },
  { key: 'reconAmount', prop: 'reconAmount', label: '对账金额', width: 116, align: 'right', sortable: false, locked: true },
  { key: 'done', prop: 'done', label: '已对账金额', width: 116, align: 'right', sortable: false },
  { key: 'inProgress', prop: 'inProgress', label: '对账中金额', width: 116, align: 'right', sortable: false },
  { key: 'unreconciled', prop: 'unreconciled', label: '未对账金额', width: 116, align: 'right', sortable: false },
  { key: 'collect', prop: 'collect', label: '到付', width: 108, align: 'right', sortable: false },
  { key: 'cod', prop: 'cod', label: '代收款', width: 108, align: 'right', sortable: false },
  { key: 'landingShare', prop: 'landingShare', label: '落货分成', width: 110, align: 'right', sortable: false },
  { key: 'arriveTransport', prop: 'arriveTransport', label: '到站付运输费', width: 124, align: 'right', sortable: false },
  { key: 'arriveUnload', prop: 'arriveUnload', label: '到站卸车费', width: 118, align: 'right', sortable: false },
  { key: 'arriveOther', prop: 'arriveOther', label: '到站其他费', width: 118, align: 'right', sortable: false },
  { key: 'dispatch', prop: 'dispatch', label: '派送费', width: 100, align: 'right', sortable: false },
  { key: 'dispatchOther', prop: 'dispatchOther', label: '派送其他费', width: 112, align: 'right', sortable: false },
  { key: 'transfer', prop: 'transfer', label: '外转费', width: 100, align: 'right', sortable: false },
  { key: 'transferDelivery', prop: 'transferDelivery', label: '外转送货费', width: 112, align: 'right', sortable: false },
  { key: 'billNo', prop: 'billNo', label: '账单号', width: 176, filterType: 'text', sortable: false }
])

const {
  states: tripStates,
  loading: tripColumnLoading,
  saving: tripColumnSaving,
  load: loadTripColumns,
  save: saveTripColumns,
  reset: resetTripColumns
} = useColumnConfig('finance:branchRecon:trip', tripSchema)

const {
  states: waybillStates,
  loading: waybillColumnLoading,
  saving: waybillColumnSaving,
  load: loadWaybillColumns,
  save: saveWaybillColumns,
  reset: resetWaybillColumns
} = useColumnConfig('finance:branchRecon:waybill', waybillSchema)

/* ------------------------------ 工具 ------------------------------ */

function num(value?: number | string | null): number {
  const n = Number(value ?? 0)
  return Number.isFinite(n) ? n : 0
}

function round2(value: number): number {
  return Math.round((value + Number.EPSILON) * 100) / 100
}

function money(value?: number | string | null): string {
  return formatMoney(num(value))
}

function plainText(value: unknown): string {
  if (value === undefined || value === null || value === '') return '—'
  return String(value)
}

function reconTag(status: number) {
  // 三态同色系：未对账红 / 对账中橙 / 已对账绿，与金额列颜色一致
  if (status === 2) return 'warning'
  if (status === 3) return 'success'
  if (status === 4) return 'primary'
  return 'danger'
}

/** 已对账 / 对账中 / 未对账 金额列的语义色类，与对账状态标签同色系 */
function reconToneClass(key: string) {
  if (key === 'done') return 'is-recon-done'
  if (key === 'inProgress') return 'is-recon-progress'
  if (key === 'unreconciled') return 'is-recon-unreconciled'
  return ''
}

/* ------------------------------ 取数与派生 ------------------------------ */

function tripStateOf(row: BranchReconTripRow) {
  let inProgress = 0
  let done = 0
  ;(row.bills || []).forEach((bill) => {
    if (bill.auditStatus === 0) inProgress += num(bill.netAmount)
    else if (bill.auditStatus === 1) done += num(bill.netAmount)
  })
  return { inProgress: round2(inProgress), done: round2(done) }
}

function arriveTotalOf(row: BranchReconTripRow): number {
  return round2(num(row.arriveTransport) + num(row.arriveUnload) + num(row.arriveOther))
}

function enrichTrips(list: BranchReconTripRow[]): TripRowView[] {
  return list.map((row) => {
    const state = tripStateOf(row)
    const firstBill = row.bills?.[0]
    const unreconciled = round2(num(row.net))
    return {
      ...row,
      unreconciled,
      inProgress: state.inProgress,
      done: state.done,
      reconAmount: round2(unreconciled + state.inProgress + state.done),
      allocTicketCount: arriveTotalOf(row) > 0 ? Number(row.waybillCount) || 0 : 0,
      billId: firstBill?.billId ?? null,
      billNo: firstBill?.billNo ?? '',
      reconTime: firstBill?.createTime ?? ''
    } as TripRowView
  })
}

function filterParams(): Record<string, unknown> {
  const params: Record<string, unknown> = {}
  const filters = tripFilters.value || {}
  const dept = filters.destDeptName
  if (dept !== undefined && dept !== null && dept !== '') params.destDeptIds = String(dept)
  const range = filters.arriveTime
  if (Array.isArray(range) && (range[0] || range[1])) {
    if (range[0]) params.arriveFrom = `${range[0]} 00:00:00`
    if (range[1]) params.arriveTo = `${range[1]} 23:59:59`
  }
  const tripKeyword = filters.subTripNo || filters.tripNo
  if (tripKeyword) params.tripNo = String(tripKeyword).trim()
  if (filters.waybillNo) params.waybillNo = String(filters.waybillNo).trim()
  const status = filters.reconStatusName
  if (status !== undefined && status !== null && status !== '') params.reconStatus = status
  return params
}

async function loadPage() {
  loading.value = true
  try {
    const result = await getBranchReconPage({ ...filterParams(), page: page.value, pageSize: pageSize.value })
    rows.value = enrichTrips(result.records || [])
    total.value = Number(result.total) || 0
    tripTotals.value = result.summary || {}
    // 下表只跟随已勾选的车次：当前明细车次不在本页则清空，不默认选首行
    if (activeTripId.value !== null && !rows.value.some((row) => row.tripDestId === activeTripId.value)) {
      activeTripId.value = null
      waybillPage.value = 1
    }
  } catch {
    rows.value = []
    total.value = 0
    tripTotals.value = {}
  } finally {
    loading.value = false
  }
  await nextTick()
  await syncWaybillSelection(activeTripId.value)
}

async function ensureWaybills(tripDestId: number) {
  if (waybillsMap[tripDestId]) return
  loadingWaybills.value = true
  try {
    const list = await getBranchReconWaybills(tripDestId)
    waybillsMap[tripDestId] = list.map(enrichWaybill)
  } catch {
    waybillsMap[tripDestId] = []
  } finally {
    loadingWaybills.value = false
  }
}

function enrichWaybill(row: BranchReconWaybillRow): WaybillRowView {
  const amountOf = (code: string) => {
    const cell = (row.cells || []).find((item) => item.feeCode === code)
    return num(cell?.amount)
  }
  const net = round2(num(row.net))
  const reconStatus = row.billAuditStatus === 1 ? 3 : row.billAuditStatus === 0 ? 2 : 1
  const reconStatusName = reconStatus === 3 ? '已对账' : reconStatus === 2 ? '对账中' : '未对账'
  const done = round2(num(row.doneAmount))
  const inProgress = round2(num(row.inProgressAmount))
  const unreconciled = net
  return {
    ...row,
    reconStatus,
    reconStatusName,
    reconAmount: round2(unreconciled + inProgress + done),
    done,
    inProgress,
    unreconciled,
    collect: amountOf('INC02'),
    cod: amountOf('FEE0029'),
    landingShare: amountOf('RCP01'),
    arriveTransport: amountOf('FEE0012'),
    arriveUnload: amountOf('FEE0019'),
    arriveOther: amountOf('FEE0020'),
    dispatch: amountOf('FEE0022'),
    dispatchOther: amountOf('FEE0026'),
    transfer: amountOf('FEE0023'),
    transferDelivery: amountOf('FEE0027')
  } as WaybillRowView
}

async function loadDepts() {
  try {
    destDepts.value = await getBranchReconDestDepts()
    const options: ColumnOption[] = destDepts.value.map((dept) => ({ label: dept.deptName, value: dept.id }))
    const deptColumn = tripSchema.find((def) => def.key === 'destDeptName')
    if (deptColumn) deptColumn.filterOptions = options
  } catch {
    destDepts.value = []
  }
}

async function loadReadMode() {
  try {
    const result = await getBranchReconReadMode()
    readOnly.value = !!result?.readOnly
  } catch {
    readOnly.value = false
  }
}

/* ------------------------------ 上表交互 ------------------------------ */

/**
 * 跨网点互斥兜底：表头「全选」会在同一帧内对所有行执行 selectable，
 * 此时 lockedDeptId 还没随勾选更新，可能一次勾中多个运达网点。
 * 这里在 selection-change 里只保留首行的网点，其余行程序化取消。
 */
function onTripSelectionChange(list: TripRowView[]) {
  if (syncingTripSelection) return
  const picked = list || []
  const prevIds = new Set(selectedRows.value.map((row) => row.tripDestId))
  const deptIds = new Set(picked.map((row) => row.destDeptId))
  if (deptIds.size > 1) {
    const keepDeptId = picked[0].destDeptId
    const keep = picked.filter((row) => row.destDeptId === keepDeptId)
    const table = tripListRef.value?.getTable?.()
    syncingTripSelection = true
    try {
      table?.clearSelection?.()
      keep.forEach((row) => table?.toggleRowSelection?.(row, true))
    } finally {
      syncingTripSelection = false
    }
    selectedRows.value = keep
    ElMessage.warning(`同一张对账单只能对账一个运达网点，已保留「${picked[0].destDeptName || '首个网点'}」`)
    if (keep.length) activate(keep[keep.length - 1])
    else clearActiveTrip()
    return
  }
  selectedRows.value = picked
  if (!picked.length) {
    clearActiveTrip()
    return
  }
  // 下表跟随勾选：优先显示本次新勾中的车次，否则保持当前已勾中的车次，再否则取首个
  const added = picked.filter((row) => !prevIds.has(row.tripDestId))
  const target =
    added[added.length - 1] ||
    picked.find((row) => row.tripDestId === activeTripId.value) ||
    picked[0]
  if (target.tripDestId !== activeTripId.value) activate(target)
}

/** 取消全部勾选：下表清空运单明细与勾选态 */
function clearActiveTrip() {
  activeTripId.value = null
  waybillPage.value = 1
  nextTick(() => syncWaybillSelection(null))
}

/** 勾选 / 取消勾选一行车次（行点击、子车次号点击都走这里，与勾选框语义一致） */
function toggleTrip(row: TripRowView) {
  const table = tripListRef.value?.getTable?.()
  if (!table) return
  const checked = selectedRows.value.some((item) => item.tripDestId === row.tripDestId)
  if (!checked && !tripSelectable(row)) return
  table.toggleRowSelection?.(row, !checked)
}

/** 点击车次行等效勾选/取消勾选，联动下方运单明细；勾选列与行内按钮不重复触发 */
function onTripRowClick(row: TripRowView, column: any, event: Event) {
  if (column?.type === 'selection') return
  const target = event?.target as HTMLElement | null
  if (target?.closest('button, a, .el-checkbox, input')) return
  toggleTrip(row)
}

function onTripFilterChange(next: Record<string, any>) {
  tripFilters.value = next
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

async function refresh() {
  if (activeTripId.value) delete waybillsMap[activeTripId.value]
  await loadPage()
  // 下表只跟随已勾选车次：刷新后若该车次已不在勾选集合内则清空
  if (activeTripId.value !== null && !selectedRows.value.some((row) => row.tripDestId === activeTripId.value)) {
    clearActiveTrip()
    return
  }
  if (activeTripId.value) await ensureWaybills(activeTripId.value)
  await nextTick()
  await syncWaybillSelection(activeTripId.value)
}

const lockDeptId = computed<number | null>(() => selectedRows.value[0]?.destDeptId ?? null)

function tripSelectable(row: TripRowView): boolean {
  if (readOnly.value || !canCreate.value) return false
  if (selectedRows.value.some((item) => item.tripDestId === row.tripDestId)) return true
  if (lockDeptId.value !== null && row.destDeptId !== lockDeptId.value) return false
  return Math.abs(num(row.unreconciled)) > 0.004
}

function tripSummary({ columns }: { columns: any[] }) {
  const labelIndex = summaryLabelIndex(columns)
  return columns.map((column, index) => {
    const key = column.property
    if (index === labelIndex) return summaryLabel(total.value)
    if (!key) return ''
    if (MONEY_KEYS.has(key)) return summaryMoney(tripTotals.value[key])
    return SUMMARY_EMPTY
  })
}

/* ------------------------------ 下表 ------------------------------ */

const activeRow = computed(() => rows.value.find((row) => row.tripDestId === activeTripId.value) || null)
const activeWaybills = computed<WaybillRowView[]>(() =>
  activeTripId.value === null ? [] : waybillsMap[activeTripId.value] || []
)
const activeIncluded = computed<Set<number>>(() => {
  const ids = activeTripId.value === null ? null : includedIdsOf(activeTripId.value)
  return new Set(ids ?? activeWaybills.value.map((item) => item.waybillId))
})
const activePicked = computed(() => activeWaybills.value.filter((item) => activeIncluded.value.has(item.waybillId)))
const filteredWaybills = computed(() => activeWaybills.value.filter(matchWaybillFilters))
const pagedWaybills = computed(() => {
  const start = (waybillPage.value - 1) * waybillPageSize.value
  return filteredWaybills.value.slice(start, start + waybillPageSize.value)
})
function includedIdsOf(tripDestId: number): number[] | null {
  // 必须直接读 includedMap[tripDestId]（缺 key 也要读），否则首次回退到默认勾选时
  // 不会登记对该 key 的依赖，后续勾选/取消变更无法触发 computed 刷新
  return includedMap[tripDestId] ?? null
}

/** 下列表表头筛选：纯前端过滤（数据源已按子车次一次性返回） */
function matchWaybillFilters(row: WaybillRowView): boolean {
  const filters = waybillFilters.value || {}
  const eq = (field: string, key: string) => {
    const expect = filters[key]
    if (expect === undefined || expect === null || expect === '') return true
    return String((row as unknown as Record<string, unknown>)[field] ?? '') === String(expect)
  }
  const contains = (field: string, key: string) => {
    const expect = filters[key]
    if (expect === undefined || expect === null || expect === '') return true
    return String((row as unknown as Record<string, unknown>)[field] ?? '')
      .toLowerCase()
      .includes(String(expect).trim().toLowerCase())
  }
  return (
    contains('waybillNo', 'waybillNo') &&
    contains('customerName', 'customerName') &&
    contains('statusName', 'statusName') &&
    eq('reconStatusName', 'reconStatusName') &&
    contains('billNo', 'billNo')
  )
}

async function activate(row: TripRowView) {
  activeTripId.value = row.tripDestId
  waybillPage.value = 1
  await ensureWaybills(row.tripDestId)
  await nextTick()
  await syncWaybillSelection(row.tripDestId)
}

function waybillHasAmount(row: WaybillRowView): boolean {
  return (row.cells || []).some((cell) => Math.abs(num(cell.amount)) > 0.004)
}

/** 默认勾选：该子车次下所有有金额的运单（对齐 README §6.1「默认全选可对账运单」） */
function defaultIncludedIds(tripDestId: number): number[] {
  return (waybillsMap[tripDestId] || []).filter(waybillHasAmount).map((row) => row.waybillId)
}

function waybillSelectable(row: WaybillRowView): boolean {
  if (readOnly.value) return false
  return waybillHasAmount(row)
}

/** 把 includedMap 的选择态回填到表格（切换车次 / 翻页 / 筛选后都要重放） */
async function syncWaybillSelection(tripDestId: number | null) {
  const table = waybillListRef.value?.getTable?.()
  if (!table) return
  syncingWaybillSelection = true
  try {
    table.clearSelection?.()
    if (tripDestId === null) return
    if (!Object.prototype.hasOwnProperty.call(includedMap, tripDestId)) {
      includedMap[tripDestId] = defaultIncludedIds(tripDestId)
    }
    const picked = new Set(includedMap[tripDestId])
    pagedWaybills.value.forEach((row) => {
      if (picked.has(row.waybillId)) table.toggleRowSelection?.(row, true)
    })
  } finally {
    syncingWaybillSelection = false
  }
}

/**
 * 勾选即「计入本次对账」：只合并当前页的增删，其它页的勾选状态保留在 includedMap 里，
 * 避免 el-table 换页丢行导致跨页勾选被清空。
 */
function onWaybillSelectionChange(list: WaybillRowView[]) {
  if (syncingWaybillSelection || activeTripId.value === null) return
  const picked = new Set((list || []).map((row) => row.waybillId))
  const merged = new Set(includedIdsOf(activeTripId.value) ?? activeWaybills.value.map((row) => row.waybillId))
  pagedWaybills.value.forEach((row) => {
    if (picked.has(row.waybillId)) merged.add(row.waybillId)
    else merged.delete(row.waybillId)
  })
  includedMap[activeTripId.value] = [...merged]
}

/** 运单行只带账单号，账单 id 从当前车次行的 bills 里反查 */
function billIdOf(row: WaybillRowView): number | null {
  if (!row.billNo) return null
  const bill = (activeRow.value?.bills || []).find((item) => item.billNo === row.billNo)
  return bill?.billId ?? null
}

function cellValue(row: WaybillRowView, key: string): number {
  return num((row as unknown as Record<string, number>)[key])
}

/** 非金额列取原始文本值（运单号/客户/状态等），不能走数值解析 */
function rawCell(row: WaybillRowView, key: string): unknown {
  return (row as unknown as Record<string, unknown>)[key]
}

function onWaybillFilterChange(next: Record<string, any>) {
  waybillFilters.value = next
  waybillPage.value = 1
  nextTick(() => syncWaybillSelection(activeTripId.value))
}

async function onWaybillPageChange(next: number) {
  waybillPage.value = next
  await nextTick()
  await syncWaybillSelection(activeTripId.value)
}

async function onWaybillPageSizeChange(next: number) {
  waybillPageSize.value = next
  waybillPage.value = 1
  await nextTick()
  await syncWaybillSelection(activeTripId.value)
}

async function reloadWaybills() {
  if (activeTripId.value === null) return
  delete waybillsMap[activeTripId.value]
  await ensureWaybills(activeTripId.value)
  await nextTick()
  await syncWaybillSelection(activeTripId.value)
}

const waybillSummaryColumns = new Set([
  'reconAmount',
  'done',
  'inProgress',
  'unreconciled',
  'collect',
  'cod',
  'landingShare',
  'arriveTransport',
  'arriveUnload',
  'arriveOther',
  'dispatch',
  'dispatchOther',
  'transfer',
  'transferDelivery'
])

function waybillSummary({ columns }: { columns: any[] }) {
  const labelIndex = summaryLabelIndex(columns)
  const sums: Record<string, number> = {}
  filteredWaybills.value.forEach((row) => {
    waybillSummaryColumns.forEach((key) => {
      sums[key] = (sums[key] || 0) + cellValue(row, key)
    })
  })
  return columns.map((column, index) => {
    const key = column.property
    if (index === labelIndex) return summaryLabel(filteredWaybills.value.length)
    if (!key) return ''
    if (waybillSummaryColumns.has(key)) return summaryMoney(sums[key])
    return SUMMARY_EMPTY
  })
}

/* ------------------------------ 汇总 ------------------------------ */

function contributionOf(row: TripRowView) {
  const ids = includedIdsOf(row.tripDestId)
  const list = waybillsMap[row.tripDestId]
  if (ids && list) {
    const picked = list.filter((item) => ids.includes(item.waybillId))
    const receivable = round2(picked.reduce((sum, item) => sum + num(item.collect) + num(item.cod), 0))
    const net = round2(picked.reduce((sum, item) => sum + num(item.net), 0))
    const landingShare = round2(picked.reduce((sum, item) => sum + num(item.landingShare), 0))
    const arrive = round2(
      picked.reduce(
        (sum, item) => sum + num(item.arriveTransport) + num(item.arriveUnload) + num(item.arriveOther),
        0
      )
    )
    return {
      tickets: picked.length,
      receivable,
      landingShare,
      arrive,
      payable: round2(receivable - net),
      net
    }
  }
  const receivable = round2(num(row.collect) + num(row.cod))
  const arrive = arriveTotalOf(row)
  return {
    tickets: Number(row.waybillCount) || 0,
    receivable,
    landingShare: round2(num(row.landingShare)),
    arrive,
    payable: round2(num(row.landingShare) + arrive + num(row.dispatch) + num(row.transfer)),
    net: round2(num(row.net))
  }
}

/** 单票金额口径：应收＝到付+代收款，应付＝应收−对账金额（落货分成+到站三项+派送+外转） */
function waybillAmountOf(row: WaybillRowView) {
  const receivable = round2(num(row.collect) + num(row.cod))
  const net = round2(num(row.net))
  return { receivable, payable: round2(receivable - net), net }
}

function sumAmounts(list: WaybillRowView[]) {
  const result = { receivable: 0, payable: 0, net: 0 }
  list.forEach((row) => {
    const item = waybillAmountOf(row)
    result.receivable += item.receivable
    result.payable += item.payable
    result.net += item.net
  })
  return {
    receivable: round2(result.receivable),
    payable: round2(result.payable),
    net: round2(result.net)
  }
}

/** 下表上方汇总条：已勾选运单 vs 剩余（未勾选）运单；未选车次时不显示 */
const waybillStats = computed(() => {
  const all = activeWaybills.value
  if (!all.length) return null
  const total = sumAmounts(all)
  const picked = sumAmounts(activePicked.value)
  return {
    total,
    picked,
    rest: {
      receivable: round2(total.receivable - picked.receivable),
      payable: round2(total.payable - picked.payable),
      net: round2(total.net - picked.net)
    }
  }
})

const bottomTotals = computed(() => {
  const result = { tickets: 0, receivable: 0, landingShare: 0, arrive: 0, payable: 0, net: 0 }
  selectedRows.value.forEach((row) => {
    const item = contributionOf(row)
    result.tickets += item.tickets
    result.receivable += item.receivable
    result.landingShare += item.landingShare
    result.arrive += item.arrive
    result.payable += item.payable
    result.net += item.net
  })
  return {
    tickets: result.tickets,
    receivable: round2(result.receivable),
    landingShare: round2(result.landingShare),
    arrive: round2(result.arrive),
    payable: round2(result.payable),
    net: round2(result.net)
  }
})

const totalTickets = computed(() => bottomTotals.value.tickets)

const settleText = computed(() => {
  const row = selectedRows.value[0]
  if (!row) return ''
  if (row.settleMode === 2) return `按比例 ${num(row.settleRatio).toFixed(4)}%`
  return '一票一议'
})

/* ------------------------------ 发起 / 详情 ------------------------------ */

const startTripIds = computed(() => selectedRows.value.map((row) => row.tripDestId))
const startIncluded = computed<Record<number, number[]>>(() => {
  const map: Record<number, number[]> = {}
  startTripIds.value.forEach((id) => {
    const ids = includedIdsOf(id)
    if (ids) map[id] = [...ids]
  })
  return map
})

function openStart() {
  if (!startTripIds.value.length) {
    ElMessage.warning('请先勾选上方车次行')
    return
  }
  if (!totalTickets.value) {
    ElMessage.warning('请至少保留一张运单参与对账')
    return
  }
  startVisible.value = true
}

function openBill(billId: number | null) {
  if (!billId) return
  detailBillId.value = billId
  detailVisible.value = true
}

function onStarted(billId: number) {
  startVisible.value = false
  selectedRows.value = []
  tripListRef.value?.clearSelection()
  Object.keys(includedMap).forEach((key) => delete includedMap[Number(key)])
  loadPage()
  if (billId) openBill(billId)
}

/* ------------------------------ 导出 ------------------------------ */

function csvOf(headers: string[], body: Array<Array<string | number>>): Blob {
  const escape = (value: string | number) => `"${String(value ?? '').replace(/"/g, '""')}"`
  const text = [headers, ...body].map((row) => row.map(escape).join(',')).join('\r\n')
  return new Blob([`\ufeff${text}`], { type: 'text/csv;charset=utf-8' })
}

async function fetchAllTrips(): Promise<TripRowView[]> {
  const base = filterParams()
  const first = await getBranchReconPage({ ...base, page: 1, pageSize: 100 })
  const all = [...(first.records || [])]
  const pages = Math.ceil((Number(first.total) || 0) / 100)
  for (let index = 2; index <= pages; index += 1) {
    const next = await getBranchReconPage({ ...base, page: index, pageSize: 100 })
    all.push(...(next.records || []))
  }
  return enrichTrips(all)
}

async function exportTrips(list?: TripRowView[]) {
  if (exporting.value) return
  exporting.value = true
  try {
    const data = list && list.length ? list : await fetchAllTrips()
    const headers = ['车次号', '子车次号', '车次名称', '运达网点', '到车时间', '卸车时间', '对账状态', '对账金额', '已对账金额', '对账中金额', '未对账金额', '票数', '到付', '代收款', '落货分成', '到站付运输费', '到站卸车费', '到站其他费', '派送费', '外转费', '账单号', '对账时间']
    const body = data.map((row) => [
      row.tripNo || '',
      row.subTripNo || '',
      row.tripName || '',
      row.destDeptName || '',
      row.arriveTime ? formatDateTime(row.arriveTime) : '',
      row.unloadTime ? formatDateTime(row.unloadTime) : '',
      row.reconStatusName || '',
      money(row.reconAmount),
      money(row.done),
      money(row.inProgress),
      money(row.unreconciled),
      row.waybillCount || 0,
      money(row.collect),
      money(row.cod),
      money(row.landingShare),
      money(row.arriveTransport),
      money(row.arriveUnload),
      money(row.arriveOther),
      money(row.dispatch),
      money(row.transfer),
      row.billNo || '',
      row.reconTime ? formatDateTime(row.reconTime) : ''
    ])
    downloadCsv(csvOf(headers, body), `网点对账_${exportStamp()}.csv`)
    ElMessage.success(`已导出 ${data.length} 行`)
  } catch (error) {
    // 请求失败已由请求层提示，这里只兜底本地组装 CSV 的异常
    if (!isToasted(error)) ElMessage.error('导出失败，请稍后重试')
  } finally {
    exporting.value = false
  }
}

/** 导出全部 = 当前筛选；导出选中 = 勾选票（两者都不含上方车次未勾选的场景之外的差异） */
function exportWaybills(list?: WaybillRowView[]) {
  if (exportingWaybills.value) return
  const data = list && list.length ? list : filteredWaybills.value
  if (!data.length) {
    ElMessage.warning('没有可导出的运单')
    return
  }
  exportingWaybills.value = true
  try {
    const headers = ['计入', '运单号', '客户', '运单状态', '对账状态', '对账金额', '已对账金额', '对账中金额', '未对账金额', '到付', '代收款', '落货分成', '到站付运输费', '到站卸车费', '到站其他费', '派送费', '派送其他费', '外转费', '外转送货费', '账单号']
    const body = data.map((row) => [
      activeIncluded.value.has(row.waybillId) ? '是' : '否',
      row.waybillNo,
      row.customerName || '',
      row.statusName || '',
      row.reconStatusName,
      money(row.reconAmount),
      money(row.done),
      money(row.inProgress),
      money(row.unreconciled),
      money(row.collect),
      money(row.cod),
      money(row.landingShare),
      money(row.arriveTransport),
      money(row.arriveUnload),
      money(row.arriveOther),
      money(row.dispatch),
      money(row.dispatchOther),
      money(row.transfer),
      money(row.transferDelivery),
      row.billNo || ''
    ])
    downloadCsv(csvOf(headers, body), `运单明细_${activeRow.value?.subTripNo || ''}_${exportStamp()}.csv`)
    ElMessage.success(`已导出 ${body.length} 票`)
  } finally {
    exportingWaybills.value = false
  }
}

onMounted(async () => {
  await Promise.all([loadDepts(), loadReadMode(), loadTripColumns(), loadWaybillColumns()])
  loadPage()
})
</script>
