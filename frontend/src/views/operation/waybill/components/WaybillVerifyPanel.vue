<template>
  <div class="waybill-verify">
    <div v-if="!canList" class="verify-empty">
      <el-empty description="无权查看核销信息" :image-size="80" />
    </div>

    <template v-else>
      <div class="verify-bar">
        <span class="verify-hint" v-html="hint" />
        <div class="verify-actions">
          <el-button @click="resetFilters">重置筛选</el-button>
          <el-button v-if="canExport" :icon="Download" :loading="exporting" @click="handleExport">
            导出
          </el-button>
        </div>
      </div>

      <div v-if="loadError" class="verify-empty">
        <el-empty description="无权查看或运单不存在" :image-size="80" />
      </div>

      <div v-else class="verify-table-wrap">
        <smart-table
            :selection="false"
          v-loading="loading"
          :data="rows"
          row-key="feeCode"
          height="100%"
          border
          show-overflow-tooltip
          show-summary
          :summary-method="summaryMethod"
          :row-class-name="rowClassName"
          class="verify-table"
          empty-text="暂无核销费用记录"
          @sort-change="handleSortChange"
        >
          <el-table-column type="index" label="序号" width="60" align="center" fixed="left" />
          <el-table-column
            v-for="def in COLUMNS"
            :key="def.key"
            :prop="def.key"
            :label="def.label"
            :width="def.width"
            :align="def.align"
          >
            <template #header>
              <div class="col-head">
                <span class="col-head__label">{{ def.label }}</span>
                <column-filter
                  v-if="def.filterType"
                  v-model="filters[def.key]"
                  :type="def.filterType"
                  :options="def.options"
                  @change="onFilterChange(def)"
                />
              </div>
            </template>
            <template #default="{ row }">
              <span v-if="def.key === 'feeCode'" class="fee-name">{{ row.feeName }}</span>

              <template v-else-if="def.key === 'billNo'">
                <template v-if="row.billNos && row.billNos.length">
                  <template v-for="(no, i) in row.billNos" :key="no">
                    <a href="javascript:void(0)" class="bill-link" @click="openBill(no)">{{ no }}</a>
                    <span v-if="i < row.billNos.length - 1" class="bill-sep">、</span>
                  </template>
                  <span v-if="row.billNos.length > 1" class="bill-multi">共 {{ row.billNos.length }} 张</span>
                </template>
                <span v-else class="unstarted-bill">未发起</span>
              </template>

              <span v-else-if="def.key === 'amount'" class="money">{{ formatMoney(row.amount) }}</span>
              <span v-else-if="def.key === 'settledAmount'" class="money">{{ formatMoney(row.settledAmount) }}</span>
              <span v-else-if="def.key === 'unsettledAmount'" class="money">
                {{ formatMoney(row.unsettledAmount) }}
              </span>

              <span v-else-if="def.key === 'verifyMode'">
                {{ row.verifyMode === null || row.verifyMode === undefined ? '—' : (VERIFY_MODE_TEXT[row.verifyMode] || '—') }}
              </span>

              <span
                v-else-if="def.key === 'verifyStatus'"
                :class="['status-badge', verifyClass(row.verifyStatus)]"
              >
                {{ VERIFY_STATUS_TEXT[row.verifyStatus] || '—' }}
              </span>

              <span v-else-if="def.key === 'auditStatus'">
                <span v-if="row.auditStatus === null || row.auditStatus === undefined" class="empty-cell">—</span>
                <span v-else :class="['status-badge', auditClass(row.auditStatus)]">
                  {{ AUDIT_TEXT[row.auditStatus] || '—' }}
                </span>
              </span>

              <span v-else-if="def.key === 'settleStatus'">
                <span v-if="row.settleStatus === null || row.settleStatus === undefined" class="empty-cell">—</span>
                <span v-else :class="['status-badge', row.settleStatus === 1 ? 'is-success' : 'is-muted']">
                  {{ SETTLE_TEXT[row.settleStatus] || '—' }}
                </span>
              </span>

              <span v-else-if="def.key === 'verifyTime'">{{ formatDateTime(row.verifyTime) }}</span>
              <span v-else-if="def.key === 'auditTime'">{{ formatDateTime(row.auditTime) }}</span>
              <span v-else-if="def.key === 'settleTime'">{{ formatDateTime(row.settleTime) }}</span>
              <span v-else-if="def.key === 'verifyByName'">{{ row.verifyByName || '—' }}</span>
              <span v-else-if="def.key === 'auditByName'">{{ row.auditByName || '—' }}</span>
              <span v-else-if="def.key === 'settleByName'">{{ row.settleByName || '—' }}</span>
              <span v-else-if="def.key === 'summary'">{{ row.summary || '—' }}</span>
            </template>
          </el-table-column>
        </smart-table>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { Download } from '@element-plus/icons-vue'
