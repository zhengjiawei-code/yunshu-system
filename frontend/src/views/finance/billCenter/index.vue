<template>
  <div class="page-container finance-page">
    <div class="page-header">
      <div class="page-title">
        <h2>账单中心</h2>
        <p class="page-desc">
          账单全生命周期管理：审核 / 驳回 / 取消审核、结算 / 取消结算、撤销与操作日志。核销账单与后续对账账单共用本页。
        </p>
      </div>
    </div>

    <underline-tabs :tabs="tabs" :model-value="currentTab" @change="switchTab" />

    <bill-table ref="tableRef" :key="currentTab" :tab="currentTab" @detail="openDetail" @action="openAction" />

    <bill-detail-drawer v-model="detailVisible" :bill-id="detailId" />

    <bill-action-dialog
      v-model="actionVisible"
      :kind="actionKind"
      :bill="actionBill"
      @done="refresh"
    />
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import UnderlineTabs from '@/components/base/UnderlineTabs.vue'
import BillTable from './components/BillTable.vue'
import BillDetailDrawer from './components/BillDetailDrawer.vue'
import BillActionDialog from './components/BillActionDialog.vue'
import type { BillRecord } from '@/types/finance'

defineOptions({ name: 'FinanceBillCenter' })

type ActionKind = 'audit' | 'cancel-audit' | 'settle' | 'cancel-settle' | 'revoke'

const tabs = [
  { value: 'audit', label: '账单审核' },
  { value: 'settle', label: '账单结算' }
]

const currentTab = ref<'audit' | 'settle'>('audit')
const tableRef = ref<InstanceType<typeof BillTable>>()

const detailVisible = ref(false)
const detailId = ref<number | null>(null)

const actionVisible = ref(false)
const actionKind = ref<ActionKind>('audit')
const actionBill = ref<BillRecord | null>(null)

function switchTab(value: string) {
  if (value !== 'audit' && value !== 'settle') return
  if (currentTab.value === value) return
  currentTab.value = value
}

function openDetail(id: number) {
  detailId.value = id
  detailVisible.value = true
}

function openAction(payload: { kind: string; row: BillRecord }) {
  actionKind.value = payload.kind as ActionKind
  actionBill.value = payload.row
  actionVisible.value = true
}

async function refresh() {
  await tableRef.value?.loadPage()
}
</script>

<style scoped>
.finance-page {
  display: flex;
  flex-direction: column;
  min-height: 0;
  height: 100%;
}

.page-header {
  padding-bottom: 8px;
}

.page-title h2 {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
}

.page-desc {
  margin: 4px 0 0;
  font-size: var(--font-size-extra-small);
  color: var(--color-text-secondary);
}

</style>
