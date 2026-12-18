<template>
  <div class="page-container">
    <div class="page-content">
      <div class="action-bar">
        <div class="action-left">
          <el-button
            v-if="canCreatePerm"
            type="primary"
            :icon="Van"
            :disabled="!canCreate"
            @click="openCreate"
          >
            新建派送
          </el-button>
          <el-button
            v-if="canEditPerm"
            :icon="Edit"
            :disabled="!canEdit"
            @click="openEdit"
          >
            修改派送
          </el-button>
          <el-button
            v-if="canCancelPerm"
            :icon="Close"
            :disabled="!canCancel"
            @click="handleCancel"
          >
            取消派送
          </el-button>
          <el-button
            v-if="canSignPerm"
            :icon="Select"
            :disabled="!canSign"
            @click="openSign"
          >
            签收
          </el-button>
          <span v-if="!selection.length" class="list-hint">请先勾选派送运单</span>
          <span v-else-if="hintWarn" class="list-hint list-hint--warn">
            <el-icon><Warning /></el-icon>
            {{ hintText }}
          </span>
          <span v-else class="list-hint">{{ hintText }}</span>
        </div>

        <div class="action-right">
          <el-button class="tool-reset" @click="resetFilters">重置</el-button>

          <ExportActions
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

      <div class="dispatch-table-wrap">
        <smart-table
          :selectable="isRowSelectable"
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
          persist-key="delivery:dispatch"
          :column-order="columnOrder"
          :column-hidden="hiddenKeys"
          :column-sortable="sortableMap"
          :row-class-name="rowClassName"
          class="dispatch-table"
          :empty-text="emptyText"
          @sort-change="handleSortChange"
          @selection-change="handleSelectionChange"
        >
          <el-table-column type="index" label="序号" width="60" align="center" fixed="left" :index="indexMethod" />

          <el-table-column
            v-for="def in visibleColumns"
            :key="def.key"
            :prop="def.prop"
            :label="def.label"
            :width="def.width"
            :min-width="def.width ? undefined : 120"
            :align="def.align"
            :fixed="def.key === 'waybillNo' ? 'left' : undefined"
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
                  :options="def.filterOptions"
                  @update:mode="(mode: TextMatchMode) => (textModes[def.key] = mode)"
                  @change="onFilterChange(def)"
                />
              </div>
            </template>
            <template #default="{ row }">
              <el-link
                v-if="def.key === 'waybillNo'"
                type="primary"
                underline="never"
                @click="goWaybillDetail(row)"
              >{{ row.waybillNo }}</el-link>
              <el-tag
                v-else-if="def.key === 'status'"
                :type="row.status === 130 ? 'info' : 'warning'"
                effect="light"
                size="small"
              >{{ statusText(row.status) }}</el-tag>
              <el-tag
                v-else-if="def.key === 'dispatchStatus'"
                :type="dispatchStatusTag(row.dispatchStatus)"
                effect="plain"
                size="small"
              >{{ dictText(DISPATCH_STATUS_OPTIONS, row.dispatchStatus) }}</el-tag>
              <span v-else-if="def.key === 'payMethod'">{{ dictText(PAY_METHOD_OPTIONS, row.payMethod) }}</span>
              <span v-else-if="def.key === 'deliveryType'">{{ dictText(DELIVERY_TYPE_OPTIONS, row.deliveryType) }}</span>
              <span v-else-if="def.key === 'needReceipt'">{{ yesNoText(row.needReceipt) }}</span>
              <span v-else-if="def.key === 'waitNotice'">{{ yesNoText(row.waitNotice) }}</span>
              <span v-else-if="MONEY_KEYS.has(def.key)">{{ formatMoney(row[def.key]) }}</span>
              <span v-else-if="NUMBER_KEYS.has(def.key)">{{ formatQuantity(row[def.key]) }}</span>
              <span v-else-if="DATE_KEYS.has(def.key)">{{ formatDateTime(row[def.key]) }}</span>
              <span v-else-if="SIGNED_KEYS.has(def.key) && row.status === 130">
                {{ row[def.key] ? formatDateTime(row[def.key]) : '—' }}
              </span>
              <span v-else-if="SIGNED_KEYS.has(def.key)">{{ cellText(row[def.key]) }}</span>
              <span v-else>{{ cellText(row[def.key]) }}</span>
            </template>
          </el-table-column>
        </smart-table>
      </div>
    </div>

    <dispatch-form-drawer
      v-model="formVisible"
      :mode="formMode"
      :dispatch-id="editingDispatchId"
      :rows="formRows"
      @done="handleFormDone"
    />

    <dispatch-sign-drawer v-model="signVisible" :rows="selection" @done="handleSignDone" />
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Close, Edit, Select, Van, Warning } from '@element-plus/icons-vue'
import SmartTable from '@/components/base/SmartTable.vue'
import ColumnFilter from '@/components/base/ColumnFilter.vue'
import ColumnSettingTrigger from '@/components/base/ColumnSettingTrigger.vue'
import ExportActions from '@/components/base/ExportActions.vue'
import type { ColumnDef, ColumnItemState } from '@/composables/useColumnConfig'
import { useColumnConfig } from '@/composables/useColumnConfig'
import type { TextMatchMode } from '@/utils/textFilter'
import {
  PAY_METHOD_OPTIONS,
  dictText,
  formatDateTime,
  formatMoney,
  formatQuantity,
  statusText
} from '@/utils/operationDict'
import { getDispatchWaybillPage, removeDispatchItems, exportDispatchList } from '@/api/delivery'
import { downloadCsv, exportStamp } from '@/utils/download'
import type { DispatchWaybillRecord } from '@/types/delivery'
import { useUserStore } from '@/stores/user'
import DispatchFormDrawer from './components/DispatchFormDrawer.vue'
import DispatchSignDrawer from './components/DispatchSignDrawer.vue'

