<template>
  <div class="page-container">
    <div class="page-header">
      <div>
        <h2 class="page-header__title">财务配置</h2>
        <p class="page-header__desc">总部级财务配置：费用管理、运单毛利公式、结算公式（含落货分成）分 Tab 维护</p>
      </div>
    </div>

    <div class="page-content finance-config">
      <underline-tabs :tabs="tabs" :model-value="currentTab" @change="switchTab" />

      <div class="finance-blocks">
        <section v-if="currentTab === 'fee'" class="config-block">
          <div class="config-block__head">
            <div class="config-block__title">
              <span class="config-block__bar"></span>
              <div>
                <h3>费用管理</h3>
                <p>收入 / 成本 / 代收 / 代付统一维护；收入四项只读，成本项可编辑、启停</p>
              </div>
            </div>
            <span class="config-block__tag">总部全局</span>
          </div>
          <div class="config-block__body">
            <fee-type-panel />
          </div>
        </section>

        <section v-else-if="currentTab === 'gross'" class="config-block">
          <div class="config-block__head">
            <div class="config-block__title">
              <span class="config-block__bar"></span>
              <div>
                <h3>运单毛利公式</h3>
                <p>单票为最小计算单位：收入加项 − 返款 − 成本减项；车次毛利只做 Σ 已配载票</p>
              </div>
            </div>
            <span class="config-block__tag">总部全局</span>
          </div>
          <div class="config-block__body">
            <gross-formula-panel />
          </div>
        </section>

        <section v-else class="config-block">
          <div class="config-block__head">
            <div class="config-block__title">
              <span class="config-block__bar"></span>
              <div>
                <h3>结算公式</h3>
                <p>结算公式为系统固定口径（只读）；落货分成公式可按网点配置，逐票计算、同组唯一默认、版本可回滚</p>
              </div>
            </div>
            <span class="config-block__tag">总部全局</span>
          </div>
          <div class="config-block__body">
            <recon-formula-panel />
          </div>
        </section>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import UnderlineTabs, { type UnderlineTab } from '@/components/base/UnderlineTabs.vue'
import FeeTypePanel from './components/FeeTypePanel.vue'
import GrossFormulaPanel from './components/GrossFormulaPanel.vue'
import ReconFormulaPanel from './components/ReconFormulaPanel.vue'

defineOptions({ name: 'FinanceConfig' })

const tabs: UnderlineTab[] = [
  { label: '费用管理', value: 'fee' },
  { label: '毛利公式', value: 'gross' },
  { label: '结算公式', value: 'recon' }
]

const currentTab = ref('fee')

function switchTab(value: string) {
  currentTab.value = value
}
</script>

<style scoped>
.finance-config {
  overflow: hidden;
}

.finance-blocks {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 18px;
  padding: 2px 2px 8px;
  min-width: 0;
}

.config-block {
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-md);
  background: var(--color-white);
  min-width: 0;
}

.config-block__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 18px;
  border-bottom: 1px solid var(--color-border-light);
}

.config-block__title {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  min-width: 0;
}

.config-block__bar {
  width: 3px;
  border-radius: 2px;
  background: var(--color-primary);
  align-self: stretch;
  margin-top: 2px;
}

.config-block__title h3 {
  margin: 0;
  font-size: var(--font-size-large);
  font-weight: var(--font-weight-semibold);
  color: var(--color-text-primary);
  line-height: 1.3;
}

.config-block__title p {
  margin: 4px 0 0;
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
  line-height: 1.5;
}

.config-block__tag {
  flex: none;
  padding: 1px 8px;
  border-radius: var(--radius-xs);
  background: var(--color-bg-page);
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
  line-height: 20px;
}

.config-block__body {
  padding: 16px 18px;
  min-width: 0;
}
</style>
