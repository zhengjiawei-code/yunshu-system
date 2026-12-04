<template>
  <teleport to="body">
    <div v-if="modelValue" class="vf-modal-mask" @mousedown.self="close">
      <div
        ref="dialogRef"
        class="vf-modal"
        role="dialog"
        aria-modal="true"
        aria-labelledby="vf-start-title"
      >
        <div class="vf-modal-head">
          <div>
            <h3 id="vf-start-title">发起核销</h3>
            <p>
              {{ tab.label }} · 共 {{ rowCount }} 张单据 · 已选
              <span class="vf-strong">{{ checkedCount }}</span> 条费用明细 · 账单类型：{{
                BILL_TYPE_TEXT[tab.billType] || '—'
              }}
            </p>
          </div>
          <button type="button" class="vf-modal-close" aria-label="关闭" @click="close">×</button>
        </div>

        <div class="vf-modal-body">
          <div class="vf-section-head">
            <h4>基本信息</h4>
            <span>带 <em>*</em> 为必填项</span>
          </div>

          <div v-if="orgConflict" class="vf-notice danger vf-mb16">
            <span>
              当前已选单据分属多个机构（{{ orgNames }}），无法在同一张账单内核销。请关闭后按机构分别发起，或只保留同一机构的单据。
            </span>
          </div>

          <div class="vf-form-grid">
            <div class="vf-form-field" :class="{ invalid: !!fieldErrors.counterparty }">
              <label>{{ roleLabel }}<span class="req">*</span></label>
              <input
                ref="counterpartyRef"
                v-model="form.counterpartyName"
                class="vf-input"
                maxlength="128"
                :placeholder="`请输入${roleLabel}名称`"
                @input="clearFieldError('counterparty')"
              />
              <span v-if="fieldErrors.counterparty" class="vf-form-error">{{ fieldErrors.counterparty }}</span>
            </div>
            <div class="vf-form-field">
              <label>联系电话</label>
              <input v-model="form.counterpartyPhone" class="vf-input" maxlength="20" placeholder="选填" />
            </div>
            <div class="vf-form-field">
              <label>经办人</label>
              <input v-model="form.agentName" class="vf-input" maxlength="64" placeholder="选填" />
            </div>
            <div class="vf-form-field span-2" :class="{ invalid: !!fieldErrors.summary }">
              <label>摘要<span class="req">*</span></label>
              <input
                ref="summaryRef"
                v-model="form.summary"
                class="vf-input"
                maxlength="200"
                placeholder="例如：12月2日现付运费核销"
                @input="clearFieldError('summary')"
              />
              <span v-if="fieldErrors.summary" class="vf-form-error">{{ fieldErrors.summary }}</span>
            </div>
            <div class="vf-form-field" :class="{ invalid: !!fieldErrors.payChannel }">
              <label>收支方式<span v-if="total > 0" class="req">*</span></label>
              <select
                ref="channelRef"
                v-model="form.payChannelId"
                class="vf-select"
                :disabled="!channels.length"
                @change="onChannelChange"
              >
                <option :value="null">请选择收支方式</option>
                <option v-for="channel in channels" :key="channel.id" :value="channel.id">
                  {{ channelOptionLabel(channel) }}
                </option>
              </select>
              <span v-if="fieldErrors.payChannel" class="vf-form-error vf-form-error--icon">
                <el-icon class="vf-error-icon"><WarningFilled /></el-icon>
                <span>{{ fieldErrors.payChannel }}</span>
              </span>
            </div>
          </div>

          <div class="vf-account-card" :class="{ 'is-empty': !selectedChannel }">
            <span class="vf-account-label">收付账户</span>
            <template v-if="selectedChannel">
              <strong>{{ selectedChannel.channelName }}</strong>
              <span>· {{ PAY_CHANNEL_TYPE_TEXT[selectedChannel.channelType] || '—' }}</span>
              <span v-if="selectedChannelDeptName">· 机构 {{ selectedChannelDeptName }}</span>
              <span v-if="selectedChannel.accountName">· 户名 {{ selectedChannel.accountName }}</span>
              <span v-if="selectedChannel.bankName">· {{ selectedChannel.bankName }}</span>
              <span v-if="selectedChannel.accountNo">· {{ selectedChannel.accountNo }}</span>
            </template>
            <span v-else>当前机构暂无匹配的收支方式，请先到「收支方式」新增或启用。</span>
          </div>

          <div class="vf-detail-section">
            <div class="vf-detail-title">
              <h4>核销明细（一行一单，勾选费用项）</h4>
              <span>每张单据一行；每个费用项独立勾选，未勾选费用项保持未核状态</span>
            </div>

            <div class="vf-items-wrap">
              <table class="vf-items-table">
                <thead>
                  <tr>
                    <template v-if="tab.entity === 'waybill'">
                      <th class="vf-col-waybill-no">运单号</th>
                      <th class="vf-col-sender">发货人</th>
                      <th class="vf-col-customer">客户名称</th>
                    </template>
                    <template v-else-if="tab.entity === 'trip'">
                      <th class="vf-col-trip-no">车次编号</th>
                      <th class="vf-col-trip-name">车次名称</th>
                    </template>
                    <th v-else class="vf-col-dest">单据 / 网点</th>
                    <th v-for="column in tab.columns" :key="column.code" class="vf-fee-head">
                      {{ column.name }}<span v-if="column.sign === 2" class="vf-minus">减项</span>
                    </th>
                    <th class="num vf-col-total">本单小计</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="group in groups" :key="group.key">
                    <template v-if="tab.entity === 'waybill'">
                      <td class="vf-col-waybill-no vf-col-no">{{ group.row.sourceNo || '—' }}</td>
                      <td class="vf-col-sender">{{ group.row.senderName || '—' }}</td>
                      <td class="vf-col-customer">
                        <span class="vf-ellipsis" :title="group.row.sourceName || '—'">
                          {{ group.row.sourceName || '—' }}
                        </span>
                      </td>
                    </template>
                    <template v-else-if="tab.entity === 'trip'">
                      <td class="vf-col-trip-no vf-col-no">{{ group.row.sourceNo || '—' }}</td>
                      <td class="vf-col-trip-name">
                        <span class="vf-ellipsis" :title="group.row.sourceName || '—'">
                          {{ group.row.sourceName || '—' }}
                        </span>
                      </td>
                    </template>
                    <td v-else class="vf-col-dest">
                      <div class="vf-col-no">
                        {{ group.row.relatedNo ? `${group.row.relatedNo} / ${group.row.sourceNo}` : group.row.sourceNo }}
                      </div>
                      <div class="vf-col-sub">{{ group.row.sourceName || '—' }}</div>
                    </td>
                    <td
                      v-for="cell in group.cells"
                      :key="cell.code"
                      class="vf-fee-cell"
                      :class="{ 'is-empty': !cell.exists, 'is-picked': cell.checked }"
                    >
                      <template v-if="cell.exists">
                        <div class="vf-fee-pick">
                          <input
                            v-model="cell.checked"
                            type="checkbox"
                            class="vf-check"
                            :title="cell.name"
                            @change="onCellToggle(group, cell)"
                          />
                          <div class="vf-amount-wrap" :class="{ 'is-invalid': !!cell.error }">
                            <span class="vf-currency">¥</span>
                            <input
                              v-model.number="cell.actual"
                              class="vf-amount"
                              type="number"
                              min="0"
                              step="0.01"
                              :disabled="!cell.checked"
                              :title="`${cell.name}：可核 ${money(cell.maxAmount)}`"
                              @input="onAmountInput(group, cell, $event)"
                              @blur="onAmountBlur(group, cell)"
                            />
                          </div>
                        </div>
                        <div class="vf-fee-cap">{{ cell.capLabel }} {{ money(cell.maxAmount) }}</div>
                        <div v-if="cell.error" class="vf-cell-error">{{ cell.error }}</div>
                        <div v-else-if="cell.hint" class="vf-cell-hint">{{ cell.hint }}</div>
                      </template>
                      <span v-else class="vf-muted">—</span>
                    </td>
                    <td class="num">
                      <span class="vf-row-total" :class="{ negative: rowTotal(group) < 0 }">
                        {{ money(rowTotal(group)) }}
                      </span>
                      <div class="vf-row-cap">可核 {{ money(group.row.remaining) }}</div>
                      <div v-if="group.error" class="vf-row-error">{{ group.error }}</div>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>

            <div v-if="rowCount > 1" class="vf-batch-note">
              <strong>批量核销：</strong>一张账单承载 {{ rowCount }} 张单据、{{ checkedCount }} 条明细；
              同一账单只能使用一个收支方式，跨机构不可混选；未勾选费用项不生成账单明细、不占用费用余额。
            </div>

            <div v-if="error" class="vf-notice danger vf-mt12">{{ error }}</div>
          </div>
        </div>

        <div class="vf-modal-foot">
          <div>
            <div class="vf-total-box">
              <span>本次核销合计</span>
              <strong :class="{ negative: total < 0 }">{{ money(total) }}</strong>
            </div>
            <div class="vf-foot-hint">未勾选费用项保持未核；负净额禁止提交；净额为 0 时按无需收付处理。</div>
          </div>
          <div class="vf-foot-actions">
            <button type="button" class="vf-btn vf-btn-default" @click="close">取消</button>
            <button
              type="button"
              class="vf-btn vf-btn-primary"
              :disabled="submitting || total < 0 || hasBlockingError || orgConflict"
              @click="submit"
            >
              {{ submitting ? '提交中…' : '确认发起核销' }}
            </button>
          </div>
        </div>
      </div>
    </div>
  </teleport>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { WarningFilled } from '@element-plus/icons-vue'
