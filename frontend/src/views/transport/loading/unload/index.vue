<template>
  <div class="page-container">
    <div class="page-content unload-work">
      <div class="work-head">
        <el-button link type="primary" size="small" @click="backToList">← 返回到货卸车</el-button>
        <span class="work-title">到站卸车</span>
        <status-tag
          v-if="pageData"
          :type="subStatusTagType(pageData.dest.subStatus)"
          :text="subStatusText(pageData.dest.subStatus)"
        />
        <span v-if="isReadonly" class="readonly-tag">只读查看</span>
      </div>

      <div v-if="pageData" class="info-card">
        <div class="info-row1">
          <span class="trip-no mono">{{ pageData.dest.subTripNo || '—' }}</span>
          <span class="info-kv">车次名称 <b>{{ pageData.trip.tripName || '—' }}</b></span>
          <span class="info-kv">到车时间 <b>{{ formatDateTime(pageData.dest.arriveTime) }}</b></span>
          <span class="info-kv">目的网点 <b>{{ pageData.dest.destDeptName || '—' }}</b></span>
          <span class="info-kv">重量 <b>{{ formatQuantity(pageData.summary.weight) }} kg</b></span>
          <span class="info-kv">体积 <b>{{ formatQuantity(pageData.summary.volume) }} m³</b></span>
          <span class="info-kv">件数 <b>{{ formatQuantity(pageData.summary.quantity) }}</b></span>
          <template v-if="pageData.feeVisible">
            <span class="info-kv">
              到站卸车费
              <b :class="{ 'is-invalid': pageData.unloadFeeValid === false }">
                {{ feeDraftInvalid ? '--' : feeText(pageData.arrivalUnloadFee, pageData.unloadFeeValid) }}
              </b>
            </span>
            <span class="info-kv">
              到站其他费
              <b :class="{ 'is-invalid': pageData.otherFeeValid === false }">
                {{ feeDraftInvalid ? '--' : feeText(pageData.arrivalOtherFee, pageData.otherFeeValid) }}
              </b>
            </span>
          </template>
          <span class="info-kv">
            到站付运输费 <b>{{ feeDraftInvalid ? '--' : formatMoney(pageData.arrivalTransportFee) }}</b>
          </span>
        </div>
        <div class="info-row2">
          <span class="rule-text">
            卸车规则：自提 → 到站待提 ｜ 送货上门 → 到站待送 ｜ 外转 → 到站待转 ｜ 大车直送 → 不参与末端卸车，保持分拨发车
          </span>
          <span class="summary-text">
            合计 {{ pageData.counts.all }} 票 · {{ formatQuantity(pageData.summary.quantity) }} 件 ·
            {{ formatQuantity(pageData.summary.weight) }} kg
          </span>
        </div>
      </div>

      <div v-if="pageData?.feeVisible" class="fee-card" :class="{ 'is-disabled': !feeEditable }">
        <div class="fee-head">
          <b>到站费用</b>
          <span class="fee-sub">
            按子车次 {{ pageData.dest.subTripNo }} 落库；「到站付运输费」按本网点取数、只读，不参与本子车次分摊
          </span>
          <span v-if="isReadonly" class="fee-tag">只读查看，费用区禁用</span>
          <span v-else-if="pageData.dest.subStatus < 30" class="fee-tag is-warn">未到站，整区禁用</span>
          <span v-else-if="!pageData.feeEditable && !(pageData.counts.all > 0)" class="fee-tag is-warn">
            无可分摊单元
          </span>
          <span
            v-if="feeSaveText"
            class="fee-save-state"
            :class="{ 'is-error': feeSaveState === 'error' }"
          >
            {{ feeSaveText }}
          </span>
        </div>
        <div class="fee-row">
          <div class="fee-field">
            <label>到站卸车费(元)</label>
            <el-input-number
              v-model="feeDraft.unloadFee"
              class="fee-input"
              placeholder="请输入"
              :min="0"
              :precision="2"
              :step="100"
              :controls="false"
              :disabled="!feeEditable"
              @update:model-value="onFeeChanged"
            />
          </div>
          <div class="fee-field">
            <label>到站其他费(元)</label>
            <el-input-number
              v-model="feeDraft.otherFee"
              class="fee-input"
              placeholder="请输入"
              :min="0"
              :precision="2"
              :step="100"
              :controls="false"
              :disabled="!feeEditable"
              @update:model-value="onFeeChanged"
            />
          </div>
          <div class="fee-field">
            <label>到站付运输费(元)</label>
            <div class="fee-readonly" title="发车页按目的网点录入，只读不可修改">
              <span class="fee-readonly__value">
                {{ feeDraftInvalid ? '--' : formatMoney(pageData.arrivalTransportFee) }}
              </span>
              <span class="fee-note">只读</span>
            </div>
          </div>
          <div class="fee-field fee-field--wide">
            <label>分摊方式</label>
            <div class="fee-alloc">按本车统一分摊方式：{{ pageData.allocMethodName || '—' }}</div>
          </div>
          <div class="fee-total">
            <label>分摊预览合计</label>
            <b>{{ feeDraftInvalid ? '--' : formatMoney(feePreview?.total ?? feeTotal) }}</b>
            <span>
              卸车费 {{ feeDraftInvalid ? '--' : formatMoney(feePreview?.unloadFee ?? feeDraft.unloadFee) }} · 其他费
              {{ feeDraftInvalid ? '--' : formatMoney(feePreview?.otherFee ?? feeDraft.otherFee) }}
            </span>
          </div>
          <div class="fee-acts">
            <el-button size="small" @click="feeDetailOpen = !feeDetailOpen">
              {{ feeDetailOpen ? '收起逐票明细' : '展开逐票明细' }}
            </el-button>
          </div>
        </div>

        <p v-if="feeDraftInvalid" class="fee-alert">
          原到站费用已失效，金额已清空，请重新录入，录入后自动保存并重新生效。
        </p>

        <div v-if="feeDetailOpen" class="fee-detail">
          <table class="fee-detail__table">
            <thead>
              <tr>
                <th style="width: 150px">运单号</th>
                <th class="num" style="width: 64px">件数</th>
                <th class="num" style="width: 110px">分摊基数</th>
                <th class="num" style="width: 74px">占比</th>
                <th class="num" style="width: 104px">卸车费分摊</th>
                <th class="num" style="width: 104px">其他费分摊</th>
                <th class="num" style="width: 96px">小计</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="unit in feePreview?.units || []" :key="unit.tripWaybillId">
                <td class="mono">{{ unit.waybillNo }}</td>
                <td class="num">{{ unit.quantity ?? '—' }}</td>
                <td class="num">{{ formatQuantity(unit.basis) }}</td>
                <td class="num">{{ formatPercent(unit.ratio) }}</td>
                <td class="num">{{ formatMoney(unit.fees?.FEE0019) }}</td>
                <td class="num">{{ formatMoney(unit.fees?.FEE0020) }}</td>
                <td class="num">{{ formatMoney(unit.allocatedFee) }}</td>
              </tr>
              <tr v-if="!(feePreview?.units || []).length">
                <td colspan="7" class="empty-cell">暂无可分摊明细</td>
              </tr>
            </tbody>
            <tfoot v-if="(feePreview?.units || []).length">
              <tr>
                <td>合计</td>
                <td class="num">—</td>
                <td class="num">—</td>
                <td class="num">100%</td>
                <td class="num">{{ formatMoney(feePreview?.unloadFee) }}</td>
                <td class="num">{{ formatMoney(feePreview?.otherFee) }}</td>
                <td class="num"><b>{{ formatMoney(feePreview?.total) }}</b></td>
              </tr>
            </tfoot>
          </table>
        </div>
      </div>

      <div class="table-card">
        <div class="work-tabs">
          <div
            v-for="item in tabDefs"
            :key="item.key"
            class="work-tab"
            :class="{ 'is-on': tab === item.key }"
            @click="switchTab(item.key)"
          >
            {{ item.label }}<span class="tab-badge">{{ item.count }}</span>
          </div>
        </div>

        <div class="work-toolbar">
          <div class="work-toolbar__left">
            <template v-if="isReadonly">
              <span class="toolbar-hint">只读查看：不提供到站/卸车操作；如需操作请返回到货卸车列表</span>
            </template>
            <template v-else>
              <el-button
                v-if="tab !== 'done'"
                type="primary"
                :disabled="!canUnloadAction"
                @click="openUnloadDialog"
              >
                卸车({{ pendingSelected.length }})
              </el-button>
              <el-button
                v-if="tab !== 'pending'"
                :disabled="!doneSelected.length"
                @click="openCancelUnloadDialog"
              >
                取消卸车
              </el-button>
              <span class="toolbar-hint">已选 {{ selected.length }} 条</span>
            </template>
          </div>
          <div class="work-toolbar__right">
            <el-button size="small" @click="resetWork">重置筛选</el-button>
            <column-setting-trigger
              :schema="schema"
              :states="states"
              :loading="columnLoading"
              :saving="columnSaving"
              size="small"
              @update:states="onStatesUpdate"
              @save="handleColumnSave"
              @reset="handleColumnReset"
            />
            <el-pagination
              v-model:current-page="page"
              v-model:page-size="pageSize"
              class="table-pager"
              size="small"
              background
              :total="total"
              :page-sizes="[20, 50, 100]"
              layout="total, sizes, prev, pager, next"
              @current-change="loadPage"
              @size-change="handleSizeChange"
            />
          </div>
        </div>

        <div class="work-table">
          <smart-table
            ref="tableRef"
            v-loading="loading"
            :data="records"
            row-key="tripWaybillId"
            height="100%"
            border
            scrollbar-always-on
            show-overflow-tooltip
            :empty-text="emptyText"
            :column-order="columnOrder"
            :column-hidden="hiddenKeys"
            @selection-change="onSelectionChange"
          >
            <el-table-column v-if="!isReadonly" type="selection" width="50" fixed="left" />
            <el-table-column type="index" label="序号" width="70" align="center" fixed="left" :index="indexMethod" />

            <el-table-column
              v-for="def in visibleColumns"
              :key="def.key"
              :prop="def.prop"
              :label="def.label"
              :min-width="def.minWidth || 90"
              :align="def.align"
              :fixed="def.key === 'waybillNo' ? 'left' : undefined"
            >
              <template #default="{ row }">
                <el-button
                  v-if="def.kind === 'link'"
                  link
                  type="primary"
                  size="small"
                  class="mono"
                  @click="openWaybill(row)"
                >
                  {{ row.waybillNo }}
                </el-button>
                <status-tag
                  v-else-if="def.kind === 'status'"
                  :type="statusTagType(row.status)"
                  :text="statusText(row.status)"
                />
                <span v-else-if="def.kind === 'money'">{{ formatMoney(numberValue(row, def.prop)) }}</span>
                <span v-else-if="def.kind === 'quantity'">{{ formatQuantity(numberValue(row, def.prop)) }}</span>
                <span v-else-if="def.kind === 'datetime'">{{ formatDateTime(dateValue(row, def.prop)) }}</span>
                <span v-else class="cell-text">{{ textValue(row, def.prop) }}</span>
              </template>
            </el-table-column>
          </smart-table>
        </div>
      </div>
    </div>

    <unload-confirm-dialog
      v-model="unloadDialog.visible"
      :trip-id="tripId"
      :dest-id="destId"
      :sub-trip-no="pageData?.dest.subTripNo"
      :trip-name="pageData?.trip.tripName"
      :rows="unloadDialog.rows"
      :zero-ticket="unloadDialog.zero"
      :fee-visible="!!pageData?.feeVisible"
      :unload-fee="pageData?.arrivalUnloadFee"
      :other-fee="pageData?.arrivalOtherFee"
      :unload-fee-valid="pageData?.unloadFeeValid"
      :other-fee-valid="pageData?.otherFeeValid"
      @done="onUnloadDone"
    />
    <cancel-unload-dialog
      v-model="cancelUnloadDialog.visible"
      :trip-id="tripId"
      :dest-id="destId"
      :sub-trip-no="pageData?.dest.subTripNo"
      :rows="cancelUnloadDialog.rows"
      @done="onCancelUnloadDone"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import SmartTable from '@/components/base/SmartTable.vue'
