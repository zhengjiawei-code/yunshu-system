<template>
  <div class="page-container">
    <div class="page-header">
      <div>
        <h2 class="page-header__title">客户档案</h2>
        <p class="page-header__desc">
          维护客户基本信息、发货人、业务员线路绑定、月结授权与合同；同名客户以电话区分
        </p>
      </div>
    </div>

    <div class="page-content">
      <div class="action-bar">
        <div class="action-left">
          <el-input
            v-model="quickFilters.keyword"
            class="keyword"
            placeholder="客户名称 / 电话 / 编码"
            clearable
            @keyup.enter="search"
          />
          <el-select v-model="quickFilters.customerNature" placeholder="客户性质" clearable class="filter">
            <el-option label="个人" :value="1" />
            <el-option label="企业" :value="2" />
          </el-select>
          <el-select v-model="quickFilters.customerType" placeholder="客户类型" clearable class="filter">
            <el-option v-for="item in CUSTOMER_TYPE_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
          <el-select v-model="quickFilters.status" placeholder="状态" clearable class="filter">
            <el-option label="启用" :value="1" />
            <el-option label="停用" :value="0" />
          </el-select>
          <el-button type="primary" @click="search">查询</el-button>
          <el-button @click="resetFilters">重置</el-button>
        </div>
        <div class="action-right">
          <el-button
            v-if="canExport"
            :icon="Download"
            :loading="exportSubmitting"
            @click="handleExport"
          >
            导出
          </el-button>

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
                    @click="handleExport"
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

          <el-button v-if="canAdd" type="primary" @click="openCreate">新增客户</el-button>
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
          stripe
          scrollbar-always-on
          show-overflow-tooltip
          show-summary
          :summary-method="summaryMethod"
          persist-key="customer:archive"
          :column-order="columnOrder"
          :column-hidden="hiddenKeys"
          :column-sortable="sortableMap"
          class="customer-table"
          :empty-text="emptyText"
          @sort-change="handleSortChange"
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
            :fixed="def.key === 'customerCode' ? 'left' : undefined"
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
              <template v-if="def.key === 'customerName'">
                <div class="customer-name is-link" @click="openView(row)">
                  <b>{{ row.customerName }}</b>
                  <span v-if="row.contactPhone" class="phone-suffix">{{ phoneSuffix(row.contactPhone) }}</span>
                </div>
                <div class="sub-text">{{ row.contactPhone }}</div>
              </template>
              <span v-else-if="def.key === 'customerNature'">{{ natureText(row.customerNature) }}</span>
              <span v-else-if="def.key === 'customerType'">{{ typeText(row.customerType) }}</span>
              <span v-else-if="def.key === 'memberLevel'">{{ memberText(row.memberLevel) }}</span>
              <span v-else-if="def.key === 'useScope'">{{ scopeText(row.useScope) }}</span>
              <div v-else-if="def.key === 'creditLimit'">
                <template v-if="row.creditLimit">
                  <div class="money">{{ money(row.creditLimit) }}</div>
                  <div class="sub-text">已用 {{ money(row.creditUsed) }}</div>
                </template>
                <span v-else>不限</span>
              </div>
              <el-tag v-else-if="def.key === 'monthlyAllowed'" :type="row.monthlyAllowed ? 'success' : 'info'" size="small">
                {{ row.monthlyAllowed ? '允许' : '否' }}
              </el-tag>
              <span v-else-if="def.key === 'monthlyPeriod'">{{ periodText(row.monthlyPeriod) }}</span>
              <el-tag v-else-if="def.key === 'signed'" :type="row.signed ? 'success' : 'info'" size="small">
                {{ row.signed ? '已签约' : '未签约' }}
              </el-tag>
              <el-tag v-else-if="def.key === 'status'" :type="row.status === 1 ? 'success' : 'danger'" size="small">
                {{ row.status === 1 ? '启用' : '停用' }}
              </el-tag>
              <span v-else-if="def.key === 'updateTime'">{{ formatDateTime(row.updateTime) }}</span>
              <span v-else>{{ cellText(row[def.key as keyof CustomerRecord]) }}</span>
            </template>
          </el-table-column>

          <el-table-column label="操作" width="170" fixed="right">
            <template #default="{ row }">
              <div class="row-actions">
                <el-button v-if="canEdit" link type="primary" @click="openEdit(row)">编辑</el-button>
                <el-button v-if="canToggle" link type="primary" @click="toggleStatus(row)">
                  {{ row.status === 1 ? '停用' : '启用' }}
                </el-button>
                <el-button v-if="canRemove" link type="danger" @click="remove(row)">删除</el-button>
              </div>
            </template>
          </el-table-column>
        </smart-table>
      </div>

      <div class="pager">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          background
          :total="total"
          :page-sizes="[20, 50, 100]"
          layout="total, sizes, prev, pager, next"
          @current-change="loadPage"
          @size-change="handleSizeChange"
        />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onActivated, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Download, Tickets } from '@element-plus/icons-vue'
