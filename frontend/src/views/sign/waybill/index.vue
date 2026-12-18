<template>
  <div class="page-container">
    <div class="page-content">
      <el-tabs v-model="activeTab" class="sig-tabs" @tab-change="handleTabChange">
        <el-tab-pane label="待签收" name="pending" />
        <el-tab-pane label="已签收" name="signed" />
      </el-tabs>

      <div class="action-bar">
        <div class="action-left">
          <template v-if="activeTab === 'pending'">
            <el-button
              v-if="canSignPerm"
              type="primary"
              :disabled="!canSign"
              @click="signVisible = true"
            >
              签收（{{ selection.length }}）
            </el-button>
            <span v-if="!selection.length" class="list-hint">请先勾选待签收运单</span>
            <span v-else-if="mismatch" class="list-hint list-hint--warn">
              <el-icon><Warning /></el-icon>
              所选运单的收货人不一致，请选择同一收货人的运单
            </span>
            <span v-else class="list-hint">
              已选 {{ selection.length }} 条 · 收货人：<b>{{ selection[0]?.receiverName }}</b>
            </span>
          </template>

          <template v-else>
            <el-button
              v-if="canCancelPerm"
              type="primary"
              :disabled="!canCancel"
              @click="cancelVisible = true"
            >
              申请取消签收（{{ selection.length }}）
            </el-button>
            <span v-if="!selection.length" class="list-hint">请先勾选已签收运单</span>
            <span v-else class="list-hint">已选 {{ selection.length }} 条</span>
          </template>
        </div>

        <div class="action-right">
          <el-button class="tool-reset" @click="resetFilters">重置</el-button>
          <ExportActions
            v-if="canExportPerm"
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
            :schema="currentSchema"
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

      <div class="sign-table-wrap">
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
          :persist-key="`sign:waybill:${activeTab}`"
          :column-order="columnOrder"
          :column-hidden="hiddenKeys"
          :column-sortable="sortableMap"
          class="sign-table"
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
                  v-model="currentFilters[def.key]"
                  :type="col(def.key).filterType"
                  :filter-mode="col(def.key).filterMode"
                  :select-multiple="col(def.key).selectMultiple ?? false"
                  :text-mode="currentTextModes[def.key]"
                  :options="def.filterOptions"
                  @update:mode="(mode: TextMatchMode) => (currentTextModes[def.key] = mode)"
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
                :type="statusTagType(row.status)"
                effect="light"
                size="small"
              >{{ statusText(row.status) }}</el-tag>
              <el-tag
                v-else-if="def.key === 'approveStatus'"
                :type="approveTagType(row.approveStatus)"
                effect="light"
                size="small"
              >{{ row.approveText || '无申请' }}</el-tag>
              <span v-else-if="def.key === 'routeEndType'">
                {{ dictText(ROUTE_END_TYPE_OPTIONS, row.routeEndType) }}
              </span>
              <span v-else-if="def.key === 'deliveryMethod'">
                {{ dictText(DELIVERY_METHOD_OPTIONS, row.deliveryMethod) }}
              </span>
              <span v-else-if="MONEY_KEYS.has(def.key)">{{ formatMoney(row[def.key]) }}</span>
              <span v-else-if="NUMBER_KEYS.has(def.key)">{{ formatQuantity(row[def.key]) }}</span>
              <span v-else-if="DATE_KEYS.has(def.key)">{{ formatDateTime(row[def.key]) }}</span>
              <span v-else>{{ cellText(row[def.key]) }}</span>
            </template>
          </el-table-column>
        </smart-table>
      </div>
    </div>

    <sign-drawer v-model="signVisible" :rows="selection" @done="handleSignDone" />
    <cancel-apply-drawer v-model="cancelVisible" :rows="selection" @done="handleSignDone" />
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Tickets, Warning } from '@element-plus/icons-vue'
import SmartTable from '@/components/base/SmartTable.vue'
import ExportActions from '@/components/base/ExportActions.vue'
import ColumnFilter from '@/components/base/ColumnFilter.vue'
import ColumnSettingTrigger from '@/components/base/ColumnSettingTrigger.vue'
import type { ColumnDef, ColumnItemState } from '@/composables/useColumnConfig'
import { useColumnConfig } from '@/composables/useColumnConfig'
import type { TextMatchMode } from '@/utils/textFilter'
import {
  DELIVERY_METHOD_OPTIONS,
  ROUTE_END_TYPE_OPTIONS,
  dictText,
  formatDateTime,
  formatMoney,
  formatQuantity,
  statusTagType,
  statusText
} from '@/utils/operationDict'
import { createExportTask, downloadExportTask, getExportTask } from '@/api/operation'
import { getPendingSignaturePage, getSignedSignaturePage } from '@/api/signature'
import type { ExportTask } from '@/types/operation'
import type { SignatureWaybillRecord } from '@/types/signature'
import { useUserStore } from '@/stores/user'
import SignDrawer from './components/SignDrawer.vue'
import CancelApplyDrawer from './components/CancelApplyDrawer.vue'