import { getPayChannelOptions, startVerification } from '@/api/finance'
import { getDeptOptions } from '@/api/system/dept'
import type { PayChannel, StartVerificationItem, VerificationRow } from '@/types/finance'
import {
  BILL_TYPE_TEXT,
  PAY_CHANNEL_TYPE_TEXT,
  docStatusText,
  type VerifyTabDef
} from '@/utils/financeDict'
import { formatMoney } from '@/utils/operationDict'
import { useUserStore } from '@/stores/user'

defineOptions({ name: 'StartVerificationDialog' })

const props = defineProps<{
  modelValue: boolean
  tab: VerifyTabDef
  rows: VerificationRow[]
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  done: []
}>()

interface FeeCell {
  code: string
  name: string
  sign: number
  exists: boolean
  feeAmount: number
  maxAmount: number
  capLabel: string
  checked: boolean
  actual: number
  error: string
  hint: string
}

interface RowGroup {
  key: string
  row: VerificationRow
  cells: FeeCell[]
  error: string
}

const userStore = useUserStore()

const groups = ref<RowGroup[]>([])
const channels = ref<PayChannel[]>([])
const submitting = ref(false)
const closing = ref(false)
const error = ref('')
const idemKey = ref('')
const dialogRef = ref<HTMLElement>()
const counterpartyRef = ref<HTMLInputElement>()
const summaryRef = ref<HTMLInputElement>()
const channelRef = ref<HTMLSelectElement>()

