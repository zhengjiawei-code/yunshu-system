<template>
  <el-dialog
    :model-value="modelValue"
    title="发起核销"
    width="1080px"
    top="6vh"
    destroy-on-close
    @update:model-value="emit('update:modelValue', $event)"
    @open="init"
  >
    <div class="start-dialog">
      <div class="dialog-tip">
        <span class="tip-label">{{ tab.label }}</span>
        <span>一张账单承载多张单据；单批最多 100 张。未勾选的费用项保持未核，勾选后可修改本次核销金额。</span>
      </div>

      <div class="dialog-table">
        <el-table :data="forms" border size="small" max-height="380" row-key="row.id">
          <el-table-column label="单据号" width="180" fixed="left">
            <template #default="{ row }">
              <div class="doc-cell">
                <span>{{ row.row.relatedNo ? `${row.row.relatedNo} / ${row.row.sourceNo}` : row.row.sourceNo }}</span>
                <small>{{ row.row.sourceName || '—' }}</small>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }">{{ docStatusText(tab.entity, row.row.statusCode) }}</template>
          </el-table-column>
          <el-table-column
            v-for="column in tab.columns"
            :key="column.code"
            width="150"
            align="right"
          >
            <template #header>
              <div class="fee-head">
                <span>{{ column.name }}</span>
                <small v-if="column.sign === 2" class="minus">减项</small>
              </div>
            </template>
            <template #default="{ row }">
              <div class="fee-cell">
                <el-checkbox v-model="cellOf(row, column.code).checked" :disabled="cellOf(row, column.code).feeAmount <= 0" />
                <el-input-number
                  v-model="cellOf(row, column.code).actual"
                  :min="0"
                  :max="99999999"
                  :precision="2"
                  :step="1"
                  :controls="false"
                  :disabled="!cellOf(row, column.code).checked"
                  size="small"
                  class="fee-input"
                />
              </div>
              <small class="fee-source">费用 {{ formatMoney(cellOf(row, column.code).feeAmount) }}</small>
            </template>
          </el-table-column>
          <el-table-column label="行净额" width="120" align="right" fixed="right">
            <template #default="{ row }">
              <span :class="{ 'negative': rowNet(row) < 0 }">{{ formatMoney(rowNet(row)) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="可核" width="110" align="right" fixed="right">
            <template #default="{ row }">{{ formatMoney(row.row.remaining) }}</template>
          </el-table-column>
        </el-table>
      </div>

      <div class="dialog-summary">
        <span>已选单据 <strong>{{ forms.length }}</strong> 张</span>
        <span>勾选费用项 <strong>{{ checkedCount }}</strong> 项</span>
        <span :class="{ 'negative': netAmount < 0 }">账单净额 <strong>{{ formatMoney(netAmount) }}</strong></span>
      </div>

      <el-form :model="header" label-width="86px" class="dialog-form">
        <div class="form-grid">
          <el-form-item label="对手方" required>
            <el-input v-model="header.counterpartyName" maxlength="128" placeholder="请输入对手方名称" />
          </el-form-item>
          <el-form-item label="联系电话">
            <el-input v-model="header.counterpartyPhone" maxlength="20" placeholder="选填" />
          </el-form-item>
          <el-form-item label="对手方角色">
            <el-select v-model="header.counterpartyRole" placeholder="请选择">
              <el-option label="付款人" :value="1" />
              <el-option label="收款人" :value="2" />
            </el-select>
          </el-form-item>
          <el-form-item label="经办人">
            <el-input v-model="header.agentName" maxlength="64" placeholder="选填" />
          </el-form-item>
          <el-form-item label="收支方式" :required="netAmount > 0">
            <el-select
              v-model="header.payChannelId"
              clearable
              filterable
              :placeholder="netAmount > 0 ? '净额大于 0 时必填' : '净额为 0 可不填'"
              :disabled="netAmount <= 0"
              style="width: 100%"
            >
              <el-option
                v-for="channel in channels"
                :key="channel.id"
                :label="channelLabel(channel)"
                :value="channel.id"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="摘要" required class="span-2">
            <el-input v-model="header.summary" maxlength="200" show-word-limit placeholder="请输入摘要（必填，≤200 字）" />
          </el-form-item>
        </div>
      </el-form>
    </div>

    <template #footer>
      <el-button @click="emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">提交核销</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getPayChannelOptions, startVerification } from '@/api/finance'
import type { PayChannel, StartVerificationItem, VerificationRow } from '@/types/finance'
import { docStatusText, type VerifyTabDef } from '@/utils/financeDict'
import { formatMoney } from '@/utils/operationDict'

defineOptions({ name: 'StartVerificationDialog' })

const props = defineProps<{
  modelValue: boolean
  tab: VerifyTabDef
  rows: VerificationRow[]
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  done: []
}>()

interface Cell {
  code: string
  name: string
  sign: number
  feeAmount: number
  checked: boolean
  actual: number
}

interface RowForm {
  row: VerificationRow
  cells: Cell[]
}

const forms = ref<RowForm[]>([])
const channels = ref<PayChannel[]>([])
const submitting = ref(false)
const header = reactive({
  counterpartyName: '',
  counterpartyPhone: '',
  counterpartyRole: 1 as number | null,
  agentName: '',
  summary: '',
  payChannelId: null as number | null
})

function init() {
  forms.value = props.rows.map((row) => ({
    row,
    cells: props.tab.columns.map((column) => {
      const fee = row.fees.find((item) => item.code === column.code)
      const amount = fee ? Number(fee.amount) : 0
      return {
        code: column.code,
        name: column.name,
        sign: column.sign === 2 ? 2 : 1,
        feeAmount: amount,
        checked: amount > 0,
        actual: amount > 0 ? amount : 0
      }
    })
  }))
  header.counterpartyName = ''
  header.counterpartyPhone = ''
  header.counterpartyRole = props.tab.direction === 2 ? 2 : 1
  header.agentName = ''
  header.summary = ''
  header.payChannelId = null
  loadChannels()
}

async function loadChannels() {
  try {
    channels.value = await getPayChannelOptions(props.tab.direction)
  } catch {
    channels.value = []
  }
}

function channelLabel(channel: PayChannel): string {
  const account = channel.accountName || channel.accountNo
  return account ? `${channel.channelName}（${account}）` : channel.channelName
}

function cellOf(form: RowForm, code: string): Cell {
  return form.cells.find((cell) => cell.code === code) || {
    code, name: '', sign: 1, feeAmount: 0, checked: false, actual: 0
  }
}

function rowNet(form: RowForm): number {
  return form.cells.reduce((sum, cell) => {
    if (!cell.checked || !cell.actual) return sum
    return sum + (cell.sign === 2 ? -Number(cell.actual) : Number(cell.actual))
  }, 0)
}

const netAmount = computed(() => forms.value.reduce((sum, form) => sum + rowNet(form), 0))

const checkedCount = computed(() =>
  forms.value.reduce(
    (sum, form) => sum + form.cells.filter((cell) => cell.checked && cell.actual > 0).length,
    0
  )
)

function buildItems(): StartVerificationItem[] {
  const items: StartVerificationItem[] = []
  forms.value.forEach((form) => {
    form.cells.forEach((cell) => {
      if (!cell.checked || !cell.actual || cell.actual <= 0) return
      items.push({
        sourceType: form.row.sourceType,
        sourceId: form.row.id,
        sourceNo: form.row.sourceNo,
        tripDestId: form.row.sourceType === 3 ? form.row.id : null,
        destDeptId: null,
        destDeptName: form.row.sourceType === 3 ? form.row.sourceName : null,
        customerName: form.row.sourceName,
        sourceStatus: form.row.statusCode,
        sourceStatusName: docStatusText(props.tab.entity, form.row.statusCode),
        feeCode: cell.code,
        feeAmount: cell.feeAmount,
        actualAmount: Number(cell.actual),
        sign: cell.sign
      })
    })
  })
  return items
}

function uuid(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return `${Date.now()}-${Math.random().toString(16).slice(2)}`
}

async function submit() {
  if (!forms.value.length) {
    ElMessage.warning('请至少选择一张单据')
    return
  }
  if (!checkedCount.value) {
    ElMessage.warning('请至少勾选一个费用项并填写核销金额')
    return
  }
  if (netAmount.value < 0) {
    ElMessage.error('核销净额为负，禁止提交')
    return
  }
  if (netAmount.value > 0 && !header.payChannelId) {
    ElMessage.warning('净额大于 0 时必须选择收支方式')
    return
  }
  if (!header.counterpartyName.trim()) {
    ElMessage.warning('请填写对手方名称')
    return
  }
  if (!header.summary.trim()) {
    ElMessage.warning('请填写摘要')
    return
  }
  const over = forms.value.find((form) => rowNet(form) > Number(form.row.remaining) + 0.0001)
  if (over) {
    ElMessage.error(`单据 ${over.row.sourceNo} 的本次净额超过可核金额 ${formatMoney(over.row.remaining)}，请调整`)
    return
  }
  submitting.value = true
  try {
    await startVerification(
      {
        tab: props.tab.key,
        summary: header.summary.trim(),
        payChannelId: header.payChannelId,
        counterpartyName: header.counterpartyName.trim(),
        counterpartyPhone: header.counterpartyPhone || null,
        counterpartyRole: header.counterpartyRole,
        agentName: header.agentName || null,
        items: buildItems()
      },
      uuid()
    )
    ElMessage.success('核销已发起，账单进入待审核')
    emit('update:modelValue', false)
    emit('done')
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.start-dialog {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.dialog-tip {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 12px;
  border-radius: 6px;
  background: var(--color-fill-light, #f5f7fa);
  font-size: var(--font-size-extra-small);
  color: var(--color-text-secondary);
}

.tip-label {
  padding: 0 6px;
  border-radius: 4px;
  background: var(--color-primary-light-9, #eef3ff);
  color: var(--color-primary, #2f6bff);
}

.dialog-table {
  max-height: 380px;
  overflow: hidden;
}

.doc-cell {
  display: flex;
  flex-direction: column;
  line-height: 1.3;
}

.doc-cell small,
.fee-source {
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
}

.fee-head {
  display: flex;
  align-items: center;
  gap: 4px;
  justify-content: flex-end;
}

.minus {
  color: var(--color-danger, #f56c6c);
}

.fee-cell {
  display: flex;
  align-items: center;
  gap: 4px;
  justify-content: flex-end;
}

.fee-input {
  width: 96px;
}

.fee-input :deep(.el-input__wrapper) {
  padding-left: 4px;
  padding-right: 4px;
}

.dialog-summary {
  display: flex;
  gap: 24px;
  justify-content: flex-end;
  padding: 6px 4px;
  font-size: var(--font-size-small);
}

.negative {
  color: var(--color-danger, #f56c6c);
  font-weight: 600;
}

.dialog-form {
  margin-top: 4px;
}

.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 4px 16px;
}

.span-2 {
  grid-column: span 2;
}
</style>
