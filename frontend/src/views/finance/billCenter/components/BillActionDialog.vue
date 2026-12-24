<template>
  <teleport to="body">
    <div v-if="modelValue" class="vf-modal-mask" @mousedown.self="close">
      <div
        ref="dialogRef"
        class="vf-modal"
        role="dialog"
        aria-modal="true"
        aria-labelledby="bill-action-title"
      >
        <div class="vf-modal-head">
          <div>
            <h3 id="bill-action-title">{{ title }}</h3>
            <p>
              {{ headerBillNo }} · 账单金额
              <span class="vf-strong">{{ formatMoney(headerAmount) }}</span>
              <template v-if="headerCounterparty"> · {{ headerCounterparty }}</template>
            </p>
          </div>
          <button type="button" class="vf-modal-close" aria-label="关闭" @click="close">×</button>
        </div>

        <div v-loading="loading" class="vf-modal-body">
          <template v-if="detail">
            <section class="bx-basic">
              <div class="vf-section-head">
                <h4>基本信息</h4>
                <span>账单全生命周期信息</span>
              </div>
              <div class="bx-info-grid">
                <div v-for="item in infoItems" :key="item.label" class="bx-info-item">
                  <span class="bx-info-label" :title="item.hint || ''">{{ item.label }}</span>
                  <span class="bx-info-value" :class="{ 'bx-money': item.money }">{{ item.value }}</span>
                </div>
              </div>
              <div class="vf-account-card bx-account">
                <span class="vf-account-label">收付账户</span>
                <template v-if="hasAccount">
                  <strong>{{ detail.bill.payChannelName || '—' }}</strong>
                  <span v-if="payChannelTypeText">· {{ payChannelTypeText }}</span>
                  <span v-if="detail.bill.accountName">· 户名 {{ detail.bill.accountName }}</span>
                  <span v-if="detail.bill.bankName">· {{ detail.bill.bankName }}</span>
                  <span v-if="detail.bill.accountNo">· {{ detail.bill.accountNo }}</span>
                </template>
                <span v-else>账单未记录收付账户信息</span>
              </div>
            </section>

            <section class="vf-detail-section bx-section">
              <div class="vf-detail-title">
                <h4>来源单据</h4>
                <span>按单据类型展示对应字段</span>
              </div>
              <div class="vf-items-wrap bx-source-wrap">
                <table class="vf-items-table bx-source-table">
                  <thead>
                    <tr>
                      <th class="bx-col-type">单据类型</th>
                      <th class="bx-col-no">关联运单号 / 车次编号</th>
                      <th class="bx-col-sender">发货人</th>
                      <th class="bx-col-customer">客户名称</th>
                      <th class="bx-col-dept">开单网点</th>
                      <th class="bx-col-dept">运达网点</th>
                      <th class="bx-col-status">单据状态</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="doc in sourceDocs" :key="doc.key">
                      <td>{{ doc.typeText }}</td>
                      <td class="bx-col-no">
                        <span class="bx-ellipsis" :title="doc.displayNo">{{ doc.displayNo }}</span>
                      </td>
                      <td>{{ doc.senderName || '—' }}</td>
                      <td>
                        <span class="bx-ellipsis" :title="doc.customerName || '—'">
                          {{ doc.customerName || '—' }}
                        </span>
                      </td>
                      <td>{{ doc.deptName || '—' }}</td>
                      <td>{{ doc.destName || '—' }}</td>
                      <td>{{ doc.statusName || '—' }}</td>
                    </tr>
                    <tr v-if="!sourceDocs.length">
                      <td colspan="7" class="bx-empty">暂无来源单据</td>
                    </tr>
                  </tbody>
                </table>
              </div>
              <div class="vf-notice bx-note">
                发货人、运达网点等字段以核销明细落库为准；当前接口未返回时显示「—」，不做推断。
              </div>
            </section>

            <section class="vf-detail-section bx-section">
              <div class="vf-detail-title">
                <h4>费用明细</h4>
                <span>整单{{ isSettle ? '结算' : '审核' }}，明细仅展示，不可单独调整</span>
              </div>
              <div class="vf-items-wrap bx-fee-wrap">
                <table class="vf-items-table bx-fee-table">
                  <thead>
                    <tr>
                      <th class="bx-col-check">勾选</th>
                      <th class="bx-col-no">来源单号</th>
                      <th class="bx-col-fee">费用名称</th>
                      <th class="bx-col-code">费用码</th>
                      <th class="bx-col-amount num">{{ feeAmountLabel }}</th>
                      <th class="bx-col-amount num">已核金额</th>
                      <th class="bx-col-amount num">核销中金额</th>
                      <th class="bx-col-amount num">可核金额</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="row in feeRows" :key="row.id">
                      <td class="bx-col-check">
                        <input
                          type="checkbox"
                          class="vf-check"
                          checked
                          disabled
                          :title="`整单${isSettle ? '结算' : '审核'}，费用项不可单独调整`"
                        />
                      </td>
                      <td class="bx-col-no">
                        <span class="bx-ellipsis" :title="row.sourceNo">{{ row.sourceNo || '—' }}</span>
                      </td>
                      <td>{{ row.feeName || '—' }}</td>
                      <td class="bx-muted">{{ row.feeCode || '—' }}</td>
                      <td class="num" :class="{ negative: row.signed < 0 }">{{ formatMoney(row.signed) }}</td>
                      <td class="num">{{ formatMoney(row.verified) }}</td>
                      <td class="num">{{ formatMoney(row.pending) }}</td>
                      <td class="num">{{ formatMoney(row.available) }}</td>
                    </tr>
                    <tr v-if="!feeRows.length">
                      <td colspan="8" class="bx-empty">暂无费用明细</td>
                    </tr>
                  </tbody>
                  <tfoot v-if="feeRows.length">
                    <tr>
                      <td colspan="4" class="bx-total-label">合计（{{ feeRows.length }} 条）</td>
                      <td class="num bx-total" :class="{ negative: amountTotal < 0 }">{{ formatMoney(amountTotal) }}</td>
                      <td class="num bx-total">{{ formatMoney(verifiedTotal) }}</td>
                      <td class="num bx-total">{{ formatMoney(pendingTotal) }}</td>
                      <td class="num bx-total">{{ formatMoney(availableTotal) }}</td>
                    </tr>
                  </tfoot>
                </table>
              </div>
            </section>
          </template>
          <el-empty v-else-if="!loading" description="账单详情加载失败" :image-size="72" />
        </div>

        <div class="vf-modal-foot bx-foot">
          <div class="bx-foot-form">
            <div v-if="formError" class="vf-form-error bx-form-error">{{ formError }}</div>
            <div v-if="kind === 'audit'" class="bx-foot-row">
              <span class="bx-foot-label">审核结果<span class="bx-req">*</span></span>
              <div class="bx-radio-group">
                <label class="bx-radio">
                  <input v-model="result" type="radio" :value="1" name="audit-result" />
                  审核通过
                </label>
                <label class="bx-radio">
                  <input v-model="result" type="radio" :value="2" name="audit-result" />
                  驳回
                </label>
              </div>
            </div>
            <div class="bx-foot-row bx-foot-grow">
              <span class="bx-foot-label">
                {{ kind === 'audit' ? '审核意见' : reasonLabel }}
                <span v-if="remarkRequired" class="bx-req">*</span>
              </span>
              <textarea
                v-model="remark"
                class="vf-input bx-textarea"
                maxlength="500"
                :placeholder="remarkPlaceholder"
                @input="formError = ''"
              />
            </div>
          </div>
          <div class="vf-foot-actions bx-foot-actions">
            <button type="button" class="vf-btn vf-btn-default" @click="close">取消</button>
            <button
              type="button"
              class="vf-btn vf-btn-primary"
              :disabled="submitting || loading"
              @click="submit"
            >
              {{ submitting ? '提交中…' : primaryText }}
            </button>
          </div>
        </div>
      </div>
    </div>
  </teleport>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import '@/views/finance/verification/verification.css'
