<template>
  <el-drawer
    :model-value="modelValue"
    :title="drawerTitle"
    size="1200px"
    destroy-on-close
    class="bill-detail-drawer"
    @update:model-value="emit('update:modelValue', $event)"
    @open="load"
  >
    <div v-loading="loading" class="bill-detail">
      <template v-if="detail">
        <!-- 账单概要 -->
        <div class="summary">
          <div class="summary-top">
            <span class="bill-no">{{ detail.bill.billNo }}</span>
            <span class="tag tag-soft">{{ BILL_TYPE_TEXT[detail.bill.billType] || '—' }}</span>
            <span class="tag tag-soft">{{ BUSINESS_TEXT[detail.bill.businessType] || '—' }}</span>
            <span :class="['tag', auditTagClass]">{{ AUDIT_TEXT[detail.bill.auditStatus] || '—' }}</span>
            <span :class="['tag', settleTagClass]">{{ SETTLE_TEXT[detail.bill.settleStatus] || '—' }}</span>
          </div>
          <div class="summary-sub">{{ detail.bill.summary || '—' }}</div>
          <div class="summary-metrics">
            <div class="metric">
              <span class="k">账单金额{{ directionLabel }}</span>
              <span class="v amount">{{ formatMoney(detail.bill.totalAmount) }}</span>
            </div>
            <div class="metric">
              <span class="k">对手方</span>
              <span class="v">{{ detail.bill.counterpartyName || '—' }}</span>
            </div>
            <div class="metric">
              <span class="k">经办人</span>
              <span class="v">{{ detail.bill.agentName || '—' }}</span>
            </div>
            <div class="metric">
              <span class="k">发起时间</span>
              <span class="v mono">{{ formatDateTime(detail.bill.verifyTime) }}</span>
            </div>
            <div class="metric">
              <span class="k">收支方式</span>
              <span class="v">{{ detail.bill.payChannelName || '—' }}</span>
            </div>
          </div>
        </div>

        <!-- 页签 -->
        <underline-tabs v-model="activeTab" :tabs="tabs" />

        <!-- 明细 -->
        <div v-show="activeTab === 'detail'" class="tab-pane">
          <section class="section">
            <div class="section-head">
              <h4>基本信息</h4>
              <span class="hint">账单全生命周期字段</span>
            </div>
            <div class="info-card">
              <div class="info-grid">
                <div v-for="item in infoItems" :key="item.label" class="info-item">
                  <span class="k">{{ item.label }}</span>
                  <span class="v" :class="{ amount: item.money }">{{ item.value }}</span>
                </div>
              </div>
              <div class="info-divider"></div>
              <div class="info-grid">
                <div class="info-item span-2">
                  <span class="k">收支方式</span>
                  <span class="v">{{ detail.bill.payChannelName || '—' }}</span>
                </div>
                <div class="info-item span-2">
                  <span class="k">对手方</span>
                  <span class="v">{{ detail.bill.counterpartyName || '—' }}</span>
                </div>
                <div class="info-item span-4 account-line">
                  <span class="k">收付账户</span>
                  <span class="v">{{ accountLine }}</span>
                </div>
              </div>
            </div>
          </section>

          <section class="section">
            <div class="section-head">
              <h4>费用明细</h4>
              <span class="hint">整单展示，费用项不可单独调整</span>
            </div>
            <div class="table-card">
              <table class="fee-table">
                <colgroup>
                  <col style="width: 52px" />
                  <col style="width: 190px" />
                  <col style="width: 130px" />
                  <col style="width: 100px" />
                  <col style="width: 120px" />
                  <col style="width: 110px" />
                  <col style="width: 110px" />
                  <col style="width: 110px" />
                </colgroup>
                <thead>
                  <tr>
                    <th>勾选</th>
                    <th>来源单号</th>
                    <th>费用名称</th>
                    <th>费用码</th>
                    <th class="right">{{ feeAmountLabel }}</th>
                    <th class="right">已核金额</th>
                    <th class="right">核销中金额</th>
                    <th class="right">可核金额</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="row in feeRows" :key="row.id">
                    <td>
                      <input
                        class="chk"
                        type="checkbox"
                        :checked="true"
                        aria-disabled="true"
                        title="整单展示，费用项不可单独调整"
                        @click.prevent
                      />
                    </td>
                    <td class="mono">{{ row.sourceNo || '—' }}</td>
                    <td>{{ row.feeName || '—' }}</td>
                    <td class="muted mono">{{ row.feeCode || '—' }}</td>
                    <td class="right" :class="{ negative: row.signed < 0 }">{{ formatMoney(row.signed) }}</td>
                    <td class="right">{{ formatMoney(row.verified) }}</td>
                    <td class="right">{{ formatMoney(row.pending) }}</td>
                    <td class="right">{{ formatMoney(row.available) }}</td>
                  </tr>
                  <tr v-if="!feeRows.length">
                    <td colspan="8" class="empty">暂无费用明细</td>
                  </tr>
                </tbody>
                <tfoot v-if="feeRows.length">
                  <tr>
                    <td colspan="4" class="total-label">合计（{{ feeRows.length }} 条）</td>
                    <td class="right total" :class="{ negative: amountTotal < 0 }">{{ formatMoney(amountTotal) }}</td>
                    <td class="right total">{{ formatMoney(verifiedTotal) }}</td>
                    <td class="right total">{{ formatMoney(pendingTotal) }}</td>
                    <td class="right total">{{ formatMoney(availableTotal) }}</td>
                  </tr>
                </tfoot>
              </table>
            </div>
          </section>
        </div>

        <!-- 操作日志 -->
        <div v-show="activeTab === 'log'" class="tab-pane">
          <div class="log-head">
            <span class="hint">按操作时间倒序 · 审核 / 结算意见与结果随节点展示</span>
            <span class="hint">时间格式 yyyy-MM-dd HH:mm:ss</span>
          </div>
          <div v-if="logs.length" class="timeline">
            <div v-for="(log, index) in logs" :key="log.id" class="tl-item">
              <span class="tl-dot" :class="dotClass(log.action)"></span>
              <div class="tl-card">
                <div class="tl-head">
                  <strong>{{ OPLOG_ACTION_TEXT[log.action] || log.action }}</strong>
                  <span :class="['tag', resultTagClass(log.action)]">结果：{{ resultText(log.action) }}</span>
                  <span v-if="index === 0" class="tl-latest">最新</span>
                  <span class="tl-time">{{ formatDateTime(log.opTime) }}</span>
                </div>
                <div class="tl-meta">
                  操作人 {{ log.operatorName || '—' }} · 操作金额 {{ formatMoney(log.amount) }}
                </div>
                <div class="tl-remark">
                  <span class="k">{{ remarkLabel(log.action) }}</span>
                  <span class="v">{{ log.remark || '—' }}</span>
                </div>
              </div>
            </div>
          </div>
          <el-empty v-else description="暂无操作日志" :image-size="60" />
          <div class="state-banner">
            当前状态：{{ AUDIT_TEXT[detail.bill.auditStatus] || '—' }} · {{ SETTLE_TEXT[detail.bill.settleStatus] || '—' }}。
            后续结算 / 取消结算、撤销等动作会按同一时间线追加节点，并展示对应意见与结果。
          </div>
        </div>
      </template>
    </div>
  </el-drawer>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import UnderlineTabs from '@/components/base/UnderlineTabs.vue'
