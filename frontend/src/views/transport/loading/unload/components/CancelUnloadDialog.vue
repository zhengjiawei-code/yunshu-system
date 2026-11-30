<template>
  <el-dialog
    v-model="visible"
    title="取消卸车"
    width="430px"
    :close-on-click-modal="false"
    append-to-body
    destroy-on-close
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-width="86px">
      <el-form-item label="子车次号">
        <span class="dialog-value mono">{{ subTripNo || '—' }}</span>
      </el-form-item>
      <el-form-item label="已选卸运单">
        <span class="dialog-value">{{ rows.length }} 票</span>
      </el-form-item>
      <el-form-item label="取消原因" prop="reason">
        <el-input
          v-model="form.reason"
          type="textarea"
          :rows="3"
          maxlength="500"
          show-word-limit
          placeholder="请填写取消卸车原因"
        />
      </el-form-item>
    </el-form>
    <p class="dialog-alert">
      取消后运单回退到到站状态，库存退回本站；已被下一车次配载或已签收的运单会被拒绝。两项到站费用保留金额并标记失效。
    </p>

    <template #footer>
      <el-button :disabled="saving" @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">确认取消卸车</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { cancelUnloadTripDest } from '@/api/transport'
import type { UnloadRecord } from '@/types/transport'

const props = defineProps<{
  modelValue: boolean
  tripId: number
  destId: number
  subTripNo?: string
  rows: UnloadRecord[]
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  done: []
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value)
})

const formRef = ref<FormInstance>()
const saving = ref(false)
const form = reactive({ reason: '' })

const rules: FormRules = {
  reason: [{ required: true, message: '取消原因不能为空', trigger: 'blur' }]
}

async function submit() {
  if (!props.rows.length || !formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    await cancelUnloadTripDest(
      props.tripId,
      props.destId,
      props.rows.map((row) => row.waybillId),
      form.reason.trim()
    )
    ElMessage.success('已取消卸车')
    visible.value = false
    emit('done')
  } catch {
    // 请求层按响应体提示
  } finally {
    saving.value = false
  }
}

watch(
  () => props.modelValue,
  (open) => {
    if (!open) return
    formRef.value?.clearValidate()
    form.reason = ''
  },
  { immediate: true }
)
</script>

<style scoped>
.dialog-value {
  color: var(--color-text-primary);
}

.dialog-alert {
  margin: 4px 0 0;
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
