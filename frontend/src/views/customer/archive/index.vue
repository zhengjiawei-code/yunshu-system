<template>
  <div class="page-container">
    <div class="page-header">
      <div>
        <h2 class="page-header__title">客户档案</h2>
        <p class="page-header__desc">客户主数据、签约信息与授信授权统一维护；同名客户以电话区分。</p>
      </div>
      <div class="page-header__actions">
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

        <el-button v-if="canAdd" class="btn-dark" :icon="Plus" @click="openCreate">新增客户</el-button>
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

      <div class="filter-bar">
        <div class="filter-left">
          <el-input
            v-model="keyword"
            class="search-input"
            placeholder="客户名称 / 电话 / 编码"
            :prefix-icon="Search"
            clearable
            @keyup.enter="search"
          />
          <el-select v-model="natureFilter" class="filter-select" placeholder="全部性质">
            <el-option label="全部性质" value="" />
            <el-option v-for="item in NATURE_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
          <el-select v-model="typeFilter" class="filter-select" placeholder="全部类型">
            <el-option label="全部类型" value="" />
            <el-option
              v-for="item in CUSTOMER_TYPE_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
          <el-select v-model="statusFilter" class="filter-select" placeholder="全部状态">
            <el-option label="全部状态" value="" />
            <el-option label="启用" :value="1" />
            <el-option label="停用" :value="0" />
          </el-select>
          <el-button class="btn-dark" @click="search">查询</el-button>
          <el-button @click="resetFilters">重置</el-button>
        </div>
        <div class="filter-total">共 {{ formatInt(total) }} 条</div>
      </div>

      <div class="table-card">
        <div class="table-wrap">
          <el-table
            v-loading="loading"
            :data="rows"
            row-key="id"
            height="100%"
            class="archive-table"
            :empty-text="loading ? ' ' : '暂无匹配的客户'"
          >
            <el-table-column label="客户" min-width="240">
              <template #default="{ row }">
                <div class="customer-cell" @click="openView(row)">
                  <div class="avatar">{{ firstChar(row.customerName) }}</div>
                  <div class="customer-main">
                    <div class="customer-title">{{ row.customerName }}</div>
                    <div class="customer-code">{{ row.customerCode }}</div>
                  </div>
                </div>
              </template>
            </el-table-column>

            <el-table-column label="性质" width="82" align="center">
              <template #default="{ row }">
                <span class="pill" :class="natureClass(row.customerNature)">{{ natureText(row.customerNature) }}</span>
              </template>
            </el-table-column>

            <el-table-column label="类型" width="100" align="center">
              <template #default="{ row }">
                <span class="pill" :class="typeClass(row.customerType)">{{ typeText(row.customerType) }}</span>
              </template>
            </el-table-column>

            <el-table-column label="联系人" width="120">
              <template #default="{ row }">
                <div class="contact-name">{{ row.contactName || row.customerName || '—' }}</div>
                <div class="contact-phone">{{ row.contactPhone || '—' }}</div>
              </template>
            </el-table-column>

            <el-table-column label="归属组织" min-width="120">
              <template #default="{ row }">
                <span class="org-name">{{ row.deptName || '—' }}</span>
              </template>
            </el-table-column>

            <el-table-column label="月结" width="130">
              <template #default="{ row }">
                <div :class="Number(row.monthlyAllowed) === 1 ? 'monthly-on' : 'monthly-off'">
                  {{ monthlyLabel(row) }}
                </div>
              </template>
            </el-table-column>

            <el-table-column label="签约" width="90" align="center">
              <template #default="{ row }">
                <span class="pill" :class="Number(row.signed) === 1 ? 'pill-green' : 'pill-gray'">
                  {{ Number(row.signed) === 1 ? '已签约' : '未签约' }}
                </span>
              </template>
            </el-table-column>

            <el-table-column label="授信使用" width="225">
              <template #default="{ row }">
                <div v-if="isUnlimited(row)" class="credit-unlimited">额度不受限</div>
                <template v-else>
                  <div class="credit-line">
                    <span class="credit-used">已用 ¥{{ formatAmount(row.creditUsed) }}</span>
                    <div class="credit-bar">
                      <div
                        class="credit-bar__fill"
                        :class="usageClass(row)"
                        :style="{ width: barWidth(row) }"
                      />
                    </div>
                    <span class="credit-percent" :class="usageClass(row)">{{ usagePercent(row) }}%</span>
                  </div>
                  <div class="credit-limit">授信 ¥{{ formatAmount(row.creditLimit) }}</div>
                </template>
              </template>
            </el-table-column>

            <el-table-column label="状态" width="90" align="center">
              <template #default="{ row }">
                <div class="status-cell">
                  <span class="status-dot" :class="Number(row.status) === 1 ? 'is-on' : 'is-off'" />
                  <span>{{ Number(row.status) === 1 ? '启用' : '停用' }}</span>
                </div>
              </template>
            </el-table-column>

            <el-table-column label="操作" width="80" align="center" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="openView(row)">查看</el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>

        <div class="table-footer">
          <span class="data-updated">数据更新于 {{ updatedAtText }}</span>
          <el-pagination
            v-model:current-page="page"
            class="archive-pager"
            background
            :page-size="pageSize"
            :total="total"
            :pager-count="5"
            layout="prev, pager, next"
            @current-change="loadPage"
          />
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onActivated, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  CreditCard,
  Download,
  OfficeBuilding,
  Plus,
  Search,
  Tickets,
  Warning
} from '@element-plus/icons-vue'
import { formatDateTime } from '@/utils/operationDict'
import { createExportTask, downloadExportTask, getExportTask } from '@/api/operation'
import { getCustomerPage } from '@/api/customer'
import type { ExportTask } from '@/types/operation'
import type { CustomerRecord } from '@/types/customer'
import { useUserStore } from '@/stores/user'

