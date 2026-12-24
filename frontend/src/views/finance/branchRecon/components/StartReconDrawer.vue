<template>
  <teleport to="body">
    <div v-if="modelValue" class="vf-modal-mask" @mousedown.self="close">
      <div ref="dialogRef" class="vf-modal br-start-modal" role="dialog" aria-modal="true" aria-labelledby="br-start-title">
        <div class="vf-modal-head">
          <div>
            <h3 id="br-start-title">发起网点对账</h3>
            <p>
              共 <span class="vf-strong">{{ groups.length }}</span> 个子车次
              · 已选 <span class="vf-strong">{{ checkedTickets }}</span> 票
              · <span class="vf-strong">{{ checkedCount }}</span> 条费用明细
              · 账单类型：网点对账
            </p>
          </div>
          <button type="button" class="vf-modal-close" aria-label="关闭" @click="close">×</button>
        </div>

        <div v-loading="loading" class="vf-modal-body">
          <template v-if="preview">
            <div v-if="preview.warnings?.length" class="br-notice warn" style="margin-bottom: 16px">
              <span>{{ preview.warnings.join('；') }}</span>
            </div>

            <div class="vf-section-head">
              <h4>基本信息</h4>
              <span>带 <em>*</em> 为必填项</span>
            </div>

            <div class="vf-form-grid">
              <div class="vf-form-field">
                <label>{{ roleLabel }}</label>
                <input class="vf-input" :value="preview.destDeptName || '—'" readonly />
              </div>
              <div class="vf-form-field">
                <label>联系电话</label>
                <input v-model="form.phone" class="vf-input" maxlength="32" placeholder="选填" />
              </div>
              <div class="vf-form-field">
                <label>经办人</label>
                <input v-model="form.agentName" class="vf-input" maxlength="32" placeholder="选填" />
              </div>
              <div class="vf-form-field span-2">
                <label>结算方式</label>
                <input class="vf-input" :value="settleText" readonly />
              </div>
              <div class="vf-form-field" :class="{ invalid: !!fieldErrors.payChannel }">
                <label>收支方式<span v-if="netRequired" class="req">*</span></label>
                <select ref="channelRef" v-model="form.payChannelId" class="vf-select" @change="fieldErrors.payChannel = ''">
                  <option :value="null">请选择收支方式</option>
                  <option v-for="channel in channels" :key="channel.id" :value="channel.id">
                    {{ channelLabel(channel) }}
                  </option>
                </select>
                <span v-if="fieldErrors.payChannel" class="vf-form-error">{{ fieldErrors.payChannel }}</span>
              </div>
              <div class="vf-form-field span-3" :class="{ invalid: !!fieldErrors.summary }">
                <label>摘要<span class="req">*</span></label>
                <input
                  ref="summaryRef"
                  v-model="form.summary"
                  class="vf-input"
                  maxlength="200"
                  placeholder="例如：2026年12月广州对账"
                  @input="fieldErrors.summary = ''"
                />
                <span v-if="fieldErrors.summary" class="vf-form-error">{{ fieldErrors.summary }}</span>
              </div>
            </div>

            <div class="vf-account-card" :class="{ 'is-empty': !selectedChannel && netRequired }">
              <span class="vf-account-label">收付账户</span>
              <template v-if="selectedChannel">
                <strong>{{ selectedChannel.channelName }}</strong>
                <span>· {{ PAY_CHANNEL_TYPE_TEXT[selectedChannel.channelType] || '—' }}</span>
                <span v-if="selectedChannel.accountName">· 户名 {{ selectedChannel.accountName }}</span>
                <span v-if="selectedChannel.bankName">· {{ selectedChannel.bankName }}</span>
                <span v-if="selectedChannel.accountNo">· {{ selectedChannel.accountNo }}</span>
              </template>
              <span v-else>
                {{ netRequired ? '选择收支方式后带出账户快照。' : '本单净额为 0，无需收付。' }}
              </span>
            </div>

            <div class="vf-section-head" style="margin-top: 22px">
              <h4>车次汇总</h4>
            </div>
            <div class="br-table-card">
              <table class="br-detail-table">
                <thead>
                  <tr>
                    <th>子车次号</th>
                    <th>到车时间</th>
                    <th class="num">票数</th>
                    <th v-for="column in columns" :key="column.feeCode" class="num">{{ column.feeName }}</th>
                    <th class="num">本车次对账金额</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="row in tripSummaries" :key="row.trip.tripDestId">
                    <td class="mono">{{ row.trip.subTripNo }}</td>
                    <td class="mono">{{ formatDateTime(row.trip.arriveTime) }}</td>
                    <td class="num">{{ row.tickets }}</td>
                    <td v-for="column in columns" :key="column.feeCode" class="num">
                      {{ row.fees[column.feeCode] ? money(row.fees[column.feeCode]) : '—' }}
                    </td>
                    <td class="num pos">{{ money(row.net) }}</td>
                  </tr>
                </tbody>
                <tfoot>
                  <tr>
                    <td>合计</td>
                    <td>—</td>
                    <td class="num">{{ totalTickets }}</td>
                    <td v-for="column in columns" :key="column.feeCode" class="num">
                      {{ byCode[column.feeCode] ? money(byCode[column.feeCode]) : '—' }}
                    </td>
                    <td class="num">{{ money(net) }}</td>
                  </tr>
                </tfoot>
              </table>
            </div>

            <div class="vf-detail-section">
              <div class="vf-detail-title">
                <h4>费用明细</h4>
              </div>
              <div class="br-matrix-wrap">
                <table class="br-matrix">
                  <thead>
                    <tr>
                      <th class="l" style="min-width: 132px">运单号</th>
                      <th
                        v-for="column in columns"
                        :key="column.feeCode"
                        :class="column.sign === 1 ? 'plus' : 'minus'"
                      >
                        {{ column.feeName }}
                        <input
                          class="br-colchk"
                          type="checkbox"
                          :checked="columnState(column.feeCode) === 'all'"
                          :indeterminate.prop="columnState(column.feeCode) === 'some'"
                          :disabled="columnCellCount(column.feeCode) === 0"
                          title="整列勾选 / 取消"
                          @change="toggleColumn(column.feeCode, ($event.target as HTMLInputElement).checked)"
                        />
                      </th>
                      <th class="num">本票合计</th>
                    </tr>
                  </thead>
                  <tbody>
                    <template v-for="group in groups" :key="group.trip.tripDestId">
                      <tr class="grp">
                        <td colspan="12">
                          子车次 {{ group.trip.subTripNo }}
                          <span class="sub">
                            到车 {{ formatDateTime(group.trip.arriveTime) }} · 按重泡比分摊 {{ tripTickets(group) }} 票
                          </span>
                        </td>
                      </tr>
                      <tr v-for="waybill in visibleWaybills(group)" :key="waybill.waybillId">
                        <td class="l mono">
                          {{ waybill.waybillNo }}
                        </td>
                        <td v-for="cell in waybill.cells" :key="cell.feeCode" class="c">
                          <label
                            v-if="Number(cell.amount) !== 0"
                            class="br-cell"
                            :class="{ off: !isChecked(waybill, cell) }"
                            :title="cellTitle(cell)"
                          >
                            <input
                              class="chk"
                              type="checkbox"
                              :checked="isChecked(waybill, cell)"
                              @change="toggleCell(waybill, cell, ($event.target as HTMLInputElement).checked)"
                            />
                            <b>{{ money(cell.amount) }}</b>
                          </label>
                          <span v-else class="muted">—</span>
                        </td>
                        <td class="num ticket-total" :class="ticketTotal(waybill) < 0 ? 'neg' : 'pos'">
                          {{ money(ticketTotal(waybill)) }}
                        </td>
                      </tr>
                    </template>
                  </tbody>
                  <tfoot>
                    <tr>
                      <td class="l">已勾选合计（{{ checkedCount }} 条）</td>
                      <td v-for="column in columns" :key="column.feeCode" class="num">
                        {{ byCode[column.feeCode] ? money(byCode[column.feeCode]) : '—' }}
                      </td>
                      <td class="num">{{ money(net) }}</td>
                    </tr>
                  </tfoot>
                </table>
              </div>
            </div>

            <div v-if="error" class="vf-notice danger" style="margin-top: 14px">{{ error }}</div>
          </template>
          <div v-else-if="!loading" class="br-empty">试算无数据，请返回列表重新选择车次</div>
        </div>

        <div class="vf-modal-foot">
          <div>
            <div class="vf-total-box">
              <span>对账净额</span>
              <strong :class="{ negative: net < 0 }">{{ money(net) }}</strong>
            </div>
          </div>
          <div class="vf-foot-actions">
            <button type="button" class="vf-btn vf-btn-default" @click="close">取消</button>
            <button
              type="button"
              class="vf-btn vf-btn-primary"
              :disabled="submitting || !checkedCount"
              @click="submit"
            >
              {{ submitting ? '提交中…' : '确认发起' }}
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
import { getPayChannelOptions, previewBranchRecon, startBranchRecon } from '@/api/finance'
import type {
  BranchReconCell,
  BranchReconCellKey,
  BranchReconPreview,
  BranchReconTripRow,
  BranchReconWaybillRow,
  PayChannel
} from '@/types/finance'
import { PAY_CHANNEL_TYPE_TEXT } from '@/utils/financeDict'
import { formatDateTime, formatMoney } from '@/utils/operationDict'
import { useUserStore } from '@/stores/user'
import '@/views/finance/verification/verification.css'
import '../branchRecon.css'

