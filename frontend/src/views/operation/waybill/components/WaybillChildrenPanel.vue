<template>
  <div v-loading="loading" class="children-body">
    <div class="totals">
      <div class="total-card">
        <span class="total-label">母单合计</span>
        <span class="total-value">
          件数 {{ data?.parentTotals.quantity ?? 0 }} · 重量 {{ data?.parentTotals.weight ?? 0 }} kg ·
          体积 {{ data?.parentTotals.volume ?? 0 }} m³
        </span>
      </div>
      <div class="total-card">
        <span class="total-label">母单余额</span>
        <span class="total-value">
          件数 {{ balance.quantity }} · 重量 {{ formatQuantity(balance.weight) }} kg ·
          体积 {{ formatQuantity(balance.volume) }} m³
        </span>
      </div>
    </div>

    <el-table
      :data="data?.children || []"
      border
      size="small"
      :height="tableHeight"
      show-overflow-tooltip
    >
      <el-table-column prop="childSeq" label="子单序号" width="90" align="center" />
      <el-table-column prop="waybillNo" label="子单号" width="180" />
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag size="small" effect="light" :type="statusTagType(row.displayStatus ?? row.status)">
            {{ statusText(row.displayStatus ?? row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="quantity" label="件数" width="80" align="right" />
      <el-table-column label="重量(kg)" width="110" align="right">
        <template #default="{ row }">{{ formatQuantity(row.weight) }}</template>
      </el-table-column>
      <el-table-column label="体积(m³)" width="110" align="right">
        <template #default="{ row }">{{ formatQuantity(row.volume) }}</template>
      </el-table-column>
      <el-table-column label="开单时间" width="160">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <template #empty>暂无有效子单</template>
    </el-table>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { getWaybillChildren } from '@/api/operation'
import type { WaybillChildren } from '@/types/operation'
import { formatDateTime, formatQuantity, statusTagType, statusText } from '@/utils/operationDict'

const props = defineProps<{
  waybillId?: number
  /** 弹窗内固定高度；详情页 Tab 不限高，跟随容器滚动 */
  tableHeight?: number | string
}>()

const emit = defineEmits<{ loaded: [parentNo: string] }>()

const loading = ref(false)
const data = ref<WaybillChildren | null>(null)

/** 母单余额 = 母单合计 − 已拆出子单合计 */
const balance = computed(() => {
  const parent = data.value?.parentTotals
  const child = data.value?.childTotals
  return {
    quantity: (parent?.quantity ?? 0) - (child?.quantity ?? 0),
    weight: round3(Number(parent?.weight ?? 0) - Number(child?.weight ?? 0)),
    volume: round3(Number(parent?.volume ?? 0) - Number(child?.volume ?? 0))
  }
})

function round3(value: number): number {
  return Math.round(value * 1000) / 1000
}

async function load() {
  if (!props.waybillId) return
  loading.value = true
  try {
    data.value = await getWaybillChildren(props.waybillId)
    emit('loaded', data.value?.parentNo || '')
  } catch {
    data.value = null
  } finally {
    loading.value = false
  }
}

watch(() => props.waybillId, load, { immediate: true })
</script>

<style scoped>
.children-body {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.totals {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.total-card {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 12px;
  border-radius: 4px;
  background: var(--color-bg-subtle);
  border: 1px solid var(--color-border-light);
}

.total-label {
  flex: none;
  color: var(--color-text-secondary);
}

.total-value {
  color: var(--color-text-primary);
  font-family: var(--font-family-number);
}
</style>
