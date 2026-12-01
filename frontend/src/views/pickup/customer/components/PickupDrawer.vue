<template>
  <page-drawer v-model="visible" title="客户提货" :size="640">
    <!-- 收货人信息条 -->
    <div class="receiver-bar">
      <div class="receiver-avatar">{{ receiverName.charAt(0) }}</div>
      <div class="receiver-info">
        <div class="receiver-name">{{ receiverName || '—' }}</div>
        <div class="receiver-phone">{{ receiverPhone || '—' }}</div>
      </div>
      <div class="receiver-sub">共 {{ rows.length }} 个运单</div>
    </div>

    <!-- 运单信息 -->
    <div class="wb-section">
      <div class="wb-section-title">
        <span>运单信息</span>
        <el-tag size="small" effect="light">{{ rows.length }} 个运单</el-tag>
        <el-link type="primary" :underline="false" class="expand-toggle" @click="toggleAllExpand">
          {{ allExpanded ? '全部收起' : '全部展开' }}
        </el-link>
      </div>
      <div class="wb-list">
        <div
          v-for="wb in rows"
          :key="wb.id"
          class="wb-card"
          :class="{ open: expandedSet.has(wb.id) }"
        >
          <div class="wb-summary" @click="toggleOneExpand(wb.id)">
            <el-icon class="wb-arrow"><ArrowRight /></el-icon>
            <span class="wb-no">{{ wb.waybillNo }}</span>
            <div class="wb-fee-group">
              <div class="wb-fee-item">
                <span class="wb-fee-label">到付运费</span>
                <span class="wb-fee-val">{{ formatMoney(wb.collectFee) }}</span>
              </div>
              <div class="wb-fee-divider" />
              <div class="wb-fee-item">
                <span class="wb-fee-label">代收货款</span>
                <span class="wb-fee-val">{{ formatMoney(wb.codAmount) }}</span>
              </div>
              <div class="wb-fee-divider" />
              <div class="wb-fee-item">
                <span class="wb-fee-label">应收合计</span>
                <span class="wb-fee-val total">{{ formatMoney(wb.totalReceivable) }}</span>
              </div>
              <div class="wb-fee-divider" />
              <div class="wb-fee-item">
                <span class="wb-fee-label">回单数量</span>
                <span class="wb-fee-val">{{ wb.receiptCount ?? 0 }}</span>
              </div>
            </div>
          </div>
          <div class="wb-detail">
            <div class="wb-detail-grid">
              <div class="wb-field">
                <span class="wb-field-label">发货人</span>
                <span class="wb-field-val">{{ wb.senderName || '—' }}</span>
              </div>
              <div class="wb-field">
                <span class="wb-field-label">发货电话</span>
                <span class="wb-field-val">{{ wb.senderPhone || '—' }}</span>
              </div>
              <div class="wb-field full">
                <span class="wb-field-label">货物名称</span>
                <span class="wb-field-val">{{ wb.goodsName || '—' }}</span>
              </div>
              <div class="wb-field">
                <span class="wb-field-label">件数</span>
                <span class="wb-field-val">{{ wb.quantity ?? '—' }}</span>
              </div>
              <div class="wb-field">
                <span class="wb-field-label">重量</span>
                <span class="wb-field-val">{{ formatWeight(wb.weight) }}</span>
              </div>
              <div class="wb-field">
                <span class="wb-field-label">体积</span>
                <span class="wb-field-val">{{ formatVolume(wb.volume) }}</span>
              </div>
              <div class="wb-field">
                <span class="wb-field-label">支付方式</span>
                <span class="wb-field-val">{{ dictText(PAY_METHOD_OPTIONS, wb.payMethod) }}</span>
              </div>
              <div class="wb-field">
                <span class="wb-field-label">到付运费</span>
                <span class="wb-field-val">{{ formatMoney(wb.collectFee) }}</span>
              </div>
              <div class="wb-field">
                <span class="wb-field-label">代收货款</span>
                <span class="wb-field-val">{{ formatMoney(wb.codAmount) }}</span>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- 提货信息 -->
    <div class="pickup-form">
      <div class="wb-section-title"><span>提货信息</span></div>
      <div class="pickup-summary">
        <div class="pickup-summary-item">
          <span class="pickup-summary-label">总应收金额</span>
          <span class="pickup-summary-val primary">¥ {{ grandTotal.toFixed(2) }}</span>
        </div>
        <div class="pickup-summary-item">
          <span class="pickup-summary-label">总运单数</span>
          <span class="pickup-summary-val">{{ rows.length }} 单</span>
        </div>
      </div>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px" @submit.prevent>
        <el-form-item label="提货人" prop="pickupName">
          <el-input v-model="form.pickupName" placeholder="请输入实际提货人姓名" maxlength="32" />
        </el-form-item>
        <el-form-item label="身份证号">
          <el-input v-model="form.pickupIdCard" placeholder="选填" maxlength="32" />
        </el-form-item>
        <el-form-item label="提货备注">
          <el-input
            v-model="form.pickupRemark"
            type="textarea"
            :rows="2"
            placeholder="选填"
            maxlength="500"
          />
        </el-form-item>
      </el-form>
    </div>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button disabled title="功能开发中">
        <el-icon><Printer /></el-icon>
        提货并打印
      </el-button>
      <el-button type="primary" :loading="submitting" @click="submitPickup">提货</el-button>
    </template>
  </page-drawer>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { ArrowRight, Printer } from '@element-plus/icons-vue'
import PageDrawer from '@/components/base/PageDrawer.vue'
import { confirmPickup } from '@/api/pickup'
import type { PickupWaybillRecord } from '@/types/pickup'
import { PAY_METHOD_OPTIONS, dictText, formatMoney, formatQuantity } from '@/utils/operationDict'

