<template>
  <page-drawer v-model="visible" :title="customerId ? '编辑客户' : '新增客户'" :size="960">
    <el-form
      ref="formRef"
      v-loading="loading"
      :model="form"
      :rules="rules"
      label-width="100px"
      @submit.prevent
    >
      <div class="section-title">基本信息</div>
      <div class="form-grid">
        <el-form-item label="客户编码">
          <el-input :model-value="customerId ? form.customerCode : '保存后自动生成'" disabled />
        </el-form-item>
        <el-form-item label="客户名称" prop="customerName">
          <el-input v-model="form.customerName" maxlength="100" placeholder="同名客户请用电话区分" />
        </el-form-item>
        <el-form-item label="客户性质" prop="customerNature">
          <el-radio-group v-model="form.customerNature">
            <el-radio :value="1">个人</el-radio>
            <el-radio :value="2">企业</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="客户类型" prop="customerType">
          <el-select v-model="form.customerType" class="full">
            <el-option v-for="item in CUSTOMER_TYPES" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="会员等级" prop="memberLevel">
          <el-select v-model="form.memberLevel" class="full">
            <el-option v-for="item in MEMBER_LEVELS" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="公司名称" prop="companyName">
          <el-input
            v-model="form.companyName"
            maxlength="128"
            :disabled="form.customerNature !== 2"
            :placeholder="form.customerNature === 2 ? '企业客户必填' : '个人客户不填'"
          />
        </el-form-item>
        <el-form-item label="所属组织" prop="deptId">
          <el-select v-model="form.deptId" class="full" placeholder="默认当前机构">
            <el-option v-for="item in deptOptions" :key="item.id" :label="item.label" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="客户电话" prop="contactPhone">
          <el-input v-model="form.contactPhone" maxlength="20" placeholder="全系统唯一，同名客户靠它区分" />
        </el-form-item>
        <el-form-item label="客户联系人" prop="contactName">
          <el-input
            v-model="form.contactName"
            maxlength="50"
            :placeholder="form.customerNature === 1 ? '默认同客户名称' : '企业客户必填'"
          />
        </el-form-item>
        <el-form-item label="客户邮箱">
          <el-input v-model="form.email" maxlength="100" />
        </el-form-item>
        <el-form-item label="客户地址" class="span2">
          <el-input v-model="form.address" maxlength="200" />
        </el-form-item>
        <el-form-item label="使用范围" prop="useScope">
          <el-radio-group v-model="form.useScope">
            <el-radio :value="1">全部</el-radio>
            <el-radio :value="2">本机构</el-radio>
            <el-radio :value="3">本机构及下级</el-radio>
            <el-radio :value="4">指定机构</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="form.useScope === 4" label="指定机构" class="span2" prop="useDeptIds">
          <el-select v-model="form.useDeptIds" multiple filterable class="full" placeholder="请选择可用机构">
            <el-option v-for="item in deptOptions" :key="item.id" :label="item.label" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="授信金额">
          <el-input-number
            v-model="form.creditLimit"
            :min="0"
            :precision="2"
            :controls="false"
            class="full"
            placeholder="0 或空表示不限"
          />
          <div class="form-hint">0 或空表示不受限；未结算现付+回付+月结超过授信金额时禁止开单</div>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" maxlength="500" />
        </el-form-item>
      </div>

      <div class="section-title">
        发货人
        <el-button link type="primary" @click="addSender">新增发货人</el-button>
      </div>
      <el-table :data="form.senders" border size="small">
        <el-table-column label="发货人" min-width="150">
          <template #default="{ row }">
            <el-input v-model="row.senderName" maxlength="50" placeholder="必填" />
          </template>
        </el-table-column>
        <el-table-column label="发货电话" min-width="160">
          <template #default="{ row }">
            <el-input v-model="row.senderPhone" maxlength="20" placeholder="必填" />
          </template>
        </el-table-column>
        <el-table-column label="默认" width="80" align="center">
          <template #default="{ $index }">
            <el-radio v-model="defaultSenderIndex" :value="$index" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80" align="center">
          <template #default="{ $index }">
            <el-button link type="danger" :disabled="form.senders.length <= 1" @click="removeSender($index)">
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="section-title">
        业务员与线路
        <el-button link type="primary" @click="addSalespersonBinding">新增绑定</el-button>
      </div>
      <el-table :data="form.salespersons" border size="small">
        <el-table-column label="业务员" min-width="180">
          <template #default="{ row }">
            <el-select v-model="row.salespersonId" filterable placeholder="请选择" class="full">
              <el-option
                v-for="item in salespersonOptions"
                :key="item.id"
                :label="`${item.salespersonName}${item.phone ? ' / ' + item.phone : ''}`"
                :value="item.id"
              />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="线路" min-width="220">
          <template #default="{ row }">
            <el-select v-model="row.routeKey" filterable placeholder="不选=不限线路" class="full">
              <el-option label="不限线路" value="0:0" />
              <el-option
                v-for="item in routeOptions"
                :key="`${item.routeScope}:${item.routeId}`"
                :label="`${item.routeScope === 1 ? '短驳/干线' : '外转/直达'} · ${item.routeName}`"
                :value="`${item.routeScope}:${item.routeId}`"
              />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80" align="center">
          <template #default="{ $index }">
            <el-button link type="danger" @click="form.salespersons.splice($index, 1)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="form-hint">同一客户同一线路只允许一个启用业务员；不选线路表示不受线路限制。</div>

      <div class="section-title">月结授权与签约</div>
      <div class="form-grid">
        <el-form-item label="允许月结">
          <el-switch v-model="form.monthlyAllowed" :active-value="1" :inactive-value="0" />
        </el-form-item>
        <el-form-item label="月结账期">
          <el-select v-model="form.monthlyPeriod" class="full" clearable :disabled="!form.monthlyAllowed">
            <el-option v-for="item in MONTHLY_PERIODS" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="是否签约">
          <el-switch v-model="form.signed" :active-value="1" :inactive-value="0" />
        </el-form-item>
        <el-form-item label="签约时间">
          <el-date-picker
            v-model="form.signTime"
            type="date"
            value-format="YYYY-MM-DD"
            class="full"
            :disabled="!form.signed"
          />
        </el-form-item>
        <el-form-item label="有效期起">
          <el-date-picker
            v-model="form.contractValidFrom"
            type="date"
            value-format="YYYY-MM-DD"
            class="full"
            :disabled="!form.signed"
          />
        </el-form-item>
        <el-form-item label="有效期止">
          <el-date-picker
            v-model="form.contractValidTo"
            type="date"
            value-format="YYYY-MM-DD"
            class="full"
            :disabled="!form.signed"
          />
        </el-form-item>
      </div>

      <div class="section-title">
        月结合同
        <el-upload
          v-if="customerId"
          :show-file-list="false"
          :before-upload="beforeContractUpload"
          :http-request="handleContractUpload"
        >
          <el-button size="small">上传合同</el-button>
        </el-upload>
        <span v-else class="form-hint">保存客户后可上传合同</span>
      </div>
      <el-table v-if="customerId" :data="form.contracts" border size="small" empty-text="暂无合同">
        <el-table-column prop="originalName" label="文件名" min-width="240" />
        <el-table-column label="大小" width="100">
          <template #default="{ row }">{{ fileSizeText(row.fileSize) }}</template>
        </el-table-column>
        <el-table-column prop="createTime" label="上传时间" width="170" />
        <el-table-column label="操作" width="140" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click="viewContract(row)">查看</el-button>
            <el-button link type="danger" @click="removeContract(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-form>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
    </template>
  </page-drawer>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules, type UploadRequestOptions } from 'element-plus'
