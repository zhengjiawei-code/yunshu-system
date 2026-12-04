<template>
  <div class="page-container customer-profile">
    <div class="profile-toolbar">
      <div>
        <h2>{{ isEdit ? '编辑客户' : '新增客户' }}</h2>
        <p>
          {{ isEdit ? '修改客户基础信息、签约信息与月结授权' : '录入客户基础信息、签约信息与月结授权；保存后返回客户档案' }}
        </p>
      </div>
      <el-button link :icon="ArrowLeft" @click="goBack">返回列表</el-button>
    </div>

    <div class="detail-layout">
      <aside class="sec-nav">
        <div class="sec-nav-head">档案分区</div>
        <button
          v-for="item in sections"
          :key="item.id"
          class="sec-nav-item"
          :class="{ 'is-active': activeSection === item.id }"
          @click="scrollTo(item.id)"
        >
          <span class="sec-num">{{ item.num }}</span>
          <span class="sec-text">
            <b>{{ item.label }}</b>
            <small>{{ item.desc }}</small>
          </span>
        </button>
      </aside>

      <div ref="scrollRef" class="detail-body" @scroll="handleScroll">
        <el-form
          ref="formRef"
          v-loading="loading"
          :model="form"
          :rules="rules"
          label-width="110px"
          @submit.prevent
        >
          <!-- 基础信息 -->
          <section id="section-basic" class="panel section-anchor">
            <div class="panel-head">
              <div>
                <h3>基础信息</h3>
                <p>客户主体身份、联系方式、使用范围、发货人与业务员绑定关系。</p>
              </div>
            </div>

            <div class="card">
              <div class="card-head">
                <div class="card-title"><span class="title-mark"></span><h4>主体信息</h4></div>
                <div class="card-status">
                  <span class="card-status-label">客户状态</span>
                  <el-switch
                    v-model="form.status"
                    :active-value="1"
                    :inactive-value="0"
                    active-text="启用"
                    inactive-text="停用"
                  />
                </div>
              </div>
              <div class="card-body">
                <div class="form-grid">
                  <el-form-item label="客户编码">
                    <el-input :model-value="isEdit ? form.customerCode : '保存后自动生成'" disabled />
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
                  <el-form-item label="客户联系人" prop="contactName">
                    <el-input
                      v-model="form.contactName"
                      maxlength="50"
                      :placeholder="form.customerNature === 1 ? '默认同客户名称' : '企业客户必填'"
                    />
                  </el-form-item>
                  <el-form-item label="客户电话" prop="contactPhone">
                    <el-input v-model="form.contactPhone" maxlength="20" placeholder="全系统唯一，同名客户靠它区分" />
                  </el-form-item>
                  <el-form-item label="客户邮箱">
                    <el-input v-model="form.email" maxlength="100" />
                  </el-form-item>
                  <el-form-item label="使用范围" prop="useScope">
                    <el-select v-model="form.useScope" class="full">
                      <el-option label="全部" :value="1" />
                      <el-option label="本机构" :value="2" />
                      <el-option label="本机构及下级" :value="3" />
                      <el-option label="指定机构" :value="4" />
                    </el-select>
                  </el-form-item>
                  <el-form-item label="客户地址" class="span3">
                    <el-input v-model="form.address" maxlength="200" />
                  </el-form-item>
                  <el-form-item v-if="form.useScope === 4" label="指定机构" prop="useDeptIds" class="span3">
                    <el-select v-model="form.useDeptIds" multiple filterable class="full" placeholder="请选择可用机构">
                      <el-option v-for="item in deptOptions" :key="item.id" :label="item.label" :value="item.id" />
                    </el-select>
                  </el-form-item>
                </div>
              </div>
            </div>

            <div class="split-row cols-1-1 people-row">
            <div class="card">
              <div class="card-head">
                <div class="card-title">
                  <span class="title-mark"></span><h4>发货人</h4>
                  <span class="count-badge">{{ form.senders.length }}</span>
                </div>
                <el-button class="btn-ghost" size="small" @click="addSender">新增发货人</el-button>
              </div>
              <div class="card-body">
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
                <div class="form-hint">至少维护一个发货人；默认发货人用于开单时自动带出。</div>
              </div>
            </div>

            <div class="card">
              <div class="card-head">
                <div class="card-title">
                  <span class="title-mark"></span><h4>业务员绑定</h4>
                  <span class="count-badge">{{ form.salespersons.length }}</span>
                </div>
                <el-button class="btn-ghost" size="small" @click="addSalespersonBinding">新增绑定</el-button>
              </div>
              <div class="card-body">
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
              </div>
            </div>
            </div>

            <div class="card">
              <div class="card-head">
                <div class="card-title"><span class="title-mark"></span><h4>备注</h4></div>
              </div>
              <div class="card-body">
                <el-form-item label="备注" label-width="72px">
                  <el-input v-model="form.remark" type="textarea" :rows="3" maxlength="500" show-word-limit />
                </el-form-item>
              </div>
            </div>
          </section>

          <!-- 签约信息 -->
          <section id="section-sign" class="panel section-anchor">
            <div class="panel-head">
              <div>
                <h3>签约信息</h3>
                <p>合同签约状态、签约时间、合同有效期与合同附件。</p>
              </div>
            </div>

            <div class="card">
              <div class="card-head">
                <div class="card-title"><span class="title-mark"></span><h4>合同签约</h4></div>
              </div>
              <div class="card-body">
                <div class="form-grid">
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
              </div>
            </div>

            <div class="card">
              <div class="card-head">
                <div class="card-title">
                  <span class="title-mark"></span><h4>合同附件</h4>
                  <span class="count-badge">{{ isEdit ? form.contracts?.length || 0 : pendingContracts.length }}</span>
                </div>
                <el-upload
                  v-if="isEdit"
                  accept=".jpg,.jpeg,.png,.pdf"
                  :show-file-list="false"
                  :before-upload="beforeContractUpload"
                  :http-request="handleContractUpload"
                >
                  <el-button size="small">上传合同</el-button>
                </el-upload>
                <el-upload
                  v-else
                  accept=".jpg,.jpeg,.png,.pdf"
                  :auto-upload="false"
                  :show-file-list="false"
                  :on-change="handlePendingContractChange"
                >
                  <el-button size="small">上传合同</el-button>
                </el-upload>
              </div>
              <div class="card-body">
                <el-table v-if="isEdit" :data="form.contracts" border size="small" empty-text="暂无合同">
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
                <el-table v-else :data="pendingContracts" border size="small" empty-text="暂未选择合同，保存时将一并上传">
                  <el-table-column label="文件名" min-width="240">
                    <template #default="{ row }">{{ row.name }}</template>
                  </el-table-column>
                  <el-table-column label="大小" width="100">
                    <template #default="{ row }">{{ fileSizeText(row.size) }}</template>
                  </el-table-column>
                  <el-table-column label="操作" width="100" align="center">
                    <template #default="{ $index }">
                      <el-button link type="danger" @click="pendingContracts.splice($index, 1)">移除</el-button>
                    </template>
                  </el-table-column>
                </el-table>
              </div>
            </div>
          </section>

          <!-- 客户授权 -->
          <section id="section-auth" class="panel section-anchor">
            <div class="panel-head">
              <div>
                <h3>客户授权</h3>
                <p>月结授权与授信额度；当前客户授权仅月结授权一项。</p>
              </div>
            </div>

            <div class="card">
              <div class="card-head">
                <div class="card-title"><span class="title-mark"></span><h4>月结授权</h4></div>
              </div>
              <div class="card-body">
                <div class="form-grid">
                  <el-form-item label="允许月结">
                    <el-switch v-model="form.monthlyAllowed" :active-value="1" :inactive-value="0" />
                  </el-form-item>
                  <el-form-item label="月结账期">
                    <el-select v-model="form.monthlyPeriod" class="full" clearable :disabled="!form.monthlyAllowed">
                      <el-option v-for="item in MONTHLY_PERIODS" :key="item.value" :label="item.label" :value="item.value" />
                    </el-select>
                  </el-form-item>
                  <el-form-item label="授信额度">
                    <el-input-number
                      v-model="form.creditLimit"
                      :min="0"
                      :precision="2"
                      :controls="false"
                      class="full"
                      placeholder="0 或空表示不限"
                    />
                    <div class="form-hint">来源字段：creditLimit；0 或空表示不受限</div>
                  </el-form-item>
                </div>
              </div>
            </div>

            <div class="metric-grid">
              <div class="metric-card">
                <div class="metric-label">授信额度</div>
                <div class="metric-value mono">{{ moneyText(form.creditLimit) === '—' ? '不限' : moneyText(form.creditLimit) }}</div>
                <div class="metric-note">来源字段：creditLimit</div>
              </div>
              <div class="metric-card">
                <div class="metric-label">已用额度</div>
                <div class="metric-value mono">{{ moneyText(credit?.used) }}</div>
                <div class="metric-note">来源：授信服务 CustomerCreditService</div>
              </div>
              <div class="metric-card">
                <div class="metric-label">可用额度</div>
                <div class="metric-value mono accent">{{ remainingText }}</div>
                <div class="metric-note">来源：授信服务 CustomerCreditService</div>
              </div>
            </div>

            <div class="inline-note">
              已用/可用额度由授信服务实时计算，保存后以实时结果为准；是否签约与合同有效期属于签约信息。
            </div>
          </section>
        </el-form>
      </div>
    </div>

    <div class="form-footer">
      <el-button @click="goBack">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onActivated, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules, type UploadFile, type UploadRequestOptions } from 'element-plus'