defineOptions({ name: 'StartReconDrawer' })

const props = defineProps<{
  modelValue: boolean
  tripDestIds: number[]
  /** 首页勾选的运单：tripDestId → waybillId[]；缺省表示该车次全部运单 */
  includedWaybillIds: Record<number, number[]>
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  done: [billId: number]
}>()

const userStore = useUserStore()

const dialogRef = ref<HTMLElement>()
const summaryRef = ref<HTMLInputElement>()
const channelRef = ref<HTMLSelectElement>()

const loading = ref(false)
const submitting = ref(false)
const closing = ref(false)
const preview = ref<BranchReconPreview | null>(null)
const channels = ref<PayChannel[]>([])
const checked = ref<Set<string>>(new Set())
const idemKey = ref('')
const error = ref('')
const baseline = ref('')

const form = reactive({
  summary: '',
  agentName: '',
  phone: '',
  payChannelId: null as number | null
})

const fieldErrors = reactive({
  summary: '',
  payChannel: ''
})

const DEST_CODES = ['FEE0012', 'FEE0019', 'FEE0020']

function num(value?: number | string | null): number {
  const n = Number(value ?? 0)
  return Number.isFinite(n) ? n : 0
}

function round2(value: number): number {
  return Math.round((value + Number.EPSILON) * 100) / 100
}

