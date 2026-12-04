<template>
  <div class="page-container customer-profile">
    <div class="detail-top">
      <el-button link :icon="ArrowLeft" @click="goBack">返回客户列表</el-button>
      <span class="crumb-sep">/</span>
      <span class="crumb-current">客户详情</span>
      <span class="detail-updated">最近更新 {{ detail?.updateTime ? formatDateTime(detail.updateTime) : '—' }}</span>
    </div>

    <div v-loading="loading" class="hero-card">
      <div class="hero-left">
        <div class="hero-avatar">{{ avatarText }}</div>
        <div class="hero-info">
          <div class="hero-title-row">
            <h2>{{ detail?.customerName || '—' }}</h2>
            <span class="tag tag-primary">{{ natureText(detail?.customerNature) }}</span>
            <span class="tag">{{ typeText(detail?.customerType) }}</span>
            <span class="tag tag-gold">{{ memberText(detail?.memberLevel) }}</span>
            <span class="status-pill" :class="detail?.status === 1 ? 'status-success' : 'status-danger'">
              <i></i>{{ detail?.status === 1 ? '启用' : '停用' }}
            </span>
          </div>
          <div class="hero-meta">
            <span class="hero-code mono">{{ detail?.customerCode || '—' }}</span>
            <span class="meta-sep"></span>
            <span class="meta-item">
              <el-icon><Phone /></el-icon>{{ detail?.contactPhone || '—' }}
            </span>
            <span class="meta-sep"></span>
            <span class="meta-item">
              <el-icon><User /></el-icon>{{ detail?.contactName || '—' }}
            </span>
            <span class="meta-sep"></span>
            <span class="meta-item">
              <el-icon><Location /></el-icon>{{ detail?.deptName || '—' }}
            </span>
          </div>
        </div>
      </div>
      <div class="hero-actions">
        <el-button v-if="canEdit" type="primary" :icon="Edit" @click="goEdit">编辑资料</el-button>
      </div>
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
        <!-- 基础信息 -->
        <section id="section-basic" class="panel section-anchor">
          <div class="panel-head">
            <div>
              <h3>基础信息</h3>
              <p>客户主体身份、联系方式、发货人与业务员绑定关系。</p>
            </div>
            <span class="panel-meta">字段来源 biz_customer</span>
          </div>

          <div class="card">
            <div class="card-head">
              <div class="card-title"><span class="title-mark"></span><h4>主体信息</h4></div>
            </div>
            <div class="card-body">
              <div class="field-grid cols-3">
                <div class="field span2">
                  <div class="field-label">客户名称</div>
                  <div class="read"><span class="field-strong">{{ detail?.customerName || '—' }}</span></div>
                </div>
                <div class="field">
                  <div class="field-label">客户编码</div>
                  <div class="read"><span class="mono code-text">{{ detail?.customerCode || '—' }}</span></div>
                </div>
                <div class="field">
                  <div class="field-label">客户性质</div>
                  <div class="read">{{ natureText(detail?.customerNature) }}</div>
                </div>
                <div class="field">
                  <div class="field-label">客户类型</div>
                  <div class="read">{{ typeText(detail?.customerType) }}</div>
                </div>
                <div class="field">
                  <div class="field-label">会员等级</div>
                  <div class="read">{{ memberText(detail?.memberLevel) }}</div>
                </div>
                <div class="field span2">
                  <div class="field-label">公司名称</div>
                  <div class="read">{{ detail?.companyName || '—' }}</div>
                </div>
                <div class="field">
                  <div class="field-label">归属组织</div>
                  <div class="read">{{ detail?.deptName || '—' }}</div>
                </div>
                <div class="field">
                  <div class="field-label">客户状态</div>
                  <div class="read">
                    <span class="status-pill" :class="detail?.status === 1 ? 'status-success' : 'status-danger'">
                      <i></i>{{ detail?.status === 1 ? '启用' : '停用' }}
                    </span>
                  </div>
                </div>
                <div class="field">
                  <div class="field-label">创建时间</div>
                  <div class="read"><span class="mono subtle">{{ detail?.createTime ? formatDateTime(detail.createTime) : '—' }}</span></div>
                </div>
              </div>
            </div>
          </div>

          <div class="split-row cols-7-5">
            <div class="card">
              <div class="card-head">
                <div class="card-title"><span class="title-mark"></span><h4>联系方式</h4></div>
              </div>
              <div class="card-body">
                <div class="field-grid cols-2">
                  <div class="field">
                    <div class="field-label">客户联系人</div>
                    <div class="read">{{ detail?.contactName || '—' }}</div>
                  </div>
                  <div class="field">
                    <div class="field-label">客户电话</div>
                    <div class="read"><span class="mono">{{ detail?.contactPhone || '—' }}</span></div>
                  </div>
                  <div class="field">
                    <div class="field-label">客户邮箱</div>
                    <div class="read">{{ detail?.email || '—' }}</div>
                  </div>
                  <div class="field span2">
                    <div class="field-label">客户地址</div>
                    <div class="read">{{ detail?.address || '—' }}</div>
                  </div>
                </div>
              </div>
            </div>

            <div class="card">
              <div class="card-head">
                <div class="card-title"><span class="title-mark"></span><h4>使用范围</h4></div>
              </div>
              <div class="card-body">
                <div class="field">
                  <div class="field-label">可见范围</div>
                  <div class="read"><span class="field-strong">{{ scopeText(detail?.useScope) }}</span></div>
                </div>
                <div v-if="detail?.useScope === 4" class="dept-label">已授权机构</div>
                <div v-if="detail?.useScope === 4" class="chip-wrap">
                  <span v-for="id in detail?.useDeptIds || []" :key="id" class="dept-chip">
                    {{ deptNameMap[id] || `机构 ${id}` }}
                  </span>
                  <span v-if="!detail?.useDeptIds?.length" class="empty-block">未选择指定机构</span>
                </div>
                <div class="inline-note">控制开单、运单查询与财务对账时可选的机构范围。</div>
              </div>
            </div>
          </div>

          <div class="card">
            <div class="card-head">
              <div class="card-title">
                <span class="title-mark"></span><h4>发货人</h4>
                <span class="count-badge">{{ detail?.senders?.length || 0 }}</span>
              </div>
            </div>
            <div class="card-body">
              <div v-if="detail?.senders?.length" class="sender-grid">
                <div v-for="(item, index) in detail.senders" :key="index" class="sender-card">
                  <div class="sender-top">
                    <div class="sender-avatar">{{ item.senderName?.slice(0, 1) || '发' }}</div>
                    <div>
                      <div class="sender-name">{{ item.senderName }}</div>
                      <div class="sender-role">{{ item.isDefault === 1 ? '默认发货人' : '发货人' }}</div>
                    </div>
                    <span v-if="item.isDefault === 1" class="sender-default">默认</span>
                  </div>
                  <div class="sender-phone"><el-icon><Phone /></el-icon>{{ item.senderPhone }}</div>
                </div>
              </div>
              <div v-else class="empty-block">暂无发货人</div>
              <div class="inline-note">默认发货人用于开单时自动带出；同名客户以电话区分。</div>
            </div>
          </div>

          <div class="card">
            <div class="card-head">
              <div class="card-title">
                <span class="title-mark"></span><h4>业务员绑定</h4>
                <span class="count-badge">{{ detail?.salespersons?.length || 0 }}</span>
              </div>
            </div>
            <div class="card-body no-pad">
              <table class="mini-table">
                <thead>
                  <tr><th>业务员</th><th>联系电话</th><th>负责线路</th></tr>
                </thead>
                <tbody>
                  <tr v-for="(item, index) in detail?.salespersons || []" :key="index">
                    <td>
                      <div class="sales-person">
                        <span class="sales-avatar">{{ item.salespersonName?.slice(0, 1) || '业' }}</span>
                        <span class="sales-name">{{ item.salespersonName || '—' }}</span>
                      </div>
                    </td>
                    <td class="mono">{{ item.phone || '—' }}</td>
                    <td>
                      <div class="route-text">{{ routeText(item) }}</div>
                    </td>
                  </tr>
                  <tr v-if="!detail?.salespersons?.length">
                    <td colspan="3" class="empty-block">暂未绑定业务员</td>
                  </tr>
                </tbody>
              </table>
              <div class="inline-note pad-x">同一客户在同一线路上只允许绑定一个启用业务员；不选线路表示不限线路。</div>
            </div>
          </div>

          <div class="card">
            <div class="card-head">
              <div class="card-title"><span class="title-mark"></span><h4>备注</h4></div>
            </div>
            <div class="card-body">
              <div class="read">
                <p class="remark-text">{{ detail?.remark || '—' }}</p>
              </div>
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
            <span class="panel-meta">来源 biz_customer · biz_customer_contract_file</span>
          </div>

          <div class="card">
            <div class="card-head">
              <div class="card-title"><span class="title-mark"></span><h4>合同签约</h4></div>
            </div>
            <div class="card-body">
              <div class="field-grid cols-4">
                <div class="field">
                  <div class="field-label">签约状态</div>
                  <div class="read">
                    <span class="status-pill" :class="detail?.signed === 1 ? 'status-success' : 'status-warning'">
                      <i></i>{{ detail?.signed === 1 ? '已签约' : '未签约' }}
                    </span>
                  </div>
                </div>
                <div class="field">
                  <div class="field-label">签约时间</div>
                  <div class="read"><span class="mono">{{ detail?.signTime || '—' }}</span></div>
                </div>
                <div class="field">
                  <div class="field-label">合同有效期起</div>
                  <div class="read"><span class="mono">{{ detail?.contractValidFrom || '—' }}</span></div>
                </div>
                <div class="field">
                  <div class="field-label">合同有效期止</div>
                  <div class="read"><span class="mono">{{ detail?.contractValidTo || '—' }}</span></div>
                </div>
              </div>
            </div>
          </div>

          <div class="card">
            <div class="card-head">
              <div class="card-title">
                <span class="title-mark"></span><h4>合同附件</h4>
                <span class="count-badge">{{ detail?.contracts?.length || 0 }}</span>
              </div>
            </div>
            <div class="card-body">
              <div v-if="detail?.contracts?.length" class="file-list">
                <div v-for="file in detail.contracts" :key="file.id" class="file-row">
                  <div class="file-ico" :class="isImage(file.contentType) ? 'img' : ''">
                    <el-icon><Document /></el-icon>
                  </div>
                  <div class="file-main">
                    <div class="file-name">{{ file.originalName }}</div>
                    <div class="file-meta">
                      <span>{{ fileSizeText(file.fileSize) }}</span>
                      <span>{{ file.createTime ? formatDateTime(file.createTime) : '—' }}</span>
                    </div>
                  </div>
                  <div class="file-actions">
                    <button class="file-action" @click="viewContract(file)">查看</button>
                  </div>
                </div>
              </div>
              <div v-else class="file-empty">暂无合同附件</div>
            </div>
          </div>
        </section>

        <!-- 客户授权 -->
        <section id="section-auth" class="panel section-anchor">
          <div class="panel-head">
            <div>
              <h3>客户授权</h3>
              <p>当前客户授权仅月结授权一项，授信额度作为月结授权的补充信息展示。</p>
            </div>
            <span class="panel-meta">额度口径：未结算现付 + 回付 + 月结（不含到付）</span>
          </div>

          <div class="card">
            <div class="card-head">
              <div class="card-title"><span class="title-mark"></span><h4>月结授权</h4></div>
            </div>
            <div class="card-body">
              <div class="field-grid cols-3">
                <div class="field">
                  <div class="field-label">月结授权</div>
                  <div class="read">
                    <span class="status-pill" :class="detail?.monthlyAllowed ? 'status-success' : 'status-info'">
                      <i></i>{{ detail?.monthlyAllowed ? '已开通' : '未开通' }}
                    </span>
                  </div>
                </div>
                <div class="field">
                  <div class="field-label">月结账期</div>
                  <div class="read">{{ periodText(detail?.monthlyPeriod) }}</div>
                </div>
                <div class="field">
                  <div class="field-label">授信额度</div>
                  <div class="read"><span class="mono">{{ creditLimitText }}</span></div>
                </div>
              </div>
              <div class="inline-note">
                月结授权沿用 monthlyAllowed、monthlyPeriod 字段；是否签约、签约时间与合同有效期属于签约信息。
              </div>
            </div>
          </div>

          <div class="metric-grid">
            <div class="metric-card">
              <div class="metric-label">授信额度</div>
              <div class="metric-value mono">{{ creditLimitText }}</div>
              <div class="metric-note">来源字段：creditLimit；0 或空表示不受限</div>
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

          <div class="card">
            <div class="card-head">
              <div class="card-title"><span class="title-mark"></span><h4>授信口径</h4></div>
            </div>
            <div class="card-body">
              <div class="field-grid cols-2">
                <div class="field">
                  <div class="field-label">额度占用口径</div>
                  <div class="read">未结算现付 + 回付 + 月结</div>
                  <div class="field-label-sub">核销中仍计入占用；到付不计入。</div>
                </div>
                <div class="field">
                  <div class="field-label">超额处理</div>
                  <div class="read">禁止开单，需调整支付方式或先核销欠款</div>
                  <div class="field-label-sub">由后端 CustomerCreditService 统一校验。</div>
                </div>
              </div>
            </div>
          </div>
        </section>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onActivated, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, Document, Edit, Location, Phone, User } from '@element-plus/icons-vue'