import { ArrowLeft } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import {
  createCustomer,
  deleteCustomerContract,
  downloadCustomerContract,
  getCustomerCredit,
  getCustomerDetail,
  getRouteOptions,
  updateCustomer,
  uploadCustomerContract
} from '@/api/customer'
import { getSalespersonOptions } from '@/api/salesperson'
import { getManageScope } from '@/api/system/dept'
import type { ManageScopeNode } from '@/types/dept'
import type {
  CustomerCredit,
  CustomerRecord,
  CustomerSalespersonBinding,
  CustomerSavePayload,
  CustomerSender,
  RouteOption,
  SalespersonRecord
} from '@/types/customer'

defineOptions({ name: 'CustomerArchiveForm' })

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

const sections = [
  { id: 'basic', num: '01', label: '基础信息', desc: '主体 · 联系人 · 发货人' },
  { id: 'sign', num: '02', label: '签约信息', desc: '签约 · 合同 · 附件' },
  { id: 'auth', num: '03', label: '客户授权', desc: '月结 · 授信额度' }
]

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const customerId = computed(() => {
  const id = Number(route.params.id)
  return Number.isFinite(id) && id > 0 ? id : undefined
})
const isEdit = computed(() => !!customerId.value)

const deptOptions = ref<{ id: number; label: string }[]>([])
const salespersonOptions = ref<SalespersonRecord[]>([])
const routeOptions = ref<RouteOption[]>([])
const credit = ref<CustomerCredit>()
const loading = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const scrollRef = ref<HTMLElement>()
const defaultSenderIndex = ref(0)
const activeSection = ref('basic')
const pendingContracts = ref<File[]>([])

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

