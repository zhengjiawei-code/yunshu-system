<template>
  <div class="page-container">
    <div class="page-content">
      <div class="action-bar">
        <div class="action-left">
          <el-button
            v-if="canConfirmPerm"
            type="primary"
            :icon="ShoppingCart"
            :disabled="!canPickup"
            @click="drawerVisible = true"
          >
            提货
          </el-button>
          <el-button
            v-if="canToDispatchPerm"
            :icon="Van"
            :disabled="!canToDispatch"
            :loading="toDispatchLoading"
            @click="handleToDispatch"
          >
            自提改送货
          </el-button>
          <span v-if="!selection.length" class="list-hint">请先勾选待提货运单</span>
          <span v-else-if="mismatch" class="list-hint list-hint--warn">
            <el-icon><Warning /></el-icon>
            所选运单的收货人不一致，请选择同一收货人的运单
          </span>
          <span v-else class="list-hint">
            已选 {{ selection.length }} 条 · 收货人：<b>{{ selection[0]?.receiverName }}</b>
          </span>
        </div>

        <div class="action-right">
          <el-button class="tool-reset" @click="resetFilters">重置</el-button>
          <ExportActions
            :selected-count="selection.length"
            :exporting="exportSubmitting"
            @export-all="handleExport()"
            @export-selected="handleExport(selection.map((row) => row.id))"
          />

          <el-popover v-if="exportTasks.length" placement="bottom-end" :width="420" trigger="click">
            <template #reference>
              <el-badge :value="activeExportCount" :hidden="!activeExportCount" :max="9">
                <el-button :icon="Tickets" aria-label="导出任务" />
              </el-badge>
            </template>
            <div class="export-panel">
              <div class="export-panel__head">导出任务</div>
              <div v-for="task in exportTasks" :key="task.id" class="export-task">
                <div class="export-task__main">
                  <span class="export-task__status" :class="exportStatusClass(task)">
                    {{ exportStatusText(task) }}
                  </span>
                  <span class="export-task__time">{{ formatDateTime(task.createTime) }}</span>
                </div>
                <div class="export-task__ops">
                  <el-button v-if="task.status === 20" link type="primary" size="small" @click="downloadTask(task)">
                    下载
                  </el-button>
                  <el-button
                    v-else-if="task.status === 30 || task.status === 40"
                    link
                    type="primary"
                    size="small"
                    @click="handleExport()"
                  >
                    重新导出
                  </el-button>
                  <span v-else class="export-task__progress">
                    {{ task.processedRows || 0 }} / {{ task.totalRows || '—' }} 行
                  </span>
                </div>
              </div>
            </div>
          </el-popover>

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

      <div class="pickup-table-wrap">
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
          persist-key="pickup:customer"
          :column-order="columnOrder"
          :column-hidden="hiddenKeys"
          :column-sortable="sortableMap"
          class="pickup-table"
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
                type="warning"
                effect="light"
                size="small"
              >{{ statusText(row.status) }}</el-tag>
              <span v-else-if="def.key === 'payMethod'">{{ dictText(PAY_METHOD_OPTIONS, row.payMethod) }}</span>
              <span
                v-else-if="MONEY_KEYS.has(def.key)"
                :class="{ 'money-strong': def.key === 'totalReceivable' }"
              >{{ formatMoney(row[def.key]) }}</span>
              <span v-else-if="NUMBER_KEYS.has(def.key)">{{ formatQuantity(row[def.key]) }}</span>
              <span v-else-if="DATE_KEYS.has(def.key)">{{ formatDateTime(row[def.key]) }}</span>
              <span v-else>{{ cellText(row[def.key]) }}</span>
            </template>
          </el-table-column>
        </smart-table>
      </div>
    </div>

    <pickup-drawer v-model="drawerVisible" :rows="selection" @done="handlePickupDone" />

    <pickup-result-dialog v-model="resultVisible" :result="convertResult" />
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ShoppingCart, Tickets, Van, Warning } from '@element-plus/icons-vue'
import SmartTable from '@/components/base/SmartTable.vue'
import ExportActions from '@/components/base/ExportActions.vue'
import ColumnFilter from '@/components/base/ColumnFilter.vue'
import ColumnSettingTrigger from '@/components/base/ColumnSettingTrigger.vue'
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
import {
  createExportTask,
  downloadExportTask,
  getExportTask
} from '@/api/operation'
import { getPickupWaybillPage, pickupToDispatch } from '@/api/pickup'
import type { PickupToDispatchResult, PickupWaybillRecord } from '@/types/pickup'
import type { ExportTask } from '@/types/operation'
import { useUserStore } from '@/stores/user'
import PickupDrawer from './components/PickupDrawer.vue'
import PickupResultDialog from './components/PickupResultDialog.vue'

