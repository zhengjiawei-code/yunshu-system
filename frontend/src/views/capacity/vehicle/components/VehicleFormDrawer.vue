<template>
  <page-drawer v-model="visible" :title="form.id ? '编辑车辆' : '新增车辆'" :size="860">
    <div v-loading="loading" class="vehicle-form">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px" @submit.prevent>
      <div class="form-section">
        <div class="form-section__title">基础信息</div>
        <div class="form-grid">
            <el-form-item label="车牌号" prop="plateNo">
              <el-input v-model="form.plateNo" maxlength="20" placeholder="请输入车牌号" />
            </el-form-item>
            <el-form-item label="车辆类型" prop="vehicleCategory">
              <el-select v-model="form.vehicleCategory" class="w-full">
                <el-option
                  v-for="item in formOptions.categories"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="车型">
              <el-select
                v-model="form.modelId"
                clearable
                filterable
                class="w-full"
                placeholder="选择车型档案（可选）"
                @change="onModelChange"
              >
                <el-option
                  v-for="item in modelOptions"
                  :key="item.id"
                  :label="item.lengthM ? `${item.modelName}（${item.lengthM} 米）` : item.modelName"
                  :value="item.id"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="车型名称">
              <el-input v-model="form.vehicleType" maxlength="50" :disabled="!!form.modelId" placeholder="未选档案时可手填" />
            </el-form-item>
            <el-form-item label="能源类型" :required="!form.id">
              <el-select v-model="form.energyType" clearable class="w-full" placeholder="请选择">
                <el-option
                  v-for="item in formOptions.energyTypes"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="车队归属" prop="fleetOwnership">
              <el-select v-model="form.fleetOwnership" class="w-full">
                <el-option
                  v-for="item in formOptions.fleetOwnerships"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="归属部门" prop="deptId">
              <el-select v-model="form.deptId" filterable class="w-full" placeholder="请选择归属部门">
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
            <el-form-item v-if="form.usageScope === 4" label="可用机构">
              <el-select
                v-model="form.scopeDeptIds"
                multiple
                filterable
                collapse-tags
                class="w-full"
                placeholder="选择可用机构"
              >
                <el-option v-for="item in formOptions.depts" :key="item.id" :label="item.deptName" :value="item.id" />
              </el-select>
            </el-form-item>
          </div>
      </div>

      <div class="form-section">
        <div class="form-section__title">车辆参数</div>
        <div class="form-grid">
          <el-form-item label="额定重量(kg)">
            <el-input-number v-model="form.vehicleLoad" :min="0" :controls="false" class="w-full" placeholder="选填" />
          </el-form-item>
          <el-form-item label="额定体积(m³)">
            <el-input-number v-model="form.vehicleVolume" :min="0" :controls="false" class="w-full" placeholder="选填" />
          </el-form-item>
          <el-form-item label="司机">
            <el-select
              v-model="form.driverId"
              filterable
              remote
              clearable
              :remote-method="searchDrivers"
              :loading="driverLoading"
              class="w-full"
              placeholder="从司机档案中选择（仅启用）"
            >
              <el-option
                v-for="item in driverOptions"
                :key="item.id"
                :label="`${item.name}（${item.phone || '无电话'}）`"
                :value="item.id"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="司机电话">
            <el-input :model-value="selectedDriverPhone" readonly placeholder="选择司机后自动带出" />
            <div v-if="legacyDriverText" class="driver-legacy">{{ legacyDriverText }}（请重新选择司机以关联档案）</div>
          </el-form-item>
          <el-form-item label="状态">
            <el-switch v-model="form.status" active-text="启用" inactive-text="停用" />
          </el-form-item>
        </div>
      </div>

      <div class="form-section">
        <div class="form-section__title">车辆照片 <span class="subtle">车头 / 车尾 / 整车均为必传</span></div>
        <div class="doc-list">
          <ImageUpload
            v-model="form.frontPhotoFileId"
            doc-type="VEHICLE_PHOTO"
            side="FRONT"
            label="车头照片"
            required
            :file-name="fileNames.VEHICLE_PHOTO_FRONT"
            @uploaded="(vo) => handleUploaded('VEHICLE_PHOTO_FRONT', vo)"
          />
          <ImageUpload
            v-model="form.rearPhotoFileId"
            doc-type="VEHICLE_PHOTO"
            side="BACK"
            label="车尾照片"
            required
            :file-name="fileNames.VEHICLE_PHOTO_BACK"
            @uploaded="(vo) => handleUploaded('VEHICLE_PHOTO_BACK', vo)"
          />
          <ImageUpload
            v-model="form.wholePhotoFileId"
            doc-type="VEHICLE_PHOTO"
            side="FULL"
            label="整车照片"
            required
            :file-name="fileNames.VEHICLE_PHOTO_FULL"
            @uploaded="(vo) => handleUploaded('VEHICLE_PHOTO_FULL', vo)"
          />
        </div>
      </div>

      <div class="form-section">
        <div class="form-section__title">证件信息 <span class="subtle">本期 OCR 未配置，编号请手工填写（非必填）</span></div>
        <div class="doc-list">
          <ImageUpload
            v-model="form.vehicleLicenseFrontFileId"
            doc-type="VEHICLE_LICENSE"
            side="FRONT"
            label="行驶证正面"
            accept="image/jpeg,image/png,application/pdf"
            :file-name="fileNames.VEHICLE_LICENSE_FRONT"
            @uploaded="(vo) => handleUploaded('VEHICLE_LICENSE_FRONT', vo)"
          />
          <ImageUpload
            v-model="form.vehicleLicenseBackFileId"
            doc-type="VEHICLE_LICENSE"
            side="BACK"
            label="行驶证反面"
            accept="image/jpeg,image/png,application/pdf"
            :file-name="fileNames.VEHICLE_LICENSE_BACK"
            @uploaded="(vo) => handleUploaded('VEHICLE_LICENSE_BACK', vo)"
          />
          <el-form-item label="证件号(VIN)" class="doc-number">
            <el-input v-model="form.vehicleLicenseNo" maxlength="30" placeholder="选填，17 位车架号" />
          </el-form-item>

          <ImageUpload
            v-model="form.transportPermitFileId"
            doc-type="TRANSPORT_PERMIT"
            label="营运许可证"
            accept="image/jpeg,image/png,application/pdf"
            :file-name="fileNames.TRANSPORT_PERMIT"
            @uploaded="(vo) => handleUploaded('TRANSPORT_PERMIT', vo)"
          />
          <el-form-item label="许可证号" class="doc-number">
            <el-input v-model="form.transportPermitNo" maxlength="50" placeholder="选填，5-40 位汉字/字母/数字/短横线" />
          </el-form-item>
        </div>
      </div>

      <div class="form-section">
        <div class="form-section__title">备注</div>
        <el-input v-model="form.remark" type="textarea" :rows="3" maxlength="500" show-word-limit />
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
import {
  createVehicle,
  getVehicleDetail,
  getVehicleFormOptions,
  updateVehicle
} from '@/api/capacity'
import type { VehicleFileInfo, VehicleFormOptions, VehicleModelOption, VehicleSavePayload } from '@/types/capacity'
import { getTripOptions } from '@/api/transport'
import { useUserStore } from '@/stores/user'