import StatusTag from '@/components/base/StatusTag.vue'
import ColumnSettingTrigger from '@/components/base/ColumnSettingTrigger.vue'
import type { ColumnDef, ColumnItemState } from '@/composables/useColumnConfig'
import { useColumnConfig } from '@/composables/useColumnConfig'
import { getUnloadPage, previewArrivalFees, saveArrivalFees } from '@/api/transport'
import type { ArrivalFeeResult, UnloadRecord, UnloadPage } from '@/types/transport'
import { formatDateTime, formatMoney, formatQuantity, statusTagType, statusText } from '@/utils/operationDict'
import { subStatusTagType, subStatusText } from '@/utils/transportDict'
import UnloadConfirmDialog from './components/UnloadConfirmDialog.vue'
import CancelUnloadDialog from './components/CancelUnloadDialog.vue'

defineOptions({ name: 'TransportUnload' })

type UnloadCellKind = 'text' | 'link' | 'status' | 'money' | 'quantity' | 'datetime'

interface UnloadColumn extends ColumnDef {
  kind?: UnloadCellKind
  prop: string
}

const route = useRoute()
const router = useRouter()

const tripId = computed(() => Number(route.query.tripId || 0))
const destId = computed(() => Number(route.query.destId || 0))
const readonlyParam = computed(() => route.query.readonly === '1')