import PageDrawer from '@/components/base/PageDrawer.vue'
import { useUserStore } from '@/stores/user'
import {
  createCustomer,
  deleteCustomerContract,
  downloadCustomerContract,
  getCustomerDetail,
  getRouteOptions,
  updateCustomer,
  uploadCustomerContract
} from '@/api/customer'
import { getSalespersonOptions } from '@/api/salesperson'
import { getManageScope } from '@/api/system/dept'
import type { ManageScopeNode } from '@/types/dept'
import type {
  CustomerRecord,
  CustomerSender,
  CustomerSalespersonBinding,
  CustomerSavePayload,
  RouteOption,
  SalespersonRecord
} from '@/types/customer'

const CUSTOMER_TYPES = [
  { label: '散户', value: 1 },
  { label: '三方', value: 2 },
  { label: '厂家', value: 3 },
  { label: '项目客户', value: 4 }
]
const MEMBER_LEVELS = [
  { label: '非会员', value: 0 },
  { label: '普通会员', value: 1 },
  { label: 'VIP会员', value: 2 },
  { label: 'SVIP会员', value: 3 }
]
const MONTHLY_PERIODS = [
  { label: '一月一结', value: 1 },
  { label: '一月两结', value: 2 },
  { label: '二月一结', value: 3 },
  { label: '三月一结', value: 4 },
  { label: '四月一结', value: 5 }
]