import SmartTable from '@/components/base/SmartTable.vue'
import ColumnFilter from '@/components/base/ColumnFilter.vue'
import ColumnSettingTrigger from '@/components/base/ColumnSettingTrigger.vue'
import type { ColumnDef, ColumnItemState, ColumnOption } from '@/composables/useColumnConfig'
import { useColumnConfig } from '@/composables/useColumnConfig'
import type { TextMatchMode } from '@/utils/textFilter'
import { formatDateTime } from '@/utils/operationDict'
import { createExportTask, downloadExportTask, getExportTask } from '@/api/operation'
import { deleteCustomer, getCustomerPage, updateCustomerStatus } from '@/api/customer'
import { getManageScope } from '@/api/system/dept'
import type { ExportTask } from '@/types/operation'
import type { CustomerRecord } from '@/types/customer'
import type { ManageScopeNode } from '@/types/dept'
import { useUserStore } from '@/stores/user'

defineOptions({ name: 'CustomerArchive' })

const NATURE_OPTIONS: ColumnOption[] = [
  { label: '个人', value: 1 },
  { label: '企业', value: 2 }
]
const CUSTOMER_TYPE_OPTIONS: ColumnOption[] = [
  { label: '散户', value: 1 },
  { label: '三方', value: 2 },
  { label: '厂家', value: 3 },
  { label: '项目客户', value: 4 }
]
const MEMBER_LEVEL_OPTIONS: ColumnOption[] = [
  { label: '非会员', value: 0 },
  { label: '普通会员', value: 1 },
  { label: 'VIP会员', value: 2 },
  { label: 'SVIP会员', value: 3 }
]
const USE_SCOPE_OPTIONS: ColumnOption[] = [
  { label: '全部', value: 1 },
  { label: '本机构', value: 2 },
  { label: '本机构及下级', value: 3 },
  { label: '指定机构', value: 4 }
]
const MONTHLY_OPTIONS: ColumnOption[] = [
  { label: '允许', value: 1 },
  { label: '否', value: 0 }
]
const MONTHLY_PERIOD_OPTIONS: ColumnOption[] = [
  { label: '一月一结', value: 1 },
  { label: '一月两结', value: 2 },
  { label: '二月一结', value: 3 },
  { label: '三月一结', value: 4 },
  { label: '四月一结', value: 5 }
]
const SIGNED_OPTIONS: ColumnOption[] = [
  { label: '已签约', value: 1 },
  { label: '未签约', value: 0 }
]
const STATUS_OPTIONS: ColumnOption[] = [
  { label: '启用', value: 1 },
  { label: '停用', value: 0 }
]

const router = useRouter()
const userStore = useUserStore()
const canAdd = computed(() => userStore.hasPerm('customer:archive:add'))
const canEdit = computed(() => userStore.hasPerm('customer:archive:edit'))
const canToggle = computed(() => userStore.hasPerm('customer:archive:toggle'))
const canRemove = computed(() => userStore.hasPerm('customer:archive:remove'))
const canExport = computed(() => userStore.hasPerm('customer:archive:export'))

const deptFilterOptions = reactive<ColumnOption[]>([])