const loading = ref(false)
const pageData = ref<UnloadPage | null>(null)
const records = ref<UnloadRecord[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const tab = ref<'all' | 'pending' | 'done'>('pending')
const selected = ref<UnloadRecord[]>([])
const tableRef = ref<InstanceType<typeof SmartTable>>()

const schema = reactive<UnloadColumn[]>([
  { key: 'waybillNo', label: '运单号', prop: 'waybillNo', minWidth: 150, kind: 'link', filterType: 'none', locked: true },
  { key: 'status', label: '运单状态', prop: 'status', minWidth: 96, kind: 'status', filterType: 'none' },
  { key: 'routeEndTypeName', label: '路由类型', prop: 'routeEndTypeName', minWidth: 84, kind: 'text', filterType: 'none' },
  { key: 'deliveryMethodName', label: '送货方式', prop: 'deliveryMethodName', minWidth: 92, kind: 'text', filterType: 'none' },
  { key: 'destName', label: '目的地', prop: 'destName', minWidth: 120, kind: 'text', filterType: 'none' },
  { key: 'goodsName', label: '货物名称', prop: 'goodsName', minWidth: 110, kind: 'text', filterType: 'none' },
  { key: 'quantity', label: '数量', prop: 'quantity', minWidth: 66, kind: 'quantity', align: 'right', filterType: 'none' },
  { key: 'weight', label: '重量(kg)', prop: 'weight', minWidth: 90, kind: 'quantity', align: 'right', filterType: 'none' },
  { key: 'volume', label: '体积(m³)', prop: 'volume', minWidth: 90, kind: 'quantity', align: 'right', filterType: 'none' },
  { key: 'freightFee', label: '运费合计', prop: 'freightFee', minWidth: 100, kind: 'money', align: 'right', filterType: 'none' },
  { key: 'receiverName', label: '收货人', prop: 'receiverName', minWidth: 90, kind: 'text', filterType: 'none' },
  { key: 'receiverPhone', label: '收货电话', prop: 'receiverPhone', minWidth: 120, kind: 'text', filterType: 'none' },
  { key: 'createTime', label: '开单时间', prop: 'createTime', minWidth: 150, kind: 'datetime', filterType: 'none' },
  { key: 'remark', label: '备注', prop: 'remark', minWidth: 120, kind: 'text', filterType: 'none' },

  { key: 'deliveryFee', label: '送货费', prop: 'deliveryFee', minWidth: 96, kind: 'money', align: 'right', filterType: 'none', defaultHidden: true },
  { key: 'collectFee', label: '代收运费', prop: 'collectFee', minWidth: 100, kind: 'money', align: 'right', filterType: 'none', defaultHidden: true }
])

const {
  states,
  loading: columnLoading,
  saving: columnSaving,
  isVisible,
  columnOrder,
  hiddenKeys,
  load: loadColumnConfig,
  save: saveColumnConfig,
  reset: resetColumnConfig
} = useColumnConfig('transport.unload', schema)

const visibleColumns = computed(() => schema.filter((item) => isVisible(item.key)))

const feeDraftDestId = ref<number | null>(null)
const feeDraft = reactive<{ unloadFee: number | undefined; otherFee: number | undefined }>({
  unloadFee: undefined,
  otherFee: undefined
})
const feePreview = ref<ArrivalFeeResult | null>(null)
const feeSaving = ref(false)
const feeSaveState = ref<'idle' | 'saving' | 'saved' | 'error'>('idle')
const feeSavedAt = ref('')
const feeDetailOpen = ref(false)
let feeAutoSaveTimer: number | undefined
let feeAutoSavePending = false

const unloadDialog = reactive<{ visible: boolean; rows: UnloadRecord[]; zero: boolean }>({
  visible: false,
  rows: [],
  zero: false
})
const cancelUnloadDialog = reactive<{ visible: boolean; rows: UnloadRecord[] }>({
  visible: false,
  rows: []
})

const isReadonly = computed(() => readonlyParam.value || !!pageData.value?.readonly)
const feeEditable = computed(() => !isReadonly.value && !!pageData.value?.feeEditable)
const feeDraftInvalid = computed(
  () => !!pageData.value && (pageData.value.unloadFeeValid === false || pageData.value.otherFeeValid === false)
)
const feeTotal = computed(() => Number(feeDraft.unloadFee || 0) + Number(feeDraft.otherFee || 0))

const pendingSelected = computed(() => selected.value.filter((row) => !row.unloaded))
const doneSelected = computed(() => selected.value.filter((row) => !!row.unloaded))

const canUnloadAction = computed(() => {
  if (isReadonly.value || !pageData.value) return false
  if ((pageData.value.counts.pending || 0) === 0) return true
  return pendingSelected.value.length > 0
})

const tabDefs = computed(() => [
  { key: 'all' as const, label: '全部', count: pageData.value?.counts.all || 0 },
  { key: 'pending' as const, label: '未卸车', count: pageData.value?.counts.pending || 0 },
  { key: 'done' as const, label: '已卸车', count: pageData.value?.counts.done || 0 }
])

const emptyText = computed(() => {
  if (loading.value) return ' '
  if (!pageData.value || pageData.value.counts.all === 0) {
    return '本子车次无末端卸车运单（大车直送不参与末端卸车）'
  }
  return tab.value === 'done' ? '暂无已卸车运单' : '暂无未卸车运单'
})

function feeText(value?: number, valid?: boolean): string {
  if (value === undefined || value === null) return '未录入'
  return valid === false ? `已失效（${formatMoney(value)}）` : formatMoney(value)
}

function formatPercent(value?: number): string {
  if (value === undefined || value === null) return '—'
  return `${(Number(value) * 100).toFixed(1)}%`
}

function textValue(row: UnloadRecord, prop: string): string {
  const value = row[prop as keyof UnloadRecord]
  return value === undefined || value === null || value === '' ? '—' : String(value)
}

function numberValue(row: UnloadRecord, prop: string): number | undefined {
  const value = row[prop as keyof UnloadRecord]
  return value === undefined || value === null || value === '' ? undefined : Number(value)
}

function dateValue(row: UnloadRecord, prop: string): string | undefined {
  const value = row[prop as keyof UnloadRecord]
  return typeof value === 'string' ? value : undefined
}

function indexMethod(index: number): number {
  return (page.value - 1) * pageSize.value + index + 1
}

function backToList() {
  router.push('/transport/loading/unload-list')
}

function openWaybill(row: UnloadRecord) {
  router.push(`/operation/waybill/${row.waybillId}`)
}

async function loadPage() {
  if (!tripId.value || !destId.value) {
    ElMessage.warning('缺少车次或子车次参数')
    return
  }
  loading.value = true
  try {
    const result = await getUnloadPage(tripId.value, destId.value, {
      tab: tab.value,
      page: page.value,
      pageSize: pageSize.value
    })
    pageData.value = result
    records.value = result.records || []
    total.value = result.total || 0
    selected.value = []
    tableRef.value?.getTable()?.clearSelection?.()
    initFeeDraft(result)
  } catch {
    records.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function initFeeDraft(result: UnloadPage) {
  if (result.feeVisible && feeDraftDestId.value !== result.dest.destId) {
    feeDraftDestId.value = result.dest.destId
    // 费用已失效：不回显旧金额，清空让用户重新录入
    const invalid = result.unloadFeeValid === false || result.otherFeeValid === false
    feeDraft.unloadFee = invalid ? undefined : Number(result.arrivalUnloadFee || 0)
    feeDraft.otherFee = invalid ? undefined : Number(result.arrivalOtherFee || 0)
    feeDetailOpen.value = false
    feePreview.value = null
    if (invalid) return
  }
  if (feeEditable.value) {
    void refreshFeePreview()
  }
}

function onFeeChanged() {
  scheduleFeeAutoSave()
}

/** 输入即自动保存：防抖 700ms，落库同时重算分摊与毛利 */
function scheduleFeeAutoSave() {
  if (!feeEditable.value) return
  if (feeAutoSaveTimer) window.clearTimeout(feeAutoSaveTimer)
  feeAutoSaveTimer = window.setTimeout(() => {
    feeAutoSaveTimer = undefined
    void autoSaveFees()
  }, 700)
}

async function autoSaveFees() {
  if (!feeEditable.value) return
  if (feeSaving.value) {
    // 保存进行中又改了值：标记待保存，本轮结束后再存一次，保证最后输入一定落库
    feeAutoSavePending = true
    return
  }
  feeSaving.value = true
  feeSaveState.value = 'saving'
  try {
    const result = await saveArrivalFees(tripId.value, destId.value, {
      unloadFee: Number(feeDraft.unloadFee || 0),
      otherFee: Number(feeDraft.otherFee || 0)
    })
    feePreview.value = result
    if (pageData.value) {
      pageData.value.arrivalUnloadFee = result.unloadFee
      pageData.value.arrivalOtherFee = result.otherFee
      pageData.value.unloadFeeValid = result.unloadFeeValid
      pageData.value.otherFeeValid = result.otherFeeValid
    }
    feeSaveState.value = 'saved'
    feeSavedAt.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })
  } catch {
    feeSaveState.value = 'error'
  } finally {
    feeSaving.value = false
    if (feeAutoSavePending) {
      feeAutoSavePending = false
      scheduleFeeAutoSave()
    }
  }
}

const feeSaveText = computed(() => {
  switch (feeSaveState.value) {
    case 'saving':
      return '保存中…'
    case 'saved':
      return `已自动保存 ${feeSavedAt.value}`
    case 'error':
      return '自动保存失败，修改后重试'
    default:
      return ''
  }
})

async function refreshFeePreview() {
  if (!feeEditable.value || feeDraftInvalid.value) {
    feePreview.value = null
    return
  }
  try {
    feePreview.value = await previewArrivalFees(tripId.value, destId.value, {
      unloadFee: Number(feeDraft.unloadFee || 0),
      otherFee: Number(feeDraft.otherFee || 0)
    })
  } catch {
    feePreview.value = null
  }
}

function switchTab(next: 'all' | 'pending' | 'done') {
  if (tab.value === next) return
  tab.value = next
  page.value = 1
  selected.value = []
  tableRef.value?.getTable()?.clearSelection?.()
  loadPage()
}

function handleSizeChange() {
  page.value = 1
  loadPage()
}

function resetWork() {
  tab.value = 'all'
  page.value = 1
  selected.value = []
  tableRef.value?.getTable()?.clearSelection?.()
  loadPage()
}

function onSelectionChange(rows: UnloadRecord[]) {
  selected.value = rows
}

function openUnloadDialog() {
  if (!canUnloadAction.value || !pageData.value) return
  const rows = (pageData.value.counts.pending || 0) === 0 ? [] : pendingSelected.value
  unloadDialog.rows = [...rows]
  unloadDialog.zero = rows.length === 0
  unloadDialog.visible = true
}

function openCancelUnloadDialog() {
  if (!doneSelected.value.length) return
  cancelUnloadDialog.rows = [...doneSelected.value]
  cancelUnloadDialog.visible = true
}

function onUnloadDone() {
  selected.value = []
  tableRef.value?.getTable()?.clearSelection?.()
  loadPage()
}

function onCancelUnloadDone() {
  selected.value = []
  tableRef.value?.getTable()?.clearSelection?.()
  loadPage()
}

function handleColumnSave() {
  void saveColumnConfig().then(() => loadPage())
}

function handleColumnReset() {
  void resetColumnConfig().then(() => {
    tableRef.value?.resetColumnWidths()
    loadPage()
  })
}

function onStatesUpdate(next: ColumnItemState[]) {
  states.value = next
}

onMounted(() => {
  // 列配置不阻塞列表首屏
  void loadColumnConfig()
  loadPage()
})

onBeforeUnmount(() => {
  if (feeAutoSaveTimer) window.clearTimeout(feeAutoSaveTimer)
})
</script>

<style scoped>
.unload-work {
  gap: 12px;
  overflow: hidden;
}

.work-head {
  display: flex;
  align-items: center;
  gap: 10px;
  flex: none;
}

.work-title {
  font-size: var(--font-size-large);
  font-weight: 600;
  color: var(--color-text-primary);
}

.readonly-tag {
  padding: 0 8px;
  border-radius: var(--radius-xs);
  background: var(--color-bg-subtle);
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
  line-height: 22px;
}

.info-card {
  flex: none;
  padding: 10px 14px;
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-md);
  background: var(--color-bg-subtle);
}