const props = defineProps<{
  modelValue: boolean
  rows: PickupWaybillRecord[]
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  done: []
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value)
})

const receiverName = computed(() => props.rows[0]?.receiverName || '')
const receiverPhone = computed(() => props.rows[0]?.receiverPhone || '')
const grandTotal = computed(() =>
  props.rows.reduce((sum, row) => sum + Number(row.totalReceivable || 0), 0)
)

const expandedSet = ref<Set<number>>(new Set())
const allExpanded = computed(
  () => props.rows.length > 0 && props.rows.every((row) => expandedSet.value.has(row.id))
)

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      expandedSet.value = new Set(props.rows.map((row) => row.id))
      Object.assign(form, { pickupName: '', pickupIdCard: '', pickupRemark: '' })
      formRef.value?.clearValidate()
    }
  }
)

function toggleOneExpand(id: number) {
  const next = new Set(expandedSet.value)
  if (next.has(id)) next.delete(id)
  else next.add(id)
  expandedSet.value = next
}

function toggleAllExpand() {
  expandedSet.value = allExpanded.value ? new Set() : new Set(props.rows.map((row) => row.id))
}

const formRef = ref<FormInstance>()
const submitting = ref(false)
const form = reactive({
  pickupName: '',
  pickupIdCard: '',
  pickupRemark: ''
})

const rules: FormRules = {
  pickupName: [
    { required: true, message: '请输入提货人姓名', trigger: 'blur' },
    { max: 32, message: '长度不能超过 32', trigger: 'blur' }
  ]
}

async function submitPickup() {
  if (!formRef.value) return
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  submitting.value = true
  try {
    const result = await confirmPickup({
      waybillIds: props.rows.map((row) => row.id),
      pickupName: form.pickupName.trim(),
      pickupIdCard: form.pickupIdCard?.trim() || null,
      pickupRemark: form.pickupRemark?.trim() || null
    })
    ElMessage.success(`提货成功！${result.waybillCount} 个运单已标记为已签收`)
    visible.value = false
    emit('done')
  } finally {
    submitting.value = false
  }
}

function formatWeight(value?: number) {
  return value === null || value === undefined ? '—' : `${formatQuantity(value)} kg`
}

function formatVolume(value?: number) {
  return value === null || value === undefined ? '—' : `${formatQuantity(value)} m³`
}
</script>

<style scoped>
.receiver-bar {
  background: var(--color-primary-light-5);
  border: 1px solid var(--color-primary-light-4);
  border-radius: var(--radius-md);
  padding: 14px 18px;
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 16px;
}

.receiver-avatar {
  width: 42px;
  height: 42px;
  border-radius: 50%;
  background: var(--color-primary);
  color: var(--color-primary-contrast);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  font-weight: 600;
  flex-shrink: 0;
}

.receiver-info {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.receiver-name {
  font-size: 16px;
  font-weight: 600;
  color: var(--color-text-primary);
}

.receiver-phone {
  font-size: 13px;
  color: var(--color-text-secondary);
  font-family: var(--font-family-number);
}

.receiver-sub {
  margin-left: auto;
  color: var(--color-text-secondary);
  font-size: 13px;
}

.wb-section {
  margin-bottom: 16px;
}

.wb-section-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
  font-size: 14px;
  font-weight: 600;
}

.expand-toggle {
  margin-left: auto;
}

.wb-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.wb-card {
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-md);
  overflow: hidden;
  background: #fff;
}

.wb-summary {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 14px;
  cursor: pointer;
  user-select: none;
  transition: background 0.12s;
}

.wb-summary:hover {
  background: var(--color-bg-subtle);
}

.wb-arrow {
  transition: transform 0.2s;
  color: var(--color-text-secondary);
}

.wb-card.open .wb-arrow {
  transform: rotate(90deg);
}

.wb-no {
  font-size: 13px;
  font-weight: 600;
  color: var(--color-primary);
  font-family: var(--font-family-number);
  min-width: 160px;
}

.wb-fee-group {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-left: auto;
}

.wb-fee-item {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 1px;
}

.wb-fee-label {
  font-size: 11px;
  color: var(--color-text-secondary);
}

.wb-fee-val {
  font-size: 13px;
  font-weight: 500;
  font-family: var(--font-family-number);
}

.wb-fee-val.total {
  color: var(--color-primary);
  font-weight: 600;
}

.wb-fee-divider {
  width: 1px;
  height: 22px;
  background: var(--color-border-light);
}

.wb-detail {
  display: none;
  padding: 0 14px 14px 40px;
  background: var(--color-bg-subtle);
}

.wb-card.open .wb-detail {
  display: block;
}

.wb-detail-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px 24px;
  padding-top: 6px;
}

.wb-field {
  display: flex;
  gap: 6px;
  align-items: baseline;
  min-width: 0;
}

.wb-field.full {
  grid-column: span 2;
}

.wb-field-label {
  font-size: 12px;
  color: var(--color-text-secondary);
  flex-shrink: 0;
}

.wb-field-val {
  font-size: 13px;
  color: var(--color-text-regular);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pickup-form {
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-md);
  padding: 14px 18px;
  background: #fff;
}

.pickup-summary {
  display: flex;
  gap: 24px;
  margin-bottom: 16px;
  padding-bottom: 14px;
  border-bottom: 1px dashed var(--color-border-light);
}

.pickup-summary-item {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.pickup-summary-label {
  font-size: 12px;
  color: var(--color-text-secondary);
}

.pickup-summary-val {
  font-size: 18px;
  font-weight: 600;
  font-family: var(--font-family-number);
}

.pickup-summary-val.primary {
  color: var(--color-primary);
}
</style>
