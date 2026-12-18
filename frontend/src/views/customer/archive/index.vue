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

    <div class="archive-body">
      <div class="stat-grid" :class="{ 'is-loading': statsLoading }">
        <div class="stat-card">
          <div class="stat-icon is-blue">
            <el-icon><OfficeBuilding /></el-icon>
          </div>
          <div class="stat-body">
            <div class="stat-label">客户总数</div>
            <div class="stat-value">{{ formatInt(stats.total) }}</div>
            <div class="stat-sub">覆盖 {{ stats.orgCount }} 个营业机构</div>
          </div>
        </div>
        <div class="stat-card">
          <div class="stat-icon is-green">
            <el-icon><CreditCard /></el-icon>
          </div>
          <div class="stat-body">
            <div class="stat-label">月结客户</div>
            <div class="stat-value">{{ formatInt(stats.monthly) }}</div>
            <div class="stat-sub">占客户总量 {{ monthlyPercent }}%</div>
          </div>
        </div>
        <div class="stat-card">
          <div class="stat-icon is-amber">
            <el-icon><Plus /></el-icon>
          </div>
          <div class="stat-body">
            <div class="stat-label">本月新增</div>
            <div class="stat-value">{{ formatInt(stats.monthNew) }}</div>
            <div class="stat-sub">{{ monthDeltaText }}</div>
          </div>
        </div>
        <div class="stat-card">
          <div class="stat-icon is-red">
            <el-icon><Warning /></el-icon>
          </div>
          <div class="stat-body">
            <div class="stat-label">授信预警</div>
            <div class="stat-value is-red">{{ formatInt(stats.creditWarning) }}</div>
            <div class="stat-sub">额度使用率 ≥ 80%</div>
          </div>
        </div>
      </div>

      <div class="archive-card">
        <div class="archive-toolbar">
          <div class="toolbar-left">
            <el-input
              v-model="keyword"
              class="search-input"
              placeholder="客户名称 / 电话 / 编码"
              clearable
              @keyup.enter="search"
            />
            <el-select v-model="natureFilter" class="filter-select" placeholder="客户性质" clearable>
              <el-option v-for="item in NATURE_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
            <el-select v-model="typeFilter" class="filter-select" placeholder="客户类型" clearable>
              <el-option
                v-for="item in CUSTOMER_TYPE_OPTIONS"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
            <el-select v-model="statusFilter" class="filter-select" placeholder="状态" clearable>
              <el-option label="启用" :value="1" />
              <el-option label="停用" :value="0" />
            </el-select>
            <el-button class="btn-dark" @click="search">查询</el-button>
            <el-button @click="resetFilters">重置</el-button>
          </div>
          <div class="toolbar-right">
            <ExportActions
              v-if="canExport"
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
              :auto-hidden-keys="responsiveHiddenKeys"
              :forced-visible-keys="forcedVisibleKeys"
              @update:states="onStatesUpdate"
              @force-visible="onForceColumnVisible"
              @unforce-visible="onUnforceColumnVisible"
              @save="handleColumnSave"
              @reset="handleColumnReset"
            />

            <el-button v-if="canAdd" class="btn-dark" :icon="Plus" @click="openCreate">新增客户</el-button>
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
            :column-responsive="responsiveColumns"
            :column-force-visible="forcedVisibleKeys"
            :column-flex="flexColumns"
            :column-max-width="maxWidthColumns"
            class="customer-table"
            :empty-text="emptyText"
            @responsive-hidden-change="onResponsiveHiddenChange"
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
              :min-width="def.width ? undefined : (def.minWidth || 120)"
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
                <span v-if="def.key === 'customerCode'" class="code-link" :title="row.customerCode" @click="openView(row)">
                  {{ cellText(row.customerCode) }}
                </span>
                <span v-else-if="def.key === 'customerName'">{{ cellText(row.customerName) }}</span>
                <span v-else-if="def.key === 'customerNature'">{{ natureText(row.customerNature) }}</span>
                <span v-else-if="def.key === 'customerType'">{{ typeText(row.customerType) }}</span>
                <span v-else-if="def.key === 'memberLevel'">{{ memberText(row.memberLevel) }}</span>
                <span v-else-if="def.key === 'useScope'">{{ scopeText(row.useScope) }}</span>
                <template v-else-if="def.key === 'creditLimit'">
                  <span v-if="!row.creditLimit">不限</span>
                  <div v-else class="credit-cell" :title="`授信 ${money(row.creditLimit)}，已用 ${money(row.creditUsed)}`">
                    <div class="money">{{ money(row.creditLimit) }}</div>
                    <div class="sub-text">已用 {{ money(row.creditUsed) }}</div>
                    <el-progress
                      class="credit-progress"
                      :percentage="creditPercent(row)"
                      :stroke-width="4"
                      :show-text="false"
                      :color="creditBarColor(row)"
                    />
                  </div>
                </template>
                <span v-else-if="def.key === 'creditUsed'" class="money">{{ money(row.creditUsed) }}</span>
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
                <span v-else-if="def.key === 'signTime' || def.key === 'contractValidTo'">
                  {{ cellText(row[def.key]) }}
                </span>
                <span v-else>{{ cellText(row[def.key]) }}</span>
              </template>
            </el-table-column>

            <el-table-column label="操作" width="160" fixed="right">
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

        <div class="archive-footer">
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
  </div>