defineOptions({ name: 'DeliveryDispatch' })

interface DispatchColumn extends ColumnDef {
  numeric?: 'number' | 'money'
  defaultHidden?: boolean
}

const router = useRouter()
const userStore = useUserStore()

const canCreatePerm = computed(() => userStore.hasPerm('delivery:dispatch:add'))
const canEditPerm = computed(() => userStore.hasPerm('delivery:dispatch:edit'))
const canCancelPerm = computed(() => userStore.hasPerm('delivery:dispatch:cancel'))
const canSignPerm = computed(() => userStore.hasPerm('delivery:dispatch:sign'))

const MONEY_KEYS = new Set(['collectFee', 'codAmount', 'dispatchFee', 'dispatchOtherFee', 'freightFee', 'deliveryFee', 'pickupFee', 'otherFee'])
const NUMBER_KEYS = new Set(['quantity', 'weight', 'volume'])
const DATE_KEYS = new Set(['arriveTime', 'createTime', 'updateTime'])
const SIGNED_KEYS = new Set(['signTime'])

const STATUS_OPTIONS = [
  { label: '到站待送', value: 110 },
  { label: '已签收', value: 130 }
]
const DISPATCH_STATUS_OPTIONS = [
  { label: '待派送', value: 0 },
  { label: '派送中', value: 2 },
  { label: '派送完成', value: 3 }
]
const DELIVERY_TYPE_OPTIONS = [
  { label: '专车配送', value: 1 },
  { label: '拼车配送', value: 2 }
]
const YES_NO_OPTIONS = [
  { label: '是', value: 1 },
  { label: '否', value: 0 }
]

