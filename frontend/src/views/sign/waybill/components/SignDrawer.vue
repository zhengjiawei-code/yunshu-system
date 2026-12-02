<template>
  <el-drawer v-model="visible" title="运单签收" size="520px" destroy-on-close @closed="reset">
    <div class="drawer-section-title"><span>待签收运单</span></div>
    <el-table :data="rows" border size="small" max-height="240">
      <el-table-column prop="waybillNo" label="运单号" min-width="150" />
      <el-table-column prop="receiverName" label="收货人" width="100" />
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="statusTagType(row.status)" size="small" effect="light">
            {{ statusText(row.status) }}
          </el-tag>
        </template>
      </el-table-column>
    </el-table>

    <div class="drawer-section-title"><span>签收信息</span></div>
    <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
      <el-form-item label="签收人" prop="signName">
        <el-input v-model="form.signName" placeholder="请输入签收人姓名" maxlength="32" clearable />
      </el-form-item>
      <el-form-item label="身份证号">
        <el-input v-model="form.signIdCard" placeholder="选填，最多32个字符" maxlength="32" clearable />
      </el-form-item>
      <el-form-item label="签收备注">
        <el-input
          v-model="form.signRemark"
          type="textarea"
          :rows="3"
          placeholder="选填，最多500个字符"
          maxlength="500"
          show-word-limit
        />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">确认签收</el-button>
    </template>
  </el-drawer>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { signWaybills } from '@/api/signature'
import type { SignatureWaybillRecord } from '@/types/signature'
import { statusTagType, statusText } from '@/utils/operationDict'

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
const form = reactive({
  signName: '',
  signIdCard: '',
  signRemark: ''
})

const rules: FormRules = {
  signName: [{ required: true, message: '请输入签收人姓名', trigger: 'blur' }]
}

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      form.signName = ''
      form.signIdCard = ''
      form.signRemark = ''
    }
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
    const result = await signWaybills({
      waybillIds: props.rows.map((row) => row.id),
      signName: form.signName.trim(),
      signIdCard: form.signIdCard.trim() || undefined,
      signRemark: form.signRemark.trim() || undefined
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
.drawer-section-title {
  display: flex;
  align-items: center;
  margin: 18px 0 10px;
  font-size: 13px;
  font-weight: var(--font-weight-medium);
  color: var(--color-text-primary);
}

.drawer-section-title:first-child {
  margin-top: 0;
}
</style>