import {
  auditBill,
  cancelAuditBill,
  cancelSettleBill,
  getBillDetail,
  revokeBill,
  settleBill
} from '@/api/finance'
import { getDeptTree } from '@/api/system/dept'
import type { BillDetail, BillRecord } from '@/types/finance'
import {
  AUDIT_TEXT,
  BILL_TYPE_TEXT,
  BUSINESS_TEXT,
  DIRECTION_TEXT,
  PAY_CHANNEL_TYPE_TEXT,
  SETTLE_TEXT
} from '@/utils/financeDict'
import { formatDateTime, formatMoney } from '@/utils/operationDict'

defineOptions({ name: 'BillActionDialog' })

const props = defineProps<{
  modelValue: boolean
  kind: 'audit' | 'cancel-audit' | 'settle' | 'cancel-settle' | 'revoke'
  bill: BillRecord | null
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  done: []
}>()

const detail = ref<BillDetail | null>(null)
const loading = ref(false)
const submitting = ref(false)
const result = ref(1)
const remark = ref('')
const formError = ref('')
const deptNames = ref<Map<number, string>>(new Map())
const dialogRef = ref<HTMLElement>()

const headerBillNo = computed(() => detail.value?.bill.billNo || props.bill?.billNo || '—')
const headerAmount = computed(() => detail.value?.bill.totalAmount ?? props.bill?.totalAmount ?? 0)
const headerCounterparty = computed(
  () => detail.value?.bill.counterpartyName || props.bill?.counterpartyName || ''
)
const isSettle = computed(() => props.kind === 'settle' || props.kind === 'cancel-settle')