/** 列声明与系统列表一致：性质/类型、月结/签约各自独立成列 */
const schema: ColumnDef[] = [
  { key: 'customerCode', label: '客户编码', prop: 'customerCode', width: 160, filterType: 'text', filterMode: 'multi', locked: true },
  { key: 'customerName', label: '客户名称', prop: 'customerName', minWidth: 180, filterType: 'text', filterMode: 'multi' },
  { key: 'contactPhone', label: '客户电话', prop: 'contactPhone', width: 140, filterType: 'text', filterMode: 'multi', defaultHidden: true },
  { key: 'customerNature', label: '性质', prop: 'customerNature', width: 90, align: 'center', filterType: 'select', filterOptions: NATURE_OPTIONS },
  { key: 'customerType', label: '类型', prop: 'customerType', width: 90, align: 'center', filterType: 'select', filterOptions: CUSTOMER_TYPE_OPTIONS },
  { key: 'monthlyAllowed', label: '月结', prop: 'monthlyAllowed', width: 90, align: 'center', filterType: 'select', filterOptions: MONTHLY_OPTIONS },
  { key: 'signed', label: '签约', prop: 'signed', width: 110, align: 'center', filterType: 'select', filterOptions: SIGNED_OPTIONS },
  { key: 'status', label: '状态', prop: 'status', width: 90, align: 'center', filterType: 'select', filterOptions: STATUS_OPTIONS, locked: true },
  { key: 'memberLevel', label: '会员', prop: 'memberLevel', width: 100, align: 'center', filterType: 'select', filterOptions: MEMBER_LEVEL_OPTIONS, defaultHidden: true },
  { key: 'companyName', label: '公司名称', prop: 'companyName', minWidth: 180, filterType: 'text', defaultHidden: true },
  { key: 'deptName', label: '所属组织', prop: 'deptName', minWidth: 130, filterType: 'select', filterOptions: deptFilterOptions },
  { key: 'useScope', label: '使用范围', prop: 'useScope', width: 120, align: 'center', filterType: 'select', filterOptions: USE_SCOPE_OPTIONS, defaultHidden: true },
  { key: 'creditLimit', label: '授信(元)', prop: 'creditLimit', width: 180, align: 'right', filterType: 'numberrange' },
  { key: 'monthlyPeriod', label: '月结账期', prop: 'monthlyPeriod', width: 110, align: 'center', filterType: 'select', filterOptions: MONTHLY_PERIOD_OPTIONS, defaultHidden: true },
  { key: 'signTime', label: '签约时间', prop: 'signTime', width: 120, align: 'center', filterType: 'none', defaultHidden: true },
  { key: 'contractValidTo', label: '合同到期', prop: 'contractValidTo', width: 120, align: 'center', filterType: 'none', defaultHidden: true },
  { key: 'remark', label: '备注', prop: 'remark', minWidth: 160, filterType: 'text', defaultHidden: true },
  { key: 'updateTime', label: '修改时间', prop: 'updateTime', width: 170, filterType: 'daterange', defaultHidden: true }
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
} = useColumnConfig('customer:archive', schema)

const tableRef = ref<InstanceType<typeof SmartTable>>()
const loading = ref(false)
const rows = ref<CustomerRecord[]>([])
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
const quickFilters = reactive<{
  keyword: string
  customerNature?: number
  customerType?: number
  status?: number
}>({ keyword: '' })

let activatedOnce = false

const visibleColumns = computed(() => schema.filter((item) => isVisible(item.key)))
const emptyText = computed(() => (loading.value ? ' ' : '暂无匹配的客户'))

function cellText(value: unknown) {
  if (value === null || value === undefined || value === '') return '—'
  return value
}

function phoneSuffix(phone?: string) {
  if (!phone) return ''
  return phone.length <= 4 ? `（${phone}）` : `（尾号${phone.slice(-4)}）`
}

function natureText(value: number) {
  return value === 2 ? '企业' : '个人'
}

function typeText(value: number) {
  return CUSTOMER_TYPE_OPTIONS.find((item) => item.value === value)?.label || '—'
}

function memberText(value: number) {
  return MEMBER_LEVEL_OPTIONS.find((item) => item.value === value)?.label || '—'
}

function scopeText(value: number) {
  return USE_SCOPE_OPTIONS.find((item) => item.value === value)?.label || '—'
}

function periodText(value?: number) {
  if (!value) return '—'
  return MONTHLY_PERIOD_OPTIONS.find((item) => item.value === value)?.label || '—'
}

