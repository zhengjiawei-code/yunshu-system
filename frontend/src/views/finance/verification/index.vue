<template>
  <div class="page-container finance-page">
    <div class="page-header">
      <div class="page-title">
        <h2>核销管理</h2>
        <p class="page-desc">
          按费用明细核销：收入按运单支付方式拆分，成本按运单 / 车次 / 子车次取数。批量发起后进入账单中心审核与结算。
        </p>
      </div>
    </div>

    <div class="tab-groups">
      <div v-for="group in VERIFY_GROUPS" :key="group.label" class="tab-group">
        <span class="group-label">{{ group.label }}</span>
        <div class="group-tabs">
          <button
            v-for="key in group.keys"
            :key="key"
            type="button"
            :class="['tab-btn', { active: currentKey === key }]"
            @click="switchTab(key)"
          >
            {{ tabOf(key).label }}
          </button>
        </div>
      </div>
    </div>

    <verification-table ref="tableRef" :key="currentKey" :tab="tabOf(currentKey)" @start="openStart" />

    <start-verification-dialog
      v-model="dialogVisible"
      :tab="tabOf(currentKey)"
      :rows="startRows"
      @done="refresh"
    />
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import VerificationTable from './components/VerificationTable.vue'
import StartVerificationDialog from './components/StartVerificationDialog.vue'
import { VERIFY_GROUPS, tabOf } from '@/utils/financeDict'
import type { VerificationRow } from '@/types/finance'

defineOptions({ name: 'FinanceVerification' })

const currentKey = ref('ALL')
const dialogVisible = ref(false)
const startRows = ref<VerificationRow[]>([])
const tableRef = ref<InstanceType<typeof VerificationTable>>()

function switchTab(key: string) {
  if (currentKey.value === key) return
  currentKey.value = key
}

function openStart(rows: VerificationRow[]) {
  startRows.value = rows
  dialogVisible.value = true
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

.tab-groups {
  display: flex;
  gap: 24px;
  padding: 6px 0 10px;
  border-bottom: 1px solid var(--color-border-light, #ebeef5);
  flex-wrap: wrap;
}

.tab-group {
  display: flex;
  align-items: center;
  gap: 8px;
}

.group-label {
  font-size: var(--font-size-extra-small);
  color: var(--color-text-secondary);
}

.group-tabs {
  display: flex;
  gap: 4px;
  flex-wrap: wrap;
}

.tab-btn {
  padding: 4px 12px;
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
