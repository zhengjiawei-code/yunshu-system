<template>
  <page-drawer v-model="visible" :title="mode === 'edit' ? '修改转出' : '新建转出'" :size="1000">
    <div v-loading="detailLoading" class="transfer-form">
      <div class="form-tip" v-if="mode === 'edit'">
        <el-icon><InfoFilled /></el-icon>
        修改转出不可增减运单；如需调整运单，请先取消转出后重新转出。已签收的运单只能原值保留。
      </div>

      <div class="form-tip form-tip--warn" v-if="skipped.length">
        <el-icon><Warning /></el-icon>
        已自动跳过 {{ skipped.length }} 票（已有有效外转记录），不会覆盖：{{ skippedNos }}
      </div>

      <div class="form-section">
        <div class="form-section__title">承运商信息</div>
        <el-form ref="formRef" :model="form" :rules="rules" label-width="90px" @submit.prevent>
          <div class="form-grid">
            <el-form-item label="承运商" prop="carrierId">
              <el-select
                v-model="form.carrierId"
                filterable
                placeholder="请选择承运商"
                style="width: 100%"
                @change="onCarrierChange"
              >
                <el-option
                  v-for="item in carrierOptions"
                  :key="item.id"
                  :label="item.carrierName"
                  :value="item.id"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="转出时间">
              <el-date-picker
                v-model="form.transferTime"
                type="datetime"
                value-format="YYYY-MM-DD HH:mm:ss"
                placeholder="默认当前时间"
                style="width: 100%"
              />
            </el-form-item>
            <el-form-item label="联系人">
              <el-input v-model="form.carrierContact" maxlength="32" placeholder="默认带出承运商联系人" />
            </el-form-item>
            <el-form-item label="联系电话">
              <el-input v-model="form.carrierPhone" maxlength="20" placeholder="默认带出承运商电话" />
            </el-form-item>
          </div>
        </el-form>
      </div>

      <div class="form-section">
        <div class="form-section__title">
          <span>外转运单明细</span>
          <el-tag size="small" effect="light">{{ items.length }} 个运单</el-tag>
        </div>
        <el-table :data="items" border size="small" max-height="420" class="item-table">
          <el-table-column label="运单号" prop="waybillNo" width="160" fixed="left">
            <template #default="{ row }">
              <div class="wb-no-cell">
                <span>{{ row.waybillNo }}</span>
                <el-tag v-if="row.recordStatus === 1" size="small" type="info" effect="plain">已签收</el-tag>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="外转费(元)" width="140">
            <template #default="{ row }">
              <el-input-number
                v-model="row.transferFee"
                :min="0"
                :precision="2"
                :controls="false"
                :disabled="row.recordStatus === 1"
                placeholder="0.00"
                class="fee-input"
              />
            </template>
          </el-table-column>
          <el-table-column label="外转送货费(元)" width="150">
            <template #default="{ row }">
              <el-input-number
                v-model="row.transferDeliveryFee"
                :min="0"
                :precision="2"
                :controls="false"
                :disabled="row.recordStatus === 1 || row.deliveryMethod !== 1"
                placeholder="0.00"
                class="fee-input"
              />
            </template>
          </el-table-column>
          <el-table-column label="外转单号" width="150">
            <template #default="{ row }">
              <el-input v-model="row.transferNo" :disabled="row.recordStatus === 1" maxlength="32" placeholder="选填" />
            </template>
          </el-table-column>
          <el-table-column label="外转备注" min-width="160">
            <template #default="{ row }">
              <el-input v-model="row.transferRemark" :disabled="row.recordStatus === 1" maxlength="200" placeholder="选填" />
            </template>
          </el-table-column>
          <el-table-column label="收货人" prop="receiverName" width="100" show-overflow-tooltip />
          <el-table-column label="收货电话" prop="receiverPhone" width="120" show-overflow-tooltip />
          <el-table-column label="收货地址" prop="receiverAddress" width="200" show-overflow-tooltip />
          <el-table-column label="数量" prop="quantity" width="70" align="right" />
          <el-table-column label="重量(kg)" width="90" align="right">
            <template #default="{ row }">{{ formatQuantity(row.weight) }}</template>
          </el-table-column>
          <el-table-column label="体积(m³)" width="90" align="right">
            <template #default="{ row }">{{ formatQuantity(row.volume) }}</template>
          </el-table-column>
        </el-table>
        <div class="item-summary">
          <span>运单数：<b>{{ items.length }}</b></span>
          <span>外转费合计：<b class="money">¥ {{ totalFee.toFixed(2) }}</b></span>
          <span>外转送货费合计：<b class="money">¥ {{ totalDeliveryFee.toFixed(2) }}</b></span>
          <span>合计：<b class="money">¥ {{ (totalFee + totalDeliveryFee).toFixed(2) }}</b></span>
        </div>
      </div>
    </div>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">
        {{ mode === 'edit' ? '保存修改' : '提交转出' }}
      </el-button>
    </template>
  </page-drawer>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { InfoFilled, Warning } from '@element-plus/icons-vue'
