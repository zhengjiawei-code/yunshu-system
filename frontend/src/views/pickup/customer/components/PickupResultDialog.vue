<template>
  <el-dialog v-model="visible" title="自提改送货结果" width="560px">
    <div class="convert-result">
      <p class="convert-summary">
        成功 <b class="ok">{{ result.successCount }}</b> 条，失败
        <b class="fail">{{ result.failCount }}</b> 条
      </p>
      <ul v-if="failedItems.length" class="fail-list">
        <li v-for="item in failedItems" :key="item.waybillId">
          <span class="fail-no">{{ item.waybillNo || `ID ${item.waybillId}` }}</span>
          <span class="fail-msg">{{ item.message }}</span>
        </li>
      </ul>
      <p v-else class="convert-tip">全部转换成功，运单已进入送货（到站待送）流程。</p>
    </div>
    <template #footer>
      <el-button type="primary" @click="visible = false">知道了</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { PickupToDispatchResult } from '@/types/pickup'

const props = defineProps<{
  modelValue: boolean
  result: PickupToDispatchResult
}>()

const emit = defineEmits<{ 'update:modelValue': [value: boolean] }>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value)
})

const failedItems = computed(() => (props.result.items || []).filter((item) => !item.success))
</script>

<style scoped>
.convert-summary {
  margin: 0 0 12px;
  font-size: 14px;
}

.convert-summary .ok {
  color: var(--color-success);
  font-size: 16px;
}

.convert-summary .fail {
  color: var(--color-danger);
  font-size: 16px;
}

.fail-list {
  margin: 0;
  padding: 10px 12px;
  max-height: 260px;
  overflow-y: auto;
  list-style: none;
  background: var(--color-bg-subtle);
  border-radius: var(--radius-sm, 4px);
}

.fail-list li {
  display: flex;
  gap: 10px;
  padding: 6px 0;
  font-size: 13px;
  line-height: 1.5;
}

.fail-list li + li {
  border-top: 1px dashed var(--color-border-light);
}

.fail-no {
  flex: 0 0 auto;
  font-family: var(--font-family-number);
  color: var(--color-text-primary);
}

.fail-msg {
  flex: 1;
  color: var(--color-danger);
}

.convert-tip {
  margin: 0;
  color: var(--color-text-secondary);
  font-size: 13px;
}
</style>
