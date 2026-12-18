<template>
  <div class="image-upload">
    <div class="image-upload__head">
      <span class="image-upload__label">
        {{ label }}<span v-if="required" class="image-upload__required">*</span>
      </span>
      <span v-if="modelValue" class="image-upload__name" :title="fileName">{{ fileName || '已上传' }}</span>
    </div>

    <div v-if="modelValue" class="image-upload__filled">
      <el-image
        v-if="isImage"
        :src="previewUrl"
        :preview-src-list="previewUrl ? [previewUrl] : []"
        fit="cover"
        preview-teleported
        class="image-upload__thumb"
      >
        <template #error>
          <div class="image-upload__thumb image-upload__thumb--empty">无预览</div>
        </template>
      </el-image>
      <div v-else class="image-upload__thumb image-upload__thumb--empty">{{ fileExt }}</div>

      <div class="image-upload__ops">
        <el-button link type="primary" size="small" @click="openView">查看</el-button>
        <el-upload
          :show-file-list="false"
          :accept="accept"
          :http-request="handleUpload"
          class="image-upload__inline"
        >
          <el-button link type="primary" size="small" :loading="uploading">重传</el-button>
        </el-upload>
        <el-button link type="danger" size="small" @click="remove">删除</el-button>
      </div>
    </div>

    <el-upload
      v-else
      drag
      :show-file-list="false"
      :accept="accept"
      :http-request="handleUpload"
      class="image-upload__drop"
      :class="{ 'is-error': !!error }"
    >
      <div class="image-upload__drop-body" :class="{ 'is-loading': uploading }">
        <el-icon class="image-upload__drop-icon"><UploadFilled /></el-icon>
        <span v-if="uploading" class="image-upload__drop-text">上传中…</span>
        <span v-else class="image-upload__drop-text">拖拽{{ kindText }}到此处，或<em>点击上传</em></span>
      </div>
    </el-upload>

    <div v-if="error" class="image-upload__error">
      <span class="image-upload__error-text">{{ error }}</span>
      <el-button link type="primary" size="small" :loading="uploading" @click="retry">重试</el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { ElMessage, type UploadRequestOptions } from 'element-plus'
import { UploadFilled } from '@element-plus/icons-vue'
import { downloadVehicleFile, uploadVehicleFile } from '@/api/capacity'
import type { VehicleFileInfo } from '@/types/capacity'

/**
 * 图片/证件上传（运力管理统一）：
 * 拖拽上传 + 缩略图预览 + 删除 + 重传；上传失败保留文件，可点「重试」再次提交。
 * docType/side 决定落库类型，文件 ID 通过 v-model 回传业务表单。
 */
const props = withDefaults(
  defineProps<{
    modelValue?: number | null
    docType: string
    side?: string
    label: string
    /** 必传标识：仅影响星号展示，校验由表单统一处理 */
    required?: boolean
    /** 已存在文件的原始名（编辑回显） */
    fileName?: string
    accept?: string
  }>(),
  {
    modelValue: null,
    side: undefined,
    required: false,
    fileName: '',
    accept: 'image/jpeg,image/png'
  }
)

const emit = defineEmits<{
  'update:modelValue': [value: number | null]
  uploaded: [value: VehicleFileInfo]
  cleared: []
}>()

const uploading = ref(false)
const error = ref('')
const fileName = ref(props.fileName)
const contentType = ref('')
const previewUrl = ref('')
const lastFile = ref<File | null>(null)
let fetching = 0

const isImage = computed(() => {
  if (contentType.value) return contentType.value.startsWith('image/')
  return !/\.pdf$/i.test(fileName.value)
})

const fileExt = computed(() => {
  const match = fileName.value.match(/\.([a-zA-Z0-9]+)$/)
  return match ? match[1].toUpperCase() : '文件'
})

const kindText = computed(() => (props.accept.includes('pdf') ? '图片/PDF' : '图片'))

watch(
  () => props.fileName,
  (value) => {
    if (value) fileName.value = value
  }
)

watch(
  () => props.modelValue,
  (value) => {
    error.value = ''
    if (!value) {
      fileName.value = ''
      contentType.value = ''
      releasePreview()
      return
    }
    void loadPreview(value)
  },
  { immediate: true }
)

onBeforeUnmount(releasePreview)

async function loadPreview(id: number) {
  if (previewUrl.value) return
  const token = ++fetching
  try {
    const blob = await downloadVehicleFile(id)
    if (token !== fetching) return
    contentType.value = blob.type
    if (contentType.value.startsWith('image/')) {
      previewUrl.value = URL.createObjectURL(blob)
    }
  } catch {
    // 预览失败不阻断表单，点击「查看」仍可再试
  }
}

function releasePreview() {
  if (previewUrl.value) {
    URL.revokeObjectURL(previewUrl.value)
    previewUrl.value = ''
  }
}

async function handleUpload(options: UploadRequestOptions) {
  await doUpload(options.file as File)
}

async function doUpload(file: File) {
  lastFile.value = file
  uploading.value = true
  error.value = ''
  try {
    const result = await uploadVehicleFile(file, props.docType, props.side)
    fileName.value = result.originalName
    contentType.value = result.contentType || file.type
    releasePreview()
    if ((result.contentType || file.type || '').startsWith('image/')) {
      previewUrl.value = URL.createObjectURL(file)
    }
    emit('update:modelValue', result.id)
    emit('uploaded', result)
    ElMessage.success('已上传')
  } catch (err) {
    error.value = (err as { message?: string })?.message || '上传失败，请重试'
  } finally {
    uploading.value = false
  }
}

async function retry() {
  if (!lastFile.value) return
  await doUpload(lastFile.value)
}

function remove() {
  emit('update:modelValue', null)
  emit('cleared')
  fileName.value = ''
  contentType.value = ''
  lastFile.value = null
  error.value = ''
  releasePreview()
}

async function openView() {
  if (!props.modelValue) return
  if (previewUrl.value) {
    window.open(previewUrl.value, '_blank')
    return
  }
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
.image-upload {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.image-upload__head {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: var(--color-text-secondary);
}

.image-upload__required {
  color: var(--color-danger);
  margin-left: 2px;
}

.image-upload__name {
  max-width: 220px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--color-text-primary);
}

.image-upload__filled {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 6px 8px;
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-sm);
  background: var(--color-fill-lighter);
}

.image-upload__thumb {
  width: 72px;
  height: 54px;
  border-radius: var(--radius-sm);
  overflow: hidden;
  flex: 0 0 auto;
  cursor: zoom-in;
}

.image-upload__thumb--empty {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: var(--color-text-placeholder);
  background: var(--color-fill-light);
  cursor: default;
}

.image-upload__ops {
  display: flex;
  align-items: center;
  gap: 2px;
  flex-wrap: wrap;
}

.image-upload__inline {
  display: inline-flex;
}

.image-upload__drop :deep(.el-upload-dragger) {
  padding: 8px 10px;
  border-radius: var(--radius-sm);
  background: var(--color-fill-lighter);
}

.image-upload__drop.is-error :deep(.el-upload-dragger) {
  border-color: var(--color-danger);
}

.image-upload__drop-body {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 38px;
  line-height: 1;
  font-size: 13px;
  color: var(--color-text-secondary);
}

.image-upload__drop-body.is-loading {
  color: var(--color-primary);
}

.image-upload__drop-icon {
  font-size: 16px;
}

.image-upload__drop-text em {
  color: var(--color-primary);
  font-style: normal;
}

.image-upload__error {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--color-danger);
}

.image-upload__error-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 100%;
}
</style>
