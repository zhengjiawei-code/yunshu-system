<template>
  <el-config-provider :locale="zhCn">
    <router-view />
  </el-config-provider>
</template>

<script setup lang="ts">
import { onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'

/** 登录态失效整页跳转后，在登录页补一条提示 */
onMounted(() => {
  const notice = sessionStorage.getItem('yunshu_auth_notice')
  if (!notice) return
  sessionStorage.removeItem('yunshu_auth_notice')
  ElMessage.error(notice)
})
</script>
