<template>
  <div class="page-container">
    <div class="page-content">
      <div class="unload-filter-bar">
        <div class="filter-item">
          <span class="filter-label">关键字</span>
          <el-input
            v-model="filters.keyword"
            clearable
            class="filter-input"
            placeholder="车次号 / 子车次号 / 名称"
            @keyup.enter="handleQuery"
            @clear="handleQuery"
          />
        </div>
        <div class="filter-item">
          <span class="filter-label">子车次状态</span>
          <el-select
            v-model="filters.subStatus"
            multiple
            collapse-tags
            collapse-tags-tooltip
            clearable
            placeholder="全部"
            class="filter-select"
            @change="handleQuery"
          >
            <el-option
              v-for="item in SUB_STATUS_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </div>
        <div class="filter-item">
          <span class="filter-label">目的网点</span>
          <el-select
            v-model="filters.destDeptId"
            filterable
            clearable
            placeholder="全部"
            class="filter-select"
            @change="handleQuery"
          >
            <el-option
              v-for="item in deptOptions"
              :key="item.id"
              :label="item.name"
              :value="item.id"
            />
          </el-select>
        </div>
        <div class="filter-actions">
          <el-button type="primary" @click="handleQuery">查询</el-button>
          <el-button @click="resetFilters">重置</el-button>
        </div>
      </div>

      <div class="action-bar">
        <div class="action-left">
          <span class="action-hint">
            未发车车次只能查看只读作业页；已发车未到站先点「到站」；卸车/取消卸车统一在作业页内操作
          </span>
        </div>
        <div class="action-right">
          <el-button :icon="Refresh" :loading="loading" @click="loadPage">刷新</el-button>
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

      <div class="unload-table-wrap">
        <smart-table
          ref="tableRef"
          v-loading="loading"
          :data="rows"
          row-key="destId"
          height="100%"
          border
          scrollbar-always-on
          show-overflow-tooltip
          show-summary
          :summary-method="summaryMethod"
          persist-key="transport:unload:list"
          :column-order="columnOrder"
          :column-hidden="hiddenKeys"
          :column-sortable="sortableMap"
          :empty-text="loading ? ' ' : '暂无到货卸车数据'"
          @sort-change="handleSortChange"
        >
          <el-table-column type="index" label="序号" width="56" align="center" fixed="left" :index="indexMethod" />

          <el-table-column
            v-for="def in visibleColumns"
            :key="def.key"
            :prop="def.prop"
            :label="def.label"
            :min-width="def.minWidth || 90"
            :align="def.align"
            :fixed="def.key === 'tripNo' ? 'left' : undefined"
          >
            <template #header>
              <div class="col-head">
                <span class="col-head__label">{{ def.label }}</span>
                <column-filter
                  v-if="col(def.key).filterType !== 'none'"
                  v-model="columnFilters[def.key]"
                  :type="col(def.key).filterType"
                  :filter-mode="col(def.key).filterMode"
                  :select-multiple="col(def.key).selectMultiple ?? false"
                  :text-mode="textModes[def.key]"
                  :options="filterOptionsOf(def)"
                  @update:mode="(mode: TextMatchMode) => (textModes[def.key] = mode)"
                  @change="onColumnFilterChange"
                />
              </div>
            </template>
            <template #default="{ row }">
              <status-tag
                v-if="def.kind === 'subStatus'"
                :type="subStatusTagType(row.subStatus)"
                :text="subStatusText(row.subStatus)"
              />
              <status-tag
                v-else-if="def.kind === 'tripStatus'"
                :type="tripStatusTagType(row.tripStatus)"
                :text="tripStatusText(row.tripStatus)"
              />
              <el-button
                v-else-if="def.kind === 'link'"
                link
                type="primary"
                size="small"
                class="link-cell"
                @click="goTripDetail(row)"
              >
                {{ row.tripNo }}
              </el-button>
              <span v-else>{{ cellText(def, row) }}</span>
            </template>
          </el-table-column>

          <el-table-column label="操作" width="150" fixed="right" align="center">
            <template #default="{ row }">
              <div class="row-actions">
                <el-button link type="primary" size="small" @click="openWork(row)">查看</el-button>
                <el-button
                  v-if="row.canArrive"
                  link
                  type="primary"
                  size="small"
                  @click="openArrive(row)"
                >
                  到站
                </el-button>
                <el-button
                  v-if="row.canCancelArrive"
                  link
                  type="danger"
                  size="small"
                  @click="openCancelArrive(row)"
                >
                  取消到站
                </el-button>
              </div>
            </template>
          </el-table-column>
        </smart-table>
      </div>
    </div>

    <arrive-confirm-dialog v-model="arrive.visible" :row="arrive.row" @done="onArriveDone" />
    <cancel-arrive-dialog v-model="cancelArrive.visible" :row="cancelArrive.row" @done="loadPage" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import SmartTable from '@/components/base/SmartTable.vue'