.info-row1 {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 18px;
}

.info-row2 {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-top: 6px;
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
}

.trip-no {
  font-size: 15px;
  font-weight: 700;
  color: var(--color-text-primary);
}

.info-kv {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
  white-space: nowrap;
}

.info-kv b {
  color: var(--color-text-primary);
  font-weight: 600;
}

.info-kv b.is-invalid {
  color: var(--color-warning);
}

.rule-text {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.summary-text {
  flex: none;
  font-family: var(--font-family-number);
}

.fee-card {
  flex: none;
  padding: 10px 14px 12px;
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-md);
}

.fee-card.is-disabled {
  background: var(--color-bg-subtle);
}

.fee-head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 8px;
}

.fee-sub {
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
}

.fee-tag {
  padding: 0 7px;
  border-radius: var(--radius-xs);
  background: var(--color-bg-subtle);
  color: var(--color-text-secondary);
  font-size: 11.5px;
  line-height: 20px;
}

.fee-tag.is-warn {
  color: var(--color-warning);
  background: var(--color-warning-light-9, #fdf6ec);
}

.fee-save-state {
  margin-left: auto;
  color: var(--color-text-placeholder);
  font-size: var(--font-size-extra-small);
}

.fee-save-state.is-error {
  color: var(--color-danger);
}

.fee-row {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 12px 20px;
}

.fee-field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  width: 130px;
}