/** 默认列：与 luohuo 派送页对齐，去掉送货方式（本列表恒为送货）与任务号 */
const schema = reactive<DispatchColumn[]>([
  { key: 'waybillNo', label: '运单号', prop: 'waybillNo', width: 170, filterType: 'text', filterMode: 'multi', locked: true },
  { key: 'status', label: '运单状态', prop: 'status', width: 110, filterType: 'select', selectMultiple: true, filterOptions: STATUS_OPTIONS, sortable: false },
  { key: 'relatedNo', label: '关联单号', prop: 'relatedNo', width: 150, filterType: 'text', filterMode: 'multi' },
  { key: 'customerName', label: '客户名称', prop: 'customerName', width: 160, filterType: 'text', filterMode: 'multi' },
  { key: 'arriveTime', label: '到站时间', prop: 'arriveTime', width: 170, filterType: 'daterange', sortable: false },
  { key: 'payMethod', label: '支付方式', prop: 'payMethod', width: 110, filterType: 'select', selectMultiple: true, filterOptions: PAY_METHOD_OPTIONS },
  { key: 'deliveryType', label: '送货类型', prop: 'deliveryType', width: 110, filterType: 'select', selectMultiple: true, filterOptions: DELIVERY_TYPE_OPTIONS },
  { key: 'deliveryVehicleType', label: '送货车型', prop: 'deliveryVehicleType', width: 120, filterType: 'text', filterMode: 'multi' },
  { key: 'receiverName', label: '收货人', prop: 'receiverName', width: 110, filterType: 'text', filterMode: 'multi' },
  { key: 'receiverPhone', label: '收货电话', prop: 'receiverPhone', width: 130, filterType: 'text', filterMode: 'multi' },
  { key: 'receiverAddress', label: '收货地址', prop: 'receiverAddress', width: 220, filterType: 'text', filterMode: 'multi' },
  { key: 'goodsName', label: '货物名称', prop: 'goodsName', width: 160, filterType: 'text', filterMode: 'multi' },
  { key: 'quantity', label: '数量', prop: 'quantity', width: 90, filterType: 'numberrange', numeric: 'number', align: 'right' },
  { key: 'weight', label: '重量(kg)', prop: 'weight', width: 100, filterType: 'numberrange', numeric: 'number', align: 'right' },
  { key: 'volume', label: '体积(m³)', prop: 'volume', width: 100, filterType: 'numberrange', numeric: 'number', align: 'right' },
  { key: 'collectFee', label: '到付运费', prop: 'collectFee', width: 120, filterType: 'numberrange', numeric: 'money', align: 'right' },
  { key: 'codAmount', label: '代收货款', prop: 'codAmount', width: 120, filterType: 'numberrange', numeric: 'money', align: 'right' },
  // 派送费/派送其他费取自运单费用明细（biz_waybill_fee），不在本表筛选/合计/排序
  { key: 'dispatchFee', label: '派送费', prop: 'dispatchFee', width: 120, filterType: 'none', sortable: false, align: 'right' },
  { key: 'dispatchOtherFee', label: '派送其他费', prop: 'dispatchOtherFee', width: 120, filterType: 'none', sortable: false, align: 'right' },
  { key: 'needReceipt', label: '回单', prop: 'needReceipt', width: 90, filterType: 'select', selectMultiple: true, filterOptions: YES_NO_OPTIONS },
  { key: 'waitNotice', label: '等通知', prop: 'waitNotice', width: 100, filterType: 'select', selectMultiple: true, filterOptions: YES_NO_OPTIONS },
  { key: 'signName', label: '签收人', prop: 'signName', width: 100, filterType: 'none', sortable: false, defaultHidden: true },
  { key: 'signTime', label: '签收时间', prop: 'signTime', width: 170, filterType: 'daterange', sortable: false, defaultHidden: true },
  { key: 'freightFee', label: '运费', prop: 'freightFee', width: 110, filterType: 'numberrange', numeric: 'money', align: 'right', defaultHidden: true },
  { key: 'deliveryFee', label: '送货费', prop: 'deliveryFee', width: 110, filterType: 'numberrange', numeric: 'money', align: 'right', defaultHidden: true },
  { key: 'pickupFee', label: '提货费', prop: 'pickupFee', width: 110, filterType: 'numberrange', numeric: 'money', align: 'right', defaultHidden: true },
  { key: 'otherFee', label: '其他费', prop: 'otherFee', width: 110, filterType: 'numberrange', numeric: 'money', align: 'right', defaultHidden: true },
  { key: 'destName', label: '目的地', prop: 'destName', width: 180, filterType: 'text', filterMode: 'multi', defaultHidden: true },
  { key: 'dispatchStatus', label: '派送状态', prop: 'dispatchStatus', width: 110, filterType: 'select', selectMultiple: true, filterOptions: DISPATCH_STATUS_OPTIONS, sortable: false, defaultHidden: true },
  { key: 'vehicleNo', label: '配送车辆', prop: 'vehicleNo', width: 120, filterType: 'none', sortable: false, defaultHidden: true },
  { key: 'driverName', label: '配送司机', prop: 'driverName', width: 110, filterType: 'none', sortable: false, defaultHidden: true },
  { key: 'driverPhone', label: '司机电话', prop: 'driverPhone', width: 130, filterType: 'none', sortable: false, defaultHidden: true },
  { key: 'deliveryRemark', label: '送货备注', prop: 'deliveryRemark', width: 160, filterType: 'text', filterMode: 'multi', defaultHidden: true },
  { key: 'createTime', label: '创建时间', prop: 'createTime', width: 170, filterType: 'daterange', defaultHidden: true },
  { key: 'updateTime', label: '最后修改时间', prop: 'updateTime', width: 170, filterType: 'daterange', defaultHidden: true }
])