defineOptions({ name: 'CustomerArchive' })

const NATURE_OPTIONS = [
  { label: '个人', value: 1 },
  { label: '企业', value: 2 }
] as const

const CUSTOMER_TYPE_OPTIONS = [
  { label: '散户', value: 1 },
  { label: '三方', value: 2 },
  { label: '厂家', value: 3 },
  { label: '项目客户', value: 4 }
] as const

const MONTHLY_PERIOD_LABELS: Record<number, string> = {
  1: '一月一结',
  2: '一月两结',
  3: '二月一结',
  4: '三月一结',
  5: '四月一结'
}

const EXPORT_COLUMNS = [
  'customerCode',
  'customerName',
  'customerNature',
  'customerType',
  'contactPhone',
  'deptName',
  'monthlyAllowed',
  'monthlyPeriod',
  'signed',
  'creditLimit',
  'creditUsed',
  'status'
]

interface ArchiveStats {
  total: number
  orgCount: number
  monthly: number
  monthNew: number
  monthDelta: number
  creditWarning: number
  updatedAt: string
}

const router = useRouter()
const userStore = useUserStore()
const canAdd = computed(() => userStore.hasPerm('customer:archive:add'))
const canExport = computed(() => userStore.hasPerm('customer:archive:export'))

const loading = ref(false)
const rows = ref<CustomerRecord[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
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
  creditWarning: 0,
  updatedAt: ''
})

const intFormatter = new Intl.NumberFormat('zh-CN', { maximumFractionDigits: 0 })
const amountFormatter = new Intl.NumberFormat('zh-CN', { maximumFractionDigits: 2 })

const monthlyPercent = computed(() =>
  stats.total > 0 ? ((stats.monthly / stats.total) * 100).toFixed(1) : '0.0'
)

const monthDeltaText = computed(() => {
  const delta = stats.monthDelta
  if (delta > 0) return `较上月 +${delta}`
  if (delta < 0) return `较上月 ${delta}`
  return '较上月 0'
})

const updatedAtText = computed(() => {
  const fallback = rows.value.reduce((latest, item) => {
    const value = item.updateTime || ''
    return value > latest ? value : latest
  }, '')
  const value = stats.updatedAt || fallback
  return value ? formatDateTime(value).slice(0, 16) : '—'
})