import { downloadCustomerContract, getCustomerCredit, getCustomerDetail } from '@/api/customer'
import { getManageScope } from '@/api/system/dept'
import { formatDateTime } from '@/utils/operationDict'
import { useUserStore } from '@/stores/user'
import type { CustomerCredit, CustomerRecord, CustomerSalespersonBinding } from '@/types/customer'
import type { ManageScopeNode } from '@/types/dept'

defineOptions({ name: 'CustomerArchiveDetail' })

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
const USE_SCOPES: Record<number, string> = { 1: '全部', 2: '本机构', 3: '本机构及下级', 4: '指定机构' }

const sections = [
  { id: 'basic', num: '01', label: '基础信息', desc: '主体 · 联系人 · 发货人' },
  { id: 'sign', num: '02', label: '签约信息', desc: '签约 · 合同 · 附件' },
  { id: 'auth', num: '03', label: '客户授权', desc: '月结 · 授信额度' }
]

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const canEdit = computed(() => userStore.hasPerm('customer:archive:edit'))

const detail = ref<CustomerRecord>()
const credit = ref<CustomerCredit>()
const deptNameMap = ref<Record<number, string>>({})
const loading = ref(false)
const scrollRef = ref<HTMLElement>()
const activeSection = ref('basic')

const customerId = computed(() => {
  const id = Number(route.params.id)
  return Number.isFinite(id) && id > 0 ? id : undefined
})
const avatarText = computed(() => detail.value?.customerName?.slice(0, 1) || '客')
const creditLimitText = computed(() => {
  const value = detail.value?.creditLimit
  return value ? Number(value).toFixed(2) : '不限'
})
const remainingText = computed(() => {
  if (credit.value?.unlimited) return '不限'
  return moneyText(credit.value?.remaining)
})

