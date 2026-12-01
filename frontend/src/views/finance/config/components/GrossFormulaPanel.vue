<template>
  <div class="gross-panel">
    <div class="gross-main" v-loading="loading">
      <template v-if="formula">
        <div class="gross-toolbar">
          <div class="gross-toolbar__left">
            <span class="gross-title">当前公式</span>
            <el-tag size="small" type="info">v{{ formula.version }}</el-tag>
            <span class="gross-meta">
              最近修改：{{ formula.updatedBy || '—' }} · {{ formula.updatedAt || '—' }}
            </span>
          </div>
          <div class="gross-toolbar__right">
            <el-button @click="restoreDefault">恢复默认</el-button>
            <el-button v-if="canSave" type="primary" :loading="saving" @click="handleSave">
              保存公式
            </el-button>
          </div>
        </div>

        <div class="gross-alert">
          公式变量全部是<b>单票级</b>：该票收入项、该票返款（rebate_total）、该票分摊到的各成本项。
          「参与毛利」开关决定成本项默认是否进入公式，本页可取消或加回，保存后以本页为准。
          代收 / 代付为台账项，不进入公式。
        </div>

        <section class="gross-section">
          <div class="section-title">收入项（该票，加项）</div>
          <el-table :data="incomeCandidates" size="small" border class="gross-table">
            <el-table-column width="56" align="center">
              <template #default="{ row }">
                <el-checkbox v-model="draft.on[row.feeCode]" @change="scheduleTrial" />
              </template>
            </el-table-column>
            <el-table-column prop="feeCode" label="费用编码" width="110">
              <template #default="{ row }"><span class="mono">{{ row.feeCode }}</span></template>
            </el-table-column>
            <el-table-column prop="feeName" label="费用名称" min-width="140" />
            <el-table-column label="类型" width="84" align="center">
              <template #default><status-tag type="primary" text="收入" /></template>
            </el-table-column>
            <el-table-column prop="sourceField" label="取数来源" min-width="190">
              <template #default="{ row }"><span class="cell-source">{{ feeSourceLabel(row.sourceField) }}</span></template>
            </el-table-column>
            <el-table-column label="加减" width="96" align="center">
              <template #default><span class="side-add">加 +</span></template>
            </el-table-column>
            <el-table-column label="单票样例值" width="120" align="right">
              <template #default="{ row }">
                <span :class="draft.on[row.feeCode] ? '' : 'muted'">
                  {{ trialAmountText(row.feeCode, true) }}
                </span>
              </template>
            </el-table-column>
          </el-table>
        </section>

        <section class="gross-section">
          <div class="section-title">返款</div>
          <div class="rebate-row">
            <el-checkbox v-model="draft.rebateDeduct" @change="scheduleTrial">
              扣减该票返款（rebate_total）
            </el-checkbox>
            <span class="muted">未勾选则不扣返款；返款只扣一次，不重复计算</span>
            <span class="rebate-value">
              单票样例值：{{ draft.rebateDeduct ? signedMoney(-(trial?.rebateTotal || 0)) : '—' }}
            </span>
          </div>
        </section>

        <section class="gross-section">
          <div class="section-title">成本项（该票分摊）</div>
          <el-table :data="displayCostCandidates" size="small" border class="gross-table">
            <el-table-column width="56" align="center">
              <template #default="{ row }">
                <el-checkbox v-model="draft.on[row.feeCode]" @change="scheduleTrial" />
              </template>
            </el-table-column>
            <el-table-column prop="feeCode" label="费用编码" width="110">
              <template #default="{ row }"><span class="mono">{{ row.feeCode }}</span></template>
            </el-table-column>
            <el-table-column prop="feeName" label="费用名称" min-width="140" />
            <el-table-column label="类型" width="84" align="center">
              <template #default><status-tag type="success" text="成本" /></template>
            </el-table-column>
            <el-table-column prop="sourceField" label="取数来源" min-width="190">
              <template #default="{ row }"><span class="cell-source">{{ feeSourceLabel(row.sourceField) }}</span></template>
            </el-table-column>
            <el-table-column label="加减" width="96" align="center">
              <template #default="{ row }">
                <el-button
                  link
                  :type="draft.sign[row.feeCode] === 'sub' ? 'primary' : 'default'"
                  size="small"
                  @click="toggleCostSide(row.feeCode)"
                >
                  {{ draft.sign[row.feeCode] === 'sub' ? '减 −' : '加 +' }}
                </el-button>
              </template>
            </el-table-column>
            <el-table-column label="单票样例值" width="120" align="right">
              <template #default="{ row }">
                <span :class="draft.on[row.feeCode] ? '' : 'muted'">
                  {{ trialAmountText(row.feeCode, false) }}
                </span>
              </template>
            </el-table-column>
          </el-table>
        </section>

        <section class="gross-section">
          <div class="section-title">公式预览（实时生成）</div>
          <div class="formula-box">{{ formulaText }}</div>
        </section>

        <section class="gross-section">
          <div class="section-title">单票试算（最小计算单位 = 运单）</div>
          <div class="sample-bar">
            <span class="sample-label">样例车次</span>
            <el-select
              v-model="sampleTripId"
              size="small"
              class="sample-select"
              placeholder="选择已配载车次"
              @change="handleSampleTripChange"
            >
              <el-option
                v-for="trip in trips"
                :key="trip.id"
                :label="`${trip.tripNo}${trip.tripName ? ' · ' + trip.tripName : ''}`"
                :value="trip.id"
              />
            </el-select>
            <span class="sample-label">样例运单</span>
            <el-select
              v-model="sampleTripWaybillId"
              size="small"
              class="sample-select sample-select--wide"
              placeholder="选择已配载运单"
              :disabled="!sampleWaybills.length"
              @change="runTrial"
            >
              <el-option
                v-for="row in sampleWaybills"
                :key="row.tripWaybillId"
                :label="row.waybillNo"
                :value="row.tripWaybillId"
              />
            </el-select>
            <el-button size="small" :loading="trialLoading" @click="runTrial">重新试算</el-button>
          </div>

          <div v-if="!trial" class="trial-empty">
            {{ trialLoading ? '正在试算…' : '暂无可试算的已配载运单，请先完成装车配载' }}
          </div>
          <template v-else>
            <el-table :data="trialRows" size="small" border class="gross-table">
              <el-table-column prop="label" label="项目" width="230" />
              <el-table-column prop="amount" label="金额" width="150" align="right">
                <template #default="{ row }">
                  <span :class="row.amountClass">{{ row.amount }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="note" label="说明" />
            </el-table>
          </template>
        </section>

        <section class="gross-section">
          <div class="section-title">车次毛利 = Σ 已配载票毛利（对账校验）</div>
          <div v-if="trial?.tripCheck" class="check-grid">
            <div class="check-box">
              <div class="check-box__line">
                车次 <b>{{ currentTrip?.tripNo || trial.tripCheck.tripId }}</b> · 已配载
                {{ sampleWaybills.length }} 票
              </div>
              <div class="check-box__line">
                Σ票毛利 = <b>{{ signedMoney(trial.tripCheck.sumTicketGross) }}</b>
              </div>
              <div class="check-box__line">
                车次毛利 = <b>{{ signedMoney(trial.tripCheck.tripGross) }}</b>
              </div>
            </div>
            <div class="check-box check-box--result">
              <div class="check-box__line">
                对账差额：
                <b :class="trial.tripCheck.balanced ? 'ok' : 'warn'">
                  {{ signedMoney(trial.tripCheck.diff) }}
                </b>
                <status-tag
                  :type="trial.tripCheck.balanced ? 'success' : 'warning'"
                  :text="trial.tripCheck.balanced ? '校验通过' : '分摊异常'"
                />
              </div>
              <div class="muted check-box__hint">
                不一致视为分摊异常：逐票分摊之和须等于车次该成本项合计，尾差由最后一票吸收。未配载 / 已解除配载的票不计入车次汇总。
              </div>
            </div>
          </div>
          <div v-else class="trial-empty">样例运单未关联车次，暂无可对账数据</div>
        </section>

        <div class="gross-alert gross-alert--warn">
          校验：至少保留一个收入项；若所选收入项合计为 0 则拒绝保存（零收入校验）。保存后写入配置变更日志并升版本号。
        </div>
      </template>

      <el-empty v-else-if="!loading" description="毛利公式加载失败，请稍后重试" />
    </div>

    <div class="gross-history" v-loading="loading">
      <div class="gross-toolbar">
        <div class="gross-toolbar__left">
          <span class="gross-title">配置变更日志</span>
          <span class="gross-meta">保留最近 20 版；可回滚到带公式快照的历史版本</span>
        </div>
      </div>
      <el-table :data="formula?.history || []" size="small" border class="gross-table">
        <el-table-column label="版本" width="80" align="center">
          <template #default="{ row }">v{{ row.version }}</template>
        </el-table-column>
        <el-table-column prop="updatedAt" label="时间" width="180" />
        <el-table-column prop="updatedBy" label="操作人" width="130" />
        <el-table-column prop="summary" label="变更内容" />
        <el-table-column label="操作" width="90" align="center">
          <template #default="{ row }">
            <el-button
              v-if="canSave && row.items && row.items.length"
              link
              type="primary"
              size="small"
              :loading="rollbackVersion === row.version"
              @click="handleRollback(row)"
            >
              回滚
            </el-button>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import StatusTag from '@/components/base/StatusTag.vue'
import { getTripLoaded, getTripPage } from '@/api/transport'
import {
  getGrossFormula,
  rollbackGrossFormula,
  saveGrossFormula,
  trialGrossFormula
} from '@/api/system/grossFormula'
import { useUserStore } from '@/stores/user'
import { formatMoney } from '@/utils/operationDict'
import { feeSourceLabel } from '@/utils/feeSource'
import type {
  GrossFormula,
  GrossFormulaCandidate,
  GrossFormulaHistory,
  GrossFormulaItem,
  GrossFormulaTrial,
  LoadedRow,
  TripRecord
} from '@/types/transport'

defineOptions({ name: 'SystemGrossFormulaPanel' })

const userStore = useUserStore()
const canSave = computed(() => userStore.hasPerm('system:config:gross:save'))

const loading = ref(false)
const saving = ref(false)
const rollbackVersion = ref<number | null>(null)
const formula = ref<GrossFormula | null>(null)

const draft = reactive({
  rebateDeduct: true,
  on: {} as Record<string, boolean>,
  sign: {} as Record<string, 'add' | 'sub'>
})

const incomeCandidates = computed<GrossFormulaCandidate[]>(() => formula.value?.incomeCandidates || [])

/** 成本候选：后端只返回 profit_enabled=1 的项；已保存公式中额外项也要展示，避免保存时被静默丢弃 */
const displayCostCandidates = computed<GrossFormulaCandidate[]>(() => {
  const list = [...(formula.value?.costCandidates || [])]
  const seen = new Set(list.map((item) => item.feeCode))
  const incomeCodes = new Set(incomeCandidates.value.map((item) => item.feeCode))
  for (const item of formula.value?.items || []) {
    if (incomeCodes.has(item.feeCode) || seen.has(item.feeCode)) continue
    seen.add(item.feeCode)
    list.push({
      feeCode: item.feeCode,
      feeName: item.name,
      side: item.side,
      sourceField: '',
      readonly: false
    })
  }
  return list
})

const formulaText = computed(() => {
  const sequence: Array<{ sign: 'add' | 'sub'; name: string }> = []
  incomeCandidates.value.forEach((item) => {
    if (draft.on[item.feeCode]) sequence.push({ sign: 'add', name: item.feeName })
  })
  if (draft.rebateDeduct) sequence.push({ sign: 'sub', name: '返款合计' })
  displayCostCandidates.value.forEach((item) => {
    if (draft.on[item.feeCode]) {
      sequence.push({ sign: draft.sign[item.feeCode] || 'sub', name: item.feeName })
    }
  })
  if (!sequence.length) return '（未选择任何项）'
  return sequence
    .map((item, index) => {
      if (index === 0) return `${item.sign === 'sub' ? '− ' : ''}${item.name}`
      return `${item.sign === 'sub' ? '−' : '+'} ${item.name}`
    })
    .join(' ')
})

/* ------------------------------ 样例车次 / 运单 ------------------------------ */

const trips = ref<TripRecord[]>([])
const sampleTripId = ref<number | null>(null)
const sampleWaybills = ref<LoadedRow[]>([])
const sampleTripWaybillId = ref<number | null>(null)
const trial = ref<GrossFormulaTrial | null>(null)
const trialLoading = ref(false)

const currentTrip = computed(() => trips.value.find((item) => item.id === sampleTripId.value) || null)

const trialRows = computed(() => {
  if (!trial.value) return []
  const rows: Array<{ label: string; amount: string; note: string; amountClass?: string }> = [
    {
      label: '样例运单',
      amount: trial.value.waybillNo || '—',
      note: `车次 ${currentTrip.value?.tripNo || '—'} 已配载票中取一票；车次毛利只做汇总`
    }
  ]
  trial.value.incomeItems.forEach((line) => {
    rows.push({
      label: `该票 ${line.name}（加）`,
      amount: signedMoney(line.amount),
      note: '单票收入项'
    })
  })
  rows.push({
    label: '该票收入合计',
    amount: formatMoney(trial.value.incomeTotal),
    note: '已勾选收入项之和（现付 + 到付 + 回付 + 月结）',
    amountClass: 'strong'
  })
  rows.push({
    label: '该票返款',
    amount: `−${formatMoney(trial.value.rebateTotal)}`,
    note: 'rebate_total，只扣一次（未勾选则不扣）'
  })
  trial.value.costItems.forEach((line) => {
    rows.push({
      label: `该票分摊 ${line.name}（${line.side === 'sub' ? '减' : '加'}）`,
      amount: signedMoney(line.side === 'sub' ? -line.amount : line.amount),
      note: '单票分摊成本项'
    })
  })
  rows.push({
    label: '该票分摊成本合计',
    amount: `−${formatMoney(trial.value.costTotal)}`,
    note: '按车次分摊方式逐票分摊，逐票之和 = 车次该成本项合计',
    amountClass: 'strong'
  })
  rows.push({
    label: '该票毛利',
    amount: signedMoney(trial.value.gross),
    note: '= 收入 − 返款 − 分摊成本',
    amountClass: trial.value.gross < 0 ? 'strong danger' : 'strong ok'
  })
  return rows
})

/* ------------------------------ 数据加载 ------------------------------ */

function applyFormula(value: GrossFormula) {
  const itemMap = new Map(value.items.map((item) => [item.feeCode, item]))
  draft.rebateDeduct = value.rebateDeduct
  draft.on = {}
  draft.sign = {}
  value.incomeCandidates.forEach((item) => {
    const saved = itemMap.get(item.feeCode)
    draft.on[item.feeCode] = !!saved
    draft.sign[item.feeCode] = 'add'
  })
  const costMap = new Map<string, GrossFormulaCandidate>(
    (value.costCandidates || []).map((item) => [item.feeCode, item])
  )
  const incomeCodes = new Set(value.incomeCandidates.map((item) => item.feeCode))
  value.items.forEach((item) => {
    if (incomeCodes.has(item.feeCode) || costMap.has(item.feeCode)) return
    costMap.set(item.feeCode, {
      feeCode: item.feeCode,
      feeName: item.name,
      side: item.side,
      sourceField: '',
      readonly: false
    })
  })
  costMap.forEach((item) => {
    const saved = itemMap.get(item.feeCode)
    draft.on[item.feeCode] = !!saved
    draft.sign[item.feeCode] = saved?.side === 'add' ? 'add' : 'sub'
  })
}

function buildItems(): GrossFormulaItem[] {
  const items: GrossFormulaItem[] = []
  incomeCandidates.value.forEach((item) => {
    if (draft.on[item.feeCode]) {
      items.push({ feeCode: item.feeCode, name: item.feeName, side: 'add' })
    }
  })
  displayCostCandidates.value.forEach((item) => {
    if (draft.on[item.feeCode]) {
      items.push({
        feeCode: item.feeCode,
        name: item.feeName,
        side: draft.sign[item.feeCode] || 'sub'
      })
    }
  })
  return items
}

async function loadFormula() {
  loading.value = true
  try {
    const value = await getGrossFormula()
    formula.value = value
    applyFormula(value)
  } catch {
    formula.value = null
  } finally {
    loading.value = false
  }
}

async function loadTrips() {
  try {
    const result = await getTripPage({ page: 1, pageSize: 50 })
    trips.value = (result.records || []).filter((item) => (item.totalWaybillCount || 0) > 0)
    if (trips.value.length) {
      await handleSampleTripChange(trips.value[0].id)
    }
  } catch {
    trips.value = []
  }
}

async function handleSampleTripChange(tripId: number) {
  sampleTripId.value = tripId
  sampleWaybills.value = []
  sampleTripWaybillId.value = null
  trial.value = null
  try {
    const result = await getTripLoaded(tripId, { page: 1, pageSize: 100 })
    sampleWaybills.value = result.records || []
    sampleTripWaybillId.value = sampleWaybills.value[0]?.tripWaybillId ?? null
    await runTrial()
  } catch {
    sampleWaybills.value = []
  }
}

let trialTimer: ReturnType<typeof setTimeout> | null = null

function scheduleTrial() {
  if (trialTimer) clearTimeout(trialTimer)
  trialTimer = setTimeout(runTrial, 300)
}

async function runTrial() {
  if (!formula.value || !sampleTripWaybillId.value) return
  trialLoading.value = true
  try {
    trial.value = await trialGrossFormula({
      formula: { rebateDeduct: draft.rebateDeduct, items: buildItems() },
      tripWaybillId: sampleTripWaybillId.value,
      tripId: sampleTripId.value ?? undefined
    })
  } catch {
    trial.value = null
  } finally {
    trialLoading.value = false
  }
}

/* ------------------------------ 交互 ------------------------------ */

function toggleCostSide(feeCode: string) {
  draft.sign[feeCode] = draft.sign[feeCode] === 'add' ? 'sub' : 'add'
  scheduleTrial()
}

function restoreDefault() {
  incomeCandidates.value.forEach((item) => {
    draft.on[item.feeCode] = true
    draft.sign[item.feeCode] = 'add'
  })
  displayCostCandidates.value.forEach((item) => {
    draft.on[item.feeCode] = true
    draft.sign[item.feeCode] = 'sub'
  })
  draft.rebateDeduct = true
  scheduleTrial()
  ElMessage.info('已恢复默认勾选（未保存）')
}

function signedMoney(value: number | string | null | undefined) {
  const num = Number(value) || 0
  return `${num < 0 ? '−' : ''}¥${formatMoney(Math.abs(num))}`
}

function trialAmountText(feeCode: string, income: boolean) {
  if (!trial.value || !draft.on[feeCode]) return '—'
  const lines = income ? trial.value.incomeItems : trial.value.costItems
  const line = lines.find((item) => item.feeCode === feeCode)
  if (!line) return signedMoney(0)
  return signedMoney(line.side === 'sub' ? -line.amount : line.amount)
}

async function handleSave() {
  if (!formula.value) return
  const incomeChecked = incomeCandidates.value.filter((item) => draft.on[item.feeCode])
  if (!incomeChecked.length) {
    ElMessage.error('至少保留一个收入项')
    return
  }
  const items = buildItems()
  if (!items.length) {
    ElMessage.error('公式不能为空')
    return
  }
  if (trial.value && Number(trial.value.incomeTotal) <= 0) {
    ElMessage.error('样例收入为 0，无法试算，暂不能保存')
    return
  }
  saving.value = true
  try {
    const saved = await saveGrossFormula({
      version: formula.value.version,
      rebateDeduct: draft.rebateDeduct,
      items,
      summary: `公式调整（${items.length} 项）`
    })
    formula.value = saved
    applyFormula(saved)
    ElMessage.success(`公式已保存，当前 v${saved.version}`)
    scheduleTrial()
  } catch {
    // 请求层已提示
  } finally {
    saving.value = false
  }
}

async function handleRollback(row: GrossFormulaHistory) {
  if (!formula.value || !row.items?.length) return
  try {
    await ElMessageBox.confirm(
      `确定回滚到 v${row.version}？系统将以该版本公式生成新版本 v${formula.value.version + 1}，历史版本保留。`,
      '版本回滚',
      { type: 'warning', confirmButtonText: '确认回滚', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  rollbackVersion.value = row.version
  try {
    const saved = await rollbackGrossFormula({
      version: formula.value.version,
      targetVersion: row.version
    })
    formula.value = saved
    applyFormula(saved)
    ElMessage.success(`已回滚到 v${row.version}，生成新版本 v${saved.version}`)
    scheduleTrial()
  } catch {
    // 请求层已提示
  } finally {
    rollbackVersion.value = null
  }
}

onMounted(async () => {
  await loadFormula()
  await loadTrips()
})
</script>

<style scoped>
.gross-panel {
  min-width: 0;
}

.gross-main {
  min-width: 0;
}

.gross-history {
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px solid var(--color-border-light);
  min-width: 0;
}

.gross-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.gross-toolbar__left {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.gross-toolbar__right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.gross-title {
  font-size: var(--font-size-large);
  font-weight: var(--font-weight-semibold);
  color: var(--color-text-primary);
}

.gross-meta {
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
}

.gross-alert {
  padding: 8px 12px;
  border-radius: var(--radius-xs);
  background: var(--color-bg-page);
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
  line-height: 1.7;
  margin-bottom: 12px;
}

.gross-alert--warn {
  color: #8a5a00;
  background: #fff7e6;
  margin-top: 12px;
  margin-bottom: 0;
}

.gross-section {
  margin-bottom: 14px;
  min-width: 0;
}

.section-title {
  font-weight: var(--font-weight-semibold);
  color: var(--color-text-primary);
  margin-bottom: 8px;
  padding-left: 8px;
  border-left: 3px solid var(--color-primary);
  line-height: 1.2;
}

.gross-table {
  width: 100%;
}

.gross-panel :deep(.el-table td.el-table__cell > .cell),
.gross-panel :deep(.el-table th.el-table__cell > .cell) {
  padding: 0 10px;
}

.rebate-row {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
  padding: 2px 0;
}

.rebate-value {
  margin-left: auto;
  color: var(--color-text-secondary);
  font-size: var(--font-size-small);
}

.formula-box {
  border: 1px dashed var(--color-border-light);
  border-radius: var(--radius-xs);
  background: var(--color-bg-page);
  padding: 10px 12px;
  line-height: 1.8;
  color: var(--color-text-regular);
  word-break: break-all;
}

.side-add {
  color: var(--color-primary);
}

.mono {
  font-family: var(--font-family-mono, ui-monospace, SFMono-Regular, Menlo, monospace);
}

.muted {
  color: var(--color-text-placeholder);
}

.cell-source {
  color: var(--color-text-regular);
  font-size: var(--font-size-extra-small);
}

.strong {
  font-weight: var(--font-weight-semibold);
}

.ok {
  color: #1f7a4d;
}

.warn {
  color: #9a6700;
}

.danger {
  color: #b42318;
}

.sample-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 10px;
}

.sample-label {
  color: var(--color-text-secondary);
  font-size: var(--font-size-small);
  white-space: nowrap;
}

.sample-select {
  width: 200px;
}

.sample-select--wide {
  width: 220px;
}

.trial-empty {
  color: var(--color-text-placeholder);
  font-size: var(--font-size-small);
  padding: 12px 0;
}

.check-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(300px, 1fr));
  gap: 12px;
}

.check-box {
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-xs);
  padding: 10px 12px;
  background: var(--color-bg-page);
  line-height: 1.9;
  font-size: var(--font-size-small);
}

.check-box__hint {
  margin-top: 6px;
  line-height: 1.6;
}
</style>