const remainingText = computed(() => {
  if (!isEdit.value) return '—'
  if (credit.value?.unlimited) return '不限'
  return moneyText(credit.value?.remaining)
})

function moneyText(value?: number) {
  if (value === undefined || value === null) return '—'
  return Number(value).toFixed(2)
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
  pendingContracts.value = []
  credit.value = undefined
  defaultSenderIndex.value = 0
  activeSection.value = 'basic'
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

async function loadCredit(id: number) {
  try {
    credit.value = await getCustomerCredit(id)
  } catch {
    // 授信信息只读，失败不阻断表单
  }
}

async function init() {
  loading.value = true
  resetForm()
  try {
    await loadOptions()
    if (customerId.value) {
      await loadDetail(customerId.value)
      await loadCredit(customerId.value)
    }
  } catch (error) {
    ElMessage.error((error as { message?: string })?.message || '客户详情加载失败')
  } finally {
    loading.value = false
  }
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
    if (customerId.value) {
      await updateCustomer(customerId.value, payload)
      ElMessage.success('保存成功')
    } else {
      const newId = await createCustomer(payload)
      if (pendingContracts.value.length) {
        let failed = 0
        for (const file of pendingContracts.value) {
          try {
            await uploadCustomerContract(newId, file)
          } catch {
            failed += 1
          }
        }
        if (failed) {
          ElMessage.warning(`客户已保存，${failed} 个合同上传失败，请在编辑页重新上传`)
          router.replace({ name: 'CustomerArchiveEdit', params: { id: String(newId) } })
          return
        }
      }
      ElMessage.success('新增成功')
    }
    goBack()
  } catch (error) {
    ElMessage.error((error as { message?: string })?.message || '保存失败')
  } finally {
    submitting.value = false
  }
}

function goBack() {
  router.push({ path: '/customer/archive' })
}

function scrollTo(id: string) {
  const container = scrollRef.value
  const target = container?.querySelector<HTMLElement>(`#section-${id}`)
  if (!container || !target) return
  activeSection.value = id
  target.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

function handleScroll() {
  const container = scrollRef.value
  if (!container) return
  if (container.scrollTop + container.clientHeight >= container.scrollHeight - 4) {
    activeSection.value = sections[sections.length - 1].id
    return
  }
  const top = container.getBoundingClientRect().top
  let current = sections[0].id
  sections.forEach((item) => {
    const el = container.querySelector<HTMLElement>(`#section-${item.id}`)
    if (el && el.getBoundingClientRect().top - top <= 80) current = item.id
  })
  activeSection.value = current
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

function handlePendingContractChange(file: UploadFile) {
  if (!file.raw) return
  if (!beforeContractUpload(file.raw)) return
  pendingContracts.value.push(file.raw)
}

async function handleContractUpload(options: UploadRequestOptions) {
  if (!customerId.value) return
  try {
    await uploadCustomerContract(customerId.value, options.file)
    ElMessage.success('合同上传成功')
    const detail = await getCustomerDetail(customerId.value)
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
    if (customerId.value) {
      const detail = await getCustomerDetail(customerId.value)
      form.contracts = detail.contracts || []
    }
    ElMessage.success('已删除')
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error((error as { message?: string })?.message || '删除失败')
    }
  }
}

let activatedOnce = false

onMounted(() => {
  init()
})

/** keep-alive 下再次进入（新增/编辑不同客户）重新初始化，避免残留上次表单 */
onActivated(() => {
  if (activatedOnce) init()
  else activatedOnce = true
})
</script>

<style scoped src="./profile.css"></style>
