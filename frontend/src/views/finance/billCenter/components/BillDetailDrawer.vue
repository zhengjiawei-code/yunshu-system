<template>
  <el-drawer
    :model-value="modelValue"
    title="账单详情"
    size="62%"
    destroy-on-close
    @update:model-value="emit('update:modelValue', $event)"
    @open="load"
  >
    <div v-loading="loading" class="bill-detail">
      <template v-if="detail">
        <section class="detail-section">
          <h4>账单信息</h4>
          <el-descriptions :column="3" border size="small">
            <el-descriptions-item label="账单号">{{ detail.bill.billNo }}</el-descriptions-item>
            <el-descriptions-item label="账单类型">{{ BILL_TYPE_TEXT[detail.bill.billType] || '—' }}</el-descriptions-item>
            <el-descriptions-item label="业务类型">{{ BUSINESS_TEXT[detail.bill.businessType] || '—' }}</el-descriptions-item>
            <el-descriptions-item label="收付方向">{{ DIRECTION_TEXT[detail.bill.payDirection] || '—' }}</el-descriptions-item>
            <el-descriptions-item label="核销方式">{{ verifyModeText }}</el-descriptions-item>
            <el-descriptions-item label="账单金额">{{ formatMoney(detail.bill.totalAmount) }}</el-descriptions-item>
            <el-descriptions-item label="明细行数">{{ detail.bill.itemCount }}</el-descriptions-item>
            <el-descriptions-item label="审核状态">{{ AUDIT_TEXT[detail.bill.auditStatus] || '—' }}</el-descriptions-item>
            <el-descriptions-item label="结算状态">{{ SETTLE_TEXT[detail.bill.settleStatus] || '—' }}</el-descriptions-item>
            <el-descriptions-item label="对手方">{{ detail.bill.counterpartyName || '—' }}</el-descriptions-item>
            <el-descriptions-item label="收支方式">{{ detail.bill.payChannelName || '—' }}</el-descriptions-item>
            <el-descriptions-item label="账户">{{ accountText }}</el-descriptions-item>
            <el-descriptions-item label="经办人">{{ detail.bill.agentName || '—' }}</el-descriptions-item>
            <el-descriptions-item label="发起人">{{ detail.bill.verifyByName || '—' }}</el-descriptions-item>
            <el-descriptions-item label="发起时间">{{ formatDateTime(detail.bill.verifyTime) }}</el-descriptions-item>
            <el-descriptions-item label="审核人">{{ detail.bill.auditByName || '—' }}</el-descriptions-item>
            <el-descriptions-item label="审核时间">{{ formatDateTime(detail.bill.auditTime) }}</el-descriptions-item>
            <el-descriptions-item label="审核意见">{{ detail.bill.auditRemark || '—' }}</el-descriptions-item>
            <el-descriptions-item label="结算单号">{{ detail.bill.settleNo || '—' }}</el-descriptions-item>
            <el-descriptions-item label="结算时间">{{ formatDateTime(detail.bill.settleTime) }}</el-descriptions-item>
            <el-descriptions-item label="结算人">{{ detail.bill.settleByName || '—' }}</el-descriptions-item>
            <el-descriptions-item label="取消审核原因">{{ detail.bill.cancelAuditReason || '—' }}</el-descriptions-item>
            <el-descriptions-item label="取消结算原因">{{ detail.bill.cancelSettleReason || '—' }}</el-descriptions-item>
            <el-descriptions-item label="摘要" :span="3">{{ detail.bill.summary || '—' }}</el-descriptions-item>
          </el-descriptions>
        </section>

        <section class="detail-section">
          <h4>费用明细</h4>
          <el-table :data="detail.items" border size="small" max-height="300">
            <el-table-column label="来源单号" width="170">
              <template #default="{ row }">
                {{ row.sourceType === 3 && row.destDeptName ? `${row.sourceNo}（${row.destDeptName}）` : row.sourceNo }}
              </template>
            </el-table-column>
            <el-table-column prop="feeName" label="费用项" width="110" />
            <el-table-column label="符号" width="60" align="center">
              <template #default="{ row }">{{ row.sign === 2 ? '减' : '加' }}</template>
            </el-table-column>
            <el-table-column label="费用金额" width="120" align="right">
              <template #default="{ row }">{{ formatMoney(row.feeAmount) }}</template>
            </el-table-column>
            <el-table-column label="已核前" width="110" align="right">
              <template #default="{ row }">{{ formatMoney(row.verifiedBefore) }}</template>
            </el-table-column>
            <el-table-column label="在途前" width="110" align="right">
              <template #default="{ row }">{{ formatMoney(row.pendingBefore) }}</template>
            </el-table-column>
            <el-table-column label="本次核销" width="120" align="right">
              <template #default="{ row }">
                <strong>{{ formatMoney(row.actualAmount) }}</strong>
              </template>
            </el-table-column>
            <el-table-column prop="verifyByName" label="发起人" width="100" />
          </el-table>
        </section>

        <section class="detail-section">
          <h4>操作日志</h4>
          <el-timeline v-if="detail.oplogs.length">
            <el-timeline-item
              v-for="log in detail.oplogs"
              :key="log.id"
              :timestamp="formatDateTime(log.opTime)"
              placement="top"
            >
              <div class="oplog-line">
                <strong>{{ OPLOG_ACTION_TEXT[log.action] || log.action }}</strong>
                <span>{{ log.operatorName }}</span>
                <span>金额 {{ formatMoney(log.amount) }}</span>
                <span v-if="log.remark" class="oplog-remark">{{ log.remark }}</span>
              </div>
            </el-timeline-item>
          </el-timeline>
          <el-empty v-else description="暂无日志" :image-size="60" />
        </section>
      </template>
    </div>
  </el-drawer>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { getBillDetail } from '@/api/finance'
import type { BillDetail } from '@/types/finance'
import {
  AUDIT_TEXT,
  BILL_TYPE_TEXT,
  BUSINESS_TEXT,
  DIRECTION_TEXT,
  OPLOG_ACTION_TEXT,
  SETTLE_TEXT,
  VERIFY_MODE_TEXT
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

const verifyModeText = computed(() => {
  const mode = detail.value?.bill?.verifyMode
  return mode == null ? '—' : (VERIFY_MODE_TEXT[mode] || '—')
})

const accountText = computed(() => {
  if (!detail.value) return '—'
  const bill = detail.value.bill
  const parts = [bill.accountName, bill.bankName, bill.accountNo].filter(Boolean)
  return parts.length ? parts.join(' · ') : '—'
})

async function load() {
  if (!props.billId) return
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
.bill-detail {
  display: flex;
  flex-direction: column;
  gap: 18px;
  padding-bottom: 24px;
}

.detail-section h4 {
  margin: 0 0 10px;
  font-size: 14px;
  font-weight: 600;
}

.oplog-line {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 14px;
  font-size: var(--font-size-small, 13px);
  color: var(--color-text-secondary);
}

.oplog-line strong {
  color: var(--color-text-primary, #303133);
}

.oplog-remark {
  color: var(--color-text-regular, #606266);
}
</style>
