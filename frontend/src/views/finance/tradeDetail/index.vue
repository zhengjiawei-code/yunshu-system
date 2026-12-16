<template>
  <div class="page-container finance-page">
    <div class="page-header">
      <div class="page-title">
        <h2>收支交易明细</h2>
        <p class="page-desc">
          统计通过系统完成的收入与支出交易，一条结算明细对应一条资金流水；冲销走反向退款交易，台账只增不改。
        </p>
      </div>
      <span class="readonly-tag">只读台账 · 由账单中心结算生成</span>
    </div>

    <div class="stats">
      <div class="stat">
        <div class="k">交易笔数</div>
        <div class="v">{{ countText(summary.totalCount) }}</div>
        <div class="sub">含退款 {{ countText(summary.refundCount) }} 笔</div>
      </div>
      <div class="stat income">
        <div class="k">收入合计</div>
        <div class="v">{{ money(summary.incomeAmount) }}</div>
        <div class="sub">正向发生额</div>
      </div>
      <div class="stat expense">
        <div class="k">支出合计</div>
        <div class="v">{{ money(summary.expenseAmount) }}</div>
        <div class="sub">含退款冲回</div>
      </div>
      <div class="stat">
        <div class="k">净流水</div>
        <div class="v">{{ money(summary.netAmount) }}</div>
        <div class="sub">收入 − 支出</div>
      </div>
      <div class="stat refund">
        <div class="k">退款合计</div>
        <div class="v">{{ money(summary.refundAmount) }}</div>
        <div class="sub">交易模式 = 退款</div>
      </div>
      <div class="stat balance">
        <div class="k">当前归集账户余额</div>
        <div class="v">{{ money(summary.accountBalance) }}</div>
        <div class="sub">实时，不随筛选变化</div>
      </div>
    </div>

    <trade-table @detail="openDetail" @summary-change="onSummaryChange" />

    <trade-detail-drawer v-model="detailVisible" :trade-id="detailId" />
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import TradeTable from './components/TradeTable.vue'
import TradeDetailDrawer from './components/TradeDetailDrawer.vue'
import { formatMoney } from '@/utils/operationDict'

defineOptions({ name: 'FinanceTradeDetail' })

const summary = reactive<Record<string, number>>({})
const detailVisible = ref(false)
const detailId = ref<number | null>(null)

function onSummaryChange(value: Record<string, number>) {
  Object.keys(summary).forEach((key) => delete summary[key])
  Object.assign(summary, value)
}

function money(value?: number | null): string {
  return formatMoney(value ?? 0)
}

function countText(value?: number | null): string {
  return Number(value || 0).toLocaleString('zh-CN')
}

function openDetail(id: number) {
  detailId.value = id
  detailVisible.value = true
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
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding-bottom: 14px;
}

.page-title h2 {
  margin: 0;
  font-size: var(--font-size-large);
  font-weight: var(--font-weight-semibold);
  letter-spacing: 0.2px;
}

.page-desc {
  margin: 6px 0 0;
  font-size: var(--font-size-extra-small);
  color: var(--color-text-secondary);
}

.readonly-tag {
  flex: none;
  padding: 4px 10px;
  background: var(--color-info-light-5);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-pill);
  color: var(--color-info-text);
  font-size: var(--font-size-extra-small);
  white-space: nowrap;
}

.stats {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 14px;
}

.stat {
  position: relative;
  overflow: hidden;
  padding: 14px 16px;
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-md);
}

.stat::before {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 3px;
  background: var(--color-primary-light-1);
  opacity: 0.35;
}

.stat .k {
  font-size: var(--font-size-extra-small);
  color: var(--color-text-secondary);
}

.stat .v {
  margin-top: 8px;
  font-size: var(--font-size-big);
  font-weight: var(--font-weight-semibold);
  font-variant-numeric: tabular-nums;
  letter-spacing: 0.3px;
  color: var(--color-text-primary);
}

.stat.income .v {
  color: var(--color-success-text);
}

.stat.expense .v {
  color: var(--color-danger-text);
}

.stat.refund .v {
  color: var(--color-text-secondary);
}

.stat.balance .v {
  color: var(--color-primary);
}

.stat .sub {
  margin-top: 4px;
  font-size: var(--font-size-extra-small);
  color: var(--color-text-placeholder);
}

@media (max-width: 1400px) {
  .stats {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}
</style>