const {
  states,
  loading: columnLoading,
  saving: columnSaving,
  col,
  isVisible,
  columnOrder,
  hiddenKeys,
  sortableMap,
  filterModesParam,
  load: loadColumnConfig,
  save: saveColumnConfig,
  reset: resetColumnConfig
} = useColumnConfig('delivery:dispatch', schema)

const tableRef = ref<InstanceType<typeof SmartTable>>()
const loading = ref(false)
const rows = ref<DispatchWaybillRecord[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const summary = ref<Record<string, number>>({})
const sortState = reactive<{ sortBy?: string; sortOrder?: 'asc' | 'desc' }>({
  sortBy: undefined,
  sortOrder: undefined
})

const filters = reactive<Record<string, any>>({})
const textModes = reactive<Record<string, TextMatchMode>>({})

const emptyText = computed(() => (loading.value ? ' ' : '暂无匹配的派送运单'))
const visibleColumns = computed(() => schema.filter((item) => isVisible(item.key)))

function cellText(value: unknown) {
  if (value === null || value === undefined || value === '') return '—'
  return value
}

function yesNoText(value?: number) {
  if (value === null || value === undefined) return '—'
  return value === 1 ? '是' : '否'
}

function dispatchStatusTag(value?: number) {
  if (value === 2) return 'warning'
  return 'info'
}

function initFilters() {
  schema.forEach((item) => {
    if (item.filterType === 'numberrange' || item.filterType === 'daterange') {
      filters[item.key] = []
    } else if (item.filterType === 'select' && item.selectMultiple) {
      filters[item.key] = []
    } else {
      filters[item.key] = undefined
    }
  })
}

function buildFilterModes(): string | undefined {
  const keyMap: Record<string, string> = {}
  schema.forEach((item) => {
    if (item.filterType === 'text' && item.filterMode === 'multi') {
      keyMap[item.key] = item.key
    }
  })
  const modes = filterModesParam(keyMap, textModes)
  return Object.keys(modes).length ? JSON.stringify(modes) : undefined
}

/** 列筛选 → 后端 f_ 参数；空值不传 */
function buildFilterParams(): Record<string, string> {
  const params: Record<string, string> = {}
  schema.forEach((item) => {
    if (!isVisible(item.key)) return
    const value = filters[item.key]
    if (item.filterType === 'numberrange') {
      const [min, max] = Array.isArray(value) ? value : []
      if ((min !== undefined && min !== null && min !== '') || (max !== undefined && max !== null && max !== '')) {
        params[`f_${item.key}`] = `${min ?? ''}~${max ?? ''}`
      }
      return
    }
    if (item.filterType === 'daterange') {
      const [start, end] = Array.isArray(value) ? value : []
      if (start || end) params[`f_${item.key}`] = `${start || ''}~${end || ''}`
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
  const modes = buildFilterModes()
  if (modes) params.filterModes = modes
  return params
}

function indexMethod(index: number): number {
  return (page.value - 1) * pageSize.value + index + 1
}

async function loadPage() {
  loading.value = true
  try {
    const result = await getDispatchWaybillPage({
      ...buildFilterParams(),
      page: page.value,
      pageSize: pageSize.value,
      sortBy: sortState.sortBy,
      sortOrder: sortState.sortOrder
    })
    rows.value = result.data || []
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

function onFilterChange(def: DispatchColumn) {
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
  return columns.map((column) => {
    if (!column.label) return ''
    if (column.label === '序号') return `合计（共 ${total.value} 条）`
    const def = schema.find((item) => item.label === column.label)
    if (!def?.numeric || !isVisible(def.key)) return ''
    const value = summary.value[def.key]
    if (value === undefined || value === null) return '—'
    return def.numeric === 'money' ? formatMoney(value) : formatQuantity(value)
  })
}

/* ---------- 选择与按钮可用性 ---------- */
const selection = ref<DispatchWaybillRecord[]>([])
const exporting = ref(false)
/** 勾选运单 ID（row-key = id），跨页保留 */
const selectedIds = computed(() => selection.value.map((row) => row.id))

/** 导出：不传 ids = 当前筛选全量；传 ids = 仅勾选运单 */
async function handleExport(ids?: number[]) {
  if (exporting.value) return
  exporting.value = true
  try {
    const params: Record<string, unknown> = {
      ...buildFilterParams(),
      sortBy: sortState.sortBy,
      sortOrder: sortState.sortOrder
    }
    if (ids && ids.length) params.ids = ids.join(',')
    const blob = await exportDispatchList(params)
    downloadCsv(blob, `货物派送_${exportStamp()}.csv`)
  } catch (error) {
    const message = (error as { message?: string })?.message
    if (message) ElMessage.error(message)
  } finally {
    exporting.value = false
  }
}

function isRowSelectable(row: DispatchWaybillRecord) {
  return row.status !== 130
}

function handleSelectionChange(list: DispatchWaybillRecord[]) {
  selection.value = list || []
}

function clearSelection() {
  selection.value = []
  tableRef.value?.getTable()?.clearSelection()
}

const allWaiting = computed(
  () => selection.value.length > 0 && selection.value.every((row) => row.status === 110 && row.dispatchStatus === 0)
)
const allShipping = computed(
  () => selection.value.length > 0 && selection.value.every((row) => row.status === 110 && row.dispatchStatus === 2)
)
const sameDispatch = computed(() => {
  if (!selection.value.length) return false
  const first = selection.value[0]?.dispatchId
  return !!first && selection.value.every((row) => row.dispatchId === first)
})
const sameReceiver = computed(() => {
  if (!selection.value.length) return false
  const first = selection.value[0]
  return selection.value.every(
    (row) => row.receiverName === first.receiverName && row.receiverPhone === first.receiverPhone
  )
})

const canCreate = computed(() => allWaiting.value)
const canEdit = computed(() => allShipping.value && sameDispatch.value)
const canCancel = computed(() => allShipping.value && sameDispatch.value)
const canSign = computed(() => allShipping.value && sameDispatch.value && sameReceiver.value)

const hintWarn = computed(() => {
  if (!selection.value.length) return false
  if (!allWaiting.value && !allShipping.value) return true
  return allShipping.value && !sameDispatch.value
})

const hintText = computed(() => {
  if (!selection.value.length) return ''
  if (!allWaiting.value && !allShipping.value) {
    return '所选运单的派送状态不一致，请选择同一状态的运单'
  }
  if (allShipping.value && !sameDispatch.value) {
    return '修改/取消/签收需选择同一派送任务的运单'
  }
  const fee = selection.value.reduce((sum, row) => sum + Number(row.dispatchFee || 0), 0)
  const otherFee = selection.value.reduce((sum, row) => sum + Number(row.dispatchOtherFee || 0), 0)
  return `已选 ${selection.value.length} 条 · 派送费 ${formatMoney(fee)} · 派送其他费 ${formatMoney(otherFee)}`
})

/* ---------- 新建 / 修改 / 取消 / 签收 ---------- */
const formVisible = ref(false)
const formMode = ref<'create' | 'edit'>('create')
const editingDispatchId = ref<number | undefined>()
const formRows = ref<DispatchWaybillRecord[]>([])

function openCreate() {
  if (!canCreate.value) return
  formMode.value = 'create'
  editingDispatchId.value = undefined
  formRows.value = [...selection.value]
  formVisible.value = true
}

function openEdit() {
  if (!canEdit.value) return
  formMode.value = 'edit'
  editingDispatchId.value = selection.value[0]?.dispatchId
  formRows.value = []
  formVisible.value = true
}

function handleFormDone() {
  clearSelection()
  loadPage()
}

async function handleCancel() {
  if (!canCancel.value) return
  const dispatchId = selection.value[0]?.dispatchId
  if (!dispatchId) return
  try {
    await ElMessageBox.confirm(
      `将选中的 ${selection.value.length} 条运单移出该派送任务：运单回到「待派送」，派送费与送货登记信息清零。是否继续？`,
      '取消派送确认',
      { type: 'warning', confirmButtonText: '确认取消派送', cancelButtonText: '返回' }
    )
  } catch {
    return
  }
  try {
    await removeDispatchItems(dispatchId, {
      waybillIds: selection.value.map((row) => row.id)
    })
    ElMessage.success('已取消派送，运单回到待派送')
    clearSelection()
    await loadPage()
  } catch {
    await loadPage()
  }
}

const signVisible = ref(false)

function openSign() {
  if (!canSign.value) return
  signVisible.value = true
}

function handleSignDone() {
  clearSelection()
  loadPage()
}

function rowClassName({ row }: { row: DispatchWaybillRecord }) {
  return row.status === 130 ? 'is-signed-row' : ''
}

function goWaybillDetail(row: DispatchWaybillRecord) {
  router.push(`/operation/waybill/${row.id}`)
}

/* ---------- 统一列设置 ---------- */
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

onMounted(() => {
  initFilters()
  // 列配置不阻塞列表首屏
  void loadColumnConfig()
  loadPage()
})

onBeforeUnmount(() => {
  if (textTimer) clearTimeout(textTimer)
})
</script>

<style scoped>
.list-hint {
  color: var(--color-text-secondary);
  font-size: 12px;
}

.list-hint--warn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--color-danger);
}

.dispatch-table-wrap {
  flex: 1;
  min-height: 0;
}

.dispatch-table :deep(.el-table__header th) {
  height: 61px;
  padding: 2px 0;
}

.dispatch-table :deep(.el-table__header th .cell) {
  overflow: visible;
  line-height: 1.4;
}

.dispatch-table :deep(.el-table__body td) {
  height: 42px;
  padding: 0;
}

.dispatch-table :deep(.el-table__footer-wrapper) {
  position: sticky;
  bottom: 0;
  z-index: 2;
}

.dispatch-table :deep(.el-table__footer td) {
  height: 36px;
  background: var(--color-bg-subtle);
}

.dispatch-table :deep(.is-signed-row) {
  color: var(--color-text-secondary);
  background: var(--color-bg-subtle);
}

.col-head {
  display: flex;
  flex-direction: column;
  gap: 4px;
  align-items: stretch;
}

.col-head__label {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  font-weight: var(--font-weight-medium);
}

.col-head :deep(.el-date-editor) {
  width: 100%;
}
</style>