defineOptions({ name: 'PickupCustomer' })

interface PickupColumn extends ColumnDef {
  numeric?: 'number' | 'money'
  defaultHidden?: boolean
}

const router = useRouter()
const userStore = useUserStore()

const canConfirmPerm = computed(() => userStore.hasPerm('pickup:customer:confirm'))
const canToDispatchPerm = computed(() => userStore.hasPerm('pickup:customer:to-dispatch'))

const MONEY_KEYS = new Set(['collectFee', 'codAmount', 'totalReceivable'])
const NUMBER_KEYS = new Set(['quantity', 'weight', 'volume'])
const DATE_KEYS = new Set(['createTime', 'arriveTime', 'updateTime'])

/** 默认列（与 luohuo 提货页对齐，删除 yunshu 不存在的到车时间/最后修改人） */
const schema = reactive<PickupColumn[]>([
  { key: 'waybillNo', label: '运单号', prop: 'waybillNo', width: 170, filterType: 'text', filterMode: 'multi', locked: true },
  { key: 'status', label: '运单状态', prop: 'status', width: 110, filterType: 'none', sortable: false },
  { key: 'receiverName', label: '收货人', prop: 'receiverName', width: 110, filterType: 'text', filterMode: 'multi' },
  { key: 'receiverPhone', label: '收货电话', prop: 'receiverPhone', width: 130, filterType: 'text', filterMode: 'multi' },
  { key: 'receiverAddress', label: '收货地址', prop: 'receiverAddress', width: 200, filterType: 'text', filterMode: 'multi' },
  { key: 'routeName', label: '路由', prop: 'routeName', width: 220, filterType: 'text', filterMode: 'multi' },
  { key: 'destProvinceName', label: '目的省', prop: 'destProvinceName', width: 100, filterType: 'text', filterMode: 'multi' },
  { key: 'destCityName', label: '目的市', prop: 'destCityName', width: 100, filterType: 'text', filterMode: 'multi' },
  { key: 'destName', label: '目的地', prop: 'destName', width: 180, filterType: 'text', filterMode: 'multi' },
  { key: 'customerName', label: '客户名称', prop: 'customerName', width: 160, filterType: 'text', filterMode: 'multi' },
  { key: 'quantity', label: '数量', prop: 'quantity', width: 90, filterType: 'numberrange', numeric: 'number', align: 'right', defaultHidden: true },
  { key: 'weight', label: '重量(kg)', prop: 'weight', width: 100, filterType: 'numberrange', numeric: 'number', align: 'right', defaultHidden: true },
  { key: 'volume', label: '体积(m³)', prop: 'volume', width: 100, filterType: 'numberrange', numeric: 'number', align: 'right', defaultHidden: true },
  {
    key: 'payMethod',
    label: '支付方式',
    prop: 'payMethod',
    width: 110,
    filterType: 'select',
    selectMultiple: true,
    filterOptions: PAY_METHOD_OPTIONS
  },
  { key: 'collectFee', label: '到付运费', prop: 'collectFee', width: 120, filterType: 'numberrange', numeric: 'money', align: 'right' },
  { key: 'codAmount', label: '代收货款', prop: 'codAmount', width: 120, filterType: 'numberrange', numeric: 'money', align: 'right' },
  { key: 'totalReceivable', label: '应收合计', prop: 'totalReceivable', width: 130, filterType: 'numberrange', numeric: 'money', align: 'right', sortable: false },
  { key: 'createTime', label: '开单时间', prop: 'createTime', width: 170, filterType: 'daterange' },
  // 到站时间归属车次目的网点；跨机构取数，不做服务端筛选/排序，避免被车次数据权限过滤成空
  { key: 'arriveTime', label: '到站时间', prop: 'arriveTime', width: 170, filterType: 'daterange', sortable: false },
  { key: 'updateTime', label: '最后修改时间', prop: 'updateTime', width: 170, filterType: 'daterange' }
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
} = useColumnConfig('pickup:customer', schema)

const tableRef = ref<InstanceType<typeof SmartTable>>()
const loading = ref(false)
const rows = ref<PickupWaybillRecord[]>([])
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

const emptyText = computed(() => (loading.value ? ' ' : '暂无匹配的提货运单'))
const visibleColumns = computed(() => schema.filter((item) => isVisible(item.key)))

function cellText(value: unknown) {
  if (value === null || value === undefined || value === '') return '—'
  return value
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
    const result = await getPickupWaybillPage({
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

function onFilterChange(def: PickupColumn) {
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

/* ---------- 选择 ---------- */
const selection = ref<PickupWaybillRecord[]>([])
const mismatch = computed(() => {
  if (selection.value.length < 2) return false
  const first = selection.value[0]
  return selection.value.some(
    (row) => row.receiverName !== first.receiverName || row.receiverPhone !== first.receiverPhone
  )
})
const canPickup = computed(() => selection.value.length > 0 && !mismatch.value)
const canToDispatch = computed(
  () => selection.value.length > 0 && selection.value.some((row) => row.status === 100 && row.deliveryMethod === 2)
)

function handleSelectionChange(list: PickupWaybillRecord[]) {
  selection.value = list || []
}

function clearSelection() {
  selection.value = []
  tableRef.value?.getTable()?.clearSelection()
}

/* ---------- 抽屉 / 改送货 ---------- */
const drawerVisible = ref(false)

function handlePickupDone() {
  clearSelection()
  loadPage()
}

const toDispatchLoading = ref(false)
const resultVisible = ref(false)
const convertResult = ref<PickupToDispatchResult>({ successCount: 0, failCount: 0, items: [] })

async function handleToDispatch() {
  if (!canToDispatch.value) return
  try {
    await ElMessageBox.confirm(
      `将选中的 ${selection.value.length} 条运单由「自提」改为「送货」：改后移出提货列表，进入送货（到站待送）流程。是否继续？`,
      '自提改送货确认',
      { type: 'warning', confirmButtonText: '确认转换', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  toDispatchLoading.value = true
  try {
    const result = await pickupToDispatch({
      waybillIds: selection.value.map((row) => row.id)
    })
    convertResult.value = result || { successCount: 0, failCount: 0, items: [] }
    resultVisible.value = true
    if (convertResult.value.successCount) {
      clearSelection()
      await loadPage()
    }
  } catch {
    // 错误已由请求层提示；回读列表避免状态漂移
    await loadPage()
  } finally {
    toDispatchLoading.value = false
  }
}

function goWaybillDetail(row: PickupWaybillRecord) {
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

/* ---------- 异步导出 ---------- */
const exportTasks = ref<ExportTask[]>([])
const exportSubmitting = ref(false)
let exportTimer: number | undefined

const activeExportCount = computed(
  () => exportTasks.value.filter((item) => item.status === 0 || item.status === 10).length
)

async function handleExport(ids?: number[]) {
  if (exportSubmitting.value) return
  exportSubmitting.value = true
  try {
    const columns = visibleColumns.value.map((item) => item.key)
    const result = await createExportTask({
      taskType: 'pickup',
      filters: buildFilterParams(),
      sort: { sortBy: sortState.sortBy, sortOrder: sortState.sortOrder },
      columns,
      ids: ids && ids.length ? ids : undefined
    })
    ElMessage.success('已提交，可在导出任务中查看')
    await refreshExportTask(result.taskId)
    startExportPolling()
  } catch {
    // 请求层已提示
  } finally {
    exportSubmitting.value = false
  }
}

async function refreshExportTask(id: number) {
  try {
    const task = await getExportTask(id)
    const index = exportTasks.value.findIndex((item) => item.id === id)
    if (index >= 0) exportTasks.value[index] = task
    else exportTasks.value.unshift(task)
  } catch {
    // 单次轮询失败不打断列表
  }
}

function startExportPolling() {
  if (exportTimer) return
  exportTimer = window.setInterval(async () => {
    if (document.hidden) return
    const active = exportTasks.value.filter((item) => item.status === 0 || item.status === 10)
    for (const task of active) {
      await refreshExportTask(task.id)
    }
    if (!exportTasks.value.some((item) => item.status === 0 || item.status === 10)) {
      stopExportPolling()
    }
  }, 3000)
}

function stopExportPolling() {
  if (exportTimer) {
    clearInterval(exportTimer)
    exportTimer = undefined
  }
}

function exportStatusText(task: ExportTask): string {
  switch (task.status) {
    case 0:
      return '排队中'
    case 10:
      return `生成中（已处理 ${task.processedRows || 0} 行）`
    case 20:
      return '已完成'
    case 30:
      return `失败：${task.failReason || '未知原因'}`
    case 40:
      return '已过期'
    default:
      return '未知状态'
  }
}

function exportStatusClass(task: ExportTask): string {
  if (task.status === 20) return 'is-success'
  if (task.status === 30) return 'is-danger'
  if (task.status === 40) return 'is-muted'
  return 'is-running'
}

async function downloadTask(task: ExportTask) {
  try {
    const blob = await downloadExportTask(task.id)
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = task.fileName || `客户提货列表_${task.id}.xlsx`
    link.click()
    URL.revokeObjectURL(url)
  } catch {
    // 请求层已提示（403/410）
  }
}

onMounted(() => {
  initFilters()
  // 列配置不阻塞列表首屏
  void loadColumnConfig()
  loadPage()
})

onBeforeUnmount(() => {
  stopExportPolling()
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

.pickup-table-wrap {
  flex: 1;
  min-height: 0;
}

.pickup-table :deep(.el-table__header th) {
  height: 61px;
  padding: 2px 0;
}

.pickup-table :deep(.el-table__header th .cell) {
  overflow: visible;
  line-height: 1.4;
}

.pickup-table :deep(.el-table__body td) {
  height: 42px;
  padding: 0;
}

.pickup-table :deep(.el-table__footer-wrapper) {
  position: sticky;
  bottom: 0;
  z-index: 2;
}

.pickup-table :deep(.el-table__footer td) {
  height: 36px;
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

.col-head :deep(.el-range-separator) {
  flex: 0 0 auto;
  padding: 0 2px;
}

.col-head :deep(.el-range-input) {
  font-size: 12px;
}

.money-strong {
  color: var(--color-primary);
  font-weight: 600;
}

.table-pager {
  margin-left: 4px;
}

.export-panel {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.export-panel__head {
  padding-bottom: 6px;
  border-bottom: 1px solid var(--color-border-light);
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
}

.export-task {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 6px 2px;
  border-bottom: 1px dashed var(--color-border-light);
}

.export-task:last-child {
  border-bottom: none;
}

.export-task__main {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.export-task__status {
  font-size: 12px;
  color: var(--color-text-primary);
}

.export-task__status.is-success {
  color: var(--color-success);
}

.export-task__status.is-danger {
  color: var(--color-danger);
}

.export-task__status.is-muted {
  color: var(--color-text-placeholder);
}

.export-task__status.is-running {
  color: var(--color-primary);
}

.export-task__time,
.export-task__progress {
  font-size: 11px;
  color: var(--color-text-secondary);
  font-family: var(--font-family-number);
}

.export-task__ops {
  flex: none;
}
</style>
