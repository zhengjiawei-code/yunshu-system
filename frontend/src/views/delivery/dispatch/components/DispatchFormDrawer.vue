<template>
  <page-drawer v-model="visible" :title="mode === 'edit' ? '修改派送' : '新建派送'" :size="900">
    <div v-loading="detailLoading" class="dispatch-form">
      <div class="form-tip" v-if="mode === 'edit'">
        <el-icon><InfoFilled /></el-icon>
        修改派送不可增减运单；如需调整运单，请先取消派送后重新派送。已签收的运单只能原值保留。
      </div>

      <div class="form-section">
        <div class="form-section__title">配送信息</div>
        <el-form ref="formRef" :model="form" :rules="rules" label-width="90px" @submit.prevent>
          <div class="form-grid">
            <el-form-item label="送货类型" prop="deliveryType">
              <el-select v-model="form.deliveryType" placeholder="请选择送货类型" style="width: 100%">
                <el-option
                  v-for="item in DELIVERY_TYPE_OPTIONS"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="送货车型" prop="deliveryVehicleType">
              <el-select
                v-model="form.deliveryVehicleType"
                filterable
                allow-create
                default-first-option
                placeholder="请选择或输入送货车型"
                style="width: 100%"
              >
                <el-option v-for="item in vehicleTypeOptions" :key="item" :label="item" :value="item" />
              </el-select>
            </el-form-item>
            <el-form-item label="配送车辆">
              <el-select
                v-model="form.vehicleNo"
                filterable
                allow-create
                clearable
                default-first-option
                placeholder="选填，选择或输入车牌"
                style="width: 100%"
                @change="onVehicleNoChange"
              >
                <el-option
                  v-for="item in vehicleOptions"
                  :key="item.id"
                  :label="item.plateNo"
                  :value="item.plateNo"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="配送司机">
              <el-select
                v-model="form.driverName"
                filterable
                allow-create
                clearable
                default-first-option
                placeholder="选填"
                style="width: 100%"
                @change="onDriverChange"
              >
                <el-option
                  v-for="item in driverOptions"
                  :key="item.id"
                  :label="item.phone ? `${item.name}（${item.phone}）` : item.name"
                  :value="item.name"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="司机电话">
              <el-input v-model="form.driverPhone" placeholder="选填" maxlength="20" />
            </el-form-item>
          </div>
        </el-form>
      </div>

      <div class="form-section">
        <div class="form-section__title">
          <span>派送运单明细</span>
          <el-tag size="small" effect="light">{{ items.length }} 个运单</el-tag>
        </div>
        <el-table :data="items" border size="small" max-height="420" class="item-table">
          <el-table-column label="运单号" prop="waybillNo" width="160" fixed="left">
            <template #default="{ row }">
              <div class="wb-no-cell">
                <span>{{ row.waybillNo }}</span>
                <el-tag v-if="row.itemStatus === 1" size="small" type="info" effect="plain">已签收</el-tag>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="派送费(元)" width="150">
            <template #default="{ row }">
              <el-input-number
                v-model="row.dispatchFee"
                :min="0"
                :precision="2"
                :controls="false"
                :disabled="row.itemStatus === 1"
                placeholder="0.00"
                class="fee-input"
              />
            </template>
          </el-table-column>
          <el-table-column label="派送其他费(元)" width="150">
            <template #default="{ row }">
              <el-input-number
                v-model="row.dispatchOtherFee"
                :min="0"
                :precision="2"
                :controls="false"
                :disabled="row.itemStatus === 1"
                placeholder="0.00"
                class="fee-input"
              />
            </template>
          </el-table-column>
          <el-table-column label="送货备注" min-width="180">
            <template #default="{ row }">
              <el-input
                v-model="row.deliveryRemark"
                :disabled="row.itemStatus === 1"
                maxlength="200"
                placeholder="选填"
              />
            </template>
          </el-table-column>
          <el-table-column label="收货人" prop="receiverName" width="110" show-overflow-tooltip />
          <el-table-column label="收货电话" prop="receiverPhone" width="130" show-overflow-tooltip />
          <el-table-column label="收货地址" prop="receiverAddress" width="220" show-overflow-tooltip />
          <el-table-column label="数量" prop="quantity" width="80" align="right" />
          <el-table-column label="重量(kg)" width="100" align="right">
            <template #default="{ row }">{{ formatQuantity(row.weight) }}</template>
          </el-table-column>
          <el-table-column label="体积(m³)" width="100" align="right">
            <template #default="{ row }">{{ formatQuantity(row.volume) }}</template>
          </el-table-column>
        </el-table>
        <div class="item-summary">
          <span>运单数：<b>{{ items.length }}</b></span>
          <span>派送费合计：<b class="money">¥ {{ totalFee.toFixed(2) }}</b></span>
          <span>派送其他费合计：<b class="money">¥ {{ totalOtherFee.toFixed(2) }}</b></span>
        </div>
      </div>
    </div>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">
        {{ mode === 'edit' ? '保存修改' : '保存派送' }}
      </el-button>
    </template>
  </page-drawer>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { InfoFilled } from '@element-plus/icons-vue'
