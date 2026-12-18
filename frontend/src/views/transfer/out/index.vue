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
            新建转出
          </el-button>
          <el-button
            v-if="canEditPerm"
            :icon="Edit"
            :disabled="!canEdit"
            @click="openEdit"
          >
            修改转出
          </el-button>
          <el-button
            v-if="canCancelPerm"
            :icon="Close"
            :disabled="!canCancel"
            @click="handleCancel"
          >
            取消转出
          </el-button>
          <el-button
            v-if="canSignPerm"
            :icon="Select"
            :disabled="!canSign"
            @click="openSign"
          >
            签收
          </el-button>
          <span v-if="!selection.length" class="list-hint">请先勾选转出运单</span>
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

      <div class="transfer-table-wrap">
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
          persist-key="transfer:out"
          :column-order="columnOrder"
          :column-hidden="hiddenKeys"
          :column-sortable="sortableMap"
          :row-class-name="rowClassName"
          class="transfer-table"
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
                :type="row.status === 130 ? 'success' : 'warning'"
                effect="light"
                size="small"
              >{{ statusText(row.status) }}</el-tag>
              <el-tag
                v-else-if="def.key === 'transferStatus'"
                :type="transferStatusTag(row.transferStatus)"
                effect="plain"
                size="small"
              >{{ dictText(TRANSFER_STATUS_OPTIONS, row.transferStatus) }}</el-tag>
              <span v-else-if="def.key === 'deliveryMethod'">{{ dictText(DELIVERY_METHOD_OPTIONS, row.deliveryMethod) }}</span>
              <span v-else-if="def.key === 'transferTotal'">{{ formatMoney(transferTotalOf(row)) }}</span>
              <span v-else-if="MONEY_KEYS.has(def.key)">{{ formatMoney(row[def.key]) }}</span>
              <span v-else-if="NUMBER_KEYS.has(def.key)">{{ formatQuantity(row[def.key]) }}</span>
              <span v-else-if="DATE_KEYS.has(def.key)">{{ formatDateTime(row[def.key]) }}</span>
              <span v-else>{{ cellText(row[def.key]) }}</span>
            </template>
          </el-table-column>
        </smart-table>
      </div>
    </div>

    <transfer-out-form-drawer
      v-model="formVisible"
      :mode="formMode"
      :rows="formRows"
      :waybill-ids="editingWaybillIds"
      :skipped="skippedRows"
      @done="handleFormDone"
    />

    <transfer-out-sign-drawer v-model="signVisible" :rows="selection" @done="handleSignDone" />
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
  DELIVERY_METHOD_OPTIONS,
  dictText,
  formatDateTime,
  formatMoney,
  formatQuantity,
  statusText
} from '@/utils/operationDict'
import { cancelTransferOut, getTransferOutPage, exportTransferOutList } from '@/api/transferOut'
import { downloadCsv, exportStamp } from '@/utils/download'
import type { TransferOutWaybillRecord } from '@/types/transferOut'
import { useUserStore } from '@/stores/user'
import TransferOutFormDrawer from './components/TransferOutFormDrawer.vue'
import TransferOutSignDrawer from './components/TransferOutSignDrawer.vue'

defineOptions({ name: 'TransferOut' })

interface TransferColumn extends ColumnDef {
  numeric?: 'number' | 'money'
  defaultHidden?: boolean
}

const router = useRouter()
const userStore = useUserStore()

const canCreatePerm = computed(() => userStore.hasPerm('transfer:out:add'))
const canEditPerm = computed(() => userStore.hasPerm('transfer:out:edit'))
const canCancelPerm = computed(() => userStore.hasPerm('transfer:out:cancel'))
const canSignPerm = computed(() => userStore.hasPerm('transfer:out:sign'))

const MONEY_KEYS = new Set(['transferFee', 'transferDeliveryFee', 'freightFee', 'deliveryFee', 'pickupFee', 'otherFee', 'collectFee', 'codAmount'])
const NUMBER_KEYS = new Set(['quantity', 'weight', 'volume'])
const DATE_KEYS = new Set(['arriveTime', 'transferTime', 'signTime', 'createTime', 'updateTime'])

const STATUS_OPTIONS = [
  { label: '到站待转', value: 120 },
  { label: '已签收', value: 130 }
]
const TRANSFER_STATUS_OPTIONS = [
  { label: '待转出', value: 0 },
  { label: '已转出', value: 2 },
  { label: '已签收', value: 3 }
]

