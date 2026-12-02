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

    <div class="bill-tabs">
      <button
        v-for="item in tabs"
        :key="item.key"
        type="button"
        :class="['tab-btn', { active: currentTab === item.key }]"
        @click="switchTab(item.key)"
      >
        {{ item.label }}
      </button>
    </div>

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
import BillTable from './components/BillTable.vue'
import BillDetailDrawer from './components/BillDetailDrawer.vue'
import BillActionDialog from './components/BillActionDialog.vue'
import type { BillRecord } from '@/types/finance'

defineOptions({ name: 'FinanceBillCenter' })

type ActionKind = 'audit' | 'cancel-audit' | 'settle' | 'cancel-settle' | 'revoke'

const tabs: Array<{ key: 'audit' | 'settle'; label: string }> = [
  { key: 'audit', label: '账单审核' },
  { key: 'settle', label: '账单结算' }
]

const currentTab = ref<'audit' | 'settle'>('audit')
const tableRef = ref<InstanceType<typeof BillTable>>()

const detailVisible = ref(false)
const detailId = ref<number | null>(null)

const actionVisible = ref(false)
const actionKind = ref<ActionKind>('audit')
const actionBill = ref<BillRecord | null>(null)

function switchTab(key: 'audit' | 'settle') {
  if (currentTab.value === key) return
  currentTab.value = key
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

.bill-tabs {
  display: flex;
  gap: 6px;
  padding: 6px 0 10px;
  border-bottom: 1px solid var(--color-border-light, #ebeef5);
}

.tab-btn {
  padding: 4px 16px;
  border: 1px solid var(--color-border, #dcdfe6);
  border-radius: 14px;
  background: transparent;
  color: var(--color-text-regular, #606266);
  font-size: var(--font-size-small, 13px);
  cursor: pointer;
  transition: all 0.15s;
}

.tab-btn:hover {
  border-color: var(--color-primary, #2f6bff);
  color: var(--color-primary, #2f6bff);
}

.tab-btn.active {
  border-color: var(--color-primary, #2f6bff);
  background: var(--color-primary, #2f6bff);
  color: #fff;
}
</style>
