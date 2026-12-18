<template>
  <div class="page-container">
    <div class="page-content">
      <div class="action-bar">
        <div class="action-left">
          <el-button
            v-if="canApprovePerm"
            type="primary"
            :disabled="!canApprove"
            @click="openApprove"
          >
            审批（{{ selection.length }}）
          </el-button>
          <el-button
            v-if="canRevokePerm"
            :disabled="!canRevoke"
            :loading="revoking"
            @click="handleRevoke"
          >
            撤销申请
          </el-button>
          <span v-if="!selection.length" class="list-hint">请先勾选取消签收申请</span>
          <span v-else-if="hasProcessed" class="list-hint list-hint--warn">
            所选申请中包含已处理单据，请仅选择「取消审批中」的申请
          </span>
          <span v-else class="list-hint">已选 {{ selection.length }} 条</span>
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

      <div class="audit-table-wrap">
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
          persist-key="audit:cancel-sign"
          :column-order="columnOrder"
          :column-hidden="hiddenKeys"
          :column-sortable="sortableMap"
          class="audit-table"
          empty-text="暂无匹配的取消签收申请"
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
            :fixed="def.key === 'applyNo' ? 'left' : undefined"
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
              <el-tag
                v-if="def.key === 'status'"
                :type="statusTagType(row.status)"
                effect="light"
                size="small"
              >{{ row.statusText || statusText(row.status) }}</el-tag>
              <el-tag
                v-else-if="def.key === 'beforeStatus'"
                type="info"
                effect="light"
                size="small"
              >{{ row.beforeStatusText || statusText(row.beforeStatus) }}</el-tag>
              <el-tag
                v-else-if="def.key === 'approveStatus'"
                :type="approveTagType(row.approveStatus)"
                effect="light"
                size="small"
              >{{ row.approveStatusText || approveText(row.approveStatus) }}</el-tag>
              <span v-else-if="DATE_KEYS.has(def.key)">{{ formatDateTime(row[def.key]) }}</span>
              <span v-else>{{ cellText(row[def.key]) }}</span>
            </template>
          </el-table-column>
        </smart-table>
      </div>
    </div>

    <el-dialog v-model="approveVisible" title="审批取消签收申请" width="520px" destroy-on-close>
      <el-form label-width="90px">
        <el-form-item label="审批结论">
          <el-radio-group v-model="approveForm.approveResult">
            <el-radio :value="1">通过</el-radio>
            <el-radio :value="2">驳回</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="审批意见">
          <el-input
            v-model="approveForm.approveRemark"
            type="textarea"
            :rows="3"
            :placeholder="approveForm.approveResult === 2 ? '驳回时必须填写审批意见' : '选填'"
            maxlength="500"
            show-word-limit
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="approveVisible = false">取消</el-button>
        <el-button type="primary" :loading="approving" @click="submitApprove">确认审批</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Tickets } from '@element-plus/icons-vue'
import SmartTable from '@/components/base/SmartTable.vue'
import ExportActions from '@/components/base/ExportActions.vue'
import ColumnFilter from '@/components/base/ColumnFilter.vue'
import ColumnSettingTrigger from '@/components/base/ColumnSettingTrigger.vue'
import type { ColumnDef, ColumnItemState } from '@/composables/useColumnConfig'
import { useColumnConfig } from '@/composables/useColumnConfig'
import type { TextMatchMode } from '@/utils/textFilter'
import { formatDateTime, statusTagType, statusText } from '@/utils/operationDict'
import { createExportTask, downloadExportTask, getExportTask } from '@/api/operation'
import {
  approveCancelApply,
  getCancelApplyPage,
  revokeCancelApply
} from '@/api/signature'
import type { ExportTask } from '@/types/operation'
import type { CancelApplyRecord } from '@/types/signature'
import { useUserStore } from '@/stores/user'

defineOptions({ name: 'AuditCancelSign' })

const userStore = useUserStore()
const canApprovePerm = computed(() => userStore.hasPerm('audit:cancel-sign:approve'))
const canRevokePerm = computed(() => userStore.hasPerm('audit:cancel-sign:revoke'))
const canExportPerm = computed(() => userStore.hasPerm('audit:cancel-sign:export'))

