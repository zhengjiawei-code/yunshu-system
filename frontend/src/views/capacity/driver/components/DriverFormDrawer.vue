<template>
  <page-drawer v-model="visible" :title="form.id ? '编辑司机' : '新增司机'" :size="860">
    <div v-loading="loading" class="driver-form">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px" @submit.prevent>
        <div class="form-section">
          <div class="form-section__title">基础信息</div>
          <div class="form-grid">
            <el-form-item label="司机姓名" prop="driverName">
              <el-input v-model="form.driverName" maxlength="50" placeholder="请输入司机姓名" />
            </el-form-item>
            <el-form-item label="电话" prop="driverPhone">
              <el-input v-model="form.driverPhone" maxlength="20" placeholder="请输入电话" />
            </el-form-item>
            <el-form-item label="所属机构" prop="deptId">
              <el-select v-model="form.deptId" filterable class="w-full" placeholder="请选择所属机构">
                <el-option v-for="item in formOptions.depts" :key="item.id" :label="item.deptName" :value="item.id" />
              </el-select>
            </el-form-item>
            <el-form-item label="使用范围" prop="usageScope">
              <el-select v-model="form.usageScope" class="w-full">
                <el-option
                  v-for="item in formOptions.usageScopes"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
            </el-form-item>
            <el-form-item v-if="form.usageScope === 4" label="指定机构">
              <el-select
                v-model="form.scopeDeptIds"
                multiple
                filterable
                collapse-tags
                collapse-tags-tooltip
                class="w-full"
                placeholder="选择可用机构"
              >
                <el-option v-for="item in formOptions.depts" :key="item.id" :label="item.deptName" :value="item.id" />
              </el-select>
            </el-form-item>
            <el-form-item label="准驾车型">
              <el-select v-model="form.vehicleClass" clearable class="w-full" placeholder="请选择准驾车型">
                <el-option v-for="item in vehicleClassOptions" :key="item" :label="item" :value="item" />
              </el-select>
            </el-form-item>
            <el-form-item label="证件有效期">
              <el-date-picker
                v-model="form.licenseExpiryDate"
                type="date"
                value-format="YYYY-MM-DD"
                class="w-full"
                placeholder="选择驾驶证有效期至"
              />
            </el-form-item>
            <el-form-item label="状态">
              <el-switch v-model="form.status" active-text="启用" inactive-text="停用" />
            </el-form-item>
          </div>
        </div>

        <div class="form-section">
          <div class="form-section__title">证件照片 <span class="subtle">四张照片均为必传</span></div>
          <div class="form-grid">
            <el-form-item label="身份证号">
              <el-input v-model="form.idCardNo" maxlength="18" placeholder="选填，18 位身份证号" />
            </el-form-item>
            <div></div>
            <ImageUpload
              v-model="form.idCardFrontFileId"
              doc-type="DRIVER_ID_CARD"
              side="FRONT"
              label="身份证正面"
              required
              :file-name="fileNames.DRIVER_ID_CARD_FRONT"
              @uploaded="(vo) => handleUploaded('DRIVER_ID_CARD_FRONT', vo)"
            />
            <ImageUpload
              v-model="form.idCardBackFileId"
              doc-type="DRIVER_ID_CARD"
              side="BACK"
              label="身份证反面"
              required
              :file-name="fileNames.DRIVER_ID_CARD_BACK"
              @uploaded="(vo) => handleUploaded('DRIVER_ID_CARD_BACK', vo)"
            />
            <ImageUpload
              v-model="form.licenseFrontFileId"
              doc-type="DRIVER_LICENSE"
              side="FRONT"
              label="驾驶证正面"
              required
              :file-name="fileNames.DRIVER_LICENSE_FRONT"
              @uploaded="(vo) => handleUploaded('DRIVER_LICENSE_FRONT', vo)"
            />
            <ImageUpload
              v-model="form.licenseBackFileId"
              doc-type="DRIVER_LICENSE"
              side="BACK"
              label="驾驶证反面"
              required
              :file-name="fileNames.DRIVER_LICENSE_BACK"
              @uploaded="(vo) => handleUploaded('DRIVER_LICENSE_BACK', vo)"
            />
          </div>
        </div>
      </el-form>
    </div>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </page-drawer>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import PageDrawer from '@/components/base/PageDrawer.vue'
import ImageUpload from '@/components/base/ImageUpload.vue'
import { createDriver, getDriverDetail, getDriverFormOptions, updateDriver } from '@/api/capacity'
import type { DriverFormOptions, DriverSavePayload, VehicleFileInfo } from '@/types/capacity'
import { VEHICLE_CLASS_OPTIONS } from '@/utils/capacityDict'
import { useUserStore } from '@/stores/user'

const props = defineProps<{
  modelValue: boolean
  driverId?: number | null
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  done: []
}>()

const userStore = useUserStore()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value)
})

const formRef = ref<FormInstance>()
const loading = ref(false)
const saving = ref(false)
const formOptions = ref<DriverFormOptions>({
  usageScopes: [],
  vehicleClasses: [],
  depts: []
})
const fileNames = reactive<Record<string, string>>({})

const form = reactive({
  id: null as number | null,
  driverName: '',
  driverPhone: '',
  deptId: null as number | null,
  usageScope: 3,
  scopeDeptIds: [] as number[],
  idCardNo: '',
  licenseExpiryDate: null as string | null,
  vehicleClass: null as string | null,
  status: true,
  idCardFrontFileId: null as number | null,
  idCardBackFileId: null as number | null,
  licenseFrontFileId: null as number | null,
  licenseBackFileId: null as number | null
})