import SmartTable from '@/components/base/SmartTable.vue'
import ColumnFilter from '@/components/base/ColumnFilter.vue'
import { exportWaybillVerifyInfo, getWaybillVerifyInfo } from '@/api/finance'
import type { WaybillVerifyRow } from '@/types/finance'
import {
  AUDIT_TEXT,
  SETTLE_TEXT,
  VERIFY_MODE_TEXT,
  VERIFY_STATUS_OPTIONS,
  VERIFY_STATUS_TEXT,
  optionsOf
} from '@/utils/financeDict'
import { downloadCsv } from '@/utils/download'
import { formatDateTime, formatMoney } from '@/utils/operationDict'
import { SUMMARY_EMPTY, summaryLabel, summaryLabelIndex, summaryMoney } from '@/utils/listSummary'
import { useUserStore } from '@/stores/user'

defineOptions({ name: 'WaybillVerifyPanel' })

const props = defineProps<{ waybillId: number }>()

const FEE_OPTIONS = [
  { label: '现付运费', value: 'INC01' },
  { label: '到付运费', value: 'INC02' },
  { label: '回付运费', value: 'INC03' },
  { label: '月结运费', value: 'INC04' },
  { label: '现返', value: 'FEE0024' },
  { label: '欠返', value: 'FEE0025' },
  { label: '外转费', value: 'FEE0023' },
  { label: '外转送货费', value: 'FEE0027' },
  { label: '派送费', value: 'FEE0022' },
  { label: '派送其他费', value: 'FEE0026' },
  { label: '代收货款', value: 'FEE0029' }
]

type FilterType = 'text' | 'select' | 'numberrange' | 'daterange'

interface ColumnDef {
  key: string
  label: string
  width: number
  align?: 'left' | 'right' | 'center'
  filterType?: FilterType
  options?: Array<{ label: string; value: string | number }>
}

const COLUMNS: ColumnDef[] = [
  { key: 'feeCode', label: '费用项', width: 120, filterType: 'select', options: FEE_OPTIONS },
  { key: 'billNo', label: '账单号', width: 200, filterType: 'text' },
  { key: 'amount', label: '核销金额', width: 120, align: 'right', filterType: 'numberrange' },
  { key: 'settledAmount', label: '已核金额', width: 120, align: 'right', filterType: 'numberrange' },
  { key: 'unsettledAmount', label: '未核金额', width: 120, align: 'right', filterType: 'numberrange' },
  { key: 'verifyMode', label: '核销方式', width: 110, filterType: 'select', options: optionsOf(VERIFY_MODE_TEXT) },
  { key: 'verifyStatus', label: '核销状态', width: 110, filterType: 'select', options: VERIFY_STATUS_OPTIONS },
  { key: 'auditStatus', label: '审核状态', width: 100, filterType: 'select', options: optionsOf(AUDIT_TEXT) },
  { key: 'settleStatus', label: '结算状态', width: 100, filterType: 'select', options: optionsOf(SETTLE_TEXT) },
  { key: 'verifyTime', label: '发起时间', width: 170, filterType: 'daterange' },
  { key: 'verifyByName', label: '发起人', width: 110, filterType: 'text' },
  { key: 'auditTime', label: '审核时间', width: 170, filterType: 'daterange' },
  { key: 'auditByName', label: '核销审核人', width: 120, filterType: 'text' },
  { key: 'settleTime', label: '结算时间', width: 170, filterType: 'daterange' },
  { key: 'settleByName', label: '结算操作人', width: 120, filterType: 'text' },
  { key: 'summary', label: '摘要', width: 240, filterType: 'text' }
]