const form = reactive({
  counterpartyName: '',
  counterpartyPhone: '',
  agentName: '',
  summary: '',
  payChannelId: null as number | null
})

const fieldErrors = reactive({
  counterparty: '',
  summary: '',
  payChannel: ''
})

const roleLabel = computed(() => (props.tab.direction === 2 ? '收款人' : '付款人'))

const selectedChannel = computed(
  () => channels.value.find((channel) => channel.id === form.payChannelId) || null
)

/** 机构 id → 名称：收支方式只返回 deptId，名称用机构树补全 */
const deptNames = ref<Record<number, string>>({})
const billDeptId = computed(() => {
  const row = props.rows.find((item) => item.deptId !== null && item.deptId !== undefined)
  return row?.deptId ?? null
})
const billDeptName = computed(() => {
  const row = props.rows.find((item) => item.deptId !== null && item.deptId !== undefined)
  if (row?.deptName) return row.deptName
  return billDeptId.value !== null ? deptNames.value[billDeptId.value] || '未知机构' : '未知机构'
})
const selectedChannelDeptName = computed(() => {
  const deptId = selectedChannel.value?.deptId
  if (deptId === null || deptId === undefined) return ''
  return deptNames.value[deptId] || (deptId === billDeptId.value ? billDeptName.value : `机构 #${deptId}`)
})
/** 抽屉内单据跨机构：防御性校验，正常入口已在列表侧拦截 */
const orgConflict = computed(() => {
  const ids = new Set(
    props.rows
      .map((item) => item.deptId)
      .filter((id): id is number => id !== null && id !== undefined)
  )
  return ids.size > 1
})
const orgNames = computed(() => {
  const names = new Set<string>()
  props.rows.forEach((row) => {
    if (row.deptName) names.add(row.deptName)
    else if (row.deptId !== null && row.deptId !== undefined) names.add(deptNames.value[row.deptId] || `机构 #${row.deptId}`)
  })
  return [...names].join('、') || '未知机构'
})