import PageDrawer from '@/components/base/PageDrawer.vue'
import { getCarrierOptions } from '@/api/system/carrier'
import { createTransferOut, getTransferOutDetail, updateTransferOut } from '@/api/transferOut'
import type { CarrierRecord } from '@/types/carrier'
import type {
  TransferOutItemPayload,
  TransferOutResult,
  TransferOutWaybillRecord
} from '@/types/transferOut'
import { formatQuantity } from '@/utils/operationDict'

const props = defineProps<{
  modelValue: boolean
  mode: 'create' | 'edit'
  rows?: TransferOutWaybillRecord[]
  waybillIds?: number[]
  skipped?: TransferOutWaybillRecord[]
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  done: []
}>()

interface FormItem {
  waybillId: number
  waybillNo: string
  transferFee: number
  transferDeliveryFee: number
  transferNo: string
  transferRemark: string
  receiverName?: string
  receiverPhone?: string
  receiverAddress?: string
  quantity?: number
  weight?: number
  volume?: number
  deliveryMethod?: number
  recordStatus?: number
}

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value)
})

const formRef = ref<FormInstance>()
const detailLoading = ref(false)
const submitting = ref(false)
const carrierOptions = ref<CarrierRecord[]>([])
const items = ref<FormItem[]>([])
let carrierLoaded = false

const form = reactive<{
  carrierId?: number
  carrierContact: string
  carrierPhone: string
  transferTime: string
}>({
  carrierId: undefined,
  carrierContact: '',
  carrierPhone: '',
  transferTime: ''
})

const rules: FormRules = {
  carrierId: [{ required: true, message: '请选择承运商', trigger: 'change' }]
}

const skipped = computed(() => props.skipped || [])
const skippedNos = computed(() => skipped.value.map((row) => row.waybillNo).join('、'))

const totalFee = computed(() => items.value.reduce((sum, item) => sum + Number(item.transferFee || 0), 0))
const totalDeliveryFee = computed(() =>
  items.value.reduce((sum, item) => sum + Number(item.transferDeliveryFee || 0), 0)
)

async function loadCarriers() {
  if (carrierLoaded) return
  try {
    carrierOptions.value = await getCarrierOptions()
    carrierLoaded = true
  } catch {
    // 下拉加载失败不阻塞，提交前仍会校验
  }
}

function onCarrierChange(id?: number) {
  const carrier = carrierOptions.value.find((item) => item.id === id)
  if (!carrier) return
  if (!form.carrierContact) form.carrierContact = carrier.contact || ''
  if (!form.carrierPhone) form.carrierPhone = carrier.phone || ''
}

function resetForm() {
  form.carrierId = undefined
  form.carrierContact = ''
  form.carrierPhone = ''
  form.transferTime = ''
  items.value = []
  formRef.value?.clearValidate()
}

function fillFromRows(rows: TransferOutWaybillRecord[]) {
  items.value = rows.map((row) => ({
    waybillId: row.id,
    waybillNo: row.waybillNo,
    transferFee: Number(row.transferFee || 0),
    transferDeliveryFee: Number(row.transferDeliveryFee || 0),
    transferNo: row.transferNo || '',
    transferRemark: row.transferRemark || '',
    receiverName: row.receiverName,
    receiverPhone: row.receiverPhone,
    receiverAddress: row.receiverAddress,
    quantity: row.quantity,
    weight: row.weight,
    volume: row.volume,
    deliveryMethod: row.deliveryMethod
  }))
}