function money(value?: number | string | null): string {
  return formatMoney(num(value))
}

const columns = computed<BranchReconCell[]>(() => preview.value?.waybills[0]?.cells || [])

interface TripGroup {
  trip: BranchReconTripRow
  waybills: BranchReconWaybillRow[]
}

const groups = computed<TripGroup[]>(() => {
  const data = preview.value
  if (!data) return []
  return data.trips.map((trip) => ({
    trip,
    waybills: data.waybills.filter((waybill) => waybill.tripDestId === trip.tripDestId)
  }))
})

const settleText = computed(() => {
  const data = preview.value
  if (!data) return '—'
  if (data.settleMode === 2) {
    return `按比例 ${num(data.settleRatio).toFixed(4)}% · ${data.landingShareFormulaName || '落货分成'} v${data.landingShareFormulaVer ?? '—'}`
  }
  return '一票一议 · 不计算落货分成'
})

/** 净额为正表示公司收款、网点付款；为负表示公司付款、网点收款 */
const roleLabel = computed(() => (net.value > 0.004 ? '付款人' : '收款人'))

const netRequired = computed(() => Math.abs(net.value) > 0.004)

const selectedChannel = computed(
  () => channels.value.find((channel) => channel.id === form.payChannelId) || null
)

function channelLabel(channel: PayChannel) {
  const type = PAY_CHANNEL_TYPE_TEXT[channel.channelType]
  return type ? `${channel.channelName}（${type}）` : channel.channelName
}

/* ------------------------------ 勾选 ------------------------------ */

function inScope(waybill: BranchReconWaybillRow): boolean {
  const ids = props.includedWaybillIds[waybill.tripDestId]
  return !ids || ids.includes(waybill.waybillId)
}

function visibleWaybills(group: TripGroup): BranchReconWaybillRow[] {
  return group.waybills.filter(
    (waybill) =>
      inScope(waybill) &&
      waybill.cells.some((cell) => Number(cell.amount) !== 0 && isChecked(waybill, cell))
  )
}

function keyOf(waybill: BranchReconWaybillRow, cell: BranchReconCell): string {
  return `${waybill.waybillId}:${cell.feeCode}`
}

function isChecked(waybill: BranchReconWaybillRow, cell: BranchReconCell): boolean {
  return checked.value.has(keyOf(waybill, cell))
}

function toggleCell(waybill: BranchReconWaybillRow, cell: BranchReconCell, on: boolean) {
  const next = new Set(checked.value)
  if (on) next.add(keyOf(waybill, cell))
  else next.delete(keyOf(waybill, cell))
  checked.value = next
  error.value = ''
}

