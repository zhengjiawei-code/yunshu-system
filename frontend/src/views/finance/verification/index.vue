<template>
  <div class="verification-page">
    <verification-table
      ref="tableRef"
      :key="`${currentKey}:${userStore.currentOrgId ?? ''}`"
      :tab="tabOf(currentKey)"
      :tabs="tabItems"
      :active-tab="currentKey"
      @tab-change="switchTab"
      @start="openStart"
    />

    <start-verification-dialog
      v-model="dialogVisible"
      :tab="startTab"
      :rows="startRows"
      @done="refresh"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import VerificationTable from './components/VerificationTable.vue'
import StartVerificationDialog from './components/StartVerificationDialog.vue'
import { getVerificationPage } from '@/api/finance'
import { VERIFY_GROUPS, VERIFY_TABS, tabOf } from '@/utils/financeDict'
import { useUserStore } from '@/stores/user'
import type { VerificationRow } from '@/types/finance'
import type { VerifyTabDef } from '@/utils/financeDict'
import './verification.css'

defineOptions({ name: 'FinanceVerification' })

interface ListTab {
  label: string
  value: string
  count?: number
  group?: string
}

const userStore = useUserStore()
const currentKey = ref('ALL')
const dialogVisible = ref(false)
const startRows = ref<VerificationRow[]>([])
const startTab = ref<VerifyTabDef>(tabOf('ALL'))
const tableRef = ref<InstanceType<typeof VerificationTable>>()
const counts = ref<Record<string, number>>({})

const tabItems = computed<ListTab[]>(() =>
  VERIFY_GROUPS.flatMap((group) =>
    group.keys.map((key) => ({
      label: tabOf(key).label,
      value: key,
      count: counts.value[key],
      group: group.label
    }))
  )
)

function switchTab(key: string) {
  if (currentKey.value === key) return
  currentKey.value = key
}

function openStart(rows: VerificationRow[]) {
  if (!rows.length) return
  startRows.value = rows
  startTab.value = tabOf(currentKey.value)
  dialogVisible.value = true
}

async function refresh() {
  await Promise.all([tableRef.value?.refresh(), loadCounts()])
}

/**
 * Tab 上的数量按“当前可核行数”统计：与列表同一口径，追加未核金额 > 0 条件取 total。
 * 后端没有单独的计数接口，这里只取 pageSize=1，避免拉全量。
 */
async function loadCounts() {
  const results = await Promise.all(
    VERIFY_TABS.map(async (tab) => {
      try {
        const page = await getVerificationPage({
          tab: tab.key,
          page: 1,
          pageSize: 1,
          f_remaining: '0.0001~'
        })
        return [tab.key, Number(page.total) || 0] as const
      } catch {
        return [tab.key, undefined] as const
      }
    })
  )
  const next: Record<string, number> = {}
  results.forEach(([key, value]) => {
    if (value !== undefined) next[key] = value
  })
  counts.value = next
}

onMounted(loadCounts)
</script>

<style scoped>
.verification-page {
  height: 100%;
}
</style>
