<template>
  <el-dialog
    :model-value="modelValue"
    :title="form.id ? '编辑收支方式' : '新增收支方式'"
    width="560px"
    destroy-on-close
    @update:model-value="emit('update:modelValue', $event)"
    @open="init"
  >
    <el-form :model="form" label-width="96px">
      <el-form-item label="收支方式" required>
        <el-select v-model="form.channelType" placeholder="请选择" style="width: 100%">
          <el-option
            v-for="(label, value) in PAY_CHANNEL_TYPE_TEXT"
            :key="value"
            :label="label"
            :value="Number(value)"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="收支名称" required>
        <el-input v-model="form.channelName" maxlength="64" show-word-limit placeholder="同机构内不可重名" />
      </el-form-item>
      <el-form-item label="用途" required>
        <el-radio-group v-model="form.usageType">
          <el-radio :value="1">仅收款</el-radio>
          <el-radio :value="2">仅付款</el-radio>
          <el-radio :value="3">收付款</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="账户名称">
        <el-input v-model="form.accountName" maxlength="128" placeholder="户名" />
      </el-form-item>
      <el-form-item label="开户银行" :required="form.channelType === 3">
        <el-input v-model="form.bankName" maxlength="64" placeholder="银行卡必填" />
      </el-form-item>
      <el-form-item label="账号 / 收款码" :required="form.channelType === 3">
        <el-input v-model="form.accountNo" maxlength="64" placeholder="银行卡必填" />
      </el-form-item>
      <el-form-item label="备注">
        <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="500" show-word-limit />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { createPayChannel, updatePayChannel } from '@/api/finance'
import type { PayChannel, PayChannelPayload } from '@/types/finance'
import { PAY_CHANNEL_TYPE_TEXT } from '@/utils/financeDict'

defineOptions({ name: 'PayChannelDialog' })

const props = defineProps<{
  modelValue: boolean
  channel: PayChannel | null
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  done: []
}>()

const submitting = ref(false)

const form = reactive<PayChannelPayload & { id?: number }>({
  channelType: 1,
  channelName: '',
  usageType: 1,
  accountName: '',
  bankName: '',
  accountNo: '',
  remark: ''
})

function init() {
  const channel = props.channel
  form.id = channel?.id
  form.channelType = channel?.channelType ?? 1
  form.channelName = channel?.channelName ?? ''
  form.usageType = channel?.usageType ?? 1
  form.accountName = channel?.accountName ?? ''
  form.bankName = channel?.bankName ?? ''
  form.accountNo = channel?.accountNo ?? ''
  form.remark = channel?.remark ?? ''
}

async function submit() {
  if (!form.channelType) {
    ElMessage.warning('请选择收支方式')
    return
  }
  if (!form.channelName.trim()) {
    ElMessage.warning('请填写收支名称')
    return
  }
  if (!form.usageType) {
    ElMessage.warning('请选择用途')
    return
  }
  if (form.channelType === 3 && (!form.bankName?.trim() || !form.accountNo?.trim())) {
    ElMessage.warning('银行卡必须填写开户银行与账号')
    return
  }
  const payload: PayChannelPayload = {
    channelType: form.channelType,
    channelName: form.channelName.trim(),
    usageType: form.usageType,
    accountName: form.accountName || null,
    bankName: form.bankName || null,
    accountNo: form.accountNo || null,
    remark: form.remark || null
  }
  submitting.value = true
  try {
    if (form.id) {
      await updatePayChannel(form.id, payload)
      ElMessage.success('已保存')
    } else {
      await createPayChannel(payload)
      ElMessage.success('已新增')
    }
    emit('update:modelValue', false)
    emit('done')
  } finally {
    submitting.value = false
  }
}
</script>