/** 抽屉头单据数与明细分组保持一致，避免与列表“已选 N 单”串数 */
const rowCount = computed(() => groups.value.length)

const checkedCount = computed(() =>
  groups.value.reduce(
    (sum, group) => sum + group.cells.filter((cell) => cell.exists && cell.checked).length,
    0
  )
)

const total = computed(() => groups.value.reduce((sum, group) => sum + rowTotal(group), 0))

/** 打开时的表单/明细快照：关闭前据此判断是否有未保存修改 */
const baseline = ref('')

function snapshot() {
  return JSON.stringify({
    form: { ...form },
    cells: groups.value.map((group) => group.cells.map((cell) => [cell.code, cell.checked, cell.actual]))
  })
}

const isDirty = computed(() => !!baseline.value && snapshot() !== baseline.value)

const hasBlockingError = computed(() =>
  groups.value.some(
    (group) => !!group.error || group.cells.some((cell) => cell.checked && !!cell.error)
  )
)

function money(value?: number | string | null) {
  return formatMoney(value)
}

function rowTotal(group: RowGroup): number {
  return group.cells.reduce((sum, cell) => {
    if (!cell.checked) return sum
    return sum + (Number(cell.actual) || 0) * cell.sign
  }, 0)
}

function rowKey(row: VerificationRow) {
  return `${row.sourceType}:${row.id}`
}

function channelLabel(channel: PayChannel) {
  const type = PAY_CHANNEL_TYPE_TEXT[channel.channelType]
  return type ? `${channel.channelName}（${type}）` : channel.channelName
}

/** 下拉文案带归属机构，避免选到其他机构的收支方式才发现冲突 */
function channelOptionLabel(channel: PayChannel) {
  const base = channelLabel(channel)
  const dept = deptNames.value[channel.deptId]
  return dept ? `${base} · ${dept}` : base
}

async function loadDeptNames() {
  try {
    const tree = await getDeptOptions()
    const map: Record<number, string> = {}
    const walk = (nodes: Array<{ id?: number; deptName?: string; children?: unknown[] }>) => {
      nodes.forEach((node) => {
        if (node.id !== undefined && node.deptName) map[node.id] = node.deptName
        if (Array.isArray(node.children)) {
          walk(node.children as Array<{ id?: number; deptName?: string; children?: unknown[] }>)
        }
      })
    }
    walk(tree as unknown as Array<{ id?: number; deptName?: string; children?: unknown[] }>)
    deptNames.value = map
  } catch {
    // 机构名称获取失败不阻断抽屉，回退显示单据自带机构名
  }
}

function channelConflictMessage(): string {
  const channel = selectedChannel.value
  if (!channel) return ''
  const channelDept = selectedChannelDeptName.value || '未知机构'
  return `所选收支方式「${channel.channelName}」归属「${channelDept}」，本次核销单据归属「${billDeptName.value}」，两者不是同一机构，不能跨机构结算。请更换收支方式，或只勾选「${billDeptName.value}」的单据；也可取消本次核销。`
}