const vehicleClassOptions = computed(() =>
  formOptions.value.vehicleClasses?.length ? formOptions.value.vehicleClasses : VEHICLE_CLASS_OPTIONS
)

const rules: FormRules = {
  driverName: [{ required: true, message: '请输入司机姓名', trigger: 'blur' }],
  driverPhone: [{ required: true, message: '请输入电话', trigger: 'blur' }],
  deptId: [{ required: true, message: '请选择所属机构', trigger: 'change' }],
  usageScope: [{ required: true, message: '请选择使用范围', trigger: 'change' }]
}

function resetForm() {
  form.id = null
  form.driverName = ''
  form.driverPhone = ''
  form.deptId = userStore.currentOrgId
  form.usageScope = 3
  form.scopeDeptIds = []
  form.idCardNo = ''
  form.licenseExpiryDate = null
  form.vehicleClass = null
  form.status = true
  form.idCardFrontFileId = null
  form.idCardBackFileId = null
  form.licenseFrontFileId = null
  form.licenseBackFileId = null
  Object.keys(fileNames).forEach((key) => delete fileNames[key])
  formRef.value?.clearValidate()
}

async function loadOptions() {
  try {
    formOptions.value = await getDriverFormOptions()
  } catch {
    // 请求层已提示
  }
}

function fileKey(docType: string, side?: string) {
  return side ? `${docType}_${side}` : docType
}

async function loadDetail() {
  if (!props.driverId) return
  const detail = await getDriverDetail(props.driverId)
  form.id = detail.id
  form.driverName = detail.driverName
  form.driverPhone = detail.driverPhone
  form.deptId = detail.deptId
  form.usageScope = detail.usageScope
  form.scopeDeptIds = detail.scopeDeptIds || []
  form.idCardNo = detail.idCardNo || ''
  form.licenseExpiryDate = detail.licenseExpiryDate || null
  form.vehicleClass = detail.vehicleClass || null
  form.status = detail.status !== false
  form.idCardFrontFileId = detail.idCardFrontFileId ?? null
  form.idCardBackFileId = detail.idCardBackFileId ?? null
  form.licenseFrontFileId = detail.licenseFrontFileId ?? null
  form.licenseBackFileId = detail.licenseBackFileId ?? null
  ;(detail.files || []).forEach((file) => {
    fileNames[fileKey(file.docType, file.side)] = file.originalName
  })
}

function handleUploaded(key: string, file: VehicleFileInfo) {
  fileNames[key] = file.originalName
}

function validateFormat(): string | null {
  if (form.usageScope === 4 && form.scopeDeptIds.length === 0) {
    return '请选择指定机构'
  }
  if (form.idCardNo && !/^\d{17}[\dXx]$/.test(form.idCardNo.trim())) {
    return '身份证号需为 18 位，最后一位可为 X'
  }
  const photoFilled = [
    form.idCardFrontFileId,
    form.idCardBackFileId,
    form.licenseFrontFileId,
    form.licenseBackFileId
  ].filter((item) => !!item).length
  if (photoFilled !== 0 && photoFilled !== 4) {
    return '身份证正反面、驾驶证正反面需四张齐全后再保存'
  }
  if (!form.id && photoFilled === 0) {
    return '请上传身份证正反面与驾驶证正反面共四张照片'
  }
  return null
}

async function submit() {
  if (!formRef.value) return
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  const error = validateFormat()
  if (error) {
    ElMessage.warning(error)
    return
  }
  const payload: DriverSavePayload = {
    driverName: form.driverName.trim(),
    driverPhone: form.driverPhone.trim(),
    deptId: form.deptId as number,
    usageScope: form.usageScope,
    scopeDeptIds: form.usageScope === 4 ? form.scopeDeptIds : [],
    idCardNo: form.idCardNo.trim().toUpperCase() || null,
    licenseExpiryDate: form.licenseExpiryDate || null,
    vehicleClass: form.vehicleClass || null,
    status: form.status,
    idCardFrontFileId: form.idCardFrontFileId,
    idCardBackFileId: form.idCardBackFileId,
    licenseFrontFileId: form.licenseFrontFileId,
    licenseBackFileId: form.licenseBackFileId
  }
  saving.value = true
  try {
    if (form.id) {
      await updateDriver(form.id, payload)
      ElMessage.success('司机已更新')
    } else {
      await createDriver(payload)
      ElMessage.success('司机已新增')
    }
    visible.value = false
    emit('done')
  } catch {
    // 请求层已提示
  } finally {
    saving.value = false
  }
}

watch(
  () => props.modelValue,
  async (open) => {
    if (!open) return
    loading.value = true
    resetForm()
    try {
      await loadOptions()
      if (props.driverId) {
        await loadDetail()
      }
    } catch {
      // 请求层已提示
    } finally {
      loading.value = false
    }
  }
)
</script>

<style scoped>
.driver-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.form-section {
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-md);
  padding: 14px 16px;
}

.form-section__title {
  font-weight: 600;
  margin-bottom: 12px;
  color: var(--color-text-primary);
}

.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 2px 16px;
}

.w-full {
  width: 100%;
}

.subtle {
  font-size: 12px;
  font-weight: 400;
  color: var(--color-text-secondary);
  margin-left: 8px;
}
</style>
