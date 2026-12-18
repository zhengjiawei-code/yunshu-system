<template>
  <el-drawer
    :model-value="modelValue"
    :title="drawerTitle"
    size="1200px"
    destroy-on-close
    class="trade-detail-drawer"
    @update:model-value="emit('update:modelValue', $event)"
    @open="onOpen"
  >
    <div v-loading="loading" class="trade-detail">
      <template v-if="trade">
        <!-- 流水概要 -->
        <div class="summary">
          <div class="summary-top">
            <span class="trade-no">{{ trade.tradeNo }}</span>
            <span :class="['tag', trade.tradeType === 1 ? 'tag-success' : 'tag-danger']">
              {{ TRADE_TYPE_TEXT[trade.tradeType] || '—' }}
            </span>
            <span :class="['tag', trade.tradeMode === 2 ? 'tag-neutral' : 'tag-success']">
              {{ TRADE_MODE_TEXT[trade.tradeMode] || '—' }}
            </span>
            <span :class="['tag', statusTagClass]">{{ TRADE_STATUS_TEXT[trade.tradeStatus] || '—' }}</span>
          </div>
          <div :class="['summary-amount', amountClass]">{{ signedMoney(trade.amount) }}</div>
          <div class="summary-sub">
            {{ formatDateTime(trade.tradeTime) }} · 结算人 {{ trade.settleByName || '—' }} · 往来单位
            {{ trade.counterpartyName || '—' }}
          </div>
        </div>

        <underline-tabs v-model="activeTab" :tabs="tabs" />

        <!-- 页签 1：交易信息 -->
        <div v-show="activeTab === 'info'" class="tab-pane">
          <section class="section">
            <div class="section-head"><h4>流水信息</h4></div>
            <div class="info-card">
              <div class="info-grid">
                <div class="info-item"><span class="k">交易流水号</span><span class="v mono">{{ trade.tradeNo }}</span></div>
                <div class="info-item"><span class="k">交易时间</span><span class="v mono">{{ formatDateTime(trade.tradeTime) }}</span></div>
                <div class="info-item"><span class="k">业务日期</span><span class="v mono">{{ trade.businessDate || '—' }}</span></div>
                <div class="info-item">
                  <span class="k">记账日期</span>
                  <span class="v mono">{{ trade.accountingDate || '—' }} · {{ trade.period || '—' }}</span>
                </div>
                <div class="info-item"><span class="k">收支类型</span><span class="v">{{ TRADE_TYPE_TEXT[trade.tradeType] || '—' }}</span></div>
                <div class="info-item"><span class="k">交易模式</span><span class="v">{{ TRADE_MODE_TEXT[trade.tradeMode] || '—' }}</span></div>
                <div class="info-item"><span class="k">交易类型</span><span class="v">{{ BILL_TYPE_TEXT[trade.billType] || '—' }}</span></div>
                <div class="info-item"><span class="k">业务类型</span><span class="v">{{ BUSINESS_TEXT[trade.businessType] || '—' }}</span></div>
                <div class="info-item"><span class="k">费用名称</span><span class="v">{{ feeNameText }}</span></div>
                <div class="info-item"><span class="k">费用编码</span><span class="v mono">{{ trade.feeCode || '—' }}</span></div>
                <div class="info-item">
                  <span class="k">交易状态</span>
                  <span class="v">
                    <span :class="['status-badge', statusBadgeClass]">
                      {{ TRADE_STATUS_TEXT[trade.tradeStatus] || '—' }}
                    </span>
                  </span>
                </div>
                <div class="info-item">
                  <span class="k">原交易流水号</span>
                  <span class="v mono">{{ detail?.originalTrade?.tradeNo || '—' }}</span>
                </div>
                <div class="info-item span-4"><span class="k">摘要</span><span class="v">{{ trade.remark || '—' }}</span></div>
              </div>
            </div>
          </section>

          <section class="section">
            <div class="section-head"><h4>金额与账户</h4></div>
            <div class="info-card">
              <div class="info-grid">
                <div class="info-item">
                  <span class="k">交易金额</span>
                  <span :class="['v', 'money', amountClass]">{{ signedMoney(trade.amount) }}</span>
                </div>
                <div class="info-item"><span class="k">记账前余额</span><span class="v money">{{ formatMoney(trade.balanceBefore) }}</span></div>
                <div class="info-item"><span class="k">记账后余额</span><span class="v money">{{ formatMoney(trade.balanceAfter) }}</span></div>
                <div class="info-item"><span class="k">币种</span><span class="v">{{ trade.currency || 'CNY' }}</span></div>
              </div>
            </div>
          </section>

          <section class="section">
            <div class="section-head"><h4>收付信息</h4></div>
            <div class="info-card">
              <div class="info-grid">
                <div class="info-item">
                  <span class="k">交易渠道</span>
                  <span class="v">{{ CHANNEL_SCENE_TEXT[trade.channelScene] || '—' }}</span>
                </div>
                <div class="info-item"><span class="k">收支方式</span><span class="v">{{ payChannelText }}</span></div>
                <div class="info-item"><span class="k">三方交易编号</span><span class="v mono">{{ trade.thirdTradeNo || '—' }}</span></div>
                <div class="info-item"><span class="k">三方支付时间</span><span class="v mono">{{ formatDateTime(trade.thirdPayTime) }}</span></div>
                <div class="info-item span-2"><span class="k">归集账户</span><span class="v">{{ accountText }}</span></div>
                <div class="info-item span-2"><span class="k">往来单位</span><span class="v">{{ counterpartyText }}</span></div>
                <div class="info-item span-2"><span class="k">归属机构</span><span class="v">{{ trade.bizDeptName || '—' }}</span></div>
                <div class="info-item span-2"><span class="k">结算机构</span><span class="v">{{ billDeptText }}</span></div>
              </div>
            </div>
          </section>
        </div>

        <!-- 页签 2：关联业务单据 -->
        <div v-show="activeTab === 'related'" class="tab-pane">
          <section class="section">
            <div class="section-head">
              <h4>追溯链路</h4>
              <span class="hint">从资金流水回溯源单据、账单与结算单</span>
            </div>
            <ul class="timeline">
              <li v-for="(node, index) in timeline" :key="index">
                <div class="tl-t">{{ node.title }}</div>
                <div class="tl-d">{{ node.desc }}</div>
              </li>
            </ul>
          </section>

          <section class="section">
            <div class="section-head"><h4>关联单据</h4></div>
            <div class="table-card">
              <table class="plain-table">
                <thead>
                  <tr>
                    <th style="width: 140px">类型</th>
                    <th style="width: 210px">单号</th>
                    <th style="width: 140px" class="right">金额</th>
                    <th style="width: 120px">状态</th>
                    <th>操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="(row, index) in relatedRows" :key="index">
                    <td>{{ row.type }}</td>
                    <td class="mono">{{ row.no }}</td>
                    <td class="right mono">{{ row.amount }}</td>
                    <td>{{ row.status }}</td>
                    <td>
                      <el-button v-if="row.action === 'waybill'" link type="primary" @click="openWaybill">
                        查看运单
                      </el-button>
                      <el-button v-else-if="row.action === 'bill'" link type="primary" @click="openBill">
                        账单中心
                      </el-button>
                      <el-button v-else-if="row.action === 'trade' && row.tradeId" link type="primary" @click="openTrade(row.tradeId)">
                        查看交易
                      </el-button>
                      <span v-else class="muted">—</span>
                    </td>
                  </tr>
                  <tr v-if="!relatedRows.length">
                    <td colspan="5" class="empty">暂无关联单据</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </section>

          <section class="section">
            <div class="section-head">
              <h4>{{ isRecon ? '对账金额' : '费用行' }}</h4>
              <span class="hint">{{ isRecon ? '对账账单按整单净额生成一条流水' : '本次结算对应的核销明细' }}</span>
            </div>
            <div v-if="isRecon" class="info-card">
              <div class="info-grid">
                <div class="info-item"><span class="k">应收合计</span><span class="v money">{{ formatMoney(detail?.bill?.grossReceivable) }}</span></div>
                <div class="info-item"><span class="k">应付合计</span><span class="v money">{{ formatMoney(detail?.bill?.grossPayable) }}</span></div>
                <div class="info-item"><span class="k">净额</span><span class="v money">{{ formatMoney(detail?.bill?.netAmount) }}</span></div>
                <div class="info-item">
                  <span class="k">对账区间</span>
                  <span class="v mono">{{ detail?.bill?.periodStart || '—' }} ~ {{ detail?.bill?.periodEnd || '—' }}</span>
                </div>
              </div>
            </div>
            <div v-else class="table-card">
              <table class="plain-table">
                <thead>
                  <tr>
                    <th style="width: 110px">费用编码</th>
                    <th style="width: 150px">费用名称</th>
                    <th class="right">费用金额</th>
                    <th class="right">已核金额</th>
                    <th class="right">核销中金额</th>
                    <th class="right">未核金额</th>
                    <th class="right">本次实核</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-if="detail?.item">
                    <td class="mono">{{ detail.item.feeCode || '—' }}</td>
                    <td>{{ detail.item.feeName || '—' }}</td>
                    <td class="right mono">{{ formatMoney(detail.item.feeAmount) }}</td>
                    <td class="right mono">{{ formatMoney(detail.item.verifiedBefore) }}</td>
                    <td class="right mono">{{ formatMoney(detail.item.pendingBefore) }}</td>
                    <td class="right mono">{{ formatMoney(detail.itemRemaining) }}</td>
                    <td class="right mono">{{ formatMoney(detail.item.actualAmount) }}</td>
                  </tr>
                  <tr v-else>
                    <td colspan="7" class="empty">暂无费用行</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </section>
        </div>

        <!-- 页签 3：操作日志 -->
        <div v-show="activeTab === 'log'" class="tab-pane">
          <section class="section">
            <div class="section-head">
              <h4>操作日志</h4>
              <span class="hint">生成与冲销记录 · 时间格式 yyyy-MM-dd HH:mm:ss</span>
            </div>
            <div class="table-card">
              <table class="plain-table">
                <thead>
                  <tr>
                    <th style="width: 180px">时间</th>
                    <th style="width: 150px">动作</th>
                    <th style="width: 130px">操作人</th>
                    <th>说明</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="(log, index) in logRows" :key="index">
                    <td class="mono">{{ log.time }}</td>
                    <td>{{ log.action }}</td>
                    <td>{{ log.operator }}</td>
                    <td>{{ log.desc }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
            <div class="state-banner">
              台账只增不改：取消结算不会删除或修改原流水金额，而是把原流水置为「已冲销」并生成等额反向退款流水，账户余额随之回退。
            </div>
          </section>
        </div>
      </template>
      <el-empty v-else-if="!loading" description="暂无交易流水" />
    </div>
  </el-drawer>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import UnderlineTabs from '@/components/base/UnderlineTabs.vue'
import { getTradeDetail } from '@/api/finance'
import type { FinanceTradeDetail, FinanceTradeRecord } from '@/types/finance'
import {
  BILL_TYPE_TEXT,
  BUSINESS_TEXT,
  CHANNEL_SCENE_TEXT,
  COUNTERPARTY_ROLE_TEXT,
  COUNTERPARTY_TYPE_TEXT,
  TRADE_MODE_TEXT,
  TRADE_STATUS_TEXT,
  TRADE_TYPE_TEXT
} from '@/utils/financeDict'
import { formatDateTime, formatMoney } from '@/utils/operationDict'

defineOptions({ name: 'TradeDetailDrawer' })

const props = defineProps<{
  modelValue: boolean
  tradeId: number | null
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
}>()

const router = useRouter()
const loading = ref(false)
const detail = ref<FinanceTradeDetail | null>(null)
const activeTab = ref('info')
const currentId = ref<number | null>(null)

const trade = computed<FinanceTradeRecord | null>(() => detail.value?.trade ?? null)
const isRecon = computed(() => (trade.value?.billType ?? 0) >= 4)

const drawerTitle = computed(() => {
  const no = trade.value?.tradeNo
  return no ? `交易详情 · ${no}` : '交易详情'
})

const tabs = [
  { label: '交易信息', value: 'info' },
  { label: '关联业务单据', value: 'related' },
  { label: '操作日志', value: 'log' }
]

const statusTagClass = computed(() => {
  const status = trade.value?.tradeStatus
  if (status === 2) return 'tag-success'
  if (status === 3) return 'tag-danger'
  return 'tag-warning'
})

const statusBadgeClass = computed(() => {
  const status = trade.value?.tradeStatus
  if (status === 2) return 'is-success'
  if (status === 3) return 'is-danger'
  return 'is-warning'
})

const amountClass = computed(() => {
  if (trade.value?.tradeMode === 2) return 'is-refund'
  return Number(trade.value?.amount ?? 0) >= 0 ? 'is-income' : 'is-expense'
})

const feeNameText = computed(() => trade.value?.feeName || (isRecon.value ? '往来对账净额' : '—'))

const payChannelText = computed(() => trade.value?.payChannelName || '—')

const accountText = computed(() => {
  const t = trade.value
  if (!t) return '—'
  return `${t.accountName || '—'} · ${t.accountBank || '—'} · ${t.accountNo || '—'}`
})

const counterpartyText = computed(() => {
  const t = trade.value
  if (!t || !t.counterpartyName) return '—'
  const type = t.counterpartyType ? COUNTERPARTY_TYPE_TEXT[t.counterpartyType] : ''
  const role = t.counterpartyRole ? COUNTERPARTY_ROLE_TEXT[t.counterpartyRole] : ''
  const extra = [type, role].filter(Boolean).join(' · ')
  return extra ? `${t.counterpartyName}（${extra}）` : t.counterpartyName
})

const billDeptText = computed(() => trade.value?.bizDeptName || '—')

const timeline = computed(() => {
  const t = trade.value
  const bill = detail.value?.bill
  const settle = detail.value?.settle
  if (!t) return []
  const nodes: Array<{ title: string; desc: string }> = []
  if (isRecon.value) {
    nodes.push({
      title: `对账账单 · ${t.billNo}`,
      desc: `${BILL_TYPE_TEXT[t.billType] || '对账账单'} · 账单净额 ${formatMoney(bill?.netAmount)} · 对账区间 ${
        bill?.periodStart || '—'
      } ~ ${bill?.periodEnd || '—'}`
    })
  } else {
    nodes.push({
      title: `来源单据 · ${t.sourceNo}`,
      desc: `${sourceTypeText(t.sourceType)} · 客户 ${t.customerName || '—'} · ${feeNameText.value} ${formatMoney(
        Math.abs(Number(t.amount))
      )}`
    })
    nodes.push({
      title: `核销账单 · ${t.billNo}`,
      desc: `${bill?.verifyTime ? formatDateTime(bill.verifyTime) + ' 发起核销' : '已发起核销'} · 已审核 · 账单金额 ${formatMoney(
        bill?.totalAmount
      )}`
    })
  }
  nodes.push({
    title: `结算单 · ${t.settleNo}`,
    desc: `${formatDateTime(settle?.settleTime)} 结算 · 结算人 ${t.settleByName || '—'} · 整单全额`
  })
  nodes.push({
    title: `资金流水 · ${t.tradeNo}`,
    desc: `${formatDateTime(t.tradeTime)} 生成 · ${TRADE_TYPE_TEXT[t.tradeType] || '—'} ${signedMoney(
      t.amount
    )} · ${TRADE_STATUS_TEXT[t.tradeStatus] || '—'}`
  })
  if (t.tradeMode === 2 && detail.value?.originalTrade) {
    nodes.push({
      title: `冲销关系 · 原交易 ${detail.value.originalTrade.tradeNo}`,
      desc: `原交易已置「已冲销」，本笔为等额反向退款流水，冲销原因：${t.remark || '—'}`
    })
  }
  if (t.tradeMode === 1 && detail.value?.refundTrade) {
    nodes.push({
      title: `冲销关系 · 退款交易 ${detail.value.refundTrade.tradeNo}`,
      desc: `本交易已冲销，退款金额 ${signedMoney(detail.value.refundTrade.amount)}，冲销原因：${
        detail.value.refundTrade.remark || '—'
      }`
    })
  }
  return nodes
})

const relatedRows = computed(() => {
  const t = trade.value
  const bill = detail.value?.bill
  const settle = detail.value?.settle
  if (!t) return []
  const rows: Array<{
    type: string
    no: string
    amount: string
    status: string
    action?: 'waybill' | 'bill' | 'trade'
    tradeId?: number
  }> = []
  if (!isRecon.value) {
    rows.push({
      type: sourceTypeText(t.sourceType),
      no: t.sourceNo,
      amount: formatMoney(Math.abs(Number(t.amount))),
      status: detail.value?.item?.sourceStatusName || '—',
      action: t.sourceType === 1 ? 'waybill' : undefined
    })
    rows.push({
      type: '核销账单',
      no: t.billNo,
      amount: formatMoney(bill?.totalAmount),
      status: bill?.auditStatus === 1 ? '已审核' : '待审核',
      action: 'bill'
    })
  } else {
    rows.push({
      type: BILL_TYPE_TEXT[t.billType] || '对账账单',
      no: t.billNo,
      amount: formatMoney(bill?.netAmount),
      status: bill?.settleStatus === 1 ? '已结算' : '未结算',
      action: 'bill'
    })
  }
  rows.push({
    type: '结算单',
    no: t.settleNo,
    amount: formatMoney(settle?.settleAmount),
    status: settle?.status === 1 ? '有效' : '已作废'
  })
  if (detail.value?.originalTrade) {
    rows.push({
      type: '原交易',
      no: detail.value.originalTrade.tradeNo,
      amount: signedMoney(detail.value.originalTrade.amount),
      status: TRADE_STATUS_TEXT[detail.value.originalTrade.tradeStatus] || '—',
      action: 'trade',
      tradeId: detail.value.originalTrade.id
    })
  }
  if (detail.value?.refundTrade) {
    rows.push({
      type: '退款交易',
      no: detail.value.refundTrade.tradeNo,
      amount: signedMoney(detail.value.refundTrade.amount),
      status: TRADE_STATUS_TEXT[detail.value.refundTrade.tradeStatus] || '—',
      action: 'trade',
      tradeId: detail.value.refundTrade.id
    })
  }
  return rows
})

const logRows = computed(() => {
  const t = trade.value
  if (!t) return []
  const rows: Array<{ time: string; action: string; operator: string; desc: string }> = []
  rows.push({
    time: formatDateTime(t.createTime || t.tradeTime),
    action: '生成流水',
    operator: t.settleByName || '—',
    desc: `随账单 ${t.billNo} 结算生成，${TRADE_TYPE_TEXT[t.tradeType] || ''} ${signedMoney(t.amount)}`
  })
  if (detail.value?.refundTrade) {
    const refund = detail.value.refundTrade
    rows.push({
      time: formatDateTime(refund.createTime || refund.tradeTime),
      action: '冲销 / 生成退款',
      operator: refund.settleByName || '—',
      desc: `生成等额退款流水 ${refund.tradeNo}，金额 ${signedMoney(refund.amount)}，原因：${refund.remark || '—'}`
    })
  }
  if (detail.value?.originalTrade) {
    const original = detail.value.originalTrade
    rows.push({
      time: formatDateTime(original.createTime || original.tradeTime),
      action: '原交易生成',
      operator: original.settleByName || '—',
      desc: `随账单 ${original.billNo} 结算生成，${TRADE_TYPE_TEXT[original.tradeType] || ''} ${signedMoney(
        original.amount
      )}`
    })
    rows.push({
      time: formatDateTime(t.createTime || t.tradeTime),
      action: '冲销原交易',
      operator: t.settleByName || '—',
      desc: `原交易 ${original.tradeNo} 已置已冲销，原因：${t.remark || '—'}`
    })
  }
  return rows
})

function signedMoney(value?: number | null): string {
  const num = Number(value) || 0
  const text = formatMoney(Math.abs(num))
  return num >= 0 ? `+${text}` : `-${text}`
}

function sourceTypeText(type?: number | null): string {
  if (type === 2) return '来源车次'
  if (type === 3) return '来源子车次'
  if (type === 4) return '手工单据'
  if (type === 5) return '对账账单'
  return '来源运单'
}

function openWaybill() {
  const t = trade.value
  if (!t) return
  router.push(`/operation/waybill/${t.sourceId}`)
}

function openBill() {
  const billNo = trade.value?.billNo
  if (!billNo) return
  router.push({ path: '/finance/bill-center', query: { billNo } })
}

function openTrade(id: number) {
  currentId.value = id
  load()
}

async function load() {
  const id = currentId.value ?? props.tradeId
  if (!id) return
  currentId.value = id
  activeTab.value = 'info'
  loading.value = true
  try {
    detail.value = await getTradeDetail(id)
  } catch {
    detail.value = null
  } finally {
    loading.value = false
  }
}

/** 每次打开抽屉都从列表传入的流水号加载，避免沿用上次查看的关联交易 */
function onOpen() {
  currentId.value = props.tradeId
  load()
}
</script>

<style scoped>
.trade-detail-drawer :deep(.el-drawer__header) {
  margin-bottom: 0;
  padding: 16px 22px;
  border-bottom: 1px solid var(--color-border-light);
  color: var(--color-text-primary);
  font-size: var(--font-size-medium);
  font-weight: var(--font-weight-semibold);
}

.trade-detail-drawer :deep(.el-drawer__body) {
  padding: 18px 24px 24px;
}

.trade-detail {
  min-height: 100%;
}

.mono {
  font-family: var(--font-family-number);
}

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

.trade-no {
  font-family: var(--font-family-number);
  font-size: var(--font-size-extra-large);
  font-weight: var(--font-weight-semibold);
  letter-spacing: 0.02em;
  color: var(--color-text-primary);
}

.summary-amount {
  margin-top: 10px;
  font-family: var(--font-family-number);
  font-size: 28px;
  font-weight: var(--font-weight-semibold);
  font-variant-numeric: tabular-nums;
  letter-spacing: 0.4px;
}

.summary-amount.is-income {
  color: var(--color-success-text);
}

.summary-amount.is-expense {
  color: var(--color-danger-text);
}

.summary-amount.is-refund {
  color: var(--color-text-secondary);
}

.summary-sub {
  margin-top: 6px;
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
}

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
  background: var(--color-bg-card);
  color: var(--color-text-secondary);
  border-color: var(--color-border-base);
}