/** 收支方式机构校验：只在用户选择后与提交时触发；打开抽屉不校验 */
function validateChannelDept(scroll = false): boolean {
  const channel = selectedChannel.value
  if (!channel || channel.deptId === null || channel.deptId === undefined || billDeptId.value === null) {
    fieldErrors.payChannel = ''
    return true
  }
  if (channel.deptId !== billDeptId.value) {
    fieldErrors.payChannel = channelConflictMessage()
    if (scroll) scrollToField(channelRef.value)
    return false
  }
  fieldErrors.payChannel = ''
  return true
}

function onChannelChange() {
  error.value = ''
  validateChannelDept(true)
}

function scrollToField(target?: HTMLElement | null) {
  const field = target?.closest('.vf-form-field') as HTMLElement | null
  field?.scrollIntoView({ block: 'center', behavior: 'smooth' })
}

/**
 * Element Plus 2.14 的 ElMessage 属性 zIndex 未生效（内部固定用全局递增层级），
 * 这里在渲染后把消息层级提到抽屉（3000）之上，保证提交类错误可见。
 */
function showErrorToast(message: string) {
  ElMessage({ type: 'error', message, duration: 5000, showClose: true })
  window.setTimeout(() => {
    document.querySelectorAll<HTMLElement>('.el-message').forEach((el) => {
      el.style.zIndex = '4100'
    })
  }, 0)
}

function buildGroups() {
  // 已核销中/已核过的单据不默认勾选，避免重复核销
  const touched = (row: VerificationRow) =>
    Number(row.verified) !== 0 || Number(row.pending) !== 0
  const seen = new Set<string>()
  const uniqueRows = props.rows.filter((row) => {
    const key = rowKey(row)
    if (seen.has(key)) return false
    seen.add(key)
    return true
  })
  groups.value = uniqueRows.map((row) => {
    const cells: FeeCell[] = props.tab.columns.map((column) => {
      const fee = row.fees.find((item) => item.code === column.code)
      const feeAmount = fee ? Number(fee.amount) || 0 : 0
      return {
        code: column.code,
        name: column.name,
        sign: column.sign === 2 ? -1 : 1,
        exists: feeAmount > 0,
        feeAmount,
        maxAmount: feeAmount,
        capLabel: '费用',
        checked: false,
        actual: 0,
        error: '',
        hint: ''
      }
    })
    // 后端只返回行级未核余额；当该行仅一个费用项时，行余额即费用项可核余额。
    const existing = cells.filter((cell) => cell.exists)
    const perRowSingle = existing.length === 1
    existing.forEach((cell) => {
      cell.capLabel = perRowSingle ? '可核' : '费用'
      cell.maxAmount = perRowSingle
        ? Math.min(cell.feeAmount, Math.max(0, Number(row.remaining) || 0))
        : cell.feeAmount
      // 可核金额大于 0 的费用项默认勾选，并带出可核金额；取消勾选时金额归零
      cell.checked = !touched(row) && cell.maxAmount > 0
      cell.actual = cell.checked ? cell.maxAmount : 0
    })
    return {
      key: rowKey(row),
      row,
      cells,
      error: ''
    }
  })
  groups.value.forEach((group) => validateGroup(group))
}