const title = computed(() => {
  switch (props.kind) {
    case 'audit': return '账单审核'
    case 'cancel-audit': return '取消审核'
    case 'settle': return '账单结算'
    case 'cancel-settle': return '取消结算'
    default: return '撤销账单'
  }
})

const reasonLabel = computed(() => {
  switch (props.kind) {
    case 'cancel-audit': return '取消原因'
    case 'cancel-settle': return '取消原因'
    case 'revoke': return '撤销原因'
    default: return '结算备注'
  }
})

const remarkRequired = computed(
  () => props.kind === 'cancel-audit' || props.kind === 'cancel-settle' || props.kind === 'revoke'
    || (props.kind === 'audit' && result.value === 2)
)

const remarkPlaceholder = computed(() => {
  if (props.kind === 'audit') {
    return result.value === 2 ? '驳回必须填写审核意见' : '选填'
  }
  if (props.kind === 'settle') return '选填'
  return '请填写原因'
})

const primaryText = computed(() => {
  switch (props.kind) {
    case 'audit': return result.value === 1 ? '审核通过' : '确认驳回'
    case 'cancel-audit': return '确认取消审核'
    case 'settle': return '确认结算'
    case 'cancel-settle': return '确认取消结算'
    default: return '确认撤销'
  }
})

const payChannelTypeText = computed(() => {
  const type = detail.value?.bill.payChannelType
  return type == null ? '' : (PAY_CHANNEL_TYPE_TEXT[type] || '')
})

const hasAccount = computed(() => {
  const bill = detail.value?.bill
  if (!bill) return false
  return !!(bill.payChannelName || bill.accountName || bill.bankName || bill.accountNo)
})

function dateOnly(value?: string | null) {
  return value ? value.slice(0, 10) : '—'
}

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
    { label: '账单日期', value: dateOnly(bill.verifyTime || bill.createTime), hint: '取发起核销日期' },
    { label: '创建时间', value: formatDateTime(bill.createTime) },
    { label: '经办人', value: bill.agentName || '—' },
    { label: '收支方式', value: bill.payChannelName || '—' },
    { label: '对手方', value: bill.counterpartyName || '—' }
  ]
})

const SOURCE_TYPE_TEXT: Record<number, string> = {
  1: '运单',
  2: '车次',
  3: '子车次'
}

