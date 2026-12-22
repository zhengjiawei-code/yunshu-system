<template>
  <span v-if="column.key === 'waybillNo'" class="waybill-no" @click="emit('open', row)">
    {{ row.waybillNo }}
    <span v-if="row.hasChildren" class="parent-badge">母</span>
  </span>

  <el-tag
    v-else-if="column.key === 'status'"
    size="small"
    effect="light"
    :type="statusTagType(row.displayStatus ?? row.status)"
  >
    {{ statusText(row.displayStatus ?? row.status) }}
  </el-tag>

  <span v-else-if="column.dict" class="dict">
    {{ dictText(column.dict, value === null || value === undefined ? undefined : Number(value)) }}
  </span>

  <el-tooltip
    v-else-if="column.key === 'landingShareTotal'"
    placement="top"
    :show-after="150"
    @show="loadLandingShare"
  >
    <template #content>
      <div class="landing-tip">
        <div class="landing-tip__head">落货分成（发车时计算）</div>
        <div v-if="!landingCount" class="landing-tip__empty">未发车或落货分成未计算</div>
        <template v-else>
          <div v-if="landingLoading" class="landing-tip__empty">加载中…</div>
          <div v-for="item in landingRows" :key="item.tripId" class="landing-tip__row">
            <span class="landing-tip__trip">{{ item.tripNo || '—' }}</span>
            <span class="landing-tip__amount">{{ formatMoney(item.amount) }}</span>
            <span class="landing-tip__ratio">
              {{ item.ratio === null || item.ratio === undefined ? '—' : `${item.ratio}%` }}
            </span>
          </div>
        </template>
      </div>
    </template>
    <span class="num" :class="{ 'num--muted': !landingCount }">{{ landingText }}</span>
  </el-tooltip>

  <span v-else-if="column.numeric === 'money'" class="num">
    {{ formatMoney(value) }}
  </span>

  <span v-else-if="column.numeric === 'number'" class="num">
    {{ formatQuantity(value) }}
  </span>

  <span v-else-if="column.key === 'bankCardNo'" class="ellipsis">
    {{ maskCard(value) }}
  </span>

  <span v-else-if="column.key === 'createTime'" class="nowrap">
    {{ formatDateTime(value === null || value === undefined ? undefined : String(value)) }}
  </span>

  <span v-else class="ellipsis" :title="textValue">{{ textValue }}</span>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import type { WaybillRecord } from '@/types/operation'
import type { DictOption } from '@/utils/operationDict'
import { getWaybillLandingShare } from '@/api/operation'
import {
  dictText,
  formatDateTime,
  formatMoney,
  formatQuantity,
  statusTagType,
  statusText
} from '@/utils/operationDict'

export interface WaybillCellColumn {
  key: string
  label: string
  numeric?: 'money' | 'number'
  dict?: DictOption[]
}

const props = defineProps<{
  column: WaybillCellColumn
  row: WaybillRecord
}>()

const emit = defineEmits<{ open: [row: WaybillRecord] }>()

const value = props.row?.[props.column.key as keyof WaybillRecord] as
  | string
  | number
  | null
  | undefined

const textValue = value === null || value === undefined || value === '' ? '—' : String(value)

/* ---------- 落货分成：一票多车 hover 展开各车次 ---------- */
const landingRows = ref<Array<{ tripId: number; tripNo?: string; amount?: number; ratio?: number }>>([])
const landingLoading = ref(false)
let landingLoaded = false

const landingCount = computed(() => Number(props.row.landingShareCalcCnt ?? 0))
const landingText = computed(() =>
  landingCount.value > 0 ? formatMoney(props.row.landingShareTotal) : '—'
)

async function loadLandingShare() {
  if (landingLoaded || !landingCount.value) return
  landingLoading.value = true
  try {
    const data = await getWaybillLandingShare(props.row.id)
    landingRows.value = data.details || []
    landingLoaded = true
  } finally {
    landingLoading.value = false
  }
}

/** 银行卡号展示脱敏：保留前 4 后 4 */
function maskCard(card?: string | number | null): string {
  const text = card === null || card === undefined ? '' : String(card)
  if (!text) return '—'
  if (text.length <= 8) return '****'
  return `${text.slice(0, 4)}****${text.slice(-4)}`
}
</script>

<style scoped>
.waybill-no {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--color-primary);
  cursor: pointer;
  font-family: var(--font-family-number);
  white-space: nowrap;
}

.waybill-no:hover {
  text-decoration: underline;
}

.parent-badge {
  flex: none;
  padding: 0 4px;
  border-radius: 3px;
  background: var(--color-primary-light-8);
  color: var(--color-primary);
  font-size: 10px;
  line-height: 15px;
}

.num {
  display: block;
  text-align: right;
  font-family: var(--font-family-number);
  font-variant-numeric: tabular-nums;
}

.num--muted {
  color: var(--color-text-placeholder);
}

.landing-tip {
  min-width: 200px;
  font-family: var(--font-family-number);
}

.landing-tip__head {
  margin-bottom: 4px;
  font-family: var(--font-family);
  font-size: 12px;
  color: var(--color-text-placeholder);
}

.landing-tip__empty {
  font-family: var(--font-family);
  font-size: 12px;
}

.landing-tip__row {
  display: grid;
  grid-template-columns: 1fr auto auto;
  gap: 8px;
  line-height: 18px;
}

.landing-tip__trip {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.landing-tip__amount {
  text-align: right;
}

.landing-tip__ratio {
  min-width: 44px;
  text-align: right;
  opacity: 0.75;
}

.nowrap {
  white-space: nowrap;
  font-family: var(--font-family-number);
}

.ellipsis {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dict {
  white-space: nowrap;
}
</style>
