<template>
  <page-drawer v-model="visible" title="派送签收" :size="640">
    <div class="sign-page">
      <div class="receiver-card">
        <div class="receiver-main">
          <span class="receiver-name">{{ receiverName || '—' }}</span>
          <span class="receiver-phone">{{ receiverPhone || '—' }}</span>
        </div>
        <div class="receiver-address">{{ receiverAddress || '—' }}</div>
      </div>

      <div class="sign-section">
        <div class="sign-section__title">
          <span>签收运单</span>
          <el-tag size="small" effect="light">{{ rows.length }} 票</el-tag>
        </div>
        <el-collapse v-model="activeNames" class="waybill-collapse">
          <el-collapse-item v-for="row in rows" :key="row.id" :name="String(row.id)">
            <template #title>
              <div class="wb-title">
                <span class="wb-no">{{ row.waybillNo }}</span>
                <span class="wb-goods">{{ row.goodsName || '—' }}</span>
                <span class="wb-amount">应收 ¥ {{ receivableOf(row).toFixed(2) }}</span>
              </div>
            </template>
            <div class="wb-detail">
              <div class="wb-detail__item">
                <span class="label">到付运费</span>
                <span class="value">¥ {{ money(row.collectFee) }}</span>
              </div>
              <div class="wb-detail__item">
                <span class="label">代收货款</span>
                <span class="value">¥ {{ money(row.codAmount) }}</span>
              </div>
              <div class="wb-detail__item">
                <span class="label">回单</span>
                <span class="value">{{ row.needReceipt === 1 ? '需要' : '不需要' }}</span>
              </div>
              <div class="wb-detail__item">
                <span class="label">数量</span>
                <span class="value">{{ formatQuantity(row.quantity) }}</span>
              </div>
              <div class="wb-detail__item">
                <span class="label">重量</span>
                <span class="value">{{ formatQuantity(row.weight) }} kg</span>
              </div>
              <div class="wb-detail__item">
                <span class="label">体积</span>
                <span class="value">{{ formatQuantity(row.volume) }} m³</span>
              </div>
            </div>
          </el-collapse-item>
        </el-collapse>
      </div>

      <div class="sign-section">
        <div class="sign-section__title">签收信息</div>
        <el-form ref="formRef" :model="form" :rules="rules" label-width="86px" @submit.prevent>
          <el-form-item label="签收人" prop="signName">
            <el-input v-model="form.signName" maxlength="32" placeholder="请输入签收人姓名" />
          </el-form-item>
          <el-form-item label="身份证号">
            <el-input v-model="form.signIdCard" maxlength="32" placeholder="选填" />
          </el-form-item>
          <el-form-item label="签收备注">
            <el-input
              v-model="form.signRemark"
              type="textarea"
              :rows="3"
              maxlength="500"
              show-word-limit
              placeholder="选填"
            />
          </el-form-item>
        </el-form>
      </div>

      <div class="sign-total">
        <span>合计应收：<b class="money">¥ {{ totalReceivable.toFixed(2) }}</b></span>
        <span class="sign-total__hint">签收后运单状态变为「已签收」，不可撤销</span>
      </div>
    </div>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">确认签收</el-button>
    </template>
  </page-drawer>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import PageDrawer from '@/components/base/PageDrawer.vue'
import { signDispatch } from '@/api/delivery'
import type { DispatchWaybillRecord } from '@/types/delivery'
import { formatQuantity } from '@/utils/operationDict'

const props = defineProps<{
  modelValue: boolean
  rows?: DispatchWaybillRecord[]
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  done: []
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value)
})

const rows = computed(() => props.rows || [])
const formRef = ref<FormInstance>()
const submitting = ref(false)
const activeNames = ref<string[]>([])

const form = reactive({
  signName: '',
  signIdCard: '',
  signRemark: ''
})

const rules: FormRules = {
  signName: [{ required: true, message: '请输入签收人姓名', trigger: 'blur' }]
}

const receiverName = computed(() => rows.value[0]?.receiverName)
const receiverPhone = computed(() => rows.value[0]?.receiverPhone)
const receiverAddress = computed(() => rows.value[0]?.receiverAddress)

function money(value?: number) {
  return Number(value || 0).toFixed(2)
}

function receivableOf(row: DispatchWaybillRecord) {
  return Number(row.collectFee || 0) + Number(row.codAmount || 0)
}

const totalReceivable = computed(() =>
  rows.value.reduce((sum, row) => sum + receivableOf(row), 0)
)

watch(
  () => props.modelValue,
  (open) => {
    if (!open) return
    form.signName = ''
    form.signIdCard = ''
    form.signRemark = ''
    formRef.value?.clearValidate()
    activeNames.value = rows.value.length ? [String(rows.value[0].id)] : []
  }
)

async function submit() {
  if (submitting.value || !formRef.value) return
  if (!rows.value.length) {
    ElMessage.warning('请选择要签收的运单')
    return
  }
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  submitting.value = true
  try {
    const result = await signDispatch({
      waybillIds: rows.value.map((row) => row.id),
      signName: form.signName.trim(),
      signIdCard: form.signIdCard.trim() || null,
      signRemark: form.signRemark.trim() || null
    })
    ElMessage.success(`签收成功，共 ${result.waybillCount} 票`)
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
.sign-page {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.receiver-card {
  padding: 12px 16px;
  border-radius: var(--radius-md);
  background: var(--color-bg-subtle);
  border: 1px solid var(--color-border-light);
}

.receiver-main {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 6px;
}

.receiver-name {
  font-size: 15px;
  font-weight: 600;
}

.receiver-phone {
  color: var(--color-text-secondary);
  font-family: var(--font-family-number);
}

.receiver-address {
  color: var(--color-text-regular);
  font-size: 13px;
  line-height: 1.5;
}

.sign-section {
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-md);
  padding: 12px 16px;
}

.sign-section__title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
  font-size: 14px;
  font-weight: 600;
}

.waybill-collapse {
  border-top: none;
}

.wb-title {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  padding-right: 8px;
}

.wb-no {
  font-family: var(--font-family-number);
  color: var(--color-text-primary);
}

.wb-goods {
  flex: 1;
  color: var(--color-text-secondary);
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.wb-amount {
  color: var(--color-primary);
  font-family: var(--font-family-number);
  font-size: 13px;
}

.wb-detail {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px 18px;
  padding: 4px 4px 8px;
}

.wb-detail__item {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
}

.wb-detail__item .label {
  color: var(--color-text-secondary);
}

.wb-detail__item .value {
  color: var(--color-text-primary);
  font-family: var(--font-family-number);
}

.sign-total {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 14px;
  border-radius: var(--radius-md);
  background: var(--color-primary-light-5);
  font-size: 13px;
}

.sign-total .money {
  color: var(--color-primary);
  font-family: var(--font-family-number);
  font-size: 16px;
}

.sign-total__hint {
  color: var(--color-text-secondary);
  font-size: 12px;
}
</style>