const sourceDocs = computed(() => {
  const map = new Map<string, {
    key: string
    typeText: string
    displayNo: string
    senderName: string
    customerName: string
    deptName: string
    destName: string
    statusName: string
  }>()
  ;(detail.value?.items || []).forEach((item) => {
    const key = `${item.sourceType}:${item.sourceId}`
    if (map.has(key)) return
    const relateNo = item.sourceRelateNo ? `${item.sourceRelateNo} / ` : ''
    map.set(key, {
      key,
      typeText: SOURCE_TYPE_TEXT[item.sourceType] || '—',
      displayNo: `${relateNo}${item.sourceNo || '—'}`,
      // 账单明细未落库发货人字段，按现有数据如实展示
      senderName: '',
      customerName: item.customerName || '',
      deptName: item.deptId ? deptNames.value.get(item.deptId) || '' : '',
      destName: item.destDeptName || item.sourceDestName || '',
      statusName: item.sourceStatusName || ''
    })
  })
  return [...map.values()]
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
  if (direction === 2) return '应付金额'
  if (direction === 1) return '应收金额'
  return '应收/应付金额'
})

const amountTotal = computed(() => feeRows.value.reduce((sum, row) => sum + row.signed, 0))
const verifiedTotal = computed(() => feeRows.value.reduce((sum, row) => sum + row.verified, 0))
const pendingTotal = computed(() => feeRows.value.reduce((sum, row) => sum + row.pending, 0))
const availableTotal = computed(() => feeRows.value.reduce((sum, row) => sum + row.available, 0))

let closing = false

function resetForm() {
  result.value = 1
  remark.value = ''
  formError.value = ''
}

async function loadDetail() {
  const id = props.bill?.id
  if (!id) return
  loading.value = true
  try {
    detail.value = await getBillDetail(id)
  } catch {
    detail.value = null
  } finally {
    loading.value = false
  }
}

async function loadDeptNames() {
  try {
    const tree = await getDeptTree()
    const map = new Map<number, string>()
    const walk = (nodes: Array<{ id: number; deptName: string; children?: unknown[] }>) => {
      nodes.forEach((node) => {
        map.set(node.id, node.deptName)
        if (Array.isArray(node.children) && node.children.length) {
          walk(node.children as Array<{ id: number; deptName: string; children?: unknown[] }>)
        }
      })
    }
    walk(tree)
    deptNames.value = map
  } catch {
    deptNames.value = new Map()
  }
}

async function open() {
  resetForm()
  detail.value = null
  void loadDeptNames()
  await loadDetail()
}

function close() {
  if (submitting.value || closing) return
  closing = true
  try {
    emit('update:modelValue', false)
  } finally {
    closing = false
  }
}

function validate(): boolean {
  if (!remarkRequired.value) return true
  if (remark.value.trim()) return true
  formError.value = props.kind === 'audit' ? '驳回必须填写审核意见' : `请填写${reasonLabel.value}`
  return false
}

async function submit() {
  const id = props.bill?.id
  if (!id) return
  formError.value = ''
  if (!validate()) return

  submitting.value = true
  try {
    const text = remark.value.trim()
    if (props.kind === 'audit') {
      await auditBill(id, { result: result.value, remark: text || undefined })
      ElMessage.success(result.value === 1 ? '审核通过' : '已驳回')
    } else if (props.kind === 'cancel-audit') {
      await cancelAuditBill(id, { reason: text })
      ElMessage.success('已取消审核')
    } else if (props.kind === 'settle') {
      await settleBill(id, { remark: text || undefined })
      ElMessage.success('结算完成')
    } else if (props.kind === 'cancel-settle') {
      await cancelSettleBill(id, { reason: text })
      ElMessage.success('已取消结算')
    } else {
      await revokeBill(id, { reason: text })
      ElMessage.success('账单已撤销')
    }
    emit('update:modelValue', false)
    emit('done')
  } catch (error) {
    const message = (error as { message?: string })?.message || '操作失败，请稍后重试'
    formError.value = message
  } finally {
    submitting.value = false
  }
}

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape') {
    event.stopPropagation()
    close()
  }
}

function bindShortcuts() {
  document.addEventListener('keydown', onKeydown)
  document.body.style.overflow = 'hidden'
}