import PageDrawer from '@/components/base/PageDrawer.vue'
import { createDispatch, getDispatchDetail, updateDispatch } from '@/api/delivery'
import { getVehicleOptions } from '@/api/capacity'
import { getTripOptions } from '@/api/transport'
import type { DispatchItemPayload, DispatchWaybillRecord } from '@/types/delivery'
import type { VehicleOptionVO } from '@/types/capacity'
import type { TripOption } from '@/types/transport'
import { formatQuantity } from '@/utils/operationDict'

const props = defineProps<{
  modelValue: boolean
  mode: 'create' | 'edit'
  dispatchId?: number
  rows?: DispatchWaybillRecord[]
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  done: []
}>()

const DELIVERY_TYPE_OPTIONS = [
  { label: '专车配送', value: 1 },
  { label: '拼车配送', value: 2 }
]

interface FormItem {
  waybillId: number
  waybillNo: string
  dispatchFee: number
  dispatchOtherFee: number
  deliveryRemark: string
  receiverName?: string
  receiverPhone?: string
  receiverAddress?: string
  quantity?: number
  weight?: number
  volume?: number
  itemStatus?: number
}

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value)
})

const formRef = ref<FormInstance>()
const detailLoading = ref(false)
const submitting = ref(false)
const items = ref<FormItem[]>([])

const form = reactive({
  deliveryType: 1,
  deliveryVehicleType: '',
  vehicleNo: '',
  vehicleId: null as number | null,
  driverName: '',
  driverPhone: ''
})

const rules: FormRules = {
  deliveryType: [{ required: true, message: '请选择送货类型', trigger: 'change' }],
  deliveryVehicleType: [{ required: true, message: '请填写送货车型', trigger: 'change' }]
}

const vehicleTypeOptions = ref<string[]>([])
const vehicleOptions = ref<VehicleOptionVO[]>([])
const driverOptions = ref<TripOption[]>([])
let optionsLoaded = false

async function loadOptions() {
  if (optionsLoaded) return
  try {
    const [types, vehicles, drivers] = await Promise.all([
      getTripOptions('vehicleType'),
      getVehicleOptions(3),
      getTripOptions('driver')
    ])
    vehicleTypeOptions.value = types.map((item) => item.name).filter(Boolean)
    vehicleOptions.value = vehicles
    driverOptions.value = drivers
    optionsLoaded = true
  } catch {
    // 下拉选项加载失败不阻塞手输
  }
}

function resetForm() {
  form.deliveryType = 1
  form.deliveryVehicleType = ''
  form.vehicleNo = ''
  form.vehicleId = null
  form.driverName = ''
  form.driverPhone = ''
  formRef.value?.clearValidate()
  items.value = []
}

function fillFromWaybills(rows: DispatchWaybillRecord[]) {
  items.value = rows.map((row) => ({
    waybillId: row.id,
    waybillNo: row.waybillNo,
    dispatchFee: 0,
    dispatchOtherFee: 0,
    deliveryRemark: '',
    receiverName: row.receiverName,
    receiverPhone: row.receiverPhone,
    receiverAddress: row.receiverAddress,
    quantity: row.quantity,
    weight: row.weight,
    volume: row.volume
  }))
}

