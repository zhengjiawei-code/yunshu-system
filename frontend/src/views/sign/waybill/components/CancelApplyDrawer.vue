<template>
  <el-drawer v-model="visible" title="申请取消签收" size="560px" destroy-on-close @closed="reset">
    <el-alert
      type="warning"
      :closable="false"
      show-icon
      title="提交后将进入审批流程，审批期间运单保持已签收状态，审批通过后自动回到签收前状态"
    />

    <div class="drawer-section-title"><span>已签收运单</span></div>
    <el-table :data="rows" border size="small" max-height="240">
      <el-table-column prop="waybillNo" label="运单号" min-width="150" />
      <el-table-column prop="receiverName" label="收货人" width="100" />
      <el-table-column prop="signName" label="签收人" width="100" />
      <el-table-column label="签收时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.signTime) }}</template>
      </el-table-column>
    </el-table>

    <div class="drawer-section-title"><span>取消信息</span></div>
    <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
      <el-form-item label="取消原因" prop="applyReason">
        <el-input
          v-model="form.applyReason"
          type="textarea"
          :rows="4"
          placeholder="请填写取消签收的原因（必填）"
          maxlength="500"
          show-word-limit
        />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">提交申请</el-button>
    </template>
  </el-drawer>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { applyCancelSign } from '@/api/signature'
import type { SignatureWaybillRecord } from '@/types/signature'
import { formatDateTime } from '@/utils/operationDict'

const props = defineProps<{
  modelValue: boolean
  rows: SignatureWaybillRecord[]
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  done: []
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (value) => emit('update:modelValue', value)
})

const formRef = ref<FormInstance>()
const submitting = ref(false)
const form = reactive({ applyReason: '' })

const rules: FormRules = {
  applyReason: [{ required: true, message: '请填写取消签收的原因', trigger: 'blur' }]
}

watch(
  () => props.modelValue,
  (open) => {
    if (open) form.applyReason = ''
  }
)

function reset() {
  formRef.value?.clearValidate()
}

async function submit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const result = await applyCancelSign({
      waybillIds: props.rows.map((row) => row.id),
      applyReason: form.applyReason.trim()
    })
    ElMessage.success(`已提交 ${result.count} 条取消签收申请`)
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
.drawer-section-title {
  display: flex;
  align-items: center;
  margin: 18px 0 10px;
  font-size: 13px;
  font-weight: var(--font-weight-medium);
  color: var(--color-text-primary);
}
</style>