import StatusTag from '@/components/base/StatusTag.vue'
import ColumnSettingTrigger from '@/components/base/ColumnSettingTrigger.vue'
import ColumnFilter from '@/components/base/ColumnFilter.vue'
import type { ColumnDef, ColumnItemState, ColumnOption } from '@/composables/useColumnConfig'
import { useColumnConfig } from '@/composables/useColumnConfig'
import type { TextMatchMode } from '@/utils/textFilter'
import { getTripOptions, getUnloadList } from '@/api/transport'
import type { UnloadListRow, UnloadListSummary } from '@/types/transport'
import { formatDateTime, formatMoney, formatQuantity } from '@/utils/operationDict'
import {
  ALLOC_METHOD_OPTIONS,
  allocMethodText,
  SUB_STATUS_OPTIONS,
  subStatusTagType,
  subStatusText,
  TRIP_STATUS_OPTIONS,
  tripStatusTagType,
  tripStatusText
} from '@/utils/transportDict'
import ArriveConfirmDialog from './components/ArriveConfirmDialog.vue'
import CancelArriveDialog from './components/CancelArriveDialog.vue'

defineOptions({ name: 'TransportUnloadList' })

type UnloadCellKind =
  | 'text'
  | 'subStatus'
  | 'tripStatus'
  | 'link'
  | 'datetime'
  | 'money'
  | 'quantity'
  | 'alloc'
  | 'fee'

interface UnloadColumn extends ColumnDef {
  kind?: UnloadCellKind
  /** 合计行取值键（后端 summary 字段） */
  summaryKey?: string
}

const router = useRouter()

/** 后端支持排序的字段（TripUnloadService#listComparator） */
const SORTABLE_PROPS = new Set([
  'tripNo',
  'subTripNo',
  'tripName',
  'tripStatus',
  'originDeptName',
  'destDeptName',
  'subStatus',
  'planDepartTime',
  'departTime',
  'planArriveTime',
  'arriveTime',
  'unloadTime',
  'plateNo',
  'driverName',
  'vehicleType',
  'unitCount',
  'quantity',
  'weight',
  'volume',
  'totalFreight',
  'totalValidFreight',
  'grossProfit',
  'createTime'
])

/**
 * 列声明：一行 = 一个子车次（子车次号 + 目的网点）。
 * 车次字段取父车次；到车/卸车时间与费用取子车次；运单数/件数/重量/体积/运费/毛利按子车次汇总。
 */