</template>

<script setup lang="ts">
import { computed, onActivated, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  CreditCard,
  OfficeBuilding,
  Plus,
  Tickets,
  Warning
} from '@element-plus/icons-vue'
import SmartTable from '@/components/base/SmartTable.vue'
import ColumnFilter from '@/components/base/ColumnFilter.vue'
import ColumnSettingTrigger from '@/components/base/ColumnSettingTrigger.vue'
import ExportActions from '@/components/base/ExportActions.vue'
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

interface ArchiveStats {
  total: number
  orgCount: number
  monthly: number
  monthNew: number
  monthDelta: number
  creditWarning: number
}

const router = useRouter()
const userStore = useUserStore()
const canAdd = computed(() => userStore.hasPerm('customer:archive:add'))
const canEdit = computed(() => userStore.hasPerm('customer:archive:edit'))
const canToggle = computed(() => userStore.hasPerm('customer:archive:toggle'))
const canRemove = computed(() => userStore.hasPerm('customer:archive:remove'))
const canExport = computed(() => userStore.hasPerm('customer:archive:export'))

const deptFilterOptions = reactive<ColumnOption[]>([])

/** 列声明与系统列表一致：名称/电话、性质/类型、月结/签约各自独立成列 */
const schema: ColumnDef[] = [
  { key: 'customerCode', label: '客户编码', prop: 'customerCode', minWidth: 170, maxWidth: 240, flex: 1.2, priority: 100, filterType: 'text', filterMode: 'multi', locked: true },
  { key: 'customerName', label: '客户名称', prop: 'customerName', minWidth: 190, maxWidth: 320, flex: 2, priority: 100, filterType: 'text', filterMode: 'multi' },
  { key: 'contactPhone', label: '客户电话', prop: 'contactPhone', minWidth: 142, maxWidth: 200, flex: 1, priority: 100, filterType: 'text', filterMode: 'multi' },
  { key: 'customerNature', label: '性质', prop: 'customerNature', width: 74, priority: 50, hideBelow: 1340, align: 'center', filterType: 'select', filterOptions: NATURE_OPTIONS },
  { key: 'customerType', label: '类型', prop: 'customerType', width: 82, priority: 50, hideBelow: 1340, align: 'center', filterType: 'select', filterOptions: CUSTOMER_TYPE_OPTIONS },
  { key: 'monthlyAllowed', label: '月结', prop: 'monthlyAllowed', width: 72, priority: 50, hideBelow: 1340, align: 'center', filterType: 'select', filterOptions: MONTHLY_OPTIONS },
  { key: 'signed', label: '签约', prop: 'signed', width: 72, priority: 50, hideBelow: 1340, align: 'center', filterType: 'select', filterOptions: SIGNED_OPTIONS },
  { key: 'status', label: '状态', prop: 'status', width: 72, priority: 100, align: 'center', filterType: 'select', filterOptions: STATUS_OPTIONS, locked: true },
  { key: 'deptName', label: '所属组织', prop: 'deptName', minWidth: 130, maxWidth: 190, flex: 1, priority: 20, hideBelow: 1600, filterType: 'select', filterOptions: deptFilterOptions },
  { key: 'creditLimit', label: '授信(元)', prop: 'creditLimit', minWidth: 134, maxWidth: 180, flex: 0.8, priority: 20, hideBelow: 1600, align: 'right', filterType: 'numberrange' },
  { key: 'creditUsed', label: '已用额度(元)', prop: 'creditUsed', width: 140, priority: 10, hideBelow: 1600, align: 'right', filterType: 'none', defaultHidden: true },
  { key: 'memberLevel', label: '会员', prop: 'memberLevel', width: 110, priority: 10, hideBelow: 1600, align: 'center', filterType: 'select', filterOptions: MEMBER_LEVEL_OPTIONS, defaultHidden: true },
  { key: 'companyName', label: '公司名称', prop: 'companyName', minWidth: 180, priority: 10, hideBelow: 1600, filterType: 'text', defaultHidden: true },
  { key: 'useScope', label: '使用范围', prop: 'useScope', width: 120, priority: 10, hideBelow: 1600, align: 'center', filterType: 'select', filterOptions: USE_SCOPE_OPTIONS, defaultHidden: true },
  { key: 'monthlyPeriod', label: '月结账期', prop: 'monthlyPeriod', width: 110, priority: 10, hideBelow: 1600, align: 'center', filterType: 'select', filterOptions: MONTHLY_PERIOD_OPTIONS, defaultHidden: true },
  { key: 'signTime', label: '签约时间', prop: 'signTime', width: 120, priority: 10, hideBelow: 1600, align: 'center', filterType: 'daterange', defaultHidden: true },
  { key: 'contractValidTo', label: '合同到期', prop: 'contractValidTo', width: 120, priority: 10, hideBelow: 1600, align: 'center', filterType: 'none', defaultHidden: true },
  { key: 'remark', label: '备注', prop: 'remark', minWidth: 160, priority: 10, hideBelow: 1600, filterType: 'text', defaultHidden: true },
  { key: 'updateTime', label: '修改时间', prop: 'updateTime', width: 170, priority: 10, hideBelow: 1600, filterType: 'daterange', defaultHidden: true }
]