const props = defineProps<{
  modelValue: boolean
  customerId?: number | null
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

const deptOptions = ref<{ id: number; label: string }[]>([])
const salespersonOptions = ref<SalespersonRecord[]>([])
const routeOptions = ref<RouteOption[]>([])
const loading = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const defaultSenderIndex = ref(0)

type SalespersonBindingRow = CustomerSalespersonBinding & { routeKey: string }

interface FormState extends Omit<CustomerSavePayload, 'salespersons'> {
  customerCode: string
  contracts: CustomerRecord['contracts']
  salespersons: SalespersonBindingRow[]
}

function emptyForm(): FormState {
  return {
    customerCode: '',
    customerName: '',
    customerNature: 1,
    customerType: 1,
    memberLevel: 0,
    companyName: '',
    deptId: userStore.currentOrgId || undefined,
    useScope: 3,
    useDeptIds: [],
    creditLimit: undefined,
    email: '',
    contactName: '',
    contactPhone: '',
    address: '',
    senders: [{ senderName: '', senderPhone: '', isDefault: 1 }],
    monthlyAllowed: 0,
    monthlyPeriod: undefined,
    signed: 0,
    signTime: undefined,
    contractValidFrom: undefined,
    contractValidTo: undefined,
    salespersons: [],
    status: 1,
    remark: '',
    contracts: []
  }
}

const form = reactive<FormState>(emptyForm())

const rules: FormRules = {
  customerName: [{ required: true, message: '请输入客户名称', trigger: 'blur' }],
  customerNature: [{ required: true, message: '请选择客户性质', trigger: 'change' }],
  customerType: [{ required: true, message: '请选择客户类型', trigger: 'change' }],
  memberLevel: [{ required: true, message: '请选择会员等级', trigger: 'change' }],
  contactPhone: [{ required: true, message: '请输入客户电话', trigger: 'blur' }],
  useScope: [{ required: true, message: '请选择使用范围', trigger: 'change' }]
}

function fileSizeText(size?: number) {
  if (!size) return '—'
  if (size < 1024) return `${size}B`
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)}KB`
  return `${(size / 1024 / 1024).toFixed(1)}MB`
}

function flatten(nodes: ManageScopeNode[], prefix = ''): { id: number; label: string }[] {
  const result: { id: number; label: string }[] = []
  for (const node of nodes) {
    result.push({ id: node.id, label: prefix + node.deptName })
    if (node.children?.length) {
      result.push(...flatten(node.children, prefix + '　'))
    }
  }
  return result
}

function resetForm() {
  Object.assign(form, emptyForm())
  defaultSenderIndex.value = 0
  formRef.value?.clearValidate()
}

async function loadOptions() {
  try {
    const [scope, salespersons, routes] = await Promise.all([
      getManageScope(),
      getSalespersonOptions(),
      getRouteOptions()
    ])
    deptOptions.value = flatten(scope.tree || [])
    salespersonOptions.value = salespersons
    routeOptions.value = routes
  } catch {
    // 下拉数据失败不阻断表单
  }
}

async function loadDetail(id: number) {
  const detail = await getCustomerDetail(id)
  Object.assign(form, {
    customerCode: detail.customerCode,
    customerName: detail.customerName,
    customerNature: detail.customerNature,
    customerType: detail.customerType,
    memberLevel: detail.memberLevel,
    companyName: detail.companyName || '',
    deptId: detail.deptId,
    useScope: detail.useScope,
    useDeptIds: detail.useDeptIds || [],
    creditLimit: detail.creditLimit,
    email: detail.email || '',
    contactName: detail.contactName || '',
    contactPhone: detail.contactPhone,
    address: detail.address || '',
    senders: (detail.senders || []).map((item) => ({
      senderName: item.senderName,
      senderPhone: item.senderPhone,
      isDefault: item.isDefault
    })) as CustomerSender[],
    monthlyAllowed: detail.monthlyAllowed,
    monthlyPeriod: detail.monthlyPeriod,
    signed: detail.signed,
    signTime: detail.signTime,
    contractValidFrom: detail.contractValidFrom,
    contractValidTo: detail.contractValidTo,
    salespersons: (detail.salespersons || []).map((item) => ({
      ...item,
      routeKey: item.routeScope && item.routeId ? `${item.routeScope}:${item.routeId}` : '0:0'
    })),
    status: detail.status,
    remark: detail.remark || '',
    contracts: detail.contracts || []
  })
  defaultSenderIndex.value = Math.max(0, form.senders.findIndex((item) => item.isDefault === 1))
}

function addSender() {
  form.senders.push({ senderName: '', senderPhone: '', isDefault: 0 })
}

function removeSender(index: number) {
  if (form.senders.length <= 1) return
  form.senders.splice(index, 1)
  if (defaultSenderIndex.value >= form.senders.length) defaultSenderIndex.value = 0
}

function addSalespersonBinding() {
  form.salespersons.push({ salespersonId: 0, routeKey: '0:0' })
}

function buildPayload(): CustomerSavePayload {
  const validSenders = form.senders.filter((item) => item.senderName.trim() && item.senderPhone.trim())
  const defaultSender = validSenders.includes(form.senders[defaultSenderIndex.value])
    ? form.senders[defaultSenderIndex.value]
    : validSenders[0]
  const senders = validSenders.map((item, index) => ({
    senderName: item.senderName.trim(),
    senderPhone: item.senderPhone.trim(),
    isDefault: item === defaultSender ? 1 : 0,
    sortOrder: index
  }))
  const salespersons = form.salespersons
    .filter((item) => item.salespersonId)
    .map((item, index) => {
      const key = item.routeKey || '0:0'
      const [scope, routeId] = key.split(':').map(Number)
      return {
        salespersonId: item.salespersonId,
        routeScope: scope === 0 ? null : scope,
        routeId: scope === 0 ? null : routeId,
        sortOrder: index
      }
    })
  return {
    customerName: form.customerName.trim(),
    customerNature: form.customerNature,
    customerType: form.customerType,
    memberLevel: form.memberLevel,
    companyName: form.customerNature === 2 ? form.companyName?.trim() : undefined,
    deptId: form.deptId,
    useScope: form.useScope,
    useDeptIds: form.useScope === 4 ? form.useDeptIds : [],
    creditLimit: form.creditLimit,
    email: form.email?.trim() || undefined,
    contactName: form.contactName?.trim() || undefined,
    contactPhone: form.contactPhone.trim(),
    address: form.address?.trim() || undefined,
    senders,
    monthlyAllowed: form.monthlyAllowed,
    monthlyPeriod: form.monthlyAllowed ? form.monthlyPeriod : undefined,
    signed: form.signed,
    signTime: form.signed ? form.signTime : undefined,
    contractValidFrom: form.signed ? form.contractValidFrom : undefined,
    contractValidTo: form.signed ? form.contractValidTo : undefined,
    salespersons,
    status: form.status,
    remark: form.remark?.trim() || undefined
  }
}

async function submit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  if (!form.senders.some((item) => item.senderName.trim() && item.senderPhone.trim())) {
    ElMessage.warning('请至少维护一个发货人（姓名和电话必填）')
    return
  }
  if (form.customerNature === 2 && !form.companyName?.trim()) {
    ElMessage.warning('企业客户必须填写公司名称')
    return
  }
  if (form.monthlyAllowed && !form.monthlyPeriod) {
    ElMessage.warning('允许月结时必须选择月结账期')
    return
  }
  if (form.signed && !form.signTime) {
    ElMessage.warning('已签约时必须填写签约时间')
    return
  }
  if (
    form.signed &&
    form.contractValidFrom &&
    form.contractValidTo &&
    form.contractValidFrom > form.contractValidTo
  ) {
    ElMessage.warning('合同有效期起不能晚于有效期止')
    return
  }
  submitting.value = true
  try {
    const payload = buildPayload()
    if (props.customerId) {
      await updateCustomer(props.customerId, payload)
      ElMessage.success('保存成功')
    } else {
      await createCustomer(payload)
      ElMessage.success('新增成功')
    }
    visible.value = false
    emit('done')
  } catch (error) {
    ElMessage.error((error as { message?: string })?.message || '保存失败')
  } finally {
    submitting.value = false
  }
}

function beforeContractUpload(file: File) {
  const allowed = ['image/jpeg', 'image/png', 'application/pdf']
  if (!allowed.includes(file.type)) {
    ElMessage.warning('合同仅支持 jpg / png / pdf')
    return false
  }
  if (file.size > 10 * 1024 * 1024) {
    ElMessage.warning('合同不能超过 10MB')
    return false
  }
  return true
}

async function handleContractUpload(options: UploadRequestOptions) {
  if (!props.customerId) return
  try {
    await uploadCustomerContract(props.customerId, options.file)
    ElMessage.success('合同上传成功')
    const detail = await getCustomerDetail(props.customerId)
    form.contracts = detail.contracts || []
  } catch (error) {
    ElMessage.error((error as { message?: string })?.message || '合同上传失败')
  }
}

async function viewContract(row: { id: number }) {
  try {
    const blob = await downloadCustomerContract(row.id)
    const url = URL.createObjectURL(blob)
    window.open(url, '_blank')
    window.setTimeout(() => URL.revokeObjectURL(url), 60_000)
  } catch (error) {
    ElMessage.error((error as { message?: string })?.message || '合同打开失败')
  }
}

async function removeContract(row: { id: number }) {
  try {
    await ElMessageBox.confirm('确定删除该合同附件吗？', '删除确认', { type: 'warning' })
    await deleteCustomerContract(row.id)
    if (props.customerId) {
      const detail = await getCustomerDetail(props.customerId)
      form.contracts = detail.contracts || []
    }
    ElMessage.success('已删除')
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error((error as { message?: string })?.message || '删除失败')
    }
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
      if (props.customerId) {
        await loadDetail(props.customerId)
      }
    } catch (error) {
      ElMessage.error((error as { message?: string })?.message || '客户详情加载失败')
    } finally {
      loading.value = false
    }
  }
)
</script>

<style scoped>
.section-title {
  display: flex;
  align-items: center;
  gap: 12px;
  margin: 18px 0 10px;
  padding-left: 8px;
  border-left: 3px solid var(--color-primary);
  font-weight: 600;
}
.form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  column-gap: 16px;
}
.form-grid .span2 {
  grid-column: span 2;
}
.full {
  width: 100%;
}
.form-hint {
  margin: 2px 0 8px;
  color: var(--color-text-placeholder);
  font-size: var(--font-size-extra-small);
  line-height: 1.5;
}
</style>