const WAYBILL_STATUS_OPTIONS = [
  { label: '到站待提', value: 100 },
  { label: '到站待送', value: 110 },
  { label: '到站待转', value: 120 },
  { label: '已签收', value: 130 }
]
const BEFORE_STATUS_OPTIONS = [
  { label: '到站待提', value: 100 },
  { label: '到站待送', value: 110 },
  { label: '到站待转', value: 120 }
]
const APPROVE_STATUS_OPTIONS = [
  { label: '取消审批中', value: 0 },
  { label: '已通过', value: 1 },
  { label: '已驳回', value: 2 },
  { label: '已撤销', value: 3 }
]
const DATE_KEYS = new Set(['applyTime', 'approveTime', 'updateTime'])

const schema = reactive<ColumnDef[]>([
  { key: 'applyNo', label: '申请单号', prop: 'applyNo', width: 160, filterType: 'text', filterMode: 'multi', locked: true },
  { key: 'waybillNo', label: '运单号', prop: 'waybillNo', width: 170, filterType: 'text', filterMode: 'multi' },
  { key: 'status', label: '运单实时状态', prop: 'status', width: 120, filterType: 'select', selectMultiple: false, filterOptions: WAYBILL_STATUS_OPTIONS, sortable: false },
  { key: 'beforeStatus', label: '签收前状态', prop: 'beforeStatus', width: 120, filterType: 'select', selectMultiple: false, filterOptions: BEFORE_STATUS_OPTIONS, sortable: false },
  { key: 'applyReason', label: '取消原因', prop: 'applyReason', width: 220, filterType: 'text', filterMode: 'multi' },
  { key: 'applyUserName', label: '申请人', prop: 'applyUserName', width: 110, filterType: 'text', filterMode: 'multi' },
  { key: 'applyTime', label: '申请时间', prop: 'applyTime', width: 170, filterType: 'daterange' },
  { key: 'approveStatus', label: '审批状态', prop: 'approveStatus', width: 110, filterType: 'select', selectMultiple: false, filterOptions: APPROVE_STATUS_OPTIONS },
  { key: 'approveUserName', label: '审批人', prop: 'approveUserName', width: 110, filterType: 'text', filterMode: 'multi' },
  { key: 'approveTime', label: '审批时间', prop: 'approveTime', width: 170, filterType: 'daterange' },
  { key: 'approveRemark', label: '审批意见', prop: 'approveRemark', width: 200, filterType: 'text', filterMode: 'multi' },
  { key: 'approveTip', label: '系统提示', prop: 'approveTip', width: 220, filterType: 'none' },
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
} = useColumnConfig('audit:cancel-sign', schema)

const tableRef = ref<InstanceType<typeof SmartTable>>()
const loading = ref(false)
const rows = ref<CancelApplyRecord[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const sortState = reactive<{ sortBy?: string; sortOrder?: 'asc' | 'desc' }>({
  sortBy: undefined,
  sortOrder: undefined
})
const filters = reactive<Record<string, any>>({})
const textModes = reactive<Record<string, TextMatchMode>>({})

const visibleColumns = computed(() => schema.filter((item) => isVisible(item.key)))

function cellText(value: unknown) {
  if (value === null || value === undefined || value === '') return '—'
  return value
}

function approveText(status?: number) {
  return APPROVE_STATUS_OPTIONS.find((item) => item.value === status)?.label ?? '—'
}

function approveTagType(status?: number) {
  if (status === 0) return 'warning'
  if (status === 1) return 'success'
  if (status === 2) return 'danger'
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

function buildFilterParams(): Record<string, string> {
  const params: Record<string, string> = {}
  schema.forEach((item) => {
    if (!isVisible(item.key)) return
    const value = filters[item.key]
    if (item.filterType === 'daterange') {
      const [start, end] = Array.isArray(value) ? value : []
      if (start || end) params[`f_${item.key}`] = `${start || ''}~${end || ''}`
      return
    }
    if (item.filterType === 'numberrange') {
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
  const keyMap: Record<string, string> = {}
  schema.forEach((item) => {
    if (item.filterType === 'text' && item.filterMode === 'multi') keyMap[item.key] = item.key
  })
  const modes = filterModesParam(keyMap, textModes)
  if (Object.keys(modes).length) params.filterModes = JSON.stringify(modes)
  return params
}

function indexMethod(index: number): number {
  return (page.value - 1) * pageSize.value + index + 1
}

async function loadPage() {
  loading.value = true
  try {
    const result = await getCancelApplyPage({
      ...buildFilterParams(),
      page: page.value,
      pageSize: pageSize.value,
      sortBy: sortState.sortBy,
      sortOrder: sortState.sortOrder
    })
    rows.value = result.data || []
    total.value = result.total || 0
  } catch {
    rows.value = []
    total.value = 0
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
  return columns.map((column) => (column.label === '序号' ? `合计（共 ${total.value} 条）` : ''))
}

/* ---------- 选择与审批 ---------- */
const selection = ref<CancelApplyRecord[]>([])
const hasProcessed = computed(() => selection.value.some((item) => item.approveStatus !== 0))
const canApprove = computed(
  () => selection.value.length > 0 && selection.value.every((item) => item.approveStatus === 0)
)
const canRevoke = computed(
  () => selection.value.length === 1 && selection.value[0]?.approveStatus === 0
)

function handleSelectionChange(list: CancelApplyRecord[]) {
  selection.value = list || []
}

function clearSelection() {
  selection.value = []
  tableRef.value?.getTable()?.clearSelection()
}

const approveVisible = ref(false)
const approving = ref(false)
const approveForm = reactive<{ approveResult: 1 | 2; approveRemark: string }>({
  approveResult: 1,
  approveRemark: ''
})

function openApprove() {
  if (!canApprove.value) return
  approveForm.approveResult = 1
  approveForm.approveRemark = ''
  approveVisible.value = true
}

async function submitApprove() {
  if (approveForm.approveResult === 2 && !approveForm.approveRemark.trim()) {
    ElMessage.warning('驳回时必须填写审批意见')
    return
  }
  approving.value = true
  try {
    const result = await approveCancelApply({
      applyIds: selection.value.map((item) => item.id),
      approveResult: approveForm.approveResult,
      approveRemark: approveForm.approveRemark.trim() || undefined
    })
    ElMessage.success(`审批完成，共 ${result.successCount} 条`)
    approveVisible.value = false
    clearSelection()
    loadPage()
  } catch {
    // 请求层已提示
  } finally {
    approving.value = false
  }
}

const revoking = ref(false)

async function handleRevoke() {
  if (!canRevoke.value) return
  const row = selection.value[0]
  try {
    await ElMessageBox.confirm(
      `确认撤销申请单「${row.applyNo}」？撤销后该申请不再进入审批。`,
      '撤销取消申请',
      { type: 'warning', confirmButtonText: '确认撤销', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  revoking.value = true
  try {
    await revokeCancelApply(row.id)
    ElMessage.success('已撤销')
    clearSelection()
    loadPage()
  } catch {
    // 请求层已提示
  } finally {
    revoking.value = false
  }
}

/* ---------- 列设置 ---------- */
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
    const result = await createExportTask({
      taskType: 'signApply',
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
    link.download = task.fileName || `取消签收审批_${task.id}.xlsx`
    link.click()
    URL.revokeObjectURL(url)
  } catch {
    // 请求层已提示
  }
}

onMounted(() => {
  initFilters()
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
  color: var(--color-danger);
}

.audit-table-wrap {
  flex: 1;
  min-height: 0;
}

.audit-table :deep(.el-table__header th) {
  height: 61px;
  padding: 2px 0;
}

.audit-table :deep(.el-table__header th .cell) {
  overflow: visible;
  line-height: 1.4;
}

.audit-table :deep(.el-table__body td) {
  height: 42px;
  padding: 0;
}

.audit-table :deep(.el-table__footer-wrapper) {
  position: sticky;
  bottom: 0;
  z-index: 2;
}

.audit-table :deep(.el-table__footer td) {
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
