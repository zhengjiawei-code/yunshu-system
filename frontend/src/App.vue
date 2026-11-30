<template>
  <router-view />
</template>

<script setup lang="ts">
import { onMounted } from 'vue'
import { ElMessage } from 'element-plus'

/** 登录态失效整页跳转后，在登录页补一条提示 */
onMounted(() => {
  const notice = sessionStorage.getItem('yunshu_auth_notice')
  if (!notice) return
  sessionStorage.removeItem('yunshu_auth_notice')
  ElMessage.error(notice)
})
</script>