async function fillFromDetail() {
  if (!props.dispatchId) return
  detailLoading.value = true
  try {
    const detail = await getDispatchDetail(props.dispatchId)
    form.deliveryType = detail.deliveryType
    form.deliveryVehicleType = detail.deliveryVehicleType || ''
    form.vehicleNo = detail.vehicleNo || ''
    form.vehicleId = detail.vehicleId ?? null
    form.driverName = detail.driverName || ''
    form.driverPhone = detail.driverPhone || ''
    items.value = (detail.items || []).map((item) => ({
      waybillId: item.waybillId,
      waybillNo: item.waybillNo,
      dispatchFee: Number(item.dispatchFee || 0),
      dispatchOtherFee: Number(item.dispatchOtherFee || 0),
      deliveryRemark: item.deliveryRemark || '',
      receiverName: item.receiverName,
      receiverPhone: item.receiverPhone,
      receiverAddress: item.receiverAddress,
      quantity: item.quantity,
      weight: item.weight,
      volume: item.volume,
      itemStatus: item.itemStatus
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
    await loadOptions()
    if (props.mode === 'edit') {
      await fillFromDetail()
    } else {
      fillFromWaybills(props.rows || [])
    }
  }
)

const totalFee = computed(() =>
  items.value.reduce((sum, item) => sum + Number(item.dispatchFee || 0), 0)
)
const totalOtherFee = computed(() =>
  items.value.reduce((sum, item) => sum + Number(item.dispatchOtherFee || 0), 0)
)

function onVehicleNoChange(value: string) {
  const matched = vehicleOptions.value.find((item) => item.plateNo === value)
  form.vehicleId = matched ? matched.id : null
}

function onDriverChange(name: string) {
  const driver = driverOptions.value.find((item) => item.name === name)
  if (driver?.phone && !form.driverPhone) {
    form.driverPhone = driver.phone
  }
}

async function submit() {
  if (submitting.value) return
  if (!formRef.value) return
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  if (!items.value.length) {
    ElMessage.warning('请至少选择一个运单')
    return
  }
  for (const item of items.value) {
    if (item.dispatchFee === null || item.dispatchFee === undefined || Number(item.dispatchFee) < 0) {
      ElMessage.warning(`运单 ${item.waybillNo} 的派送费不合法`)
      return
    }
    if (item.dispatchOtherFee !== null && item.dispatchOtherFee !== undefined && Number(item.dispatchOtherFee) < 0) {
      ElMessage.warning(`运单 ${item.waybillNo} 的派送其他费不合法`)
      return
    }
  }
  const payloadItems: DispatchItemPayload[] = items.value.map((item) => ({
    waybillId: item.waybillId,
    dispatchFee: Number(item.dispatchFee || 0),
    dispatchOtherFee: Number(item.dispatchOtherFee || 0),
    deliveryRemark: item.deliveryRemark?.trim() || null
  }))
  submitting.value = true
  try {
    const payload = {
      deliveryType: form.deliveryType,
      deliveryVehicleType: form.deliveryVehicleType.trim(),
      vehicleNo: form.vehicleNo?.trim() || null,
      vehicleId: form.vehicleId,
      driverName: form.driverName?.trim() || null,
      driverPhone: form.driverPhone?.trim() || null,
      items: payloadItems
    }
    if (props.mode === 'edit' && props.dispatchId) {
      const result = await updateDispatch(props.dispatchId, payload)
      ElMessage.success(`已保存，共 ${result.waybillCount} 个运单`)
    } else {
      const result = await createDispatch(payload)
      ElMessage.success(
        `派送成功，共 ${result.waybillCount} 个运单，派送费 ¥ ${Number(result.totalDispatchFee || 0).toFixed(2)}，派送其他费 ¥ ${Number(result.totalDispatchOtherFee || 0).toFixed(2)}`
      )
    }
    visible.value = false
    emit('done')
  } catch {
    // 请求层已提示
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.dispatch-form {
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
  gap: 24px;
  margin-top: 12px;
  font-size: 13px;
  color: var(--color-text-regular);
}

.item-summary .money {
  color: var(--color-primary);
  font-family: var(--font-family-number);
}
</style>