const schema = reactive<UnloadColumn[]>([
  { key: 'tripNo', label: '车次号', prop: 'tripNo', minWidth: 150, kind: 'link', filterType: 'text', filterMode: 'multi', locked: true },
  { key: 'subTripNo', label: '子车次号', prop: 'subTripNo', minWidth: 160, kind: 'text', filterType: 'text', filterMode: 'multi', locked: true },
  { key: 'subStatus', label: '子车次状态', prop: 'subStatus', minWidth: 110, kind: 'subStatus', filterType: 'select', selectMultiple: true, filterOptions: SUB_STATUS_OPTIONS },
  { key: 'tripName', label: '车次名称', prop: 'tripName', minWidth: 140, kind: 'text', filterType: 'text' },
  { key: 'originDeptName', label: '始发网点', prop: 'originDeptName', minWidth: 130, kind: 'text', filterType: 'select' },
  { key: 'destDeptName', label: '目的网点', prop: 'destDeptName', minWidth: 130, kind: 'text', filterType: 'select', selectMultiple: true },
  { key: 'planDepartTime', label: '计划发车时间', prop: 'planDepartTime', minWidth: 150, kind: 'datetime', filterType: 'daterange' },
  { key: 'departTime', label: '发车时间', prop: 'departTime', minWidth: 150, kind: 'datetime', filterType: 'daterange' },
  { key: 'planArriveTime', label: '计划到站时间', prop: 'planArriveTime', minWidth: 150, kind: 'datetime', filterType: 'daterange' },
  { key: 'arriveTime', label: '到车时间', prop: 'arriveTime', minWidth: 150, kind: 'datetime', filterType: 'daterange' },
  { key: 'unloadTime', label: '卸车时间', prop: 'unloadTime', minWidth: 150, kind: 'datetime', filterType: 'daterange' },
  { key: 'plateNo', label: '车牌号', prop: 'plateNo', minWidth: 110, kind: 'text', filterType: 'text', filterMode: 'multi' },
  { key: 'driverName', label: '司机', prop: 'driverName', minWidth: 90, kind: 'text', filterType: 'text' },
  { key: 'vehicleType', label: '车辆型号', prop: 'vehicleType', minWidth: 110, kind: 'text', filterType: 'select' },
  { key: 'unitCount', label: '运单数', prop: 'unitCount', minWidth: 88, kind: 'quantity', align: 'right', filterType: 'numberrange' },
  { key: 'quantity', label: '件数', prop: 'quantity', minWidth: 88, kind: 'quantity', align: 'right', filterType: 'numberrange', summaryKey: 'quantity' },
  { key: 'weight', label: '重量(kg)', prop: 'weight', minWidth: 104, kind: 'quantity', align: 'right', filterType: 'numberrange', summaryKey: 'weight' },
  { key: 'volume', label: '体积(m³)', prop: 'volume', minWidth: 100, kind: 'quantity', align: 'right', filterType: 'numberrange', summaryKey: 'volume' },
  { key: 'totalFreight', label: '总运费', prop: 'totalFreight', minWidth: 110, kind: 'money', align: 'right', filterType: 'numberrange', summaryKey: 'totalFreight' },
  { key: 'totalValidFreight', label: '总有效运费', prop: 'totalValidFreight', minWidth: 120, kind: 'money', align: 'right', filterType: 'numberrange', summaryKey: 'totalValidFreight' },
  { key: 'grossProfit', label: '毛利', prop: 'grossProfit', minWidth: 110, kind: 'money', align: 'right', filterType: 'numberrange', summaryKey: 'grossProfit' },
  { key: 'createTime', label: '创建时间', prop: 'createTime', minWidth: 150, kind: 'datetime', filterType: 'daterange' },

  /* 隐藏列池（列设置可勾回） */
  { key: 'tripStatus', label: '父车次状态', prop: 'tripStatus', minWidth: 110, kind: 'tripStatus', filterType: 'select', selectMultiple: true, filterOptions: TRIP_STATUS_OPTIONS, sortable: false, defaultHidden: true },
  { key: 'driverPhone', label: '司机电话', prop: 'driverPhone', minWidth: 120, kind: 'text', filterType: 'text', sortable: false, defaultHidden: true },
  { key: 'vehicleLoad', label: '车辆载重(kg)', prop: 'vehicleLoad', minWidth: 110, kind: 'quantity', align: 'right', filterType: 'numberrange', sortable: false, defaultHidden: true },
  { key: 'vehicleVolume', label: '车辆容积(m³)', prop: 'vehicleVolume', minWidth: 110, kind: 'quantity', align: 'right', filterType: 'numberrange', sortable: false, defaultHidden: true },
  { key: 'unloadedCount', label: '已卸票数', prop: 'unloadedCount', minWidth: 96, kind: 'quantity', align: 'right', filterType: 'numberrange', sortable: false, defaultHidden: true },
  { key: 'totalPrepaidFreight', label: '现付运费收入', prop: 'totalPrepaidFreight', minWidth: 120, kind: 'money', align: 'right', filterType: 'numberrange', sortable: false, defaultHidden: true },
  { key: 'totalCollectFreight', label: '到付运费收入', prop: 'totalCollectFreight', minWidth: 120, kind: 'money', align: 'right', filterType: 'numberrange', sortable: false, defaultHidden: true },
  { key: 'totalReturnFreight', label: '回付运费收入', prop: 'totalReturnFreight', minWidth: 120, kind: 'money', align: 'right', filterType: 'numberrange', sortable: false, defaultHidden: true },
  { key: 'totalMonthlyFreight', label: '月结运费收入', prop: 'totalMonthlyFreight', minWidth: 120, kind: 'money', align: 'right', filterType: 'numberrange', sortable: false, defaultHidden: true },
  { key: 'allocMethod', label: '全车分摊方式', prop: 'allocMethod', minWidth: 120, kind: 'alloc', filterType: 'select', filterOptions: ALLOC_METHOD_OPTIONS, sortable: false, defaultHidden: true },
  { key: 'arrivalTransportFee', label: '到站付运输费', prop: 'arrivalTransportFee', minWidth: 120, kind: 'money', align: 'right', filterType: 'numberrange', sortable: false, defaultHidden: true },
  { key: 'arrivalUnloadFee', label: '到站卸车费', prop: 'arrivalUnloadFee', minWidth: 110, kind: 'fee', align: 'right', filterType: 'numberrange', sortable: false, defaultHidden: true },
  { key: 'arrivalOtherFee', label: '到站其他费', prop: 'arrivalOtherFee', minWidth: 110, kind: 'fee', align: 'right', filterType: 'numberrange', sortable: false, defaultHidden: true },
  { key: 'arriveByName', label: '到车人', prop: 'arriveByName', minWidth: 90, kind: 'text', filterType: 'text', sortable: false, defaultHidden: true },
  { key: 'unloadByName', label: '卸车人', prop: 'unloadByName', minWidth: 90, kind: 'text', filterType: 'text', sortable: false, defaultHidden: true },
  { key: 'updateTime', label: '更新时间', prop: 'updateTime', minWidth: 150, kind: 'datetime', filterType: 'daterange', sortable: false, defaultHidden: true },
  { key: 'closeReason', label: '关闭原因', prop: 'closeReason', minWidth: 200, kind: 'text', filterType: 'text', sortable: false, defaultHidden: true },
  { key: 'closeTime', label: '关闭时间', prop: 'closeTime', minWidth: 150, kind: 'datetime', filterType: 'daterange', sortable: false, defaultHidden: true },
  { key: 'closeByName', label: '关闭人', prop: 'closeByName', minWidth: 90, kind: 'text', filterType: 'text', sortable: false, defaultHidden: true },
  { key: 'remark', label: '备注', prop: 'remark', minWidth: 200, kind: 'text', filterType: 'text', sortable: false, defaultHidden: true }
])

