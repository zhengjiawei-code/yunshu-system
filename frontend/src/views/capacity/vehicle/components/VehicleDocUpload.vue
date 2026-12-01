<template>
  <div class="doc-upload">
    <div class="doc-upload__label">{{ label }}</div>
    <div class="doc-upload__body">
      <span v-if="fileName" class="doc-upload__name" :title="fileName">{{ fileName }}</span>
      <span v-else class="doc-upload__empty">未上传</span>
      <el-upload
        :show-file-list="false"
        :http-request="handleUpload"
        accept=".jpg,.jpeg,.png,.pdf"
        class="doc-upload__action"
      >
        <el-button size="small" :loading="uploading">{{ modelValue ? '重新上传' : '上传' }}</el-button>
      </el-upload>
      <el-button v-if="modelValue" size="small" link type="primary" @click="view">查看</el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage, type UploadRequestOptions } from 'element-plus'
import { downloadVehicleFile, uploadVehicleFile } from '@/api/capacity'
import type { VehicleFileInfo } from '@/types/capacity'

const props = defineProps<{
  modelValue?: number | null
  docType: string
  side?: string
  label: string
  fileName?: string
}>()

const emit = defineEmits<{
  'update:modelValue': [value: number]
  uploaded: [value: VehicleFileInfo]
}>()

const uploading = ref(false)

async function handleUpload(options: UploadRequestOptions) {
  uploading.value = true
  try {
    const file = options.file as File
    const result = await uploadVehicleFile(file, props.docType, props.side)
    emit('update:modelValue', result.id)
    emit('uploaded', result)
    ElMessage.success('证件已上传')
  } catch {
    // 请求层已提示
  } finally {
    uploading.value = false
  }
}

async function view() {
  if (!props.modelValue) return
  try {
    const blob = await downloadVehicleFile(props.modelValue)
    const url = URL.createObjectURL(blob)
    window.open(url, '_blank')
    setTimeout(() => URL.revokeObjectURL(url), 60_000)
  } catch {
    // 请求层已提示
  }
}
</script>

<style scoped>
.doc-upload {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 10px;
  border: 1px dashed var(--color-border);
  border-radius: var(--radius-sm);
  background: var(--color-fill-lighter);
}

.doc-upload__label {
  width: 110px;
  color: var(--color-text-secondary);
  font-size: 13px;
  flex: 0 0 auto;
}

.doc-upload__body {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  flex: 1;
}

.doc-upload__name {
  max-width: 200px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
}

.doc-upload__empty {
  font-size: 13px;
  color: var(--color-text-placeholder);
}

.doc-upload__action {
  flex: 0 0 auto;
}
</style>