const responsiveColumns = Object.fromEntries(
  schema.map((def) => [def.key, { priority: def.priority, hideBelow: def.hideBelow }])
)
const flexColumns = Object.fromEntries(
  schema.filter((def) => def.flex).map((def) => [def.key, def.flex as number])
)
const maxWidthColumns = Object.fromEntries(
  schema.filter((def) => def.maxWidth).map((def) => [def.key, def.maxWidth as number])
)
const responsiveHiddenKeys = ref<string[]>([])
const forcedVisibleKeys = ref<string[]>([])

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
const selectedIds = ref<number[]>([])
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

const keyword = ref('')
const natureFilter = ref<number | ''>('')
const typeFilter = ref<number | ''>('')
const statusFilter = ref<number | ''>('')

const statsLoading = ref(false)
const stats = reactive<ArchiveStats>({
  total: 0,
  orgCount: 0,
  monthly: 0,
  monthNew: 0,
  monthDelta: 0,
  creditWarning: 0
})

const intFormatter = new Intl.NumberFormat('zh-CN', { maximumFractionDigits: 0 })

const visibleColumns = computed(() => schema.filter((item) => isVisible(item.key)))
const emptyText = computed(() => (loading.value ? ' ' : '暂无匹配的客户'))

const monthlyPercent = computed(() =>
  stats.total > 0 ? ((stats.monthly / stats.total) * 100).toFixed(1) : '0.0'
)

const monthDeltaText = computed(() => {
  const delta = stats.monthDelta
  if (delta > 0) return `较上月 +${delta}`
  if (delta < 0) return `较上月 ${delta}`
  return '较上月 0'
})

function formatInt(value?: number) {
  return intFormatter.format(Number(value || 0))
}