function formatInt(value?: number) {
  return intFormatter.format(Number(value || 0))
}

function formatAmount(value?: number) {
  return amountFormatter.format(Number(value || 0))
}

function firstChar(name?: string) {
  return (name || '客').trim().charAt(0).toUpperCase()
}

function natureText(value: number) {
  return value === 2 ? '企业' : '个人'
}

function typeText(value: number) {
  return CUSTOMER_TYPE_OPTIONS.find((item) => item.value === value)?.label || '—'
}

function periodText(value?: number) {
  return value ? MONTHLY_PERIOD_LABELS[value] || '—' : '—'
}

function monthlyLabel(row: CustomerRecord) {
  if (Number(row.monthlyAllowed) !== 1) return '非月结'
  return row.monthlyPeriod ? `月结 · ${periodText(row.monthlyPeriod)}` : '月结'
}

function natureClass(value: number) {
  return value === 2 ? 'pill-blue' : 'pill-orange'
}

function typeClass(value: number) {
  if (value === 3) return 'pill-cyan'
  return value === 1 ? 'pill-gray' : 'pill-blue'
}

function isUnlimited(row: CustomerRecord) {
  return !row.creditLimit || Number(row.creditLimit) <= 0
}

function usagePercent(row: CustomerRecord) {
  const limit = Number(row.creditLimit || 0)
  const used = Number(row.creditUsed || 0)
  return limit > 0 ? Math.round((used / limit) * 100) : 0
}

function usageClass(row: CustomerRecord) {
  const percent = usagePercent(row)
  if (percent >= 100) return 'is-danger'
  if (percent >= 80) return 'is-warning'
  return 'is-normal'
}

function barWidth(row: CustomerRecord) {
  return `${Math.min(usagePercent(row), 100)}%`
}

function buildQueryParams() {
  return {
    keyword: keyword.value.trim() || undefined,
    customerNature: natureFilter.value === '' ? undefined : natureFilter.value,
    customerType: typeFilter.value === '' ? undefined : typeFilter.value,
    status: statusFilter.value === '' ? undefined : statusFilter.value
  }
}

