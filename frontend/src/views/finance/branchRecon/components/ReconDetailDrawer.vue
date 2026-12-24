<template>
  <teleport to="body">
    <div v-if="modelValue" class="vf-modal-mask br-detail-mask" @mousedown.self="close">
      <div class="vf-modal br-start-modal br-detail-modal" role="dialog" aria-modal="true" aria-labelledby="br-detail-title">
        <div class="vf-modal-head">
          <div>
            <h3 id="br-detail-title">对账详情</h3>
            <p v-if="bill">
              <span class="vf-strong">{{ bill.billNo }}</span>
              · {{ AUDIT_TEXT[bill.auditStatus] || '—' }}
              · {{ SETTLE_TEXT[bill.settleStatus] || '—' }}
              · {{ bill.counterpartyName || '—' }}
              · 共 {{ trips.length }} 个子车次 · {{ totalTickets }} 票
            </p>
          </div>
          <button type="button" class="vf-modal-close" aria-label="关闭" @click="close">×</button>
        </div>

        <div v-loading="loading" class="vf-modal-body">
          <template v-if="bill">
            <div class="vf-section-head">
              <h4>基本信息</h4>
            </div>

            <div class="vf-form-grid">
              <div class="vf-form-field">
                <label>{{ roleLabel }}</label>
                <input class="vf-input" :value="bill.counterpartyName || '—'" readonly />
              </div>
              <div class="vf-form-field">
                <label>联系电话</label>
                <input class="vf-input" :value="bill.counterpartyPhone || '—'" readonly />
              </div>
              <div class="vf-form-field">
                <label>经办人</label>
                <input class="vf-input" :value="bill.agentName || '—'" readonly />
              </div>
              <div class="vf-form-field span-2">
                <label>结算方式</label>
                <input class="vf-input" :value="settleText" readonly />
              </div>
              <div class="vf-form-field">
                <label>收支方式</label>
                <input class="vf-input" :value="channelText" readonly />
              </div>
              <div class="vf-form-field span-3">
                <label>摘要</label>
                <input class="vf-input" :value="bill.summary || '—'" readonly />
              </div>
            </div>

            <div class="vf-account-card" :class="{ 'is-empty': !hasAccount }">
              <span class="vf-account-label">收付账户</span>
              <template v-if="hasAccount">
                <strong>{{ bill.payChannelName || '—' }}</strong>
                <span v-if="bill.payChannelType">· {{ PAY_CHANNEL_TYPE_TEXT[bill.payChannelType] || '—' }}</span>
                <span v-if="bill.accountName">· 户名 {{ bill.accountName }}</span>
                <span v-if="bill.bankName">· {{ bill.bankName }}</span>
                <span v-if="bill.accountNo">· {{ bill.accountNo }}</span>
              </template>
              <span v-else>—</span>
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
                    <th v-for="column in FEE_ROWS" :key="column.code" class="num">{{ column.name }}</th>
                    <th class="num">本车次对账金额</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="trip in trips" :key="trip.tripDestId">
                    <td class="mono">{{ trip.subTripNo }}</td>
                    <td class="mono">{{ formatDateTime(trip.arriveTime) }}</td>
                    <td class="num">{{ trip.tickets }}</td>
                    <td v-for="column in FEE_ROWS" :key="column.code" class="num">
                      {{ trip.amounts[column.code] ? money(trip.amounts[column.code]) : '—' }}
                    </td>
                    <td class="num pos">{{ money(trip.net) }}</td>
                  </tr>
                </tbody>
                <tfoot>
                  <tr>
                    <td>合计</td>
                    <td>—</td>
                    <td class="num">{{ totalTickets }}</td>
                    <td v-for="column in FEE_ROWS" :key="column.code" class="num">
                      {{ feeTotals[column.code] ? money(feeTotals[column.code]) : '—' }}
                    </td>
                    <td class="num">{{ money(bill.netAmount) }}</td>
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
                      <th v-for="column in FEE_ROWS" :key="column.code" :class="column.sign === 1 ? 'plus' : 'minus'">
                        {{ column.name }}
                      </th>
                      <th class="num">本票合计</th>
                    </tr>
                  </thead>
                  <tbody>
                    <template v-for="trip in trips" :key="trip.tripDestId">
                      <tr class="grp">
                        <td colspan="12">
                          子车次 {{ trip.subTripNo }}
                          <span class="sub">
                            到车 {{ formatDateTime(trip.arriveTime) }} · 按重泡比分摊 {{ trip.tickets }} 票
                          </span>
                        </td>
                      </tr>
                      <tr v-for="row in trip.rows" :key="row.key">
                        <td class="l mono">
                          {{ row.waybillNo }}
                          <span v-if="row.excludedCount" class="br-mini">剔除 {{ row.excludedCount }} 项</span>
                        </td>
                        <td v-for="column in FEE_ROWS" :key="column.code" class="c">
                          <b v-if="row.amounts[column.code]" class="br-amount">{{ money(row.amounts[column.code]) }}</b>
                          <span v-else class="muted">—</span>
                        </td>
                        <td class="num ticket-total" :class="row.net < 0 ? 'neg' : 'pos'">{{ money(row.net) }}</td>
                      </tr>
                    </template>
                  </tbody>
                  <tfoot>
                    <tr>
                      <td class="l">已勾选合计（{{ items.length }} 条）</td>
                      <td v-for="column in FEE_ROWS" :key="column.code" class="num">
                        {{ feeTotals[column.code] ? money(feeTotals[column.code]) : '—' }}
                      </td>
                      <td class="num">{{ money(bill.netAmount) }}</td>
                    </tr>
                  </tfoot>
                </table>
              </div>
            </div>
          </template>
          <div v-else-if="!loading" class="br-empty">未获取到对账单</div>
        </div>

        <div class="vf-modal-foot">
          <div class="vf-total-box">
            <span>对账净额</span>
            <strong :class="{ negative: netAmount < 0 }">{{ money(netAmount) }}</strong>
          </div>
          <div class="vf-foot-actions">
            <button
              v-if="canUnaudit && bill?.auditStatus === 1 && bill?.settleStatus === 0"
              type="button"
              class="vf-btn vf-btn-default"
              @click="openAction('cancel-audit')"
            >
              取消审核
            </button>
            <button
              v-if="canSettle && bill?.auditStatus === 1 && bill?.settleStatus === 0"
              type="button"
              class="vf-btn vf-btn-primary"
              @click="openAction('settle')"
            >
              结算
            </button>
            <button
              v-if="canUnsettle && bill?.settleStatus === 1"
              type="button"
              class="vf-btn vf-btn-default"
              @click="openAction('cancel-settle')"
            >
              取消结算
            </button>
            <button
              v-if="canRevoke && bill && bill.auditStatus !== 1 && bill.settleStatus !== 1"
              type="button"
              class="vf-btn vf-btn-default"
              style="color: var(--color-danger)"
              @click="openAction('revoke')"
            >
              撤销
            </button>
            <button type="button" class="vf-btn vf-btn-default" @click="close">关闭</button>
          </div>
        </div>
      </div>
    </div>

    <bill-action-dialog v-model="actionVisible" :kind="actionKind" :bill="bill" @done="onActionDone" />
  </teleport>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import BillActionDialog from '@/views/finance/billCenter/components/BillActionDialog.vue'
