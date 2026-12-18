<template>
  <div class="page-container">
    <div class="page-header">
      <div>
        <h2 class="page-header__title">司机管理</h2>
        <p class="page-header__desc">维护司机档案、使用范围与证件照片；证件照片均为必传，支持拖拽上传与重传</p>
      </div>
    </div>

    <div class="page-content">
      <div class="action-bar">
        <div class="action-left">
          <el-button v-if="canAdd" type="primary" @click="openCreate">新增司机</el-button>
        </div>
        <div class="action-right">
          <el-button class="tool-reset" @click="resetFilters">重置</el-button>
          <ExportActions
            :selected-count="selectedIds.length"
            :exporting="exportSubmitting"
            @export-all="handleExport()"
            @export-selected="handleExport(selectedIds)"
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
          persist-key="capacity:driver"
          :column-order="columnOrder"
          :column-hidden="hiddenKeys"
          :column-sortable="sortableMap"
          class="driver-table"
          empty-text="暂无匹配的司机"
          @sort-change="handleSortChange"
          @selection-change="onSelectionChange"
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
            :fixed="def.key === 'driverName' ? 'left' : undefined"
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
              <el-tag v-if="def.key === 'usageScope'" size="small" effect="plain">
                {{ row.usageScopeText || labelOf(DRIVER_USAGE_SCOPE_OPTIONS, row.usageScope) }}
              </el-tag>
              <el-tag v-else-if="def.key === 'status'" :type="row.status ? 'success' : 'info'" size="small">
                {{ row.status ? '启用' : '停用' }}
              </el-tag>
              <span v-else-if="def.key === 'updateTime'">{{ formatDateTime(row.updateTime) }}</span>
              <span v-else>{{ cellText(row[def.key]) }}</span>
            </template>
          </el-table-column>

          <el-table-column label="操作" width="180" fixed="right" align="center">
            <template #default="{ row }">
              <el-button v-if="canEdit" link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
              <el-button v-if="canToggle" link type="warning" size="small" @click="toggleStatus(row)">
                {{ row.status ? '停用' : '启用' }}
              </el-button>
              <el-button v-if="canRemove" link type="danger" size="small" @click="handleDelete(row)">删除</el-button>
            </template>
          </el-table-column>
        </smart-table>
      </div>
    </div>

    <DriverFormDrawer v-model="drawerVisible" :driver-id="editingId" @done="loadPage" />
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
import DriverFormDrawer from './components/DriverFormDrawer.vue'
import { deleteDriver, getDriverFormOptions, getDriverPage, updateDriverStatus } from '@/api/capacity'
import { createExportTask, downloadExportTask, getExportTask } from '@/api/operation'
import type { ExportTask } from '@/types/operation'
import type { DriverVO } from '@/types/capacity'
import { DRIVER_USAGE_SCOPE_OPTIONS, VEHICLE_CLASS_OPTIONS, labelOf } from '@/utils/capacityDict'
import { formatDateTime } from '@/utils/operationDict'
import { useUserStore } from '@/stores/user'

defineOptions({ name: 'CapacityDriver' })

const userStore = useUserStore()
const canAdd = computed(() => userStore.hasPerm('capacity:driver:add'))
const canEdit = computed(() => userStore.hasPerm('capacity:driver:edit'))
const canToggle = computed(() => userStore.hasPerm('capacity:driver:toggle'))
const canRemove = computed(() => userStore.hasPerm('capacity:driver:remove'))

const deptFilterOptions = reactive<{ label: string; value: number }[]>([])

const schema: ColumnDef[] = [
  { key: 'driverName', label: '司机姓名', prop: 'driverName', width: 140, filterType: 'text' },
  { key: 'driverPhone', label: '电话', prop: 'driverPhone', width: 140, filterType: 'text' },
  {
    key: 'deptName',
    label: '所属机构',
    prop: 'deptName',
    minWidth: 160,
    filterType: 'select',
    filterOptions: deptFilterOptions
  },
  {
    key: 'usageScope',
    label: '使用范围',
    prop: 'usageScope',
    width: 130,
    filterType: 'select',
    filterOptions: DRIVER_USAGE_SCOPE_OPTIONS
  },
  {
    key: 'vehicleClass',
    label: '准驾车型',
    prop: 'vehicleClass',
    width: 110,
    align: 'center',
    filterType: 'select',
    filterOptions: VEHICLE_CLASS_OPTIONS.map((item) => ({ label: item, value: item }))
  },
  {
    key: 'licenseExpiryDate',
    label: '证件有效期',
    prop: 'licenseExpiryDate',
    width: 140,
    align: 'center',
    filterType: 'daterange'
  },
  {
    key: 'idCardNo',
    label: '身份证号',
    prop: 'idCardNo',
    minWidth: 180,
    filterType: 'text',
    defaultHidden: true
  },
  {
    key: 'status',
    label: '状态',
    prop: 'status',
    width: 90,
    align: 'center',
    filterType: 'select',
    filterOptions: [
      { label: '启用', value: 'true' },
      { label: '停用', value: 'false' }
    ]
  },
  { key: 'updateByName', label: '修改人', prop: 'updateByName', width: 110, filterType: 'text' },
  { key: 'updateTime', label: '修改时间', prop: 'updateTime', width: 170, filterType: 'none' }
]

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
} = useColumnConfig('capacity:driver', schema)

