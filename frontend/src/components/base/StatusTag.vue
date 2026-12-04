<template>
  <el-tag class="status-tag" :type="type" size="small" effect="light">
    <span v-if="dot" class="status-tag__dot" />
    {{ text }}
  </el-tag>
</template>

<script setup lang="ts">
/** 全站状态标签统一出口，页面禁止直接写 el-tag */
withDefaults(
  defineProps<{
    type?: 'primary' | 'success' | 'info' | 'warning' | 'danger'
    text: string
    /** 状态圆点：用于核销进度等需要一眼区分状态的列表 */
    dot?: boolean
  }>(),
  { dot: false }
)
</script>

<style scoped>
.status-tag {
  padding: 0 7px;
  border-radius: var(--radius-xs);
  font-size: var(--font-size-extra-small);
  line-height: 20px;
}

.status-tag__dot {
  display: inline-block;
  width: 5px;
  height: 5px;
  margin-right: 4px;
  border-radius: 50%;
  background-color: currentColor;
  vertical-align: 1px;
}
</style>
