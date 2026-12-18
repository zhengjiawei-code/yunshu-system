<template>
  <div class="page-container">
    <div class="page-header">
      <div>
        <h2 class="page-header__title">车型管理</h2>
        <p class="page-header__desc">维护车型名称、车长与使用范围；列头可筛选、排序，支持列配置、导出与单元格复制</p>
      </div>
    </div>

    <div class="page-content">
      <div class="action-bar">
        <div class="action-left">
          <el-button v-if="canAdd" type="primary" @click="openCreate">新增车型</el-button>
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
          :fill-width="false"
          persist-key="capacity:vehicle-model"
          :column-order="columnOrder"
          :column-hidden="hiddenKeys"
          :column-sortable="sortableMap"
          class="model-table"
          empty-text="暂无匹配的车型"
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
            :fixed="def.key === 'modelName' ? 'left' : undefined"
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
                {{ row.usageScopeText || labelOf(USAGE_SCOPE_OPTIONS, row.usageScope) }}
              </el-tag>
              <el-tag v-else-if="def.key === 'status'" :type="row.status ? 'success' : 'info'" size="small">
                {{ row.status ? '启用' : '停用' }}
              </el-tag>
              <span v-else-if="def.key === 'updateTime'">{{ formatDateTime(row.updateTime) }}</span>
              <span v-else>{{ cellText(row[def.key]) }}</span>
            </template>
          </el-table-column>

          <!-- 操作列不做右侧固定：窄屏下固定列会盖住「修改时间」，让整表横向滚动更可控 -->
          <el-table-column label="操作" width="156" align="center">
            <template #default="{ row }">
              <el-button v-if="canEdit" link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
              <el-button v-if="canEdit" link type="warning" size="small" @click="toggleStatus(row)">
                {{ row.status ? '停用' : '启用' }}
              </el-button>
              <el-button v-if="canRemove" link type="danger" size="small" @click="handleDelete(row)">删除</el-button>
            </template>
          </el-table-column>
        </smart-table>
      </div>
    </div>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑车型' : '新增车型'" width="560px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px" @submit.prevent>
        <el-form-item label="车型名称" prop="modelName">
          <el-input v-model="form.modelName" maxlength="20" show-word-limit placeholder="如 9.6 米厢车" />
        </el-form-item>
        <el-form-item label="车长(米)" prop="lengthM">
          <el-input-number v-model="form.lengthM" :min="0.1" :max="99.9" :precision="1" :controls="false" class="w-full" />
        </el-form-item>
        <el-form-item label="使用范围" prop="usageScope">
          <el-select v-model="form.usageScope" class="w-full">
            <el-option v-for="item in USAGE_SCOPE_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.usageScope === 4" label="可用机构" prop="scopeDeptIds">
          <el-select v-model="form.scopeDeptIds" multiple filterable collapse-tags class="w-full" placeholder="选择可用机构">
            <el-option v-for="item in deptOptions" :key="item.id" :label="item.deptName" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sortOrder" :min="0" :controls="false" class="w-full" />
        </el-form-item>
        <el-form-item label="状态">
          <el-switch v-model="form.status" active-text="启用" inactive-text="停用" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="3" maxlength="500" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Tickets } from '@element-plus/icons-vue'
import SmartTable from '@/components/base/SmartTable.vue'
import ExportActions from '@/components/base/ExportActions.vue'
import ColumnFilter from '@/components/base/ColumnFilter.vue'
import ColumnSettingTrigger from '@/components/base/ColumnSettingTrigger.vue'
import type { ColumnDef, ColumnItemState } from '@/composables/useColumnConfig'
import { useColumnConfig } from '@/composables/useColumnConfig'
import type { TextMatchMode } from '@/utils/textFilter'
import {
  createVehicleModel,
  deleteVehicleModel,
  getVehicleFormOptions,
  getVehicleModelDetail,
  getVehicleModelPage,
  updateVehicleModel,
  updateVehicleModelStatus
} from '@/api/capacity'
import { createExportTask, downloadExportTask, getExportTask } from '@/api/operation'
import type { ExportTask } from '@/types/operation'
import type { DeptOption, VehicleModelVO } from '@/types/capacity'
import { USAGE_SCOPE_OPTIONS, labelOf } from '@/utils/capacityDict'
import { formatDateTime } from '@/utils/operationDict'
import { useUserStore } from '@/stores/user'

