<template>
  <div class="page-container">
    <div class="page-header">
      <div>
        <h2 class="page-header__title">系统配置</h2>
        <p class="page-header__desc">系统级基础参数配置</p>
      </div>
    </div>

    <div class="page-content system-config">
      <el-tabs v-model="activeTab" class="config-tabs">
        <el-tab-pane label="基础配置" name="basic">
          <div class="basic-placeholder">
            <el-empty description="基础配置暂未开放，全局重泡比等参数后续在此维护" />
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'

defineOptions({ name: 'SystemConfig' })

const activeTab = ref('basic')
</script>

<style scoped>
.system-config {
  overflow: hidden;
}

.config-tabs {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
}

.config-tabs :deep(.el-tabs__header) {
  margin-bottom: 10px;
}

.config-tabs :deep(.el-tabs__content) {
  flex: 1;
  min-height: 0;
}

.config-tabs :deep(.el-tab-pane) {
  height: 100%;
}

.basic-placeholder {
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
}
</style>