const props = defineProps<{
  modelValue: boolean
  vehicleId?: number | null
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
const driverOptions = ref<{ id: number; name: string; phone: string }[]>([])
const driverLoading = ref(false)
const driverPhoneFallback = ref('')
const legacyDriverText = ref('')

/** 电话只读回填：优先取司机档案实时值，编辑回显时用详情里的值兜底 */
const selectedDriverPhone = computed(() => {
  if (!form.driverId) return ''
  const hit = driverOptions.value.find((item) => item.id === form.driverId)
  return hit?.phone || driverPhoneFallback.value || ''
})

async function searchDrivers(keyword?: string) {
  driverLoading.value = true
  try {
    const list = await getTripOptions('driver', keyword || undefined)
    driverOptions.value = list.map((item) => ({
      id: item.id as number,
      name: item.name || '',
      phone: item.phone || ''
    }))
  } catch {
    // 请求层已提示
  } finally {
    driverLoading.value = false
  }
}
const formOptions = ref<VehicleFormOptions>({
  categories: [],
  energyTypes: [],
  fleetOwnerships: [],
  usageScopes: [],
  models: [],
  depts: []
})
const detailModel = ref<VehicleModelOption | null>(null)
const fileNames = reactive<Record<string, string>>({})

const form = reactive({
  id: null as number | null,
  plateNo: '',
  vehicleCategory: 2,
  modelId: null as number | null,
  vehicleType: '',
  vehicleLoad: undefined as number | undefined,
  vehicleVolume: undefined as number | undefined,
  energyType: null as number | null,
  fleetOwnership: 1,
  usageScope: 1,
  scopeDeptIds: [] as number[],
  deptId: null as number | null,
  driverId: null as number | null,
  status: true,
  remark: '',
  frontPhotoFileId: null as number | null,
  rearPhotoFileId: null as number | null,
  wholePhotoFileId: null as number | null,
  vehicleLicenseFrontFileId: null as number | null,
  vehicleLicenseBackFileId: null as number | null,
  vehicleLicenseNo: '',
  transportPermitFileId: null as number | null,
  transportPermitNo: ''
})

const rules: FormRules = {
  plateNo: [{ required: true, message: '请输入车牌号', trigger: 'blur' }],
  vehicleCategory: [{ required: true, message: '请选择车辆类型', trigger: 'change' }],
  fleetOwnership: [{ required: true, message: '请选择车队归属', trigger: 'change' }],
  usageScope: [{ required: true, message: '请选择使用范围', trigger: 'change' }],
  deptId: [{ required: true, message: '请选择归属部门', trigger: 'change' }]
}

/** 清空选择时电话一并清空 */
watch(
  () => form.driverId,
  (value) => {
    if (!value) {
      driverPhoneFallback.value = ''
    } else if (legacyDriverText.value) {
      legacyDriverText.value = ''
    }
  }
)

const modelOptions = computed<VehicleModelOption[]>(() => {
  const list = [...formOptions.value.models]
  if (detailModel.value && !list.some((item) => item.id === detailModel.value?.id)) {
    list.unshift(detailModel.value)
  }
  return list
})

function resetForm() {
  form.id = null
  form.plateNo = ''
  form.vehicleCategory = 2
  form.modelId = null
  form.vehicleType = ''
  form.vehicleLoad = undefined
  form.vehicleVolume = undefined
  form.energyType = null
  form.fleetOwnership = 1
  form.usageScope = 1
  form.scopeDeptIds = []
  form.deptId = userStore.currentOrgId
  form.driverId = null
  driverOptions.value = []
  legacyDriverText.value = ''
  form.status = true
  form.remark = ''
  form.frontPhotoFileId = null
  form.rearPhotoFileId = null
  form.wholePhotoFileId = null
  form.vehicleLicenseFrontFileId = null
  form.vehicleLicenseBackFileId = null
  form.vehicleLicenseNo = ''
  form.transportPermitFileId = null
  form.transportPermitNo = ''
  Object.keys(fileNames).forEach((key) => delete fileNames[key])
  detailModel.value = null
  formRef.value?.clearValidate()
}

async function loadOptions() {
  try {
    formOptions.value = await getVehicleFormOptions()
  } catch {
    // 请求层已提示
  }
}

function fileKey(docType: string, side?: string) {
  return side ? `${docType}_${side}` : docType
}

async function loadDetail() {
  if (!props.vehicleId) return
  const detail = await getVehicleDetail(props.vehicleId)
  form.id = detail.id
  form.plateNo = detail.plateNo
  form.vehicleCategory = detail.vehicleCategory
  form.modelId = detail.modelId ?? null
  form.vehicleType = detail.vehicleType || ''
  form.vehicleLoad = detail.vehicleLoad ?? undefined
  form.vehicleVolume = detail.vehicleVolume ?? undefined
  form.energyType = detail.energyType ?? null
  form.fleetOwnership = detail.fleetOwnership
  form.usageScope = detail.usageScope
  form.scopeDeptIds = detail.scopeDeptIds || []
  form.deptId = detail.deptId
  form.driverId = detail.driverId ?? null
  legacyDriverText.value = detail.driverId || !detail.driverName
    ? ''
    : `历史司机：${detail.driverName}${detail.driverPhone ? ` / ${detail.driverPhone}` : ''}`
  driverPhoneFallback.value = detail.driverId ? detail.driverPhone || '' : ''
  if (detail.driverId && !driverOptions.value.some((item) => item.id === detail.driverId)) {
    driverOptions.value.unshift({
      id: detail.driverId,
      name: detail.driverName || '',
      phone: detail.driverPhone || ''
    })
  }
  form.status = detail.status !== false
  form.remark = detail.remark || ''
  form.frontPhotoFileId = detail.frontPhotoFileId ?? null
  form.rearPhotoFileId = detail.rearPhotoFileId ?? null
  form.wholePhotoFileId = detail.wholePhotoFileId ?? null
  form.vehicleLicenseFrontFileId = detail.vehicleLicenseFrontFileId ?? null
  form.vehicleLicenseBackFileId = detail.vehicleLicenseBackFileId ?? null
  form.vehicleLicenseNo = detail.vehicleLicenseNo || ''
  form.transportPermitFileId = detail.transportPermitFileId ?? null
  form.transportPermitNo = detail.transportPermitNo || ''
  if (detail.modelId) {
    detailModel.value = {
      id: detail.modelId,
      modelName: detail.modelName || detail.vehicleType || '原车型',
      lengthM: detail.modelLengthM
    }
  }
  ;(detail.files || []).forEach((file) => {
    fileNames[fileKey(file.docType, file.side)] = file.originalName
  })
}

function onModelChange(id: number | null) {
  if (!id) return
  const model = modelOptions.value.find((item) => item.id === id)
  if (model) form.vehicleType = model.modelName
}

function handleUploaded(key: string, file: VehicleFileInfo) {
  fileNames[key] = file.originalName
}

function validateFormat(): string | null {
  if (form.usageScope === 4 && form.scopeDeptIds.length === 0) {
    return '请选择自定义可用机构'
  }
  if (!form.id && form.energyType == null) {
    return '请选择能源类型'
  }
  const photoFilled = [form.frontPhotoFileId, form.rearPhotoFileId, form.wholePhotoFileId]
    .filter((item) => !!item).length
  if (photoFilled !== 0 && photoFilled !== 3) {
    return '车头、车尾、整车照片需三张齐全后再保存'
  }
  if (!form.id && photoFilled === 0) {
    return '请上传车头、车尾、整车三张照片'
  }
  const vin = form.vehicleLicenseNo.trim().toUpperCase()
  if (vin && !/^[A-HJ-NPR-Z0-9]{17}$/.test(vin)) {
    return 'VIN 需为 17 位字母数字（不含 I/O/Q）'
  }
  const permitNo = form.transportPermitNo.trim()
  if (permitNo && !/^[A-Za-z0-9\u4e00-\u9fa5-]{5,40}$/.test(permitNo)) {
    return '营运许可证号需为 5-40 位汉字、字母、数字或短横线'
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
  const payload: VehicleSavePayload = {
    plateNo: form.plateNo.trim(),
    vehicleCategory: form.vehicleCategory,
    modelId: form.modelId,
    vehicleType: form.vehicleType.trim() || null,
    vehicleLoad: form.vehicleLoad ?? null,
    vehicleVolume: form.vehicleVolume ?? null,
    energyType: form.energyType,
    fleetOwnership: form.fleetOwnership,
    usageScope: form.usageScope,
    scopeDeptIds: form.usageScope === 4 ? form.scopeDeptIds : [],
    deptId: form.deptId as number,
    driverId: form.driverId,
    status: form.status,
    remark: form.remark.trim() || null,
    frontPhotoFileId: form.frontPhotoFileId,
    rearPhotoFileId: form.rearPhotoFileId,
    wholePhotoFileId: form.wholePhotoFileId,
    vehicleLicenseFrontFileId: form.vehicleLicenseFrontFileId,
    vehicleLicenseBackFileId: form.vehicleLicenseBackFileId,
    vehicleLicenseNo: form.vehicleLicenseNo.trim().toUpperCase() || null,
    transportPermitFileId: form.transportPermitFileId,
    transportPermitNo: form.transportPermitNo.trim() || null
  }
  saving.value = true
  try {
    if (form.id) {
      await updateVehicle(form.id, payload)
      ElMessage.success('车辆已更新')
    } else {
      await createVehicle(payload)
      ElMessage.success('车辆已新增')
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
      await Promise.all([loadOptions(), searchDrivers()])
      if (props.vehicleId) {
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
.vehicle-form {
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

.driver-legacy {
  margin-top: 2px;
  font-size: 12px;
  color: var(--color-text-secondary);
  line-height: 1.4;
}

.doc-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.doc-number {
  margin-bottom: 0;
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
