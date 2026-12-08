<template>
  <el-popover v-model:visible="panelVisible" placement="bottom-end" :width="panelWidth" trigger="click">
    <template #reference>
      <el-button
        ref="triggerRef"
        :size="size"
        :icon="Setting"
        class="column-setting-trigger"
        aria-label="列设置"
      />
    </template>
    <column-setting
      :schema="schema"
      :states="states"
      :loading="loading"
      :saving="saving"
      :auto-hidden-keys="autoHiddenKeys"
      :forced-visible-keys="forcedVisibleKeys"
      @update:states="emit('update:states', $event)"
      @force-visible="emit('force-visible', $event)"
      @unforce-visible="emit('unforce-visible', $event)"
      @save="emit('save')"
      @reset="emit('reset')"
    />
  </el-popover>
  <el-tooltip
    content="列设置"
    placement="top"
    :show-after="300"
    :virtual-ref="triggerEl"
    virtual-triggering
  />
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Setting } from '@element-plus/icons-vue'
import type { ColumnDef, ColumnItemState } from '@/composables/useColumnConfig'
import { onColumnConfigSaveResult } from '@/composables/useColumnConfig'
import ColumnSetting from './ColumnSetting.vue'

const props = withDefaults(
  defineProps<{
    schema: ColumnDef[]
    states: ColumnItemState[]
    loading?: boolean
    saving?: boolean
    size?: 'large' | 'default' | 'small'
    /** 窄屏自动收起的列 */
    autoHiddenKeys?: string[]
    /** 用户在列设置里手动强制显示的窄屏列 */
    forcedVisibleKeys?: string[]
  }>(),
  {
    loading: false,
    saving: false,
    size: 'default',
    autoHiddenKeys: () => [],
    forcedVisibleKeys: () => []
  }
)

const emit = defineEmits<{
  'update:states': [value: ColumnItemState[]]
  'force-visible': [key: string]
  'unforce-visible': [key: string]
  save: []
  reset: []
}>()

/** tooltip 与 popover 共用同一个按钮，但互不嵌套，避免遮挡点击 */
const triggerRef = ref<{ $el?: HTMLElement }>()
const triggerEl = computed(() => triggerRef.value?.$el)

/** 面板宽度：默认 720px 保障字段名可读，小屏按视口自适应，避免右侧出界 */
const viewportWidth = ref(window.innerWidth)
function onResize() {
  viewportWidth.value = window.innerWidth
}
onMounted(() => window.addEventListener('resize', onResize))
onBeforeUnmount(() => window.removeEventListener('resize', onResize))
const panelWidth = computed(() => Math.min(720, viewportWidth.value - 32))

/**
 * 保存成功自动收起面板：订阅本页列设置实例的保存结果。
 * 保存失败时保持打开，由接口层给出错误提示，方便用户继续调整。
 */
const panelVisible = ref(false)
let offSaveResult: (() => void) | null = null
watch(
  () => props.states,
  (states) => {
    offSaveResult?.()
    offSaveResult = states ? onColumnConfigSaveResult(states, (ok) => {
      if (ok) panelVisible.value = false
    }) : null
  },
  { immediate: true }
)
onBeforeUnmount(() => offSaveResult?.())
</script>

<style scoped>
/* 图标按钮：正方形，宽高对齐相邻按钮尺寸，确保同一行同一高度 */
.column-setting-trigger {
  padding: 0;
  width: var(--button-size-default);
}

.column-setting-trigger.el-button--small {
  width: var(--el-component-size-small);
}

.column-setting-trigger.el-button--large {
  width: var(--el-component-size-large);
}
</style>
