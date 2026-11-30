<template>
  <el-dialog
    v-model="visible"
    title="确认到站"
    width="430px"
    :close-on-click-modal="false"
    append-to-body
    destroy-on-close
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-width="86px">
      <el-form-item label="子车次号">
        <span class="dialog-value mono">{{ row?.subTripNo || '—' }}</span>
      </el-form-item>
      <el-form-item label="车次名称">
        <span class="dialog-value">{{ row?.tripName || '—' }}</span>
      </el-form-item>
      <el-form-item label="目的网点">
        <span class="dialog-value">{{ row?.destDeptName || '—' }}</span>
      </el-form-item>
      <el-form-item label="到站时间" prop="arriveTime">
        <el-date-picker
          v-model="form.arriveTime"
          type="datetime"
          value-format="YYYY-MM-DDTHH:mm:ss"
          format="YYYY-MM-DD HH:mm"
          placeholder="请选择到站时间"
          class="dialog-control"
        />
      </el-form-item>
    </el-form>
    <p class="dialog-alert">
      确认后写入子车次及本车运单的实际到站时间，运单由已发车更新为末端到车；大车直送不做末端状态推进。
    </p>

    <template #footer>
      <el-button :disabled="saving" @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">确认到站</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { type FormInstance, type FormRules } from 'element-plus'
import { arriveTripDest } from '@/api/transport'
import type { UnloadListRow } from '@/types/transport'

const props = defineProps<{
  modelValue: boolean
  row: UnloadListRow | null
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
const form = reactive({ arriveTime: '' })

const rules: FormRules = {
  arriveTime: [{ required: true, message: '到站时间不能为空', trigger: 'change' }]
}

function nowText(): string {
  const date = new Date()
  const pad = (value: number) => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(
    date.getHours()
  )}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

async function submit() {
  if (!props.row || !formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    await arriveTripDest(props.row.tripId, props.row.destId, form.arriveTime)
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
    form.arriveTime = nowText()
  },
  { immediate: true }
)
</script>

<style scoped>
.dialog-value {
  color: var(--color-text-primary);
}

.dialog-control {
  width: 100%;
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