defineOptions({ name: 'CapacityVehicleModel' })

const userStore = useUserStore()
const canAdd = computed(() => userStore.hasPerm('capacity:vehicle_model:add'))
const canEdit = computed(() => userStore.hasPerm('capacity:vehicle_model:edit'))
const canRemove = computed(() => userStore.hasPerm('capacity:vehicle_model:remove'))

const deptFilterOptions = reactive<{ label: string; value: number }[]>([])

const schema: ColumnDef[] = [
  { key: 'modelName', label: '车型名称', prop: 'modelName', width: 120, filterType: 'text' },
  // 列宽按「表头文字 + 漏斗」实测需要值给：车长(米) 需 86px（98）、归属部门/使用范围需 91（100）、
  // 排序号无漏斗需 63（74）；列宽合计 1215，1440 视口表宽 1158 需横向滚动 57px（只影响末尾操作列）。
  { key: 'lengthM', label: '车长(米)', prop: 'lengthM', width: 98, align: 'right', filterType: 'numberrange' },
  {
    key: 'deptName',
    label: '归属部门',
    prop: 'deptName',
    width: 100,
    filterType: 'select',
    filterOptions: deptFilterOptions
  },
  {
    key: 'usageScope',
    label: '使用范围',
    prop: 'usageScope',
    width: 100,
    filterType: 'select',
    filterOptions: USAGE_SCOPE_OPTIONS
  },
  {
    key: 'status',
    label: '状态',
    prop: 'status',
    width: 76,
    align: 'center',
    filterType: 'select',
    filterOptions: [
      { label: '启用', value: 'true' },
      { label: '停用', value: 'false' }
    ]
  },
  // 「修改时间/修改人」紧跟在状态之后：13 列在 960 视口放不下（表宽 830 < 列宽合计 1215），
  // 这两列排在末尾时会被挤到横向滚动区，窄屏看起来像「整列消失」；前移到可见区后，
  // 1440/1280/960 三档首屏都能看到修改时间，剩余低频列（排序/备注/操作）靠横向滚动查看。
  // 修改时间 185：19 位时间串实测文本 140px，单元格内容区 = 列宽 - 45，185 下可完整显示
  { key: 'updateTime', label: '修改时间', prop: 'updateTime', width: 185, filterType: 'daterange' },
  { key: 'updateByName', label: '修改人', prop: 'updateByName', width: 120, filterType: 'text' },
  { key: 'sortOrder', label: '排序', prop: 'sortOrder', width: 74, align: 'center', filterType: 'none' },
  { key: 'remark', label: '备注', prop: 'remark', width: 80, filterType: 'text' }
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
} = useColumnConfig('capacity:vehicle-model', schema, {
  // 存量配置保存的是旧顺序（修改时间在末尾），仅改 schema 默认顺序不生效；
  // 用 moveAfter 把「修改时间/修改人」挪到状态之后，保证老用户也能在窄屏首屏看到时间列。
  moveAfter: { updateTime: 'status', updateByName: 'updateTime' }
})