import { getBillDetail } from '@/api/finance'
import type { BillDetail } from '@/types/finance'
import {
  AUDIT_TEXT,
  BILL_TYPE_TEXT,
  BUSINESS_TEXT,
  DIRECTION_TEXT,
  OPLOG_ACTION_TEXT,
  PAY_CHANNEL_TYPE_TEXT,
  SETTLE_TEXT
} from '@/utils/financeDict'
import { formatDateTime, formatMoney } from '@/utils/operationDict'

defineOptions({ name: 'BillDetailDrawer' })

const props = defineProps<{
  modelValue: boolean
  billId: number | null
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
}>()

const loading = ref(false)
const detail = ref<BillDetail | null>(null)
const activeTab = ref('detail')

const drawerTitle = computed(() => {
  const billNo = detail.value?.bill.billNo
  return billNo ? `账单详情 · ${billNo}` : '账单详情'
})

const directionLabel = computed(() => {
  const text = detail.value ? DIRECTION_TEXT[detail.value.bill.payDirection] : ''
  return text ? `（${text}）` : ''
})

const auditTagClass = computed(() => {
  const status = detail.value?.bill.auditStatus
  if (status === 1) return 'tag-success'
  if (status === 2) return 'tag-danger'
  return 'tag-warning'
})

const settleTagClass = computed(() => (detail.value?.bill.settleStatus === 1 ? 'tag-success' : 'tag-neutral'))