async function fillFromDetail() {
  detailLoading.value = true
  try {
    const detail = await getTransferOutDetail(props.waybillIds || [])
    form.carrierId = detail.carrierId
    form.carrierContact = detail.carrierContact || ''
    form.carrierPhone = detail.carrierPhone || ''
    form.transferTime = detail.transferTime || ''
    items.value = (detail.items || []).map((item) => ({
      waybillId: item.waybillId,
      waybillNo: item.waybillNo,
      transferFee: Number(item.transferFee || 0),
      transferDeliveryFee: Number(item.transferDeliveryFee || 0),
      transferNo: item.transferNo || '',
      transferRemark: item.transferRemark || '',
      receiverName: item.receiverName,
      receiverPhone: item.receiverPhone,
      receiverAddress: item.receiverAddress,
      quantity: item.quantity,
      weight: item.weight,
      volume: item.volume,
      deliveryMethod: item.deliveryMethod,
      recordStatus: item.recordStatus
    }))
  } catch {
    visible.value = false
  } finally {
    detailLoading.value = false
  }
}

watch(
  () => props.modelValue,
  async (open) => {
    if (!open) return
    resetForm()
    await loadCarriers()
    if (props.mode === 'edit') {
      await fillFromDetail()
    } else {
      fillFromRows(props.rows || [])
    }
  }
)

function resultMessage(result: TransferOutResult) {
  const lines = [`成功转出 ${result.successCount} 票`]
  if (result.skipped?.length) {
    lines.push(`跳过 ${result.skipped.length} 票：` +
      result.skipped.map((item) => `${item.waybillNo}（${item.reason}）`).join('；'))
  }
  if (result.failed?.length) {
    lines.push(`失败 ${result.failed.length} 票：` +
      result.failed.map((item) => `${item.waybillNo}（${item.reason}）`).join('；'))
  }
  return lines.join('\n')
}

async function submit() {
  if (submitting.value || !formRef.value) return
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  if (!items.value.length && props.mode === 'edit') {
    ElMessage.warning('没有可修改的运单')
    return
  }
  for (const item of items.value) {
    if (item.recordStatus === 1) continue
    if (item.transferFee === null || item.transferFee === undefined || Number(item.transferFee) < 0) {
      ElMessage.warning(`运单 ${item.waybillNo} 的外转费不合法`)
      return
    }
    if (item.deliveryMethod === 1) {
      if (!item.transferDeliveryFee || Number(item.transferDeliveryFee) <= 0) {
        ElMessage.warning(`运单 ${item.waybillNo} 送货方式为送货，外转送货费必须大于 0`)
        return
      }
    } else {
      item.transferDeliveryFee = 0
    }
  }

  const payloadItems: TransferOutItemPayload[] = items.value.map((item) => ({
    waybillId: item.waybillId,
    transferFee: Number(item.transferFee || 0),
    transferDeliveryFee: Number(item.transferDeliveryFee || 0),
    transferNo: item.transferNo?.trim() || null,
    transferRemark: item.transferRemark?.trim() || null
  }))

  submitting.value = true
  try {
    const payload = {
      waybillIds: props.waybillIds?.length ? props.waybillIds : payloadItems.map((item) => item.waybillId),
      carrierId: form.carrierId as number,
      carrierContact: form.carrierContact?.trim() || null,
      carrierPhone: form.carrierPhone?.trim() || null,
      transferTime: form.transferTime || null,
      items: payloadItems
    }
    const result = props.mode === 'edit'
      ? await updateTransferOut(payload)
      : await createTransferOut(payload)
    visible.value = false
    emit('done')
    if (result.skipped?.length || result.failed?.length) {
      await ElMessageBox.alert(resultMessage(result), '转出结果', {
        type: result.failed?.length ? 'error' : 'warning',
        confirmButtonText: '知道了'
      })
    } else {
      ElMessage.success(props.mode === 'edit' ? '修改成功' : `转出成功，共 ${result.successCount} 票`)
    }
  } catch {
    // 请求层已提示
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.transfer-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.form-tip {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 10px 14px;
  border-radius: var(--radius-md);
  background: var(--color-primary-light-5);
  border: 1px solid var(--color-primary-light-4);
  color: var(--color-text-regular);
  font-size: 12px;
}

.form-tip--warn {
  background: var(--color-warning-light-9);
  border-color: var(--color-warning-light-7);
  color: var(--color-warning-dark-2);
}

.form-section {
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-md);
  padding: 14px 18px;
  background: #fff;
}

.form-section__title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
  font-size: 14px;
  font-weight: 600;
}

.form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 18px;
}

.wb-no-cell {
  display: flex;
  align-items: center;
  gap: 6px;
  font-family: var(--font-family-number);
}

.fee-input {
  width: 100%;
}

.item-summary {
  display: flex;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 20px;
  margin-top: 12px;
  font-size: 13px;
  color: var(--color-text-regular);
}

.item-summary .money {
  color: var(--color-primary);
  font-family: var(--font-family-number);
}
</style>