function toggleColumn(feeCode: string, on: boolean) {
  const next = new Set(checked.value)
  preview.value?.waybills.forEach((waybill) => {
    if (!inScope(waybill)) return
    waybill.cells.forEach((cell) => {
      if (cell.feeCode !== feeCode || Number(cell.amount) === 0) return
      if (on) next.add(keyOf(waybill, cell))
      else next.delete(keyOf(waybill, cell))
    })
  })
  checked.value = next
}

function columnCells(feeCode: string): Array<{ waybill: BranchReconWaybillRow; cell: BranchReconCell }> {
  const result: Array<{ waybill: BranchReconWaybillRow; cell: BranchReconCell }> = []
  preview.value?.waybills.forEach((waybill) => {
    if (!inScope(waybill)) return
    const cell = waybill.cells.find((item) => item.feeCode === feeCode)
    if (cell && Number(cell.amount) !== 0) result.push({ waybill, cell })
  })
  return result
}

function columnCellCount(feeCode: string): number {
  return columnCells(feeCode).length
}

function columnState(feeCode: string): 'all' | 'some' | 'none' {
  const cells = columnCells(feeCode)
  if (!cells.length) return 'none'
  const picked = cells.filter((item) => isChecked(item.waybill, item.cell)).length
  if (picked === 0) return 'none'
  return picked === cells.length ? 'all' : 'some'
}

function cellTitle(cell: BranchReconCell): string {
  const parts = [`${cell.feeName} ${money(cell.amount)}（${cell.sign === 1 ? '加项' : '减项'}）`]
  if (num(cell.occupied) > 0) parts.push(`原额 ${money(cell.original)}，已占用 ${money(cell.occupied)}`)
  if (cell.feeCode === 'RCP01' && cell.landingShareStatus !== undefined && cell.landingShareStatus !== 1) {
    parts.push('该票落货分成未计算，按 0 计入')
  }
  if (cell.feeCode === 'RCP01' && cell.calcRatio !== null && cell.calcRatio !== undefined) {
    parts.push(`分成比例 ${num(cell.calcRatio).toFixed(4)}%`)
  }
  return parts.join('；')
}

/* ------------------------------ 金额 ------------------------------ */

function ticketTotal(waybill: BranchReconWaybillRow): number {
  return round2(
    waybill.cells.reduce((sum, cell) => {
      if (!isChecked(waybill, cell)) return sum
      return sum + num(cell.amount) * (cell.sign === 1 ? 1 : -1)
    }, 0)
  )
}

const checkedCells = computed<Array<{ waybill: BranchReconWaybillRow; cell: BranchReconCell }>>(() => {
  const result: Array<{ waybill: BranchReconWaybillRow; cell: BranchReconCell }> = []
  preview.value?.waybills.forEach((waybill) => {
    waybill.cells.forEach((cell) => {
      if (isChecked(waybill, cell) && Number(cell.amount) !== 0) result.push({ waybill, cell })
    })
  })
  return result
})

const byCode = computed<Record<string, number>>(() => {
  const map: Record<string, number> = {}
  checkedCells.value.forEach(({ cell }) => {
    map[cell.feeCode] = round2(num(map[cell.feeCode]) + num(cell.amount))
  })
  return map
})

const checkedCount = computed(() => checkedCells.value.length)

const checkedTickets = computed(
  () => new Set(checkedCells.value.map(({ waybill }) => waybill.waybillId)).size
)

const receivable = computed(() => round2(num(byCode.value.INC02) + num(byCode.value.FEE0029)))
const landingShare = computed(() => round2(num(byCode.value.RCP01)))
const arrive = computed(() =>
  round2(DEST_CODES.reduce((sum, code) => sum + num(byCode.value[code]), 0))
)
const dispatchTransfer = computed(() =>
  round2(['FEE0022', 'FEE0026', 'FEE0023', 'FEE0027'].reduce((sum, code) => sum + num(byCode.value[code]), 0))
)
const payable = computed(() => round2(landingShare.value + arrive.value + dispatchTransfer.value))
const net = computed(() => round2(receivable.value - payable.value))

function tripTickets(group: TripGroup): number {
  return visibleWaybills(group).length
}

interface TripSummaryView {
  trip: BranchReconTripRow
  tickets: number
  fees: Record<string, number>
  net: number
}