const accountLine = computed(() => {
  const bill = detail.value?.bill
  if (!bill) return '—'
  const channel = bill.payChannelName || ''
  const channelType = bill.payChannelType ? PAY_CHANNEL_TYPE_TEXT[bill.payChannelType] : ''
  if (!channel && !bill.accountName && !bill.bankName && !bill.accountNo) return '—'
  const channelText = channel ? `${channel}${channelType ? `（${channelType}）` : ''}` : '—'
  return `${channelText} · 户名 ${bill.accountName || '—'} · 银行 ${bill.bankName || '—'} · 账号 ${bill.accountNo || '—'}`
})

const infoItems = computed(() => {
  const bill = detail.value?.bill
  if (!bill) return []
  return [
    { label: '账单号', value: bill.billNo || '—' },
    { label: '账单类型', value: BILL_TYPE_TEXT[bill.billType] || '—' },
    { label: '业务类型', value: BUSINESS_TEXT[bill.businessType] || '—' },
    { label: '收付方向', value: DIRECTION_TEXT[bill.payDirection] || '—' },

    { label: '账单金额', value: formatMoney(bill.totalAmount), money: true },
    { label: '审核状态', value: AUDIT_TEXT[bill.auditStatus] || '—' },
    { label: '结算状态', value: SETTLE_TEXT[bill.settleStatus] || '—' },
    { label: '明细行数', value: String(bill.itemCount ?? '—') },

    { label: '发起人', value: bill.verifyByName || '—' },
    { label: '发起时间', value: formatDateTime(bill.verifyTime) },
    { label: '创建时间', value: formatDateTime(bill.createTime) },
    { label: '经办人', value: bill.agentName || '—' },

    { label: '审核人', value: bill.auditByName || '—' },
    { label: '审核时间', value: formatDateTime(bill.auditTime) },
    { label: '审核意见', value: bill.auditRemark || '—' },
    { label: '结算单号', value: bill.settleNo || '—' },

    { label: '结算时间', value: formatDateTime(bill.settleTime) },
    { label: '结算人', value: bill.settleByName || '—' },
    { label: '取消审核原因', value: bill.cancelAuditReason || '—' },
    { label: '取消结算原因', value: bill.cancelSettleReason || '—' }
  ]
})

const feeRows = computed(() => {
  const bill = detail.value?.bill
  if (!bill) return []
  const settled = bill.settleStatus === 1
  const rejected = bill.auditStatus === 2
  const directionSign = bill.billType !== 5 && bill.payDirection === 2 ? -1 : 1
  return (detail.value?.items || []).map((item) => {
    const feeAmount = Number(item.feeAmount) || 0
    const actual = Number(item.actualAmount) || 0
    const verified = (Number(item.verifiedBefore) || 0) + (settled ? actual : 0)
    const pending = (Number(item.pendingBefore) || 0) + (!settled && !rejected ? actual : 0)
    const available = Math.max(0, feeAmount - verified - pending)
    const polarity = item.sign === 2 ? -1 : 1
    return {
      ...item,
      signed: directionSign * polarity * actual,
      verified,
      pending,
      available
    }
  })
})

const feeAmountLabel = computed(() => {
  const direction = detail.value?.bill.payDirection
  if (direction === 1) return '应收金额'
  if (direction === 2) return '应付金额'
  return '应收/应付金额'
})

const amountTotal = computed(() => feeRows.value.reduce((sum, row) => sum + row.signed, 0))
const verifiedTotal = computed(() => feeRows.value.reduce((sum, row) => sum + row.verified, 0))
const pendingTotal = computed(() => feeRows.value.reduce((sum, row) => sum + row.pending, 0))
const availableTotal = computed(() => feeRows.value.reduce((sum, row) => sum + row.available, 0))

const logs = computed(() =>
  [...(detail.value?.oplogs || [])].sort((a, b) => (b.opTime || '').localeCompare(a.opTime || ''))
)

const tabs = computed(() => [
  { value: 'detail', label: '明细', count: detail.value?.items.length ?? 0 },
  { value: 'log', label: '操作日志', count: detail.value?.oplogs.length ?? 0 }
])

function dotClass(action: number) {
  if (action === 2 || action === 5) return 'success'
  if (action === 3 || action === 7) return 'danger'
  if (action === 4 || action === 6) return 'warning'
  return 'primary'
}

function resultTagClass(action: number) {
  if (action === 2 || action === 5) return 'tag-success'
  if (action === 3 || action === 7) return 'tag-danger'
  if (action === 4 || action === 6) return 'tag-warning'
  return 'tag-primary'
}

function resultText(action: number) {
  switch (action) {
    case 1: return '账单已生成'
    case 2: return '已审核'
    case 3: return '已驳回'
    case 4: return '已取消审核'
    case 5: return '已结算'
    case 6: return '已取消结算'
    case 7: return '已撤销'
    default: return '—'
  }
}