async function loadPage() {
  loading.value = true
  try {
    const result = await getCustomerPage({
      ...buildQueryParams(),
      page: page.value,
      pageSize: pageSize.value
    })
    rows.value = result.records || []
    total.value = result.total || 0
  } catch (error) {
    rows.value = []
    total.value = 0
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
    stats.updatedAt = all.reduce((latest, item) => {
      const value = item.updateTime || ''
      return value > latest ? value : latest
    }, '')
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

function resetFilters() {
  keyword.value = ''
  natureFilter.value = ''
  typeFilter.value = ''
  statusFilter.value = ''
  page.value = 1
  loadPage()
}

/* ------------------------------ 新增 / 查看 ------------------------------ */
function openCreate() {
  router.push({ name: 'CustomerArchiveCreate' })
}

function openView(row: CustomerRecord) {
  router.push({ name: 'CustomerArchiveDetail', params: { id: String(row.id) } })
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
    const filters: Record<string, string> = {}
    const params = buildQueryParams()
    if (params.keyword) filters.keyword = params.keyword
    if (params.customerNature !== undefined) filters.customerNature = String(params.customerNature)
    if (params.customerType !== undefined) filters.customerType = String(params.customerType)
    if (params.status !== undefined) filters.status = String(params.status)

    const result = await createExportTask({
      taskType: 'customer',
      filters,
      sort: {},
      columns: EXPORT_COLUMNS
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

.filter-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 16px;
  background: #fff;
  border: 1px solid #e4e7ec;
  border-radius: 10px;
  box-shadow: 0 1px 2px rgba(16, 24, 40, 0.04);
}

.filter-left {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  min-width: 0;
}

.search-input {
  width: 240px;
}

.filter-select {
  width: 120px;
}

.filter-total {
  flex: none;
  font-size: 13px;
  color: #667085;
  white-space: nowrap;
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

.table-card {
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

.table-wrap {
  flex: 1;
  min-height: 0;
}

.archive-table {
  --el-table-border-color: #eef0f4;
  --el-table-header-bg-color: #f8fafc;
  --el-table-row-hover-bg-color: #f9fafb;
}

.archive-table :deep(.el-table__header th) {
  height: 44px;
  padding: 0;
  background: #f8fafc;
  color: #667085;
  font-size: 12px;
  font-weight: 500;
}

.archive-table :deep(.el-table__cell) {
  padding: 8px 0;
}

.archive-table :deep(.el-table__row) {
  height: 56px;
}

.archive-table :deep(.el-table__row td) {
  border-bottom: 1px solid #f0f2f5;
}

.archive-table :deep(.el-table__inner-wrapper::before) {
  display: none;
}

.customer-cell {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  cursor: pointer;
}

.avatar {
  width: 36px;
  height: 36px;
  flex: none;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: #eef4ff;
  color: #2f6fd0;
  font-size: 15px;
  font-weight: 600;
}

.customer-main {
  min-width: 0;
}

.customer-title {
  overflow: hidden;
  color: #101828;
  font-size: 13px;
  font-weight: 600;
  line-height: 1.4;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.customer-cell:hover .customer-title {
  color: #2f6fd0;
}

.customer-code {
  margin-top: 2px;
  overflow: hidden;
  color: #98a2b3;
  font-size: 12px;
  line-height: 1.4;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pill {
  display: inline-flex;
  align-items: center;
  height: 20px;
  padding: 0 8px;
  border-radius: 4px;
  font-size: 12px;
  line-height: 1;
  white-space: nowrap;
}

.pill-blue {
  background: #eff4ff;
  color: #175cd3;
}

.pill-gray {
  background: #f2f4f7;
  color: #475467;
}

.pill-orange {
  background: #fff4e6;
  color: #b54708;
}

.pill-green {
  background: #ecfdf3;
  color: #027a48;
}

.pill-cyan {
  background: #ecfdff;
  color: #0e7090;
}

.contact-name {
  color: #344054;
  font-size: 13px;
  line-height: 1.4;
}

.contact-phone {
  margin-top: 2px;
  color: #98a2b3;
  font-size: 12px;
  line-height: 1.4;
}

.org-name {
  color: #344054;
  font-size: 13px;
}

.monthly-on {
  color: #027a48;
  font-size: 13px;
  white-space: nowrap;
}

.monthly-off {
  color: #98a2b3;
  font-size: 13px;
}

.credit-line {
  display: flex;
  align-items: center;
  gap: 8px;
}

.credit-used {
  flex: none;
  color: #344054;
  font-size: 12px;
  white-space: nowrap;
}

.credit-bar {
  flex: 1;
  min-width: 36px;
  height: 5px;
  overflow: hidden;
  border-radius: 999px;
  background: #eaecf0;
}

.credit-bar__fill {
  height: 100%;
  border-radius: 999px;
  background: #2f6fd0;
}

.credit-bar__fill.is-warning {
  background: #f79009;
}

.credit-bar__fill.is-danger {
  background: #f04438;
}

.credit-percent {
  flex: none;
  width: 34px;
  color: #667085;
  font-size: 12px;
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.credit-percent.is-warning {
  color: #b54708;
}

.credit-percent.is-danger {
  color: #b42318;
}

.credit-limit {
  margin-top: 4px;
  color: #98a2b3;
  font-size: 12px;
}

.credit-unlimited {
  color: #98a2b3;
  font-size: 13px;
}

.status-cell {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  color: #344054;
  font-size: 13px;
}

.status-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}

.status-dot.is-on {
  background: #12b76a;
}

.status-dot.is-off {
  background: #f04438;
}

.table-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 16px;
  border-top: 1px solid #eef0f4;
}

.data-updated {
  color: #98a2b3;
  font-size: 12px;
}

.archive-pager :deep(.el-pagination.is-background .el-pager li.is-active) {
  background: #1f2d3d;
  color: #fff;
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