.status-badge {
  display: inline-block;
  padding: 0 8px;
  border-radius: var(--radius-pill);
  font-size: var(--font-size-extra-small);
  line-height: 20px;
}

.status-badge.is-success {
  background: var(--color-success-light-5);
  color: var(--color-success-text);
}

.status-badge.is-warning {
  background: var(--color-warning-light-5);
  color: var(--color-warning-text);
}

.status-badge.is-danger {
  background: var(--color-danger-light-5);
  color: var(--color-danger-text);
}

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

.info-card {
  padding: 12px 16px;
  background: var(--color-bg-subtle);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-sm);
}

.info-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px 22px;
}

.info-item {
  display: flex;
  gap: 8px;
  min-width: 0;
  font-size: var(--font-size-extra-small);
}

.info-item .k {
  flex: none;
  width: 84px;
  color: var(--color-text-secondary);
  white-space: nowrap;
}

.info-item .v {
  min-width: 0;
  color: var(--color-text-primary);
  line-height: 1.5;
  word-break: break-word;
}

.info-item .v.money {
  font-family: var(--font-family-number);
  font-variant-numeric: tabular-nums;
  font-weight: var(--font-weight-semibold);
}

.info-item .v.is-income {
  color: var(--color-success-text);
}

.info-item .v.is-expense {
  color: var(--color-danger-text);
}