defineOptions({ name: 'SignWaybill' })

interface SignatureColumn extends ColumnDef {
  numeric?: 'number' | 'money'
}

const router = useRouter()
const userStore = useUserStore()

const canSignPerm = computed(() => userStore.hasPerm('sign:waybill:sign'))
const canCancelPerm = computed(() => userStore.hasPerm('sign:waybill:cancel-apply'))
const canExportPerm = computed(() => userStore.hasPerm('sign:waybill:export'))

const SIGNABLE_STATUS_OPTIONS = [
  { label: '到站待提', value: 100 },
  { label: '到站待送', value: 110 },
  { label: '到站待转', value: 120 }
]
const SIGNED_STATUS_OPTIONS = [{ label: '已签收', value: 130 }]
const APPROVE_STATUS_OPTIONS = [
  { label: '无申请', value: -1 },
  { label: '取消审批中', value: 0 },
  { label: '已通过', value: 1 },
  { label: '已驳回', value: 2 }
]

const MONEY_KEYS = new Set([
  'collectFee',
  'codAmount',
  'dispatchFee',
  'transferFee',
  'transferDeliveryFee'
])
const NUMBER_KEYS = new Set(['quantity', 'weight', 'volume'])
const DATE_KEYS = new Set(['arriveTime', 'signTime', 'createTime', 'updateTime'])

const pendingSchema = reactive<SignatureColumn[]>([
  { key: 'waybillNo', label: '运单号', prop: 'waybillNo', width: 170, filterType: 'text', filterMode: 'multi', locked: true },
  { key: 'status', label: '运单状态', prop: 'status', width: 110, filterType: 'select', selectMultiple: false, filterOptions: SIGNABLE_STATUS_OPTIONS },
  { key: 'routeEndType', label: '路由类型', prop: 'routeEndType', width: 100, filterType: 'select', selectMultiple: false, filterOptions: ROUTE_END_TYPE_OPTIONS },
  { key: 'deliveryMethod', label: '送货方式', prop: 'deliveryMethod', width: 100, filterType: 'select', selectMultiple: false, filterOptions: DELIVERY_METHOD_OPTIONS },
  { key: 'customerName', label: '落货客户', prop: 'customerName', width: 160, filterType: 'text', filterMode: 'multi' },
  { key: 'receiverName', label: '收货人', prop: 'receiverName', width: 110, filterType: 'text', filterMode: 'multi' },
  { key: 'receiverPhone', label: '收货电话', prop: 'receiverPhone', width: 130, filterType: 'text', filterMode: 'multi' },
  { key: 'receiverAddress', label: '收货地址', prop: 'receiverAddress', width: 200, filterType: 'text', filterMode: 'multi', defaultHidden: true },
  { key: 'goodsName', label: '货物名称', prop: 'goodsName', width: 160, filterType: 'text', filterMode: 'multi' },
  { key: 'quantity', label: '数量', prop: 'quantity', width: 90, filterType: 'numberrange', numeric: 'number', align: 'right' },
  { key: 'weight', label: '重量(kg)', prop: 'weight', width: 100, filterType: 'numberrange', numeric: 'number', align: 'right' },
  { key: 'volume', label: '体积(m³)', prop: 'volume', width: 100, filterType: 'numberrange', numeric: 'number', align: 'right' },
  { key: 'collectFee', label: '代收运费', prop: 'collectFee', width: 120, filterType: 'numberrange', numeric: 'money', align: 'right' },
  { key: 'codAmount', label: '代收货款', prop: 'codAmount', width: 120, filterType: 'numberrange', numeric: 'money', align: 'right' },
  { key: 'createTime', label: '开单时间', prop: 'createTime', width: 170, filterType: 'daterange', defaultHidden: true },
  { key: 'updateTime', label: '最后修改时间', prop: 'updateTime', width: 170, filterType: 'daterange' }
])