import { getBranchReconDetail } from '@/api/finance'
import type { BillDetail, BillItem, BranchReconExcluded } from '@/types/finance'
import { AUDIT_TEXT, PAY_CHANNEL_TYPE_TEXT, SETTLE_TEXT } from '@/utils/financeDict'
import { formatDateTime, formatMoney } from '@/utils/operationDict'
import { useUserStore } from '@/stores/user'
import '@/views/finance/verification/verification.css'
import '../branchRecon.css'

defineOptions({ name: 'ReconDetailDrawer' })

const props = defineProps<{
  modelValue: boolean
  billId: number | null
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  changed: []
}>()

const userStore = useUserStore()
const canUnaudit = computed(() => userStore.hasPerm('finance:bill:unaudit'))
const canSettle = computed(() => userStore.hasPerm('finance:bill:settle'))
const canUnsettle = computed(() => userStore.hasPerm('finance:bill:unsettle'))
const canRevoke = computed(() => userStore.hasPerm('finance:bill:revoke'))

const loading = ref(false)
const detail = ref<BillDetail | null>(null)
const actionVisible = ref(false)
const actionKind = ref<'cancel-audit' | 'settle' | 'cancel-settle' | 'revoke'>('settle')

const FEE_ROWS = [
  { code: 'INC02', name: '到付运费', sign: 1 },
  { code: 'FEE0029', name: '代收款', sign: 1 },
  { code: 'RCP01', name: '落货分成', sign: 2 },
  { code: 'FEE0012', name: '到站付运输费', sign: 2 },
  { code: 'FEE0019', name: '到站卸车费', sign: 2 },
  { code: 'FEE0020', name: '到站其他费', sign: 2 },
  { code: 'FEE0022', name: '派送费', sign: 2 },
  { code: 'FEE0026', name: '派送其他费', sign: 2 },
  { code: 'FEE0023', name: '外转费', sign: 2 },
  { code: 'FEE0027', name: '外转送货费', sign: 2 }
]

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

