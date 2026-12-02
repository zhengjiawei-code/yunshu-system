<template>
  <el-dialog
    :model-value="modelValue"
    :title="title"
    width="520px"
    destroy-on-close
    @update:model-value="emit('update:modelValue', $event)"
    @open="init"
  >
    <div v-if="bill" class="action-dialog">
      <div class="action-summary">
        <div><span class="label">账单号</span>{{ bill.billNo }}</div>
        <div><span class="label">账单金额</span><strong>{{ formatMoney(bill.totalAmount) }}</strong></div>
        <div><span class="label">对手方</span>{{ bill.counterpartyName || '—' }}</div>
        <div><span class="label">收支方式</span>{{ bill.payChannelName || '—' }}</div>
      </div>

      <el-form v-if="kind === 'audit'" label-width="80px">
        <el-form-item label="审核结果" required>
          <el-radio-group v-model="result">
            <el-radio :value="1">审核通过</el-radio>
            <el-radio :value="2">驳回</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="审核意见" :required="result === 2">
          <el-input
            v-model="remark"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            :placeholder="result === 2 ? '驳回必须填写审核意见' : '选填'"
          />
        </el-form-item>
      </el-form>

      <el-form v-else label-width="80px">
        <el-form-item :label="reasonLabel" required>
          <el-input v-model="remark" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="请填写原因" />
        </el-form-item>
      </el-form>
    </div>

    <template #footer>
      <el-button @click="emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">确定</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  auditBill,
  cancelAuditBill,
  cancelSettleBill,
  revokeBill,
  settleBill
} from '@/api/finance'
import type { BillRecord } from '@/types/finance'
import { formatMoney } from '@/utils/operationDict'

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

const result = ref(1)
const remark = ref('')
const submitting = ref(false)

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

function init() {
  result.value = 1
  remark.value = ''
}

async function submit() {
  if (!props.bill) return
  const id = props.bill.id
  submitting.value = true
  try {
    if (props.kind === 'audit') {
      if (result.value === 2 && !remark.value.trim()) {
        ElMessage.warning('驳回必须填写审核意见')
        return
      }
      await auditBill(id, { result: result.value, remark: remark.value.trim() || undefined })
      ElMessage.success(result.value === 1 ? '审核通过' : '已驳回')
    } else if (props.kind === 'cancel-audit') {
      if (!remark.value.trim()) {
        ElMessage.warning('请填写取消审核原因')
        return
      }
      await cancelAuditBill(id, { reason: remark.value.trim() })
      ElMessage.success('已取消审核')
    } else if (props.kind === 'settle') {
      await settleBill(id, { remark: remark.value.trim() || undefined })
      ElMessage.success('结算完成')
    } else if (props.kind === 'cancel-settle') {
      if (!remark.value.trim()) {
        ElMessage.warning('请填写取消结算原因')
        return
      }
      await cancelSettleBill(id, { reason: remark.value.trim() })
      ElMessage.success('已取消结算')
    } else {
      if (!remark.value.trim()) {
        ElMessage.warning('请填写撤销原因')
        return
      }
      await revokeBill(id, { reason: remark.value.trim() })
      ElMessage.success('账单已撤销')
    }
    emit('update:modelValue', false)
    emit('done')
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.action-dialog {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.action-summary {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px 16px;
  padding: 10px 12px;
  border-radius: 6px;
  background: var(--color-fill-light, #f5f7fa);
  font-size: var(--font-size-small, 13px);
}

.action-summary .label {
  color: var(--color-text-secondary);
  margin-right: 6px;
}
</style>