const signedSchema = reactive<SignatureColumn[]>([
  { key: 'customerName', label: '落货客户', prop: 'customerName', width: 160, filterType: 'text', filterMode: 'multi' },
  { key: 'waybillNo', label: '运单号', prop: 'waybillNo', width: 180, filterType: 'text', filterMode: 'multi', locked: true },
  { key: 'status', label: '运单状态', prop: 'status', width: 110, filterType: 'select', selectMultiple: false, filterOptions: SIGNED_STATUS_OPTIONS, sortable: false },
  { key: 'arriveTime', label: '到货时间', prop: 'arriveTime', width: 170, filterType: 'daterange', sortable: false },
  { key: 'signTime', label: '签收时间', prop: 'signTime', width: 170, filterType: 'daterange' },
  { key: 'signName', label: '签收人', prop: 'signName', width: 110, filterType: 'text', filterMode: 'multi' },
  { key: 'approveStatus', label: '审批状态', prop: 'approveStatus', width: 120, filterType: 'select', selectMultiple: false, filterOptions: APPROVE_STATUS_OPTIONS, sortable: false },
  { key: 'routeEndType', label: '路由类型', prop: 'routeEndType', width: 100, filterType: 'select', selectMultiple: false, filterOptions: ROUTE_END_TYPE_OPTIONS },
  { key: 'receiverName', label: '收货人', prop: 'receiverName', width: 110, filterType: 'text', filterMode: 'multi' },
  { key: 'receiverPhone', label: '收货电话', prop: 'receiverPhone', width: 130, filterType: 'text', filterMode: 'multi' },
  { key: 'receiverAddress', label: '收货地址', prop: 'receiverAddress', width: 200, filterType: 'text', filterMode: 'multi' },
  { key: 'goodsName', label: '货物名称', prop: 'goodsName', width: 160, filterType: 'text', filterMode: 'multi' },
  { key: 'quantity', label: '数量', prop: 'quantity', width: 90, filterType: 'numberrange', numeric: 'number', align: 'right' },
  { key: 'weight', label: '重量(kg)', prop: 'weight', width: 100, filterType: 'numberrange', numeric: 'number', align: 'right' },
  { key: 'volume', label: '体积(m³)', prop: 'volume', width: 100, filterType: 'numberrange', numeric: 'number', align: 'right' },
  { key: 'deliveryMethod', label: '送货方式', prop: 'deliveryMethod', width: 100, filterType: 'select', selectMultiple: false, filterOptions: DELIVERY_METHOD_OPTIONS, defaultHidden: true },
  { key: 'dispatchFee', label: '派送费', prop: 'dispatchFee', width: 110, filterType: 'numberrange', numeric: 'money', align: 'right', defaultHidden: true },
  { key: 'transferFee', label: '外转费', prop: 'transferFee', width: 110, filterType: 'numberrange', numeric: 'money', align: 'right', defaultHidden: true },
  { key: 'transferDeliveryFee', label: '外转送货费', prop: 'transferDeliveryFee', width: 120, filterType: 'numberrange', numeric: 'money', align: 'right', defaultHidden: true },
  { key: 'collectFee', label: '代收运费', prop: 'collectFee', width: 120, filterType: 'numberrange', numeric: 'money', align: 'right', defaultHidden: true },
  { key: 'codAmount', label: '代收货款', prop: 'codAmount', width: 120, filterType: 'numberrange', numeric: 'money', align: 'right', defaultHidden: true },
  { key: 'updateTime', label: '最后修改时间', prop: 'updateTime', width: 170, filterType: 'daterange', defaultHidden: true }
])