const bill = computed(() => detail.value?.bill || null)
const items = computed<BillItem[]>(() => detail.value?.items || [])
const netAmount = computed(() => num(bill.value?.netAmount))

const roleLabel = computed(() => (netAmount.value > 0.004 ? '付款人' : '收款人'))

const settleText = computed(() => {
  const data = bill.value
  if (!data) return '—'
  if (data.settleMode === 2) {
    return `按比例 ${num(data.settleRatio).toFixed(4)}% · ${data.landingShareFormulaName || '落货分成'} v${data.landingShareFormulaVer ?? '—'}`
  }
  return '一票一议'
})

const channelText = computed(() => {
  const data = bill.value
  if (!data?.payChannelName) return '—'
  const type = data.payChannelType ? PAY_CHANNEL_TYPE_TEXT[data.payChannelType] : ''
  return type ? `${data.payChannelName}（${type}）` : data.payChannelName
})

const hasAccount = computed(() => {
  const data = bill.value
  return !!(data && (data.payChannelName || data.accountName || data.bankName || data.accountNo))
})

const excludedByWaybill = computed<Record<string, BranchReconExcluded[]>>(() => {
  const raw = bill.value?.excludedSummary
  if (!raw) return {}
  let parsed: BranchReconExcluded[] = []
  try {
    const value = JSON.parse(raw)
    parsed = Array.isArray(value) ? value : []
  } catch {
    return {}
  }
  const map: Record<string, BranchReconExcluded[]> = {}
  parsed.forEach((entry) => {
    const list = map[entry.waybillNo] || (map[entry.waybillNo] = [])
    list.push(entry)
  })
  return map
})

interface WaybillView {
  key: number
  waybillNo: string
  amounts: Record<string, number>
  net: number
  excludedCount: number
}

interface TripView {
  tripDestId: number
  subTripNo: string
  arriveTime?: string | null
  tickets: number
  amounts: Record<string, number>
  net: number
  rows: WaybillView[]
}

const trips = computed<TripView[]>(() => {
  const map = new Map<number, TripView>()
  items.value.forEach((item) => {
    const tripKey = num(item.tripDestId)
    let trip = map.get(tripKey)
    if (!trip) {
      trip = {
        tripDestId: tripKey,
        subTripNo: item.subTripNo || `子车次 #${tripKey}`,
        arriveTime: item.arriveTime,
        tickets: 0,
        amounts: {},
        net: 0,
        rows: []
      }
      map.set(tripKey, trip)
    }
    const waybillKey = num(item.sourceId)
    let row = trip.rows.find((entry) => entry.key === waybillKey)
    if (!row) {
      row = {
        key: waybillKey,
        waybillNo: item.sourceNo,
        amounts: {},
        net: 0,
        excludedCount: (excludedByWaybill.value[item.sourceNo] || []).length
      }
      trip.rows.push(row)
    }
    const amount = num(item.actualAmount)
    row.amounts[item.feeCode] = round2(num(row.amounts[item.feeCode]) + amount)
    row.net = round2(row.net + (item.sign === 2 ? -amount : amount))
    trip.amounts[item.feeCode] = round2(num(trip.amounts[item.feeCode]) + amount)
  })
  const result = [...map.values()]
  result.forEach((trip) => {
    trip.tickets = trip.rows.length
    trip.net = round2(trip.rows.reduce((sum, row) => sum + row.net, 0))
  })
  return result
})

const totalTickets = computed(() => trips.value.reduce((sum, trip) => sum + trip.tickets, 0))

const feeTotals = computed<Record<string, number>>(() => {
  const map: Record<string, number> = {}
  items.value.forEach((item) => {
    map[item.feeCode] = round2(num(map[item.feeCode]) + num(item.actualAmount))
  })
  return map
})

function close() {
  emit('update:modelValue', false)
}

function openAction(kind: typeof actionKind.value) {
  actionKind.value = kind
  actionVisible.value = true
}

function onActionDone() {
  actionVisible.value = false
  load()
  emit('changed')
}

async function load() {
  if (!props.billId) return
  loading.value = true
  try {
    detail.value = await getBranchReconDetail(props.billId)
  } catch {
    detail.value = null
  } finally {
    loading.value = false
  }
}

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape') close()
}

watch(
  () => [props.modelValue, props.billId] as const,
  ([visible]) => {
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