const tableRef = ref<InstanceType<typeof SmartTable>>()
const loading = ref(false)
const selectedIds = ref<number[]>([])
const rows = ref<DriverVO[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const sortState = reactive<{ sortBy?: string; sortOrder?: 'asc' | 'desc' }>({
  sortBy: undefined,
  sortOrder: undefined
})
const filters = reactive<Record<string, any>>({})
const textModes = reactive<Record<string, TextMatchMode>>({})

const drawerVisible = ref(false)
const editingId = ref<number | null>(null)

const visibleColumns = computed(() => schema.filter((item) => isVisible(item.key)))

function cellText(value: unknown) {
  if (value === null || value === undefined || value === '') return '—'
  return value
}

function initFilters() {
  schema.forEach((item) => {
    if (item.filterType === 'select' && item.selectMultiple) {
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

function buildFilterParams(): Record<string, string> {
  const params: Record<string, string> = {}
  schema.forEach((item) => {
    if (!isVisible(item.key)) return
    const value = filters[item.key]
    if (item.filterType === 'daterange') {
      const [start, end] = Array.isArray(value) ? value : []
      if (start || end) {
        params[`f_${item.key}`] = `${start ?? ''}~${end ?? ''}`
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
    const data = await getDriverPage({
      ...buildFilterParams(),
      page: page.value,
      pageSize: pageSize.value,
      sortBy: sortState.sortBy,
      sortOrder: sortState.sortOrder
    })
    rows.value = data.records || []
    total.value = data.total || 0
  } catch {
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function handleSizeChange() {
  page.value = 1
  void loadPage()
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
  void loadPage()
}

let textTimer: ReturnType<typeof setTimeout> | undefined

function onFilterChange(item: ColumnDef) {
  if (textTimer) clearTimeout(textTimer)
  const delay = item.filterType === 'text' ? 350 : 0
  textTimer = setTimeout(() => {
    page.value = 1
    void loadPage()
  }, delay)
}

function resetFilters() {
  initFilters()
  Object.keys(textModes).forEach((key) => delete textModes[key])
  sortState.sortBy = undefined
  sortState.sortOrder = undefined
  tableRef.value?.getTable()?.clearSort()
  page.value = 1
  void loadPage()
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
  void loadPage()
}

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
      taskType: 'driver',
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

function onSelectionChange(selection: DriverVO[]) {
  selectedIds.value = selection.map((row) => row.id)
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
    link.download = task.fileName || `司机列表_${task.id}.xlsx`
    link.click()
    URL.revokeObjectURL(url)
  } catch {
    // 请求层已提示
  }
}

function openCreate() {
  editingId.value = null
  drawerVisible.value = true
}

function openEdit(row: DriverVO) {
  editingId.value = row.id
  drawerVisible.value = true
}

async function toggleStatus(row: DriverVO) {
  try {
    await updateDriverStatus(row.id, !row.status)
    ElMessage.success('状态已更新')
    await loadPage()
  } catch {
    // 请求层已提示
  }
}

async function handleDelete(row: DriverVO) {
  try {
    await ElMessageBox.confirm(`确认删除司机「${row.driverName}」？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteDriver(row.id)
    ElMessage.success('已删除')
    await loadPage()
  } catch {
    // 请求层已提示
  }
}

async function loadDeptOptions() {
  try {
    const options = await getDriverFormOptions()
    deptFilterOptions.splice(0, deptFilterOptions.length,
      ...(options.depts || []).map((item) => ({ label: item.deptName, value: item.id })))
  } catch {
    // 下拉失败不阻塞列表
  }
}

onMounted(() => {
  initFilters()
  void loadColumnConfig()
  void loadDeptOptions()
  void loadPage()
})

onBeforeUnmount(() => {
  stopExportPolling()
  if (textTimer) clearTimeout(textTimer)
})
</script>

<style scoped>
.table-wrap {
  flex: 1;
  min-height: 0;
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
}

.export-task__main {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.export-task__status {
  font-size: 13px;
}

.export-task__status.is-success {
  color: var(--color-success);
}

.export-task__status.is-danger {
  color: var(--color-danger);
}

.export-task__status.is-muted {
  color: var(--color-text-secondary);
}

.export-task__status.is-running {
  color: var(--color-primary);
}

.export-task__time {
  color: var(--color-text-secondary);
  font-size: 12px;
}

.export-task__progress {
  color: var(--color-text-secondary);
  font-size: 12px;
}
</style>