const router = useRouter()
const userStore = useUserStore()
const canList = computed(() => userStore.hasPerm('finance:verification:list'))
const canExport = computed(() => userStore.hasPerm('finance:verification:export'))

const loading = ref(false)
const exporting = ref(false)
const loadError = ref(false)
const rows = ref<WaybillVerifyRow[]>([])
const summary = ref<Record<string, number>>({})
const allTotal = ref(0)
const rejectedCount = ref(0)
const unstartedCount = ref(0)
const waybillNo = ref('')
const sortState = reactive<{ sortBy?: string; sortOrder?: 'asc' | 'desc' }>({})
const filters = reactive<Record<string, any>>({})

const hint = computed(() => {
  const parts: string[] = []
  if (rejectedCount.value) parts.push(`<b>${rejectedCount.value}</b> 条已驳回`)
  if (unstartedCount.value) parts.push(`<b>${unstartedCount.value}</b> 条未发起`)
  const extra = parts.length ? `（其中 ${parts.join('、')}）` : ''
  return `共 <b>${allTotal.value}</b> 条费用记录${extra} · 只读视图，审核与结算请到「核销管理 → 账单中心」`
})

function initFilters() {
  COLUMNS.forEach((item) => {
    if (item.filterType === 'numberrange' || item.filterType === 'daterange') filters[item.key] = []
    else filters[item.key] = undefined
  })
}

function buildParams(): Record<string, unknown> {
  const params: Record<string, unknown> = {}
  if (sortState.sortBy) {
    params.sortBy = sortState.sortBy
    params.sortOrder = sortState.sortOrder
  }
  COLUMNS.forEach((item) => {
    const value = filters[item.key]
    if (item.filterType === 'numberrange' || item.filterType === 'daterange') {
      const [min, max] = Array.isArray(value) ? value : []
      if ((min !== undefined && min !== null && min !== '') || (max !== undefined && max !== null && max !== '')) {
        params[`f_${item.key}`] = `${min ?? ''}~${max ?? ''}`
      }
      return
    }
    if (value !== undefined && value !== null && String(value).trim() !== '') {
      params[`f_${item.key}`] = String(value).trim()
    }
  })
  return params
}

async function load() {
  if (!canList.value) return
  loading.value = true
  loadError.value = false
  try {
    const result = await getWaybillVerifyInfo(props.waybillId, buildParams())
    rows.value = result.records || []
    summary.value = result.summary || {}
    allTotal.value = result.allTotal || 0
    rejectedCount.value = result.rejectedCount || 0
    unstartedCount.value = result.unstartedCount || 0
    waybillNo.value = result.waybillNo || ''
  } catch {
    loadError.value = true
    rows.value = []
    summary.value = {}
  } finally {
    loading.value = false
  }
}

let filterTimer: ReturnType<typeof setTimeout> | undefined

function onFilterChange(def: ColumnDef) {
  if (def.filterType === 'text') {
    if (filterTimer) clearTimeout(filterTimer)
    filterTimer = setTimeout(load, 300)
    return
  }
  load()
}

function handleSortChange({ prop, order }: { prop?: string; order?: 'ascending' | 'descending' | null }) {
  if (!order || !prop) {
    sortState.sortBy = undefined
    sortState.sortOrder = undefined
  } else {
    sortState.sortBy = prop
    sortState.sortOrder = order === 'ascending' ? 'asc' : 'desc'
  }
  load()
}

