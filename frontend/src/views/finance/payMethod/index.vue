<template>
  <div class="page-container finance-page">
    <div class="page-header">
      <div class="page-title">
        <h2>收支方式</h2>
        <p class="page-desc">
          按机构维护收付款账户；停用后不可被新账单引用，历史账单保留快照不受影响。
        </p>
      </div>
    </div>

    <div class="panel-bar">
      <div class="panel-left">
        <el-button v-if="canAdd" type="primary" @click="openCreate">新增收支方式</el-button>
      </div>
      <div class="panel-right">
        <el-button class="tool-reset" @click="resetFilters">重置</el-button>
        <ExportActions
          v-if="canList"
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

    <div class="table-wrap">
      <smart-table
        @selection-change="onSelectionChange"
        ref="tableRef"
        v-loading="loading"
        :data="rows"
        row-key="id"
        height="100%"
        border
        scrollbar-always-on
        show-overflow-tooltip
        :persist-key="'finance:pay-channel'"
        :column-order="columnOrder"
        :column-hidden="hiddenKeys"
        :column-sortable="sortableMap"
        class="channel-table"
        empty-text="暂无收支方式"
        @sort-change="handleSortChange"
      >
        <el-table-column type="index" label="序号" width="60" align="center" fixed="left" :index="indexMethod" />
        <el-table-column
          v-for="def in visibleColumns"
          :key="def.key"
          :prop="def.key"
          :label="def.label"
          :width="def.width"
          :min-width="def.width ? undefined : (def.minWidth || 120)"
          :align="def.align"
          :fixed="def.key === 'channelName' ? 'left' : undefined"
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
                :options="col(def.key).filterOptions"
                @update:mode="(mode: TextMatchMode) => (textModes[def.key] = mode)"
                @change="onFilterChange(def)"
              />
            </div>
          </template>
          <template #default="{ row }">
            <span v-if="def.key === 'channelType'">{{ PAY_CHANNEL_TYPE_TEXT[row.channelType] || '—' }}</span>
            <span v-else-if="def.key === 'usageType'">{{ PAY_USAGE_TEXT[row.usageType] || '—' }}</span>
            <span v-else-if="def.key === 'deptId'">{{ deptNameMap[row.deptId] || '—' }}</span>
            <span v-else-if="def.key === 'scopeType'">
              {{ deptScopeText(row.scopeType, row.scopeDeptNames) }}
            </span>
            <span v-else-if="def.key === 'status'" :class="['status-badge', row.status === 1 ? 'is-success' : 'is-muted']">
              {{ row.status === 1 ? '启用' : '停用' }}
            </span>
            <span v-else>{{ plainValue(row, def.key) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button v-if="canEdit" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="canToggle" link :type="row.status === 1 ? 'danger' : 'primary'" @click="toggle(row)">
              {{ row.status === 1 ? '停用' : '启用' }}
            </el-button>
          </template>
        </el-table-column>
      </smart-table>
    </div>

    <pay-channel-dialog v-model="dialogVisible" :channel="editing" @done="refresh" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import SmartTable from '@/components/base/SmartTable.vue'
import ExportActions from '@/components/base/ExportActions.vue'
import ColumnFilter from '@/components/base/ColumnFilter.vue'
import ColumnSettingTrigger from '@/components/base/ColumnSettingTrigger.vue'
import type { ColumnDef, ColumnItemState, ColumnOption } from '@/composables/useColumnConfig'
import { useColumnConfig } from '@/composables/useColumnConfig'
import type { TextMatchMode } from '@/utils/textFilter'
import { getPayChannelPage, togglePayChannel, exportPayChannels } from '@/api/finance'
import { getDeptOptions } from '@/api/system/dept'
import type { PayChannel } from '@/types/finance'
import { PAY_CHANNEL_TYPE_TEXT, PAY_USAGE_TEXT, optionsOf } from '@/utils/financeDict'
import { downloadCsv } from '@/utils/download'
import { deptScopeText } from '@/utils/deptScope'
import { useUserStore } from '@/stores/user'
import PayChannelDialog from './components/PayChannelDialog.vue'

defineOptions({ name: 'FinancePayMethod' })

const userStore = useUserStore()
const canList = computed(() => userStore.hasPerm('finance:pay_channel:list'))
const canAdd = computed(() => userStore.hasPerm('finance:pay_channel:add'))
const canEdit = computed(() => userStore.hasPerm('finance:pay_channel:edit'))
const canToggle = computed(() => userStore.hasPerm('finance:pay_channel:toggle'))

const tableRef = ref<InstanceType<typeof SmartTable>>()
const loading = ref(false)
const rows = ref<PayChannel[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const sortState = reactive<{ sortBy?: string; sortOrder?: 'asc' | 'desc' }>({})
const filters = reactive<Record<string, any>>({})
const textModes = reactive<Record<string, TextMatchMode>>({})
const deptNameMap = reactive<Record<number, string>>({})
const deptOptions = ref<ColumnOption[]>([])

const dialogVisible = ref(false)
const editing = ref<PayChannel | null>(null)
const exporting = ref(false)
const selectedIds = ref<number[]>([])

function onSelectionChange(rows: Array<{ id: number }>) {
  selectedIds.value = (rows || []).map((row) => row.id)
}

const schema = reactive<ColumnDef[]>(buildSchema())

function buildSchema(): ColumnDef[] {
  return [
    { key: 'channelName', label: '收支名称', width: 180, filterType: 'text' },
    { key: 'channelType', label: '收支方式', width: 110, filterType: 'select', filterOptions: optionsOf(PAY_CHANNEL_TYPE_TEXT) },
    { key: 'usageType', label: '用途', width: 100, filterType: 'select', filterOptions: optionsOf(PAY_USAGE_TEXT) },
    { key: 'accountName', label: '账户名称', width: 150, filterType: 'text' },
    { key: 'bankName', label: '开户银行', width: 150, filterType: 'text' },
    { key: 'accountNo', label: '账号 / 收款码', width: 180, filterType: 'text' },
    { key: 'deptId', label: '归属机构', width: 140, filterType: 'select', filterOptions: [] },
    { key: 'scopeType', label: '使用范围', minWidth: 180, filterType: 'none' },
    { key: 'status', label: '状态', width: 90, filterType: 'select', filterOptions: [
      { label: '启用', value: 1 }, { label: '停用', value: 0 }
    ] },
    { key: 'remark', label: '备注', minWidth: 160, filterType: 'text' }
  ]
}

const {
  states,
  loading: columnLoading,
  saving: columnSaving,
  col,
  isVisible,
  columnOrder,
  hiddenKeys,
  sortableMap,
  load: loadColumnConfig,
  save: saveColumnConfig,
  reset: resetColumnConfig
} = useColumnConfig('finance:pay-channel', schema)

const visibleColumns = computed(() => schema.filter((item) => isVisible(item.key)))

function initFilters() {
  schema.forEach((item) => {
    if (item.filterType === 'select' && item.selectMultiple) filters[item.key] = []
    else filters[item.key] = undefined
  })
}

function plainValue(row: PayChannel, key: string): string {
  const value = (row as unknown as Record<string, unknown>)[key]
  return value === undefined || value === null || value === '' ? '—' : String(value)
}

function indexMethod(index: number): number {
  return (page.value - 1) * pageSize.value + index + 1
}

function buildParams(): Record<string, unknown> {
  const params: Record<string, unknown> = { page: page.value, pageSize: pageSize.value }
  if (sortState.sortBy) {
    params.sortBy = sortState.sortBy
    params.sortOrder = sortState.sortOrder
  }
  schema.forEach((item) => {
    if (!isVisible(item.key)) return
    const value = filters[item.key]
    if (Array.isArray(value)) {
      if (value.length) params[`f_${item.key}`] = value.join(',')
      return
    }
    if (value !== undefined && value !== null && String(value).trim() !== '') {
      params[`f_${item.key}`] = String(value).trim()
    }
  })
  return params
}

async function loadPage() {
  loading.value = true
  try {
    const result = await getPayChannelPage(buildParams())
    rows.value = result.records || []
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

function openCreate() {
  editing.value = null
  dialogVisible.value = true
}

function openEdit(row: PayChannel) {
  editing.value = row
  dialogVisible.value = true
}

async function toggle(row: PayChannel) {
  const next = row.status === 1 ? 0 : 1
  try {
    await ElMessageBox.confirm(
      `确认${next === 1 ? '启用' : '停用'}收支方式「${row.channelName}」吗？${next === 0 ? '停用后不可被新账单引用。' : ''}`,
      next === 1 ? '启用' : '停用',
      { type: 'warning' }
    )
  } catch {
    return
  }
  await togglePayChannel(row.id, next)
  ElMessage.success(next === 1 ? '已启用' : '已停用')
  await loadPage()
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
  loadPage()
}

async function loadDeptOptions() {
  try {
    const tree = await getDeptOptions()
    const options: ColumnOption[] = []
    const walk = (nodes: Array<{ id?: number; deptName?: string; children?: unknown[] }>) => {
      nodes.forEach((node) => {
        if (node.id && node.deptName) {
          options.push({ label: node.deptName, value: node.id })
          deptNameMap[node.id] = node.deptName
        }
        if (Array.isArray(node.children)) walk(node.children as Array<{ id?: number; deptName?: string; children?: unknown[] }>)
      })
    }
    walk(tree as unknown as Array<{ id?: number; deptName?: string; children?: unknown[] }>)
    deptOptions.value = options
    const deptDef = schema.find((item) => item.key === 'deptId')
    if (deptDef) deptDef.filterOptions = options
  } catch {
    // 机构下拉失败不阻断列表
  }
}

onMounted(async () => {
  initFilters()
  await loadDeptOptions()
  await loadColumnConfig()
  await loadPage()
})

async function refresh() {
  await loadPage()
}

async function handleExport(ids?: number[]) {
  exporting.value = true
  try {
    const params = buildParams()
    if (ids && ids.length) {
      params.ids = ids.join(',')
    }
    const blob = await exportPayChannels(params)
    downloadCsv(blob, '收支方式.csv')
  } finally {
    exporting.value = false
  }
}
</script>

<style scoped>
.finance-page {
  display: flex;
  flex-direction: column;
  min-height: 0;
  height: 100%;
}

.page-header {
  padding-bottom: 8px;
}

.page-title h2 {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
}

.page-desc {
  margin: 4px 0 0;
  font-size: var(--font-size-extra-small);
  color: var(--color-text-secondary);
}

.panel-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 8px 0 10px;
  flex-wrap: wrap;
}

.panel-right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.table-wrap {
  flex: 1;
  min-height: 0;
}

.channel-table {
  height: 100%;
}

.col-head {
  display: flex;
  align-items: center;
  gap: 4px;
  width: 100%;
}

.col-head__label {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.status-badge {
  display: inline-block;
  padding: 0 8px;
  border-radius: 10px;
  font-size: var(--font-size-extra-small);
  line-height: 20px;
}

.status-badge.is-success { background: #e8f7ee; color: #18a058; }
.status-badge.is-muted { background: #f2f3f5; color: #909399; }
</style>
