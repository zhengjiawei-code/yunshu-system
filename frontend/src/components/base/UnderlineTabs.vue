<template>
  <div v-if="tabs.length" class="underline-tabs">
    <template v-for="group in tabGroups" :key="group.label || '__default__'">
      <span v-if="group.label" class="underline-tabs__group">{{ group.label }}</span>
      <button
        v-for="tab in group.items"
        :key="tab.value"
        type="button"
        class="underline-tabs__item"
        :class="{ 'is-active': tab.value === modelValue }"
        @click="selectTab(tab.value)"
      >
        {{ tab.label }}
        <span v-if="tab.count !== undefined && tab.count !== null" class="underline-tabs__count">
          {{ tab.count }}
        </span>
      </button>
    </template>
  </div>
</template>

<script lang="ts">
export interface UnderlineTab {
  label: string
  value: string
  count?: number
  group?: string
}
</script>

<script setup lang="ts">
import { computed } from 'vue'

defineOptions({ name: 'UnderlineTabs' })

const props = defineProps<{
  tabs: UnderlineTab[]
  modelValue: string
}>()

const emit = defineEmits<{
  'update:modelValue': [value: string]
  change: [value: string]
}>()

const tabGroups = computed(() => {
  const groups: Array<{ label: string; items: UnderlineTab[] }> = []
  props.tabs.forEach((tab) => {
    const label = tab.group || ''
    let group = groups.find((item) => item.label === label)
    if (!group) {
      group = { label, items: [] }
      groups.push(group)
    }
    group.items.push(tab)
  })
  return groups
})

function selectTab(value: string) {
  if (value === props.modelValue) return
  emit('update:modelValue', value)
  emit('change', value)
}
</script>

<style scoped>
.underline-tabs {
  display: flex;
  align-items: center;
  gap: 2px;
  flex: none;
  margin-bottom: 12px;
  border-bottom: 1px solid var(--color-border-light);
  overflow-x: auto;
}

.underline-tabs__group {
  flex: none;
  padding: 0 8px 0 4px;
  color: var(--color-text-placeholder);
  font-size: 11px;
  letter-spacing: 0.04em;
}

.underline-tabs__group + .underline-tabs__group {
  margin-left: 8px;
  padding-left: 12px;
  border-left: 1px solid var(--color-border-light);
}

.underline-tabs__item {
  position: relative;
  flex: none;
  height: 38px;
  padding: 0 9px;
  border: 0;
  background: transparent;
  color: var(--color-text-secondary);
  font-size: 13px;
  cursor: pointer;
  font-family: inherit;
  white-space: nowrap;
}

.underline-tabs__item:hover {
  color: var(--color-text-primary);
}

.underline-tabs__item.is-active {
  color: var(--color-primary);
  font-weight: var(--font-weight-medium);
}

.underline-tabs__item.is-active::after {
  content: '';
  position: absolute;
  left: 8px;
  right: 8px;
  bottom: 0;
  height: 2px;
  border-radius: 2px 2px 0 0;
  background-color: var(--color-primary);
}

.underline-tabs__count {
  margin-left: 5px;
  padding: 1px 5px;
  border-radius: var(--radius-pill);
  background-color: var(--color-bg-subtle);
  color: var(--color-text-placeholder);
  font-size: 10.5px;
  font-weight: 400;
}

.underline-tabs__item.is-active .underline-tabs__count {
  background-color: var(--color-primary-light-5);
  color: var(--color-primary);
}
</style>