function remarkLabel(action: number) {
  switch (action) {
    case 2:
    case 3:
      return '审核意见'
    case 4:
      return '取消原因'
    case 5:
    case 6:
      return '结算意见'
    case 7:
      return '撤销原因'
    default:
      return '备注'
  }
}

async function load() {
  if (!props.billId) return
  activeTab.value = 'detail'
  loading.value = true
  try {
    detail.value = await getBillDetail(props.billId)
  } catch {
    detail.value = null
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.bill-detail-drawer :deep(.el-drawer__header) {
  margin-bottom: 0;
  padding: 16px 22px;
  border-bottom: 1px solid var(--color-border-light);
  color: var(--color-text-primary);
  font-size: var(--font-size-medium);
  font-weight: var(--font-weight-semibold);
}

.bill-detail-drawer :deep(.el-drawer__body) {
  padding: 18px 24px 24px;
}

.bill-detail {
  min-height: 100%;
}

.mono {
  font-family: var(--font-family-number);
}

/* 概要 */
.summary {
  padding: 16px 18px;
  background: var(--color-bg-subtle);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-xs);
}

.summary-top {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.bill-no {
  font-family: var(--font-family-number);
  font-size: var(--font-size-extra-large);
  font-weight: var(--font-weight-semibold);
  letter-spacing: 0.02em;
  color: var(--color-text-primary);
}

.summary-sub {
  margin-top: 6px;
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
}

.summary-metrics {
  display: grid;
  grid-template-columns: 1.1fr 1.1fr 1fr 1.3fr 1.4fr;
  gap: 10px 20px;
  margin-top: 14px;
  padding-top: 14px;
  border-top: 1px solid var(--color-border-light);
}

.metric {
  min-width: 0;
}

.metric .k {
  display: block;
  margin-bottom: 3px;
  color: var(--color-text-secondary);
  font-size: 11.5px;
}

.metric .v {
  display: block;
  overflow: hidden;
  color: var(--color-text-primary);
  font-size: var(--font-size-small);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.metric .v.amount {
  font-family: var(--font-family-number);
  font-size: var(--font-size-large);
  font-weight: var(--font-weight-semibold);
}

/* 标签 */
.tag {
  display: inline-flex;
  align-items: center;
  height: 22px;
  padding: 0 8px;
  border: 1px solid var(--color-border-base);
  border-radius: var(--radius-xs);
  font-size: 11.5px;
  line-height: 1;
  white-space: nowrap;
}

.tag-soft {
  background: var(--color-bg-card);
  color: var(--color-text-regular);
  border-color: var(--color-border-base);
}

.tag-primary {
  background: var(--color-primary-light-5);
  color: var(--color-primary);
  border-color: var(--color-primary-light-3);
}

.tag-success {
  background: var(--color-success-light-5);
  color: var(--color-success-text);
  border-color: var(--color-success-light-3);
}

.tag-warning {
  background: var(--color-warning-light-5);
  color: var(--color-warning-text);
  border-color: var(--color-warning-light-3);
}

.tag-danger {
  background: var(--color-danger-light-5);
  color: var(--color-danger-text);
  border-color: var(--color-danger-light-3);
}

.tag-neutral {
  background: var(--color-bg-subtle);
  color: var(--color-text-secondary);
  border-color: var(--color-border-light);
}

/* 分区 */
.section {
  margin-top: 18px;
}

.section-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 8px;
}

.section-head h4 {
  margin: 0;
  font-size: var(--font-size-small);
  font-weight: var(--font-weight-semibold);
  letter-spacing: var(--letter-spacing-title);
}

.section-head .hint {
  color: var(--color-text-placeholder);
  font-size: 11.5px;
}

/* 基本信息 */
.info-card {
  padding: 12px 16px;
  background: var(--color-bg-subtle);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-sm);
}

.info-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 9px 22px;
}

.info-item {
  display: flex;
  gap: 8px;
  min-width: 0;
  font-size: var(--font-size-extra-small);
}

.info-item .k {
  flex: none;
  width: 64px;
  color: var(--color-text-secondary);
  white-space: nowrap;
}