function money(value?: number) {
  return Number(value || 0).toFixed(2)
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

/** 顶部快捷筛选 → 普通查询参数；空值不传 */
function buildQuickParams(): Record<string, string> {
  const params: Record<string, string> = {}
  const keyword = quickFilters.keyword.trim()
  if (keyword) params.keyword = keyword
  if (quickFilters.customerNature !== undefined) params.customerNature = String(quickFilters.customerNature)
  if (quickFilters.customerType !== undefined) params.customerType = String(quickFilters.customerType)
  if (quickFilters.status !== undefined) params.status = String(quickFilters.status)
  return params
}

function indexMethod(index: number): number {
  return (page.value - 1) * pageSize.value + index + 1
}

async function loadPage() {
  loading.value = true
  try {
    const result = await getCustomerPage({
      ...buildFilterParams(),
      ...buildQuickParams(),
      page: page.value,
      pageSize: pageSize.value,
      sortBy: sortState.sortBy,
      sortOrder: sortState.sortOrder
    })
    rows.value = result.records || []
    total.value = result.total || 0
    summary.value = { creditLimit: result.summary?.creditLimit || 0 }
  } catch (error) {
    rows.value = []
    total.value = 0
    summary.value = {}
    ElMessage.error((error as { message?: string })?.message || '客户列表加载失败')
  } finally {
    loading.value = false
  }
}

function search() {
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

function onFilterChange(item: ColumnDef) {
  if (textTimer) clearTimeout(textTimer)
  const delay = item.filterType === 'text' ? 300 : 0
  textTimer = setTimeout(() => {
    page.value = 1
    loadPage()
  }, delay)
}

function resetFilters() {
  quickFilters.keyword = ''
  quickFilters.customerNature = undefined
  quickFilters.customerType = undefined
  quickFilters.status = undefined
  initFilters()
  Object.keys(textModes).forEach((key) => delete textModes[key])
  sortState.sortBy = undefined
  sortState.sortOrder = undefined
  tableRef.value?.getTable()?.clearSort()
  page.value = 1
  loadPage()
}

/** 合计：仅汇总当前筛选范围内的授信金额，已用额度由授信服务实时计算不汇总 */
function summaryMethod({ columns }: { columns: Array<{ label: string }> }) {
  return columns.map((column, index) => {
    if (index === 0) return `合计（共 ${total.value} 个客户）`
    const def = schema.find((item) => item.label === column.label)
    if (!def || def.key !== 'creditLimit' || !isVisible(def.key)) return ''
    const value = summary.value.creditLimit
    return value === undefined || value === null ? '—' : money(value)
  })
}

/* ------------------------------ 列配置 ------------------------------ */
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

async function loadDeptOptions() {
  try {
    const scope = await getManageScope()
    const list: ColumnOption[] = []
    const walk = (nodes: ManageScopeNode[]) => {
      nodes.forEach((node) => {
        list.push({ label: node.deptName, value: node.id })
        if (node.children?.length) walk(node.children)
      })
    }
    walk(scope.tree || [])
    deptFilterOptions.splice(0, deptFilterOptions.length, ...list)
  } catch {
    // 机构下拉失败不阻断列表
  }
}

/* ------------------------------ 新增 / 编辑 ------------------------------ */
function openCreate() {
  router.push({ name: 'CustomerArchiveCreate' })
}

function openView(row: CustomerRecord) {
  router.push({ name: 'CustomerArchiveDetail', params: { id: String(row.id) } })
}

function openEdit(row: CustomerRecord) {
  router.push({ name: 'CustomerArchiveEdit', params: { id: String(row.id) } })
}

async function toggleStatus(row: CustomerRecord) {
  try {
    await updateCustomerStatus(row.id, row.status === 1 ? 0 : 1)
    ElMessage.success('状态已更新')
    await loadPage()
  } catch (error) {
    ElMessage.error((error as { message?: string })?.message || '操作失败')
  }
}

async function remove(row: CustomerRecord) {
  try {
    await ElMessageBox.confirm(`确定删除客户「${row.customerName}」吗？有运单引用时只能停用。`, '删除确认', {
      type: 'warning'
    })
    await deleteCustomer(row.id)
    ElMessage.success('删除成功')
    await loadPage()
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error((error as { message?: string })?.message || '删除失败')
    }
  }
}

/* ------------------------------ 异步导出 ------------------------------ */
const exportTasks = ref<ExportTask[]>([])
const exportSubmitting = ref(false)
let exportTimer: number | undefined

const activeExportCount = computed(
  () => exportTasks.value.filter((item) => item.status === 0 || item.status === 10).length
)

async function handleExport() {
  if (exportSubmitting.value) return
  exportSubmitting.value = true
  try {
    const columns = visibleColumns.value.map((item) => item.key)
    const result = await createExportTask({
      taskType: 'customer',
      filters: { ...buildFilterParams(), ...buildQuickParams() },
      sort: { sortBy: sortState.sortBy, sortOrder: sortState.sortOrder },
      columns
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
    link.download = task.fileName || `客户档案_${task.id}.xlsx`
    link.click()
    URL.revokeObjectURL(url)
  } catch {
    // 请求层已提示
  }
}

onMounted(() => {
  initFilters()
  loadColumnConfig()
  loadDeptOptions()
  loadPage()
})

/** keep-alive 下每次回到列表都重新拉取，保证新增/编辑后数据刷新 */
onActivated(() => {
  if (activatedOnce) loadPage()
  else activatedOnce = true
})

onBeforeUnmount(() => {
  stopExportPolling()
  if (textTimer) clearTimeout(textTimer)
})
</script>

<style scoped>
.keyword {
  width: 230px;
}

.filter {
  width: 130px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  padding: 12px 0;
}

.table-wrap {
  flex: 1;
  min-height: 0;
}

.customer-table :deep(.el-table__header th) {
  height: 61px;
  padding: 2px 0;
}

.customer-table :deep(.el-table__header th .cell) {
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

.customer-name {
  display: flex;
  align-items: center;
  gap: 4px;
}

.customer-name.is-link {
  cursor: pointer;
}

.customer-name.is-link:hover b {
  color: var(--color-primary);
}

.phone-suffix {
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
}

.sub-text {
  color: var(--color-text-placeholder);
  font-size: var(--font-size-extra-small);
}

.money {
  font-variant-numeric: tabular-nums;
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