/** 默认列：按设计 §5 列表列与默认显隐 */
const schema = reactive<TransferColumn[]>([
  { key: 'waybillNo', label: '运单号', prop: 'waybillNo', width: 170, filterType: 'text', filterMode: 'multi', locked: true },
  { key: 'transferStatus', label: '外转状态', prop: 'transferStatus', width: 110, filterType: 'select', selectMultiple: true, filterOptions: TRANSFER_STATUS_OPTIONS },
  { key: 'status', label: '运单状态', prop: 'status', width: 110, filterType: 'select', selectMultiple: true, filterOptions: STATUS_OPTIONS, sortable: false, defaultHidden: true },
  { key: 'customerName', label: '客户名称', prop: 'customerName', width: 160, filterType: 'text', filterMode: 'multi' },
  { key: 'receiverName', label: '收货人', prop: 'receiverName', width: 110, filterType: 'text', filterMode: 'multi' },
  { key: 'receiverPhone', label: '收货电话', prop: 'receiverPhone', width: 130, filterType: 'text', filterMode: 'multi' },
  { key: 'receiverAddress', label: '收货地址', prop: 'receiverAddress', width: 220, filterType: 'text', filterMode: 'multi' },
  { key: 'routeName', label: '路由', prop: 'routeName', width: 180, filterType: 'text', filterMode: 'multi', defaultHidden: true },
  { key: 'destName', label: '目的网点', prop: 'destName', width: 160, filterType: 'text', filterMode: 'multi' },
  { key: 'goodsName', label: '货物名称', prop: 'goodsName', width: 160, filterType: 'text', filterMode: 'multi', defaultHidden: true },
  { key: 'quantity', label: '数量', prop: 'quantity', width: 90, filterType: 'numberrange', numeric: 'number', align: 'right', defaultHidden: true },
  { key: 'weight', label: '重量(kg)', prop: 'weight', width: 100, filterType: 'numberrange', numeric: 'number', align: 'right', defaultHidden: true },
  { key: 'volume', label: '体积(m³)', prop: 'volume', width: 100, filterType: 'numberrange', numeric: 'number', align: 'right', defaultHidden: true },
  { key: 'carrierName', label: '承运商', prop: 'carrierName', width: 150, filterType: 'text', filterMode: 'multi' },
  { key: 'carrierContact', label: '联系人', prop: 'carrierContact', width: 110, filterType: 'text', filterMode: 'multi' },
  { key: 'carrierPhone', label: '联系电话', prop: 'carrierPhone', width: 130, filterType: 'text', filterMode: 'multi' },
  { key: 'transferNo', label: '外转单号', prop: 'transferNo', width: 150, filterType: 'text', filterMode: 'multi' },
  // 外转费/外转送货费取自运单费用明细（biz_waybill_fee），不在本表筛选/排序
  { key: 'transferFee', label: '外转费', prop: 'transferFee', width: 110, filterType: 'none', sortable: false, align: 'right', numeric: 'money' },
  { key: 'transferDeliveryFee', label: '外转送货费', prop: 'transferDeliveryFee', width: 120, filterType: 'none', sortable: false, align: 'right', numeric: 'money' },
  { key: 'transferTotal', label: '费用合计', prop: 'transferTotal', width: 120, filterType: 'none', sortable: false, align: 'right', numeric: 'money' },
  { key: 'transferTime', label: '转出时间', prop: 'transferTime', width: 170, filterType: 'daterange', sortable: false },
  { key: 'signName', label: '签收人', prop: 'signName', width: 100, filterType: 'text', filterMode: 'multi' },
  { key: 'signTime', label: '签收时间', prop: 'signTime', width: 170, filterType: 'daterange', sortable: false },
  { key: 'transferRemark', label: '转出备注', prop: 'transferRemark', width: 160, filterType: 'text', filterMode: 'multi', defaultHidden: true },
  { key: 'arriveTime', label: '到站时间', prop: 'arriveTime', width: 170, filterType: 'daterange', sortable: false },
  { key: 'createTime', label: '开单时间', prop: 'createTime', width: 170, filterType: 'daterange' },
  { key: 'updateTime', label: '最后修改时间', prop: 'updateTime', width: 170, filterType: 'daterange', defaultHidden: true },
  { key: 'deliveryMethod', label: '送货方式', prop: 'deliveryMethod', width: 110, filterType: 'select', selectMultiple: true, filterOptions: DELIVERY_METHOD_OPTIONS, defaultHidden: true }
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
} = useColumnConfig('transfer:out', schema)

const tableRef = ref<InstanceType<typeof SmartTable>>()
const loading = ref(false)
const rows = ref<TransferOutWaybillRecord[]>([])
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

const emptyText = computed(() => (loading.value ? ' ' : '暂无匹配的外转运单'))
const visibleColumns = computed(() => schema.filter((item) => isVisible(item.key)))

function cellText(value: unknown) {
  if (value === null || value === undefined || value === '') return '—'
  return value
}

function transferTotalOf(row: TransferOutWaybillRecord) {
  return Number(row.transferFee || 0) + Number(row.transferDeliveryFee || 0)
}

function transferStatusTag(value?: number) {
  if (value === 3) return 'success'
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
    const result = await getTransferOutPage({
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

let timer: ReturnType<typeof setTimeout> | undefined

function onFilterChange(def: TransferColumn) {
  if (def.filterType === 'text') {
    if (timer) clearTimeout(timer)
    timer = setTimeout(() => {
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
const selection = ref<TransferOutWaybillRecord[]>([])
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
    const blob = await exportTransferOutList(params)
    downloadCsv(blob, `货物转出_${exportStamp()}.csv`)
  } catch (error) {
    const message = (error as { message?: string })?.message
    if (message) ElMessage.error(message)
  } finally {
    exporting.value = false
  }
}

function handleSelectionChange(list: TransferOutWaybillRecord[]) {
  selection.value = list || []
}

function clearSelection() {
  selection.value = []
  tableRef.value?.getTable()?.clearSelection()
}

const allWaitTransfer = computed(() => selection.value.length > 0 && selection.value.every((row) => row.status === 120))
const allTransferred = computed(
  () => selection.value.length > 0 && selection.value.every((row) => row.status === 120 && row.transferStatus === 2)
)
const sameReceiver = computed(() => {
  if (!selection.value.length) return false
  const first = selection.value[0]
  return selection.value.every(
    (row) => row.receiverName === first.receiverName && row.receiverPhone === first.receiverPhone
  )
})
const skippedSelected = computed(
  () => selection.value.filter((row) => row.transferStatus === 2 || row.transferStatus === 3)
)

const canCreate = computed(() => allWaitTransfer.value)
const canEdit = computed(() => allTransferred.value)
const canCancel = computed(() => allTransferred.value)
const canSign = computed(() => allTransferred.value && sameReceiver.value)

const hintWarn = computed(() => {
  if (!selection.value.length) return false
  if (!allWaitTransfer.value) return true
  return skippedSelected.value.length > 0
})

const hintText = computed(() => {
  if (!selection.value.length) return ''
  if (!allWaitTransfer.value) {
    return '所选运单状态不一致，请选择到站待转的运单'
  }
  if (skippedSelected.value.length) {
    return `已选 ${selection.value.length} 条 · 其中 ${skippedSelected.value.length} 条已有有效外转记录，提交时自动跳过`
  }
  const fee = selection.value.reduce((sum, row) => sum + Number(row.transferFee || 0), 0)
  const delivery = selection.value.reduce((sum, row) => sum + Number(row.transferDeliveryFee || 0), 0)
  return `已选 ${selection.value.length} 条 · 外转费 ${formatMoney(fee)} · 外转送货费 ${formatMoney(delivery)}`
})

/* ---------- 新建 / 修改 / 取消 / 签收 ---------- */
const formVisible = ref(false)
const formMode = ref<'create' | 'edit'>('create')
const formRows = ref<TransferOutWaybillRecord[]>([])
const skippedRows = ref<TransferOutWaybillRecord[]>([])
const editingWaybillIds = ref<number[]>([])

function openCreate() {
  if (!canCreate.value) return
  formMode.value = 'create'
  formRows.value = selection.value.filter((row) => row.transferStatus !== 2 && row.transferStatus !== 3)
  skippedRows.value = [...skippedSelected.value]
  editingWaybillIds.value = selection.value.map((row) => row.id)
  formVisible.value = true
}

function openEdit() {
  if (!canEdit.value) return
  formMode.value = 'edit'
  formRows.value = []
  skippedRows.value = []
  editingWaybillIds.value = selection.value.map((row) => row.id)
  formVisible.value = true
}

function handleFormDone() {
  clearSelection()
  loadPage()
}

async function handleCancel() {
  if (!canCancel.value) return
  try {
    await ElMessageBox.confirm(
      `将选中的 ${selection.value.length} 条运单取消外转：运单回到「到站待转」，外转费用作废，记录保留痕迹。是否继续？`,
      '取消转出确认',
      { type: 'warning', confirmButtonText: '确认取消转出', cancelButtonText: '返回' }
    )
  } catch {
    return
  }
  try {
    const result = await cancelTransferOut({ waybillIds: selection.value.map((row) => row.id) })
    ElMessage.success(`已取消转出，共 ${result.successCount} 票`)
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

function rowClassName({ row }: { row: TransferOutWaybillRecord }) {
  return row.status === 130 ? 'is-signed-row' : ''
}

function goWaybillDetail(row: TransferOutWaybillRecord) {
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
  if (timer) clearTimeout(timer)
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

.transfer-table-wrap {
  flex: 1;
  min-height: 0;
}

.transfer-table :deep(.el-table__header th) {
  height: 61px;
  padding: 2px 0;
}

.transfer-table :deep(.el-table__header th .cell) {
  overflow: visible;
  line-height: 1.4;
}

.transfer-table :deep(.el-table__body td) {
  height: 42px;
  padding: 0;
}

.transfer-table :deep(.el-table__footer-wrapper) {
  position: sticky;
  bottom: 0;
  z-index: 2;
}

.transfer-table :deep(.el-table__footer td) {
  height: 36px;
  background: var(--color-bg-subtle);
}

.transfer-table :deep(.is-signed-row) {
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