.info-item .v {
  min-width: 0;
  overflow: hidden;
  color: var(--color-text-primary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.info-item .v.amount {
  font-family: var(--font-family-number);
  font-weight: var(--font-weight-semibold);
}

.info-item.span-2 {
  grid-column: span 2;
}

.info-item.span-4 {
  grid-column: 1 / -1;
}

.info-divider {
  height: 1px;
  margin: 12px 0;
  background: var(--color-border-light);
}

.account-line {
  color: var(--color-text-primary);
}

/* 表格 */
.table-card {
  overflow: hidden;
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-sm);
}

.fee-table {
  width: 100%;
  border-collapse: collapse;
}

.fee-table th {
  height: 36px;
  padding: 0 12px;
  background: var(--table-header-bg);
  border-bottom: 1px solid var(--color-border-light);
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
  font-weight: var(--font-weight-medium);
  text-align: left;
  white-space: nowrap;
}

.fee-table td {
  height: 40px;
  padding: 0 12px;
  border-bottom: 1px solid var(--color-border-lighter);
  color: var(--color-text-regular);
  font-size: var(--font-size-extra-small);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.fee-table tbody tr:last-child td {
  border-bottom: 0;
}

.fee-table tbody tr:hover td {
  background: var(--table-hover-bg);
}

.fee-table .right {
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.fee-table .muted {
  color: var(--color-text-placeholder);
}

.fee-table tfoot td {
  height: 40px;
  padding: 0 12px;
  background: var(--color-bg-subtle);
  border-top: 1px solid var(--color-border-base);
  color: var(--color-text-primary);
  font-size: var(--font-size-extra-small);
  font-weight: var(--font-weight-semibold);
  font-variant-numeric: tabular-nums;
}

.fee-table tfoot .total-label {
  color: var(--color-text-secondary);
  font-weight: var(--font-weight-normal);
  text-align: right;
}

.fee-table .empty {
  padding: 20px 8px;
  color: var(--color-text-placeholder);
  text-align: center;
}

.negative {
  color: var(--color-danger);
}

.chk {
  width: 14px;
  height: 14px;
  margin: 0;
  accent-color: var(--color-primary);
  cursor: not-allowed;
}

/* 操作日志 */
.log-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.log-head .hint {
  color: var(--color-text-secondary);
  font-size: 11.5px;
}

.timeline {
  position: relative;
  padding-left: 22px;
}

.timeline::before {
  content: '';
  position: absolute;
  left: 5px;
  top: 8px;
  bottom: 8px;
  width: 1px;
  background: var(--color-border-base);
}

.tl-item {
  position: relative;
  margin-bottom: 14px;
}

.tl-item:last-child {
  margin-bottom: 0;
}

.tl-dot {
  position: absolute;
  left: -22px;
  top: 6px;
  width: 11px;
  height: 11px;
  border: 2px solid var(--color-bg-card);
  border-radius: var(--radius-circle);
  background: var(--color-text-placeholder);
  box-shadow: 0 0 0 1px var(--color-border-base);
}

.tl-dot.primary {
  background: var(--color-primary);
  box-shadow: 0 0 0 1px var(--color-primary-light-3);
}

.tl-dot.success {
  background: var(--color-success-text);
  box-shadow: 0 0 0 1px var(--color-success-light-3);
}

.tl-dot.warning {
  background: var(--color-warning);
  box-shadow: 0 0 0 1px var(--color-warning-light-3);
}

.tl-dot.danger {
  background: var(--color-danger);
  box-shadow: 0 0 0 1px var(--color-danger-light-3);
}

.tl-card {
  padding: 12px 14px;
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-sm);
  box-shadow: var(--shadow-xs);
}

.tl-head {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.tl-head strong {
  font-size: var(--font-size-small);
  font-weight: var(--font-weight-semibold);
}

.tl-time {
  color: var(--color-text-secondary);
  font-family: var(--font-family-number);
  font-size: 11.5px;
}

.tl-meta {
  margin-top: 5px;
  color: var(--color-text-secondary);
  font-size: 11.5px;
}

.tl-remark {
  display: flex;
  gap: 8px;
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px dashed var(--color-border-light);
  font-size: var(--font-size-extra-small);
}

.tl-remark .k {
  flex: none;
  width: 64px;
  color: var(--color-text-secondary);
}

.tl-remark .v {
  color: var(--color-text-primary);
}

.tl-latest {
  margin-left: auto;
  padding: 1px 7px;
  background: var(--color-primary-light-5);
  border: 1px solid var(--color-primary-light-3);
  border-radius: var(--radius-pill);
  color: var(--color-primary);
  font-size: 10.5px;
}

.state-banner {
  margin-top: 14px;
  padding: 10px 12px;
  background: var(--color-bg-subtle);
  border: 1px dashed var(--color-border-base);
  border-radius: var(--radius-sm);
  color: var(--color-text-secondary);
  font-size: 11.5px;
}
</style>