function init() {
  idemKey.value = `vf-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
  baseline.value = ''
  buildGroups()
  form.counterpartyName = ''
  form.counterpartyPhone = ''
  form.agentName = userStore.displayName || ''
  form.summary = ''
  form.payChannelId = null
  fieldErrors.counterparty = ''
  fieldErrors.summary = ''
  fieldErrors.payChannel = ''
  error.value = ''
  loadChannels()
  loadDeptNames()
  nextTick(() => {
    counterpartyRef.value?.focus()
  })
}

async function loadChannels() {
  try {
    channels.value = await getPayChannelOptions(props.tab.direction)
  } catch {
    channels.value = []
  }
  // 不预选收支方式，保持空值 + 占位文案，由用户主动选择
  baseline.value = snapshot()
}

function validateCell(cell: FeeCell): boolean {
  if (!cell.checked) {
    cell.error = ''
    return true
  }
  const value = Number(cell.actual) || 0
  if (value <= 0) {
    cell.error = '请输入核销金额'
    return false
  }
  if (value > cell.maxAmount + 0.0001) {
    cell.error = `不能超过${cell.capLabel}金额 ${money(cell.maxAmount)}`
    return false
  }
  cell.error = ''
  return true
}

function validateGroup(group: RowGroup) {
  let cellValid = true
  group.cells.forEach((cell) => {
    if (cell.checked && !validateCell(cell)) cellValid = false
  })
  if (!cellValid) {
    group.error = ''
    return
  }
  if (rowTotal(group) > Number(group.row.remaining) + 0.0001) {
    group.error = `本单合计超出可核金额 ${money(group.row.remaining)}`
  } else {
    group.error = ''
  }
}

function clearFieldError(key: 'counterparty' | 'summary' | 'payChannel') {
  fieldErrors[key] = ''
  error.value = ''
}

function onCellToggle(group: RowGroup, cell: FeeCell) {
  error.value = ''
  if (cell.checked) {
    if (Number(cell.actual) <= 0) cell.actual = cell.maxAmount
  } else {
    cell.actual = 0
  }
  cell.error = ''
  cell.hint = ''
  validateGroup(group)
}

function onAmountInput(group: RowGroup, cell: FeeCell, event: Event) {
  error.value = ''
  const raw = (event.target as HTMLInputElement).value
  const value = raw === '' ? 0 : Number(raw)
  cell.actual = Number.isFinite(value) ? Math.max(0, value) : 0
  cell.hint = ''
  validateCell(cell)
  validateGroup(group)
}

function onAmountBlur(group: RowGroup, cell: FeeCell) {
  if (cell.checked && Number(cell.actual) > cell.maxAmount + 0.0001) {
    cell.actual = Number(cell.maxAmount.toFixed(2))
    cell.error = ''
    cell.hint = `已按${cell.capLabel}上限 ${money(cell.maxAmount)} 调整`
    window.setTimeout(() => {
      cell.hint = ''
    }, 2400)
  }
  validateGroup(group)
}

function focusFirstInvalid() {
  nextTick(() => {
    if (fieldErrors.counterparty) {
      counterpartyRef.value?.focus()
      return
    }
    if (fieldErrors.summary) {
      summaryRef.value?.focus()
      return
    }
    if (fieldErrors.payChannel) {
      channelRef.value?.focus()
      return
    }
    const input = document.querySelector<HTMLInputElement>(
      '.vf-items-table .vf-amount-wrap.is-invalid input'
    )
    input?.focus()
  })
}

function buildItems(): StartVerificationItem[] {
  const items: StartVerificationItem[] = []
  groups.value.forEach((group) => {
    group.cells.forEach((cell) => {
      if (!cell.exists || !cell.checked) return
      const actual = Number(cell.actual) || 0
      if (actual <= 0) return
      items.push({
        sourceType: group.row.sourceType,
        sourceId: group.row.id,
        sourceNo: group.row.sourceNo,
        tripDestId: group.row.sourceType === 3 ? group.row.id : null,
        destDeptId: null,
        destDeptName: group.row.sourceType === 3 ? group.row.sourceName : null,
        customerName: group.row.sourceName,
        sourceStatus: group.row.statusCode,
        sourceStatusName: docStatusText(props.tab.entity, group.row.statusCode),
        feeCode: cell.code,
        feeAmount: cell.feeAmount,
        actualAmount: actual,
        sign: cell.sign
      })
    })
  })
  return items
}

async function submit() {
  error.value = ''
  if (orgConflict.value) {
    error.value = `已选单据分属多个机构（${orgNames.value}），请按机构分别发起核销。`
    return
  }
  if (!checkedCount.value) {
    error.value = '请至少勾选一个费用项并填写核销金额；全部不勾选无法生成账单。'
    return
  }

  let cellError = ''
  groups.value.forEach((group) => {
    group.cells.forEach((cell) => {
      if (cell.checked && !validateCell(cell) && !cellError) {
        cellError = `单据 ${group.row.sourceNo} 的「${cell.name}」${cell.error}。`
      }
    })
    validateGroup(group)
    if (group.error && !cellError) cellError = `单据 ${group.row.sourceNo}：${group.error}。`
  })
  if (cellError) {
    error.value = cellError
    focusFirstInvalid()
    return
  }

  if (total.value < 0) {
    error.value = '核销明细净额不能为负，请调整返款/欠返金额。'
    return
  }

  fieldErrors.payChannel = total.value > 0 && !form.payChannelId ? '净额大于 0 时必须选择收支方式' : ''
  if (!fieldErrors.payChannel) validateChannelDept(false)
  fieldErrors.counterparty = form.counterpartyName.trim() ? '' : `请填写${roleLabel.value}名称`
  fieldErrors.summary = form.summary.trim() ? '' : '请填写摘要'
  if (fieldErrors.payChannel || fieldErrors.counterparty || fieldErrors.summary) {
    if (fieldErrors.payChannel) scrollToField(channelRef.value)
    focusFirstInvalid()
    return
  }

  submitting.value = true
  try {
    await startVerification(
      {
        tab: props.tab.key,
        summary: form.summary.trim(),
        payChannelId: form.payChannelId,
        counterpartyName: form.counterpartyName.trim(),
        counterpartyPhone: form.counterpartyPhone || null,
        counterpartyRole: props.tab.direction === 2 ? 2 : 1,
        agentName: form.agentName || null,
        items: buildItems()
      },
      idemKey.value
    )
    emit('update:modelValue', false)
    emit('done')
    ElMessage.success('核销已发起，账单进入待审核')
  } catch (err) {
    const raw = err instanceof Error
      ? err.message
      : typeof (err as { message?: unknown })?.message === 'string'
        ? String((err as { message: string }).message)
        : ''
    const message = raw.includes('不属于同一机构')
      ? channelConflictMessage() || raw
      : raw || '发起核销失败，请稍后重试。'
    error.value = message
    if (raw.includes('不属于同一机构')) {
      fieldErrors.payChannel = message
      scrollToField(channelRef.value)
    }
    // 请求层已用默认层级弹过同一条错误（会被抽屉遮住），这里关掉后按抽屉之上的层级重弹一次
    if ((err as { __toasted?: boolean })?.__toasted) ElMessage.closeAll()
    showErrorToast(message)
  } finally {
    submitting.value = false
  }
}

async function close() {
  // 关闭中（含确认框打开）不重复触发，避免 Esc 连按弹出多个确认框
  if (submitting.value || closing.value) return
  closing.value = true
  try {
    if (isDirty.value) {
      try {
        await ElMessageBox.confirm(
          '关闭后本次填写的表单与核销金额不会保留，确定关闭吗？',
          '未保存提示',
          {
            confirmButtonText: '仍然关闭',
            cancelButtonText: '继续编辑',
            type: 'warning',
            customClass: 'vf-unsaved-box',
            // 抽屉 z-index 为 3000，确认框需要盖在其上
            modalClass: 'vf-unsaved-modal'
          }
        )
      } catch {
        return
      }
    }
    emit('update:modelValue', false)
  } finally {
    closing.value = false
  }
}

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape') {
    event.stopPropagation()
    close()
  }
}

function bindShortcuts() {
  document.addEventListener('keydown', onKeydown)
  document.body.style.overflow = 'hidden'
}

function unbindShortcuts() {
  document.removeEventListener('keydown', onKeydown)
  document.body.style.overflow = ''
}

watch(
  () => props.modelValue,
  (visible) => {
    if (visible) {
      init()
      bindShortcuts()
    } else {
      unbindShortcuts()
    }
  }
)

onBeforeUnmount(unbindShortcuts)
</script>