const pendingConfig = useColumnConfig('sign:waybill:pending', pendingSchema)
const signedConfig = useColumnConfig('sign:waybill:signed', signedSchema)

const activeTab = ref<'pending' | 'signed'>('pending')
const currentConfig = computed(() => (activeTab.value === 'pending' ? pendingConfig : signedConfig))
const currentSchema = computed(() => (activeTab.value === 'pending' ? pendingSchema : signedSchema))
const states = computed(() => currentConfig.value.states.value)
const columnLoading = computed(() => currentConfig.value.loading.value)
const columnSaving = computed(() => currentConfig.value.saving.value)
const columnOrder = computed(() => currentConfig.value.columnOrder.value)
const hiddenKeys = computed(() => currentConfig.value.hiddenKeys.value)
const sortableMap = computed(() => currentConfig.value.sortableMap.value)

const pendingFilters = reactive<Record<string, any>>({})
const signedFilters = reactive<Record<string, any>>({})
const pendingTextModes = reactive<Record<string, TextMatchMode>>({})
const signedTextModes = reactive<Record<string, TextMatchMode>>({})
const currentFilters = computed(() => (activeTab.value === 'pending' ? pendingFilters : signedFilters))
const currentTextModes = computed(() =>
  activeTab.value === 'pending' ? pendingTextModes : signedTextModes
)