const {
  states,
  loading: columnLoading,
  saving: columnSaving,
  isVisible,
  col,
  filterModesParam,
  columnOrder,
  hiddenKeys,
  load: loadColumnConfig,
  save: saveColumnConfig,
  reset: resetColumnConfig
} = useColumnConfig('transport.unload.list', schema)

/** 仅后端白名单字段可排序 */
const sortableMap = computed(() => {
  const result: Record<string, boolean> = {}
  states.value.forEach((item) => {
    const def = schema.find((entry) => entry.key === item.key)
    const key = def?.prop || def?.elKey || item.key
    result[key] = item.sortable && (!def?.prop || SORTABLE_PROPS.has(def.prop))
  })
  return result
})

const tableRef = ref<InstanceType<typeof SmartTable>>()
const loading = ref(false)
const rows = ref<UnloadListRow[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const summary = ref<Partial<UnloadListSummary>>({})
const sortState = reactive<{ sortBy?: string; sortOrder?: 'asc' | 'desc' }>({
  sortBy: undefined,
  sortOrder: undefined
})

const filters = reactive<{
  keyword: string
  subStatus: number[]
  destDeptId: number | undefined
}>({
  keyword: '',
  subStatus: [],
  destDeptId: undefined
})

const deptOptions = ref<Array<{ id: number; name: string }>>([])
const vehicleTypeOptions = ref<ColumnOption[]>([])

/** 表头列筛选值：键为列 key；日期区间/数值区间/多选下拉默认空数组 */
const columnFilters = reactive<Record<string, unknown>>({})
const textModes = reactive<Record<string, TextMatchMode>>({})

const deptColumnOptions = computed<ColumnOption[]>(() =>
  deptOptions.value.map((item) => ({ label: item.name, value: item.id }))
)

const visibleColumns = computed(() => schema.filter((item) => isVisible(item.key)))

const arrive = reactive<{ visible: boolean; row: UnloadListRow | null }>({
  visible: false,
  row: null
})
const cancelArrive = reactive<{ visible: boolean; row: UnloadListRow | null }>({
  visible: false,
  row: null
})

function filterOptionsOf(def: UnloadColumn): ColumnOption[] | undefined {
  if (def.key === 'originDeptName' || def.key === 'destDeptName') return deptColumnOptions.value
  if (def.key === 'vehicleType') return vehicleTypeOptions.value
  return def.filterOptions
}

function initColumnFilters() {
  schema.forEach((item) => {
    const type = item.filterType || 'text'
    if (type === 'numberrange' || type === 'daterange' || (type === 'select' && item.selectMultiple)) {
      columnFilters[item.key] = []
    } else {
      columnFilters[item.key] = undefined
    }
  })
}

/* ------------------------------ 列渲染 ------------------------------ */

function cellText(def: UnloadColumn, row: UnloadListRow): string {
  const value = row[def.prop as keyof UnloadListRow]
  switch (def.kind) {
    case 'datetime':
      return formatDateTime(value as string | undefined)
    case 'money':
      return formatMoney(value as number | undefined)
    case 'quantity':
      return formatQuantity(value as number | undefined)
    case 'alloc':
      return allocMethodText(row.allocMethod)
    case 'fee': {
      const text = formatMoney(value as number | undefined)
      const valid = row[`${def.key}Valid` as keyof UnloadListRow]
      return valid === false ? `${text}（无效）` : text
    }
    default:
      return value === undefined || value === null || value === '' ? '—' : String(value)
  }
}

function indexMethod(index: number): number {
  return (page.value - 1) * pageSize.value + index + 1
}

function summaryMethod({ columns }: { columns: Array<{ label: string }> }) {
  return columns.map((column) => {
    if (!column.label) return ''
    if (column.label === '序号') return '合计'
    const def = schema.find((item) => item.label === column.label)
    if (!def?.summaryKey) return ''
    const value = summary.value[def.summaryKey as keyof UnloadListSummary]
    if (value === undefined || value === null) return '—'
    if (def.summaryKey === 'quantity' || def.summaryKey === 'weight' || def.summaryKey === 'volume') {
      return formatQuantity(value)
    }
    return formatMoney(value)
  })
}

/* ------------------------------ 查询 ------------------------------ */

function textValueOf(key: string): string | undefined {
  const value = columnFilters[key]
  return typeof value === 'string' && value.trim() ? value.trim() : undefined
}

function applyDateRange(params: Record<string, string>, key: string, prefix: string) {
  const value = columnFilters[key]
  if (!Array.isArray(value)) return
  const [start, end] = value as Array<string | undefined>
  if (start) params[`${prefix}Start`] = start
  if (end) params[`${prefix}End`] = end
}

function applyNumberRange(params: Record<string, string>, key: string, prefix: string) {
  const value = columnFilters[key]
  if (!Array.isArray(value)) return
  const [min, max] = value as Array<number | undefined>
  if (min !== undefined && min !== null) params[`${prefix}Min`] = String(min)
  if (max !== undefined && max !== null) params[`${prefix}Max`] = String(max)
}

const TEXT_FILTERS: Record<string, string> = {
  tripNo: 'tripNo',
  subTripNo: 'subTripNo',
  tripName: 'tripName',
  plateNo: 'plateNo',
  driverName: 'driverName',
  driverPhone: 'driverPhone',
  arriveByName: 'arriveByName',
  unloadByName: 'unloadByName',
  closeReason: 'closeReason',
  closeByName: 'closeByName',
  remark: 'remark'
}

function buildFilterParams(): Record<string, string> {
  const params: Record<string, string> = {}
  // 顶部查询条
  if (filters.keyword.trim()) params.keyword = filters.keyword.trim()
  if (filters.subStatus.length) params.subStatus = filters.subStatus.join(',')
  if (filters.destDeptId) params.destDeptId = String(filters.destDeptId)

  // 表头文本筛选：同字段以表头为准
  Object.entries(TEXT_FILTERS).forEach(([key, param]) => {
    const value = textValueOf(key)
    if (value) params[param] = value
  })

  const subStatusFilter = columnFilters.subStatus
  if (Array.isArray(subStatusFilter) && subStatusFilter.length) {
    params.subStatus = subStatusFilter.join(',')
  }
  const tripStatusFilter = columnFilters.tripStatus
  if (Array.isArray(tripStatusFilter) && tripStatusFilter.length) {
    params.tripStatus = tripStatusFilter.join(',')
  }
  const destFilter = columnFilters.destDeptName
  if (Array.isArray(destFilter) && destFilter.length) {
    params.destDeptId = destFilter.join(',')
  }
  const SELECT_FILTERS: Record<string, string> = {
    originDeptName: 'originDeptId',
    vehicleType: 'vehicleType',
    allocMethod: 'allocMethod'
  }
  Object.entries(SELECT_FILTERS).forEach(([key, param]) => {
    const value = columnFilters[key]
    if (value !== undefined && value !== null && value !== '') params[param] = String(value)
  })

  const DATE_FILTERS: Record<string, string> = {
    planDepartTime: 'planDepart',
    departTime: 'depart',
    planArriveTime: 'planArrive',
    arriveTime: 'arrive',
    unloadTime: 'unload',
    createTime: 'create',
    updateTime: 'update',
    closeTime: 'close'
  }
  Object.entries(DATE_FILTERS).forEach(([key, prefix]) => applyDateRange(params, key, prefix))

  const NUMBER_FILTERS: Record<string, string> = {
    unitCount: 'unitCount',
    quantity: 'quantity',
    weight: 'weight',
    volume: 'volume',
    totalFreight: 'totalFreight',
    totalValidFreight: 'totalValidFreight',
    grossProfit: 'grossProfit',
    totalPrepaidFreight: 'totalPrepaidFreight',
    totalCollectFreight: 'totalCollectFreight',
    totalReturnFreight: 'totalReturnFreight',
    totalMonthlyFreight: 'totalMonthlyFreight',
    vehicleLoad: 'vehicleLoad',
    vehicleVolume: 'vehicleVolume',
    arrivalTransportFee: 'arrivalTransportFee',
    arrivalUnloadFee: 'arrivalUnloadFee',
    arrivalOtherFee: 'arrivalOtherFee',
    unloadedCount: 'unloadedCount'
  }
  Object.entries(NUMBER_FILTERS).forEach(([key, prefix]) => applyNumberRange(params, key, prefix))

  const modes = filterModesParam(TEXT_FILTERS, textModes)
  if (Object.keys(modes).length) params.filterModes = JSON.stringify(modes)
  return params
}

function buildQuery(): Record<string, unknown> {
  return {
    ...buildFilterParams(),
    page: page.value,
    pageSize: pageSize.value,
    sortBy: sortState.sortBy,
    sortOrder: sortState.sortOrder
  }
}

async function loadPage() {
  loading.value = true
  try {
    const result = await getUnloadList(buildQuery())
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

function handleQuery() {
  page.value = 1
  loadPage()
}

function handleSizeChange() {
  page.value = 1
  loadPage()
}

function onColumnFilterChange() {
  page.value = 1
  loadPage()
}

function resetFilters() {
  filters.keyword = ''
  filters.subStatus = []
  filters.destDeptId = undefined
  initColumnFilters()
  Object.keys(textModes).forEach((key) => delete textModes[key])
  sortState.sortBy = undefined
  sortState.sortOrder = undefined
  tableRef.value?.getTable()?.clearSort?.()
  page.value = 1
  loadPage()
}

function handleSortChange({
  prop,
  order
}: {
  prop?: string
  order?: 'ascending' | 'descending' | null
}) {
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

/* ------------------------------ 列设置 ------------------------------ */

function onStatesUpdate(next: ColumnItemState[]) {
  states.value = next
}

async function handleColumnSave() {
  await saveColumnConfig()
  loadPage()
}

async function handleColumnReset() {
  await resetColumnConfig()
  tableRef.value?.resetColumnWidths()
  initColumnFilters()
  page.value = 1
  loadPage()
}

/* ------------------------------ 行操作 ------------------------------ */

function goTripDetail(row: UnloadListRow) {
  router.push({ path: '/transport/loading/detail', query: { id: row.tripId } })
}

function openWork(row: UnloadListRow) {
  router.push({
    path: '/transport/loading/unload',
    query: { tripId: row.tripId, destId: row.destId }
  })
}

function openArrive(row: UnloadListRow) {
  arrive.row = row
  arrive.visible = true
}

function onArriveDone() {
  ElMessage.success('已确认到站')
  loadPage()
}

function openCancelArrive(row: UnloadListRow) {
  cancelArrive.row = row
  cancelArrive.visible = true
}

onMounted(async () => {
  initColumnFilters()
  await loadColumnConfig()
  try {
    const options = await getTripOptions('dept')
    deptOptions.value = options
      .filter((item) => !!item.name)
      .map((item) => ({ id: item.id, name: item.name as string }))
  } catch {
    // 下拉失败不阻断列表
  }
  try {
    const options = await getTripOptions('vehicleType')
    vehicleTypeOptions.value = options
      .filter((item) => !!item.name)
      .map((item) => ({ label: item.name as string, value: item.name as string }))
  } catch {
    // 车辆型号下拉失败不影响其他筛选
  }
  loadPage()
})
</script>

<style scoped>
.unload-filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px 16px;
  padding-bottom: 12px;
  margin-bottom: 12px;
  border-bottom: 1px dashed var(--color-border-light);
}

.filter-item {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.filter-label {
  flex: none;
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
  white-space: nowrap;
}

.filter-input {
  width: 220px;
}

.filter-select {
  width: 150px;
}

.filter-actions {
  display: flex;
  align-items: center;
  gap: var(--spacing-sm);
  margin-left: auto;
}

.action-hint {
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
  line-height: 1.5;
}

.unload-table-wrap {
  flex: 1;
  min-width: 0;
  min-height: 0;
}

.col-head {
  display: flex;
  align-items: center;
  gap: 4px;
  min-width: 0;
}

.col-head__label {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.mono {
  font-family: var(--font-family-number);
}

.link-cell {
  font-family: var(--font-family-number);
}

.row-actions {
  display: flex;
  justify-content: flex-start;
  flex-wrap: nowrap;
  gap: 8px;
}

.row-actions :deep(.el-button) {
  flex-shrink: 0;
}

.row-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}

.table-pager {
  margin-left: 4px;
}
</style>