.fee-field--wide {
  width: auto;
}

.fee-field label,
.fee-total label {
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
}

.fee-input {
  width: 100%;
}

.fee-readonly {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  width: 100%;
  height: 32px;
  padding: 0 10px;
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-xs);
  background: var(--color-bg-subtle);
  color: var(--color-text-primary);
  font-family: var(--font-family-number);
  box-sizing: border-box;
}

.fee-readonly__value {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.fee-note {
  color: var(--color-text-placeholder);
  font-size: 11px;
}

.fee-alloc {
  min-width: 200px;
  height: 30px;
  line-height: 30px;
  color: var(--color-text-primary);
  font-size: var(--font-size-extra-small);
}

.fee-total {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 150px;
}

.fee-total b {
  color: var(--color-primary);
  font-size: 17px;
  font-family: var(--font-family-number);
}

.fee-total span {
  color: var(--color-text-secondary);
  font-size: 11px;
  font-family: var(--font-family-number);
}

.fee-acts {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-left: auto;
}

.fee-alert {
  margin: 8px 0 0;
  padding: 6px 10px;
  border-radius: var(--radius-xs);
  background: var(--color-warning-light-9, #fdf6ec);
  color: var(--color-warning);
  font-size: var(--font-size-extra-small);
}

.fee-detail {
  margin-top: 10px;
  max-height: 260px;
  overflow: auto;
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-xs);
}

.fee-detail__table {
  width: 100%;
  border-collapse: collapse;
  font-size: var(--font-size-extra-small);
}

.fee-detail__table th,
.fee-detail__table td {
  padding: 6px 10px;
  border-bottom: 1px solid var(--color-border-light);
  text-align: left;
  white-space: nowrap;
}

.fee-detail__table th {
  position: sticky;
  top: 0;
  z-index: 1;
  background: var(--color-bg-subtle);
  color: var(--color-text-secondary);
  font-weight: 500;
}

.fee-detail__table .num {
  text-align: right;
  font-family: var(--font-family-number);
}

.fee-detail__table tfoot td {
  background: var(--color-bg-subtle);
  font-weight: 600;
}

.empty-cell {
  text-align: center !important;
  color: var(--color-text-placeholder);
}

.table-card {
  flex: 1;
  min-height: 0;
  min-width: 0;
  display: flex;
  flex-direction: column;
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-md);
  overflow: hidden;
}