const tableRef = ref<InstanceType<typeof SmartTable>>()
const loading = ref(false)
const selectedIds = ref<number[]>([])
const rows = ref<VehicleModelVO[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const sortState = reactive<{ sortBy?: string; sortOrder?: 'asc' | 'desc' }>({
  sortBy: undefined,
  sortOrder: undefined
})
const filters = reactive<Record<string, any>>({})
const textModes = reactive<Record<string, TextMatchMode>>({})

const dialogVisible = ref(false)
const saving = ref(false)
const formRef = ref<FormInstance>()
const deptOptions = ref<DeptOption[]>([])
const form = reactive({
  id: null as number | null,
  modelName: '',
  lengthM: 9.6,
  usageScope: 1,
  scopeDeptIds: [] as number[],
  sortOrder: 0,
  status: true,
  remark: ''
})

const rules: FormRules = {
  modelName: [{ required: true, message: '请输入车型名称', trigger: 'blur' }],
  lengthM: [{ required: true, message: '请输入车长', trigger: 'blur' }],
  usageScope: [{ required: true, message: '请选择使用范围', trigger: 'change' }],
  scopeDeptIds: [
    {
      validator: (_rule, value, callback) => {
        if (form.usageScope === 4 && (!value || value.length === 0)) {
          callback(new Error('请选择自定义可用机构'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ]
}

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
    const data = await getVehicleModelPage({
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
      taskType: 'vehicle-model',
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

function onSelectionChange(selection: VehicleModelVO[]) {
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
    link.download = task.fileName || `车型列表_${task.id}.xlsx`
    link.click()
    URL.revokeObjectURL(url)
  } catch {
    // 请求层已提示
  }
}

async function ensureDeptOptions() {
  if (deptOptions.value.length) return
  try {
    deptOptions.value = (await getVehicleFormOptions()).depts || []
  } catch {
    deptOptions.value = []
  }
}

async function loadDeptFilterOptions() {
  try {
    const options = await getVehicleFormOptions()
    deptFilterOptions.splice(0, deptFilterOptions.length,
      ...(options.depts || []).map((item) => ({ label: item.deptName, value: item.id })))
  } catch {
    // 下拉失败不阻塞列表
  }
}

function resetForm() {
  form.id = null
  form.modelName = ''
  form.lengthM = 9.6
  form.usageScope = 1
  form.scopeDeptIds = []
  form.sortOrder = 0
  form.status = true
  form.remark = ''
}

async function openCreate() {
  resetForm()
  await ensureDeptOptions()
  dialogVisible.value = true
}

async function openEdit(row: VehicleModelVO) {
  await ensureDeptOptions()
  try {
    const detail = await getVehicleModelDetail(row.id)
    form.id = detail.id
    form.modelName = detail.modelName
    form.lengthM = Number(detail.lengthM ?? 0)
    form.usageScope = detail.usageScope
    form.scopeDeptIds = detail.scopeDeptIds || []
    form.sortOrder = detail.sortOrder || 0
    form.status = detail.status !== false
    form.remark = detail.remark || ''
    dialogVisible.value = true
  } catch {
    // 请求层已提示
  }
}

async function submit() {
  if (!formRef.value) return
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  saving.value = true
  try {
    const payload = {
      modelName: form.modelName.trim(),
      lengthM: Number(form.lengthM),
      usageScope: form.usageScope,
      scopeDeptIds: form.usageScope === 4 ? form.scopeDeptIds : [],
      sortOrder: form.sortOrder || 0,
      status: form.status,
      remark: form.remark?.trim() || null
    }
    if (form.id) {
      await updateVehicleModel(form.id, payload)
      ElMessage.success('车型已更新')
    } else {
      await createVehicleModel(payload)
      ElMessage.success('车型已新增')
    }
    dialogVisible.value = false
    await loadPage()
  } catch {
    // 请求层已提示
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row: VehicleModelVO) {
  try {
    await updateVehicleModelStatus(row.id, !row.status)
    ElMessage.success('状态已更新')
    await loadPage()
  } catch {
    // 请求层已提示
  }
}

async function handleDelete(row: VehicleModelVO) {
  try {
    await ElMessageBox.confirm(`确认删除车型「${row.modelName}」？被车辆引用时将无法删除。`, '删除确认', {
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await deleteVehicleModel(row.id)
    ElMessage.success('已删除')
    await loadPage()
  } catch {
    // 请求层已提示
  }
}

onMounted(() => {
  initFilters()
  void loadColumnConfig()
  void loadDeptFilterOptions()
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

.model-table :deep(.el-table__header th) {
  height: 61px;
  padding: 2px 0;
}

.model-table :deep(.el-table__header th .cell) {
  overflow: visible;
  line-height: 1.4;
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

/* 表头左右留白收窄到 8px，让「车长(米)」这类短内容列不必为大内边距买单 */
.model-table :deep(.el-table__header th .cell) {
  padding-left: 8px;
  padding-right: 8px;
}

/* 正文左右留白与表头对齐到 8px：默认 12/22 会把「修改时间」这类 19 位时间串提前截断 */
.model-table :deep(.el-table__body td .cell) {
  padding-left: 8px;
  padding-right: 8px;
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

.w-full {
  width: 100%;
}
</style>