function resetFilters() {
  initFilters()
  sortState.sortBy = undefined
  sortState.sortOrder = undefined
  load()
}

function rowClassName({ row }: { row: WaybillVerifyRow }): string {
  if (!row.billNos || row.billNos.length === 0) return 'verify-row-unstarted'
  if (row.auditStatus === 2) return 'verify-row-rejected'
  return ''
}

function verifyClass(status: number): string {
  if (status === 5) return 'is-success'
  if (status === 4) return 'is-primary'
  if (status === 3) return 'is-warning'
  return 'is-muted'
}

function auditClass(status: number): string {
  if (status === 1) return 'is-success'
  if (status === 2) return 'is-danger'
  return 'is-warning'
}

function summaryMethod({ columns }: { columns: Array<{ label: string; property?: string }> }) {
  const labelIndex = summaryLabelIndex(columns)
  return columns.map((column, index) => {
    if (index === labelIndex) return summaryLabel(rows.value.length)
    if (!column.label) return ''
    if (column.label === '核销金额') return summaryMoney(summary.value.amount)
    if (column.label === '已核金额') return summaryMoney(summary.value.settledAmount)
    if (column.label === '未核金额') return summaryMoney(summary.value.unsettledAmount)
    return SUMMARY_EMPTY
  })
}

function openBill(billNo: string) {
  router.push({ path: '/finance/bill-center', query: { billNo } })
}

async function handleExport() {
  exporting.value = true
  try {
    const blob = await exportWaybillVerifyInfo(props.waybillId, buildParams())
    downloadCsv(blob, `运单核销信息_${waybillNo.value || props.waybillId}.csv`)
  } finally {
    exporting.value = false
  }
}

onMounted(() => {
  initFilters()
  load()
})

watch(
  () => props.waybillId,
  () => {
    initFilters()
    sortState.sortBy = undefined
    sortState.sortOrder = undefined
    load()
  }
)
</script>

<style scoped>
.waybill-verify {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
}

.verify-empty {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
}

.verify-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding: 2px 0 10px;
  flex: none;
}

.verify-hint {
  font-size: var(--font-size-extra-small);
  color: var(--color-text-secondary);
  line-height: 1.6;
}

.verify-hint :deep(b) {
  color: var(--color-text-primary);
}

.verify-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.verify-table-wrap {
  flex: 1;
  min-height: 0;
}

.verify-table {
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

.fee-name {
  color: var(--color-text-primary);
  font-weight: var(--font-weight-medium, 500);
}

.bill-link {
  color: var(--color-primary);
  text-decoration: none;
  border-bottom: 1px dashed var(--color-primary-light-3);
  font-family: var(--font-family-number);
}

.bill-link:hover {
  border-bottom-style: solid;
}

.bill-sep {
  color: var(--color-text-secondary);
}

.bill-multi {
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
  margin-left: 4px;
}

.unstarted-bill {
  color: var(--color-text-placeholder);
  font-size: var(--font-size-extra-small);
}

.empty-cell {
  color: var(--color-text-placeholder);
}

.money {
  font-variant-numeric: tabular-nums;
}

.status-badge {
  display: inline-block;
  padding: 0 8px;
  border-radius: 10px;
  font-size: var(--font-size-extra-small);
  line-height: 20px;
}

.status-badge.is-success {
  background: #e8f7ee;
  color: #18a058;
}

.status-badge.is-warning {
  background: #fff7e6;
  color: #d98f00;
}

.status-badge.is-danger {
  background: #fdecec;
  color: #f56c6c;
}

.status-badge.is-primary {
  background: #e8eef5;
  color: #365079;
}

.status-badge.is-muted {
  background: #f2f3f5;
  color: #909399;
}

:deep(.verify-row-unstarted td.el-table__cell) {
  background: #fafafa;
}

:deep(.verify-row-rejected td.el-table__cell) {
  background: #fffafa;
}
</style>