function cellText(value: unknown) {
  if (value === null || value === undefined || value === '') return '—'
  return value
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

function creditPercent(row: Record<string, any>) {
  const limit = Number(row.creditLimit || 0)
  const used = Number(row.creditUsed || 0)
  if (limit <= 0) return 0
  return Math.min(100, Math.max(0, Math.round((used / limit) * 100)))
}

function creditBarColor(row: Record<string, any>) {
  const percent = creditPercent(row)
  if (percent >= 80) return '#f04438'
  if (percent >= 60) return '#f79009'
  return '#3f608f'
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

/** 顶部快捷筛选参数 */
function buildQuickParams(): Record<string, string | number> {
  const params: Record<string, string | number> = {}
  if (keyword.value.trim()) params.keyword = keyword.value.trim()
  if (natureFilter.value !== '') params.customerNature = natureFilter.value
  if (typeFilter.value !== '') params.customerType = typeFilter.value
  if (statusFilter.value !== '') params.status = statusFilter.value
  return params
}

function indexMethod(index: number): number {
  return (page.value - 1) * pageSize.value + index + 1
}

async function loadPage() {
  loading.value = true
  try {
    const result = await getCustomerPage({
      ...buildQuickParams(),
      ...buildFilterParams(),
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

async function loadStats() {
  statsLoading.value = true
  try {
    const first = await getCustomerPage({ page: 1, pageSize: 200 })
    const totalCount = first.total || 0
    let all = [...(first.records || [])]
    const pageCount = Math.ceil(totalCount / 200)
    if (pageCount > 1) {
      const rest = await Promise.all(
        Array.from({ length: pageCount - 1 }, (_, index) =>
          getCustomerPage({ page: index + 2, pageSize: 200 })
        )
      )
      rest.forEach((item) => {
        all = all.concat(item.records || [])
      })
    }

    stats.total = totalCount
    stats.orgCount = new Set(all.map((item) => item.deptId).filter(Boolean)).size
    stats.monthly = all.filter((item) => Number(item.monthlyAllowed) === 1).length

    const now = new Date()
    const monthStart = new Date(now.getFullYear(), now.getMonth(), 1).getTime()
    const prevMonthStart = new Date(now.getFullYear(), now.getMonth() - 1, 1).getTime()
    const createTime = (item: CustomerRecord) =>
      item.createTime ? new Date(item.createTime).getTime() : 0
    const monthNew = all.filter((item) => createTime(item) >= monthStart).length
    const prevNew = all.filter((item) => {
      const value = createTime(item)
      return value >= prevMonthStart && value < monthStart
    }).length
    stats.monthNew = monthNew
    stats.monthDelta = monthNew - prevNew

    stats.creditWarning = all.filter((item) => {
      const limit = Number(item.creditLimit || 0)
      const used = Number(item.creditUsed || 0)
      return limit > 0 && used / limit >= 0.8
    }).length
  } catch {
    // 统计失败不阻断列表
  } finally {
    statsLoading.value = false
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
  keyword.value = ''
  natureFilter.value = ''
  typeFilter.value = ''
  statusFilter.value = ''
  initFilters()
  Object.keys(textModes).forEach((key) => delete textModes[key])
  sortState.sortBy = undefined
  sortState.sortOrder = undefined
  tableRef.value?.getTable()?.clearSort()
  page.value = 1
  loadPage()
}

/** 合计：仅汇总当前筛选范围内的授信金额 */
function summaryMethod({ columns }: { columns: Array<{ label: string }> }) {
  return columns.map((column, index) => {
    if (index === 0) return '合计'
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

function onResponsiveHiddenChange(keys: string[]) {
  responsiveHiddenKeys.value = keys
}

function onForceColumnVisible(key: string) {
  if (!forcedVisibleKeys.value.includes(key)) {
    forcedVisibleKeys.value = [...forcedVisibleKeys.value, key]
  }
}

function onUnforceColumnVisible(key: string) {
  forcedVisibleKeys.value = forcedVisibleKeys.value.filter((item) => item !== key)
}

async function handleColumnSave() {
  await saveColumnConfig()
}

async function handleColumnReset() {
  await resetColumnConfig()
  forcedVisibleKeys.value = []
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

/* ------------------------------ 新增 / 编辑 / 查看 ------------------------------ */
function openCreate() {
  router.push({ name: 'CustomerArchiveCreate' })
}

function openEdit(row: CustomerRecord) {
  router.push({ name: 'CustomerArchiveEdit', params: { id: String(row.id) } })
}

function openView(row: CustomerRecord) {
  router.push({ name: 'CustomerArchiveDetail', params: { id: String(row.id) } })
}

async function toggleStatus(row: CustomerRecord) {
  try {
    await updateCustomerStatus(row.id, row.status === 1 ? 0 : 1)
    ElMessage.success('状态已更新')
    await loadPage()
    await loadStats()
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
    await loadStats()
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

async function handleExport(ids?: number[]) {
  if (exportSubmitting.value) return
  exportSubmitting.value = true
  try {
    const filters: Record<string, string> = {
      ...buildFilterParams(),
      ...Object.fromEntries(Object.entries(buildQuickParams()).map(([key, value]) => [key, String(value)]))
    }
    const result = await createExportTask({
      taskType: 'customer',
      filters,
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

function onSelectionChange(selection: CustomerRecord[]) {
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
  loadStats()
})

/** keep-alive 下每次回到列表都重新拉取，保证新增/编辑后数据刷新 */
let activatedOnce = false
onActivated(() => {
  if (activatedOnce) {
    loadPage()
    loadStats()
  } else {
    activatedOnce = true
  }
})

onBeforeUnmount(() => {
  stopExportPolling()
  if (textTimer) clearTimeout(textTimer)
})
</script>

<style scoped>
.archive-body {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  transition: opacity 0.2s;
}

.stat-grid.is-loading {
  opacity: 0.7;
}

.stat-card {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 16px 18px;
  background: #fff;
  border: 1px solid #e4e7ec;
  border-radius: 10px;
  box-shadow: 0 1px 2px rgba(16, 24, 40, 0.04);
}

.stat-icon {
  width: 40px;
  height: 40px;
  flex: none;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 10px;
  font-size: 20px;
}

.stat-icon.is-blue {
  background: #eaf2ff;
  color: #2f6fd0;
}

.stat-icon.is-green {
  background: #e9f8f0;
  color: #12b76a;
}

.stat-icon.is-amber {
  background: #fff6e6;
  color: #f79009;
}

.stat-icon.is-red {
  background: #feeceb;
  color: #f04438;
}

.stat-body {
  min-width: 0;
}

.stat-label {
  font-size: 12px;
  color: #667085;
}

.stat-value {
  margin-top: 2px;
  font-size: 24px;
  font-weight: 600;
  line-height: 1.2;
  color: #101828;
  font-variant-numeric: tabular-nums;
}

.stat-value.is-red {
  color: #d92d20;
}

.stat-sub {
  margin-top: 3px;
  font-size: 12px;
  color: #98a2b3;
}

.archive-card {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  background: #fff;
  border: 1px solid #e4e7ec;
  border-radius: 10px;
  box-shadow: 0 1px 2px rgba(16, 24, 40, 0.04);
  overflow: hidden;
}

.archive-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 16px;
  border-bottom: 1px solid #eef0f4;
  flex-wrap: wrap;
}

.toolbar-left {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  min-width: 0;
}

.toolbar-right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex: none;
}

.search-input {
  width: 220px;
}

.filter-select {
  width: 112px;
}

.btn-dark {
  background: #1f2d3d;
  border-color: #1f2d3d;
  color: #fff;
}

.btn-dark:hover,
.btn-dark:focus {
  background: #2b3b4f;
  border-color: #2b3b4f;
  color: #fff;
}

.table-wrap {
  flex: 1;
  min-height: 0;
}

.customer-table :deep(.el-table__header th) {
  height: 58px;
  padding: 2px 0;
}

.customer-table :deep(.el-table__header th .cell) {
  overflow: visible;
  line-height: 1.4;
}

.customer-table :deep(.el-table__cell .cell) {
  padding-left: 8px;
  padding-right: 8px;
}

.customer-table :deep(.el-table__row) {
  height: 52px;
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

.code-link {
  color: #2f6fd0;
  font-weight: 600;
  cursor: pointer;
}

.code-link:hover {
  color: #175cd3;
  text-decoration: underline;
}

.sub-text {
  margin-top: 2px;
  color: #98a2b3;
  font-size: 12px;
  line-height: 1.4;
}

.money {
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.credit-cell {
  min-width: 0;
}

.credit-progress {
  margin-top: 3px;
}

.credit-progress :deep(.el-progress-bar__outer) {
  background-color: #eef1f5;
}

.credit-progress :deep(.el-progress-bar__inner) {
  min-width: 0;
}

.archive-footer {
  display: flex;
  justify-content: flex-end;
  padding: 10px 16px;
  border-top: 1px solid #eef0f4;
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

@media (max-width: 1280px) {
  .stat-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