const tableRef = ref<InstanceType<typeof SmartTable>>()
const loading = ref(false)
const rows = ref<SignatureWaybillRecord[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const summary = ref<Record<string, number>>({})
const sortState = reactive<{ sortBy?: string; sortOrder?: 'asc' | 'desc' }>({
  sortBy: undefined,
  sortOrder: undefined
})

const emptyText = computed(() =>
  loading.value ? ' ' : activeTab.value === 'pending' ? '暂无匹配的待签收运单' : '暂无匹配的已签收运单'
)
const visibleColumns = computed(() =>
  currentSchema.value.filter((item) => currentConfig.value.isVisible(item.key))
)

function col(key: string) {
  return currentConfig.value.col(key)
}

function isVisible(key: string) {
  return currentConfig.value.isVisible(key)
}

function cellText(value: unknown) {
  if (value === null || value === undefined || value === '') return '—'
  return value
}

function approveTagType(status?: number) {
  if (status === 0) return 'warning'
  if (status === 1) return 'success'
  if (status === 2) return 'danger'
  return 'info'
}

function initFilters(schema: SignatureColumn[], target: Record<string, any>) {
  schema.forEach((item) => {
    if (item.filterType === 'numberrange' || item.filterType === 'daterange') {
      target[item.key] = []
    } else if (item.filterType === 'select' && item.selectMultiple) {
      target[item.key] = []
    } else {
      target[item.key] = undefined
    }
  })
}

function buildFilterModes(schema: SignatureColumn[], modes: Record<string, TextMatchMode>) {
  const keyMap: Record<string, string> = {}
  schema.forEach((item) => {
    if (item.filterType === 'text' && item.filterMode === 'multi') {
      keyMap[item.key] = item.key
    }
  })
  const result = currentConfig.value.filterModesParam(keyMap, modes)
  return Object.keys(result).length ? JSON.stringify(result) : undefined
}

function buildFilterParams(): Record<string, string> {
  const params: Record<string, string> = {}
  const filters = currentFilters.value
  const schema = currentSchema.value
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
  const modes = buildFilterModes(schema, currentTextModes.value)
  if (modes) params.filterModes = modes
  return params
}

function indexMethod(index: number): number {
  return (page.value - 1) * pageSize.value + index + 1
}

async function loadPage() {
  loading.value = true
  try {
    const params = {
      ...buildFilterParams(),
      page: page.value,
      pageSize: pageSize.value,
      sortBy: sortState.sortBy,
      sortOrder: sortState.sortOrder
    }
    const result =
      activeTab.value === 'pending'
        ? await getPendingSignaturePage(params)
        : await getSignedSignaturePage(params)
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

function handleTabChange() {
  clearSelection()
  sortState.sortBy = undefined
  sortState.sortOrder = undefined
  page.value = 1
  loadPage()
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

function onFilterChange(def: SignatureColumn) {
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
  if (activeTab.value === 'pending') {
    initFilters(pendingSchema, pendingFilters)
    Object.keys(pendingTextModes).forEach((key) => delete pendingTextModes[key])
  } else {
    initFilters(signedSchema, signedFilters)
    Object.keys(signedTextModes).forEach((key) => delete signedTextModes[key])
  }
  page.value = 1
  loadPage()
}

function summaryMethod({ columns }: { columns: Array<{ label: string }> }) {
  return columns.map((column) => {
    if (!column.label) return ''
    if (column.label === '序号') return `合计（共 ${total.value} 条）`
    const def = currentSchema.value.find((item) => item.label === column.label)
    if (!def?.numeric || !isVisible(def.key)) return ''
    const value = summary.value[def.key]
    if (value === undefined || value === null) return '—'
    return def.numeric === 'money' ? formatMoney(value) : formatQuantity(value)
  })
}

/* ---------- 选择 ---------- */
const selection = ref<SignatureWaybillRecord[]>([])
const mismatch = computed(() => {
  if (activeTab.value !== 'pending' || selection.value.length < 2) return false
  const first = selection.value[0]
  return selection.value.some(
    (row) => row.receiverName !== first.receiverName || row.receiverPhone !== first.receiverPhone
  )
})
const canSign = computed(() => selection.value.length > 0 && !mismatch.value)
const canCancel = computed(() => selection.value.length > 0)

function handleSelectionChange(list: SignatureWaybillRecord[]) {
  selection.value = list || []
}

function clearSelection() {
  selection.value = []
  tableRef.value?.getTable()?.clearSelection()
}

/* ---------- 抽屉 ---------- */
const signVisible = ref(false)
const cancelVisible = ref(false)

function handleSignDone() {
  clearSelection()
  loadPage()
}

function goWaybillDetail(row: SignatureWaybillRecord) {
  router.push(`/operation/waybill/${row.id}`)
}

/* ---------- 列设置 ---------- */
function onStatesUpdate(next: ColumnItemState[]) {
  currentConfig.value.states.value = next
}

async function handleColumnSave() {
  await currentConfig.value.save()
}

async function handleColumnReset() {
  await currentConfig.value.reset()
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
    const result = await createExportTask({
      taskType: activeTab.value === 'pending' ? 'signPending' : 'signSigned',
      filters: buildFilterParams(),
      sort: { sortBy: sortState.sortBy, sortOrder: sortState.sortOrder },
      columns: visibleColumns.value.map((item) => item.key),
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
    link.download = task.fileName || `运单签收_${task.id}.xlsx`
    link.click()
    URL.revokeObjectURL(url)
  } catch {
    // 请求层已提示
  }
}

onMounted(() => {
  initFilters(pendingSchema, pendingFilters)
  initFilters(signedSchema, signedFilters)
  void pendingConfig.load()
  void signedConfig.load()
  loadPage()
})

onBeforeUnmount(() => {
  stopExportPolling()
  if (textTimer) clearTimeout(textTimer)
})
</script>

<style scoped>
.sig-tabs {
  flex: none;
  margin-bottom: 4px;
}

.sig-tabs :deep(.el-tabs__header) {
  margin: 0;
}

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

.sign-table-wrap {
  flex: 1;
  min-height: 0;
}

.sign-table :deep(.el-table__header th) {
  height: 61px;
  padding: 2px 0;
}

.sign-table :deep(.el-table__header th .cell) {
  overflow: visible;
  line-height: 1.4;
}

.sign-table :deep(.el-table__body td) {
  height: 42px;
  padding: 0;
}

.sign-table :deep(.el-table__footer-wrapper) {
  position: sticky;
  bottom: 0;
  z-index: 2;
}

.sign-table :deep(.el-table__footer td) {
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