function natureText(value?: number) {
  return value === 2 ? '企业' : value === 1 ? '个人' : '—'
}
function typeText(value?: number) {
  return CUSTOMER_TYPES.find((item) => item.value === value)?.label || '—'
}
function memberText(value?: number) {
  return MEMBER_LEVELS.find((item) => item.value === value)?.label || '—'
}
function scopeText(value?: number) {
  return value ? USE_SCOPES[value] : '—'
}
function periodText(value?: number) {
  return value ? MONTHLY_PERIODS.find((item) => item.value === value)?.label || '—' : '—'
}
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
function isImage(contentType?: string) {
  return !!contentType && contentType.startsWith('image/')
}
function routeText(item: CustomerSalespersonBinding) {
  if (!item.routeScope) return '不限线路'
  return item.routeName || `线路 ${item.routeId}`
}

function flatten(nodes: ManageScopeNode[], result: Record<number, string> = {}) {
  nodes.forEach((node) => {
    result[node.id] = node.deptName
    if (node.children?.length) flatten(node.children, result)
  })
  return result
}

async function loadDetail() {
  if (!customerId.value) return
  loading.value = true
  try {
    detail.value = await getCustomerDetail(customerId.value)
    try {
      credit.value = await getCustomerCredit(customerId.value)
    } catch {
      credit.value = undefined
    }
  } catch (error) {
    ElMessage.error((error as { message?: string })?.message || '客户详情加载失败')
  } finally {
    loading.value = false
  }
}

async function loadDeptMap() {
  try {
    const scope = await getManageScope()
    deptNameMap.value = flatten(scope.tree || [])
  } catch {
    // 机构名称失败不阻断详情
  }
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

function goBack() {
  router.push({ path: '/customer/archive' })
}

function goEdit() {
  if (!customerId.value) return
  router.push({ name: 'CustomerArchiveEdit', params: { id: String(customerId.value) } })
}

async function viewContract(file: { id: number }) {
  try {
    const blob = await downloadCustomerContract(file.id)
    const url = URL.createObjectURL(blob)
    window.open(url, '_blank')
    window.setTimeout(() => URL.revokeObjectURL(url), 60_000)
  } catch (error) {
    ElMessage.error((error as { message?: string })?.message || '合同打开失败')
  }
}

let activatedOnce = false

onMounted(() => {
  loadDeptMap()
  loadDetail()
})

onActivated(() => {
  if (activatedOnce) loadDetail()
  else activatedOnce = true
})
</script>

<style scoped src="./profile.css"></style>
