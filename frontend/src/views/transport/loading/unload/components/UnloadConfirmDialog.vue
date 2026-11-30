<template>
  <el-dialog
    v-model="visible"
    :title="`完成卸车 · ${subTripNo || ''}`"
    width="520px"
    :close-on-click-modal="false"
    append-to-body
    destroy-on-close
  >
    <div class="desc-list">
      <div class="desc-row">
        <span class="desc-k">车次号</span>
        <span class="desc-v mono">{{ subTripNo || '—' }}</span>
      </div>
      <div class="desc-row">
        <span class="desc-k">车次名称</span>
        <span class="desc-v">{{ tripName || '—' }}</span>
      </div>
      <div class="desc-row">
        <span class="desc-k">本次卸车</span>
        <span class="desc-v">{{ zeroTicket ? '0 票（无末端卸车运单）' : `${rows.length} 票` }}</span>
      </div>
      <template v-if="feeVisible">
        <div class="desc-row">
          <span class="desc-k">到站卸车费</span>
          <span class="desc-v">{{ feeText(unloadFee, unloadFeeValid) }}</span>
        </div>
        <div class="desc-row">
          <span class="desc-k">到站其他费</span>
          <span class="desc-v">{{ feeText(otherFee, otherFeeValid) }}</span>
        </div>
      </template>
    </div>

    <div v-if="rows.length" class="confirm-table">
      <table>
        <thead>
          <tr>
            <th style="width: 140px">运单号</th>
            <th style="width: 96px">送货方式</th>
            <th class="num" style="width: 64px">件数</th>
            <th class="num" style="width: 92px">重量kg</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.tripWaybillId">
            <td class="mono">{{ row.waybillNo }}</td>
            <td>{{ row.deliveryMethodName || '—' }}</td>
            <td class="num">{{ row.quantity ?? '—' }}</td>
            <td class="num">{{ formatQuantity(row.weight) }}</td>
          </tr>
        </tbody>
      </table>
    </div>

    <p class="dialog-alert">
      {{
        zeroTicket
          ? '本子车次无末端卸车运单（大车直送不参与末端卸车），是否直接完成卸车？确认后子车次置为完成卸车，运单状态不变。'
          : '确认后运单按「自提 → 到站待提 ｜ 送货上门 → 到站待送 ｜ 外转 → 到站待转」推进；本子车次全部卸完自动置为完成卸车。'
      }}
    </p>

    <template #footer>
      <el-button :disabled="saving" @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">确认卸车</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { unloadTripDest } from '@/api/transport'
import { formatMoney, formatQuantity } from '@/utils/operationDict'
import type { UnloadRecord } from '@/types/transport'

const props = defineProps<{
  modelValue: boolean
  tripId: number
  destId: number
  subTripNo?: string
  tripName?: string
  rows: UnloadRecord[]
  zeroTicket: boolean
  feeVisible: boolean
  unloadFee?: number
  otherFee?: number
  unloadFeeValid?: boolean
  otherFeeValid?: boolean
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  done: []
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value)
})

const saving = ref(false)

function feeText(value?: number, valid?: boolean): string {
  if (value === undefined || value === null) return '未录入'
  return valid === false ? `已失效（${formatMoney(value)}）` : formatMoney(value)
}

async function submit() {
  if (saving.value) return
  saving.value = true
  try {
    const waybillIds = props.zeroTicket ? [] : props.rows.map((row) => row.waybillId)
    await unloadTripDest(props.tripId, props.destId, waybillIds)
    ElMessage.success(props.zeroTicket ? '已按 0 票完成卸车' : `已卸车 ${props.rows.length} 票`)
    visible.value = false
    emit('done')
  } catch {
    // 请求层按响应体提示
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.desc-list {
  display: grid;
  gap: 6px;
  margin-bottom: 12px;
}

.desc-row {
  display: flex;
  gap: 12px;
  font-size: var(--font-size-extra-small);
}

.desc-k {
  flex: none;
  width: 78px;
  color: var(--color-text-secondary);
}

.desc-v {
  color: var(--color-text-primary);
}

.confirm-table {
  max-height: 220px;
  overflow: auto;
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-xs);
}

.confirm-table table {
  width: 100%;
  border-collapse: collapse;
  font-size: var(--font-size-extra-small);
}

.confirm-table th,
.confirm-table td {
  padding: 6px 10px;
  border-bottom: 1px solid var(--color-border-light);
  text-align: left;
  white-space: nowrap;
}

.confirm-table th {
  position: sticky;
  top: 0;
  background: var(--color-bg-subtle);
  color: var(--color-text-secondary);
  font-weight: 500;
}

.confirm-table .num {
  text-align: right;
  font-family: var(--font-family-number);
}

.dialog-alert {
  margin: 10px 0 0;
  padding: 8px 12px;
  border-radius: var(--radius-xs);
  background: var(--color-bg-subtle);
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
  line-height: 1.6;
}

.mono {
  font-family: var(--font-family-number);
}
</style>