.info-item .v.is-refund {
  color: var(--color-text-secondary);
}

.info-item.span-2 {
  grid-column: span 2;
}

.info-item.span-4 {
  grid-column: 1 / -1;
}

.table-card {
  overflow: hidden;
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-sm);
}

.plain-table {
  width: 100%;
  border-collapse: collapse;
  table-layout: fixed;
  font-size: var(--font-size-extra-small);
}

.plain-table th {
  height: 36px;
  padding: 0 12px;
  background: var(--table-header-bg);
  border-bottom: 1px solid var(--color-border-light);
  color: var(--color-text-secondary);
  font-weight: var(--font-weight-medium);
  text-align: left;
  white-space: nowrap;
}

.plain-table td {
  min-height: 40px;
  padding: 10px 12px;
  border-bottom: 1px solid var(--color-border-lighter);
  color: var(--color-text-regular);
  line-height: 1.5;
  word-break: break-word;
}

.plain-table tbody tr:last-child td {
  border-bottom: 0;
}

.plain-table tbody tr:hover td {
  background: var(--table-hover-bg);
}

.plain-table .right {
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.plain-table .empty {
  padding: 20px 8px;
  color: var(--color-text-placeholder);
  text-align: center;
}

.muted {
  color: var(--color-text-placeholder);
}

.timeline {
  margin: 0;
  padding: 4px 0 0;
  list-style: none;
}

.timeline li {
  position: relative;
  margin-left: 7px;
  padding: 0 0 18px 26px;
  border-left: 1px dashed var(--color-border-base);
}

.timeline li:last-child {
  padding-bottom: 0;
  border-left-color: transparent;
}

.timeline li::before {
  content: '';
  position: absolute;
  left: -5px;
  top: 2px;
  width: 9px;
  height: 9px;
  background: var(--color-primary-light-1);
  border-radius: var(--radius-circle);
  box-shadow: 0 0 0 3px var(--color-primary-light-5);
}

.timeline .tl-t {
  font-size: var(--font-size-small);
  font-weight: var(--font-weight-semibold);
  color: var(--color-text-primary);
}

.timeline .tl-d {
  margin-top: 4px;
  font-size: var(--font-size-extra-small);
  color: var(--color-text-secondary);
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
