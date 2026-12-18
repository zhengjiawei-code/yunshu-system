<template>
  <el-dropdown trigger="click" :disabled="disabled" @command="onCommand">
    <el-button class="tool-export" :icon="Download" :loading="exporting" :disabled="disabled">
      导出
      <el-icon class="el-icon--right"><ArrowDown /></el-icon>
    </el-button>
    <template #dropdown>
      <el-dropdown-menu>
        <el-dropdown-item command="all">导出全部（当前筛选）</el-dropdown-item>
        <el-dropdown-item command="selected" :disabled="selectedCount === 0">
          导出选中项{{ selectedCount > 0 ? `（${selectedCount}）` : '（未选择）' }}
        </el-dropdown-item>
      </el-dropdown-menu>
    </template>
  </el-dropdown>
</template>

<script setup lang="ts">
import { ArrowDown, Download } from '@element-plus/icons-vue'

/**
 * 标准列表导出入口：统一两个选项
 * - 导出全部：当前筛选条件下的全部数据（后端全量，不受分页限制）
 * - 导出选中项：仅导出勾选记录（按 id 集合）
 */
withDefaults(
  defineProps<{
    selectedCount?: number
    exporting?: boolean
    disabled?: boolean
  }>(),
  {
    selectedCount: 0,
    exporting: false,
    disabled: false
  }
)

const emit = defineEmits<{
  (e: 'export-all'): void
  (e: 'export-selected'): void
}>()

function onCommand(command: string) {
  if (command === 'all') emit('export-all')
  if (command === 'selected') emit('export-selected')
}
</script>