function unbindShortcuts() {
  document.removeEventListener('keydown', onKeydown)
  document.body.style.overflow = ''
}

watch(
  () => props.modelValue,
  (visible) => {
    if (visible) {
      void open()
      bindShortcuts()
    } else {
      unbindShortcuts()
    }
  }
)

onBeforeUnmount(unbindShortcuts)
</script>

<style scoped>
.bx-basic {
  flex: none;
}

.bx-info-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  border: 1px solid var(--color-border-base);
  border-radius: var(--radius-sm);
  overflow: hidden;
}

.bx-info-item {
  display: flex;
  align-items: baseline;
  gap: 10px;
  min-width: 0;
  padding: 10px 12px;
  border-bottom: 1px solid var(--color-border-lighter);
}

.bx-info-item:not(:nth-child(3n)) {
  border-right: 1px solid var(--color-border-lighter);
}

.bx-info-label {
  flex: none;
  width: 64px;
  color: var(--color-text-secondary);
  font-size: 12px;
}

.bx-info-value {
  min-width: 0;
  color: var(--color-text-primary);
  font-size: 12.5px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.bx-money {
  font-variant-numeric: tabular-nums;
  font-weight: 600;
}

.bx-account {
  margin-top: 12px;
}

.bx-section {
  display: block;
  flex: none;
  margin-top: 20px;
}

.bx-source-wrap {
  min-height: 0;
  max-height: 220px;
}

.bx-source-table {
  min-width: 980px;
}

.bx-source-table .bx-col-type { width: 90px; }
.bx-source-table .bx-col-no { width: 190px; }
.bx-source-table .bx-col-sender { width: 100px; }
.bx-source-table .bx-col-customer { width: 150px; }
.bx-source-table .bx-col-dept { width: 130px; }
.bx-source-table .bx-col-status { width: 100px; }

.bx-fee-wrap {
  min-height: 0;
  max-height: 360px;
}

.bx-fee-table {
  min-width: 920px;
}

.bx-fee-table .bx-col-check { width: 52px; text-align: center; }
.bx-fee-table .bx-col-no { width: 170px; }
.bx-fee-table .bx-col-fee { width: 130px; }
.bx-fee-table .bx-col-code { width: 100px; }
.bx-fee-table .bx-col-amount { width: 118px; }

.bx-fee-table tfoot td {
  position: sticky;
  bottom: 0;
  border-top: 1px solid var(--color-border-base);
  background: var(--color-bg-subtle);
}

.bx-total-label {
  color: var(--color-text-secondary);
  font-size: 12px;
  text-align: right;
}

.bx-total {
  font-variant-numeric: tabular-nums;
  font-weight: 650;
}

.bx-ellipsis {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.bx-muted {
  color: var(--color-text-placeholder);
}

.bx-empty {
  padding: 20px 8px;
  color: var(--color-text-placeholder);
  text-align: center;
}

.bx-note {
  margin-top: 8px;
}

.num {
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.negative {
  color: var(--color-danger);
}

.bx-foot {
  align-items: flex-end;
}

.bx-foot-form {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 8px;
  min-width: 0;
}

.bx-foot-row {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.bx-foot-grow {
  align-items: flex-start;
}

.bx-foot-label {
  flex: none;
  width: 72px;
  color: var(--color-text-regular);
  font-size: 12px;
  line-height: 22px;
}

.bx-req {
  margin-left: 2px;
  color: var(--color-danger);
}

.bx-radio-group {
  display: flex;
  gap: 18px;
}

.bx-radio {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--color-text-regular);
  font-size: 12.5px;
  cursor: pointer;
}

.bx-radio input {
  width: 14px;
  height: 14px;
  accent-color: var(--color-primary);
  cursor: pointer;
}

.bx-textarea {
  height: auto;
  min-height: 52px;
  padding: 7px 10px;
  line-height: 1.5;
  resize: vertical;
}

.bx-form-error {
  margin-bottom: 2px;
}

.bx-foot-actions {
  flex: none;
  align-items: center;
  padding-left: 16px;
}
</style>