.work-tabs {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 6px 14px 0;
  border-bottom: 1px solid var(--color-border-light);
  flex: none;
}

.work-tab {
  position: relative;
  padding: 6px 10px 9px;
  cursor: pointer;
  color: var(--color-text-secondary);
  font-size: var(--font-size-base);
  white-space: nowrap;
}

.work-tab.is-on {
  color: var(--color-primary);
  font-weight: 600;
}

.work-tab.is-on::after {
  content: '';
  position: absolute;
  left: 10px;
  right: 10px;
  bottom: -1px;
  height: 2px;
  border-radius: 2px;
  background: var(--color-primary);
}

.tab-badge {
  margin-left: 4px;
  padding: 0 6px;
  border-radius: 10px;
  background: var(--color-bg-subtle);
  color: var(--color-text-secondary);
  font-size: 11px;
  line-height: 18px;
}

.work-tab.is-on .tab-badge {
  background: var(--color-primary-light-9);
  color: var(--color-primary);
}

.work-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 14px;
  flex: none;
}

.work-toolbar__left,
.work-toolbar__right {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.work-toolbar__left {
  flex-wrap: wrap;
}

.toolbar-hint {
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
}

.work-table {
  flex: 1;
  min-height: 0;
  min-width: 0;
}

.mono {
  font-family: var(--font-family-number);
}

.cell-text {
  color: var(--color-text-primary);
}

.table-pager {
  margin-left: 4px;
}
</style>