const tripSummaries = computed<TripSummaryView[]>(() =>
  groups.value.map((group) => {
    const waybills = visibleWaybills(group)
    const fees: Record<string, number> = {}
    let net = 0
    waybills.forEach((waybill) => {
      waybill.cells.forEach((cell) => {
        if (Number(cell.amount) === 0 || !isChecked(waybill, cell)) return
        fees[cell.feeCode] = round2(num(fees[cell.feeCode]) + num(cell.amount))
        net += num(cell.amount) * (cell.sign === 1 ? 1 : -1)
      })
    })
    return { trip: group.trip, tickets: waybills.length, fees, net: round2(net) }
  })
)

const totalTickets = computed(() => tripSummaries.value.reduce((sum, row) => sum + row.tickets, 0))

/* ------------------------------ 初始化 ------------------------------ */

function snapshot(): string {
  return JSON.stringify({
    form: { ...form },
    checked: [...checked.value].sort()
  })
}

const isDirty = computed(() => !!baseline.value && snapshot() !== baseline.value)

function initChecked() {
  const data = preview.value
  if (!data) return
  const next = new Set<string>()
  data.waybills.forEach((waybill) => {
    if (!inScope(waybill)) return
    waybill.cells.forEach((cell) => {
      if (Number(cell.amount) !== 0) next.add(keyOf(waybill, cell))
    })
  })
  checked.value = next
}

async function loadChannels() {
  const direction = preview.value?.payDirection === 2 ? 2 : preview.value?.payDirection === 1 ? 1 : undefined
  try {
    channels.value = await getPayChannelOptions(direction, userStore.currentOrgId ?? null)
  } catch {
    channels.value = []
  }
}

async function load() {
  loading.value = true
  error.value = ''
  fieldErrors.summary = ''
  fieldErrors.payChannel = ''
  idemKey.value = `br-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
  baseline.value = ''
  try {
    preview.value = await previewBranchRecon({ tripDestIds: [...props.tripDestIds], items: [] })
    initChecked()
    form.summary = preview.value.defaultSummary || ''
    form.agentName = userStore.displayName || ''
    form.phone = ''
    form.payChannelId = null
    await loadChannels()
    baseline.value = snapshot()
    nextTick(() => summaryRef.value?.focus())
  } catch (err) {
    preview.value = null
    error.value = errorText(err) || '试算失败，请返回列表重试'
  } finally {
    loading.value = false
  }
}

function errorText(err: unknown): string {
  if (err instanceof Error) return err.message
  const message = (err as { message?: unknown })?.message
  return typeof message === 'string' ? message : ''
}

/* ------------------------------ 提交 ------------------------------ */

function buildItems(): BranchReconCellKey[] {
  const items: BranchReconCellKey[] = []
  checkedCells.value.forEach(({ waybill, cell }) => {
    items.push({ tripDestId: waybill.tripDestId, waybillId: waybill.waybillId, feeCode: cell.feeCode })
  })
  return items
}

async function submit() {
  if (!preview.value) return
  error.value = ''
  fieldErrors.summary = form.summary.trim() ? '' : '请填写摘要'
  fieldErrors.payChannel =
    netRequired.value && !form.payChannelId ? '净额不为 0 时必须选择收支方式' : ''
  if (!checkedCount.value) {
    error.value = '请至少勾选一个费用项；全部不勾选无法生成账单。'
    return
  }
  if (fieldErrors.summary || fieldErrors.payChannel) {
    if (fieldErrors.summary) summaryRef.value?.focus()
    else channelRef.value?.focus()
    return
  }
  submitting.value = true
  try {
    const detail = await startBranchRecon(
      {
        tripDestIds: [...props.tripDestIds],
        items: buildItems(),
        summary: form.summary.trim(),
        agentName: form.agentName || null,
        counterpartyPhone: form.phone || null,
        payChannelId: form.payChannelId
      },
      idemKey.value
    )
    emit('update:modelValue', false)
    emit('done', detail.bill.id)
    ElMessage.success('网点对账已发起，账单进入待审核')
  } catch (err) {
    error.value = errorText(err) || '发起对账失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}

async function close() {
  if (submitting.value || closing.value) return
  closing.value = true
  try {
    if (isDirty.value) {
      try {
        await ElMessageBox.confirm(
          '关闭后本次勾选与填写内容不会保留，确定关闭吗？',
          '未保存提示',
          {
            confirmButtonText: '仍然关闭',
            cancelButtonText: '继续编辑',
            type: 'warning',
            customClass: 'vf-unsaved-box',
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

watch(
  () => props.modelValue,
  (visible) => {
    if (visible) {
      load()
      window.addEventListener('keydown', onKeydown)
    } else {
      window.removeEventListener('keydown', onKeydown)
    }
  },
  { immediate: true }
)

onBeforeUnmount(() => window.removeEventListener('keydown', onKeydown))
</script>
