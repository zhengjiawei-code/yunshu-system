<template>
  <div class="login-page">
    <!-- 全屏货车实景 + 墨蓝面纱 -->
    <img class="login-bg" src="/login/hero-truck.jpg" alt="" aria-hidden="true" />
    <div class="login-veil" aria-hidden="true"></div>
    <div class="login-grid" aria-hidden="true"></div>

    <header class="login-top">
      <div class="login-logo">
        <span class="login-logo__mark" aria-hidden="true">运</span>
        <span class="login-logo__name">运输管理系统</span>
      </div>
      <span class="login-top__tag">INTERNAL · YUNSHU</span>
    </header>

    <main class="login-main">
      <div class="login-copy">
        <h1>每一车货的进度<br />都在同一条链路上</h1>
        <p>
          开单揽收、调度派车、末端分流、到货签收、回单核销、财务结算，<br />
          节点状态实时可见，异常有据可查。
        </p>

        <!-- 作业链路示意：开单揽收 → 调度派车 → 末端分流 → 到货签收 → 回单核销 → 财务结算 -->
        <svg
          class="login-route"
          viewBox="0 0 448 108"
          role="img"
          aria-label="作业链路示意：开单揽收、调度派车、末端分流、到货签收、回单核销、财务结算"
        >
          <line x1="24" y1="46" x2="424" y2="46" stroke="rgba(255,255,255,.18)" stroke-width="1" stroke-dasharray="4 5" />
          <line x1="24" y1="46" x2="104" y2="46" stroke="var(--color-primary-light-3)" stroke-width="1.5" opacity=".85" />

          <g>
            <circle cx="24" cy="46" r="6" fill="#182534" stroke="var(--color-primary-light-3)" stroke-width="1.5" />
            <circle cx="24" cy="46" r="2" fill="var(--color-primary-light-3)" />
            <text class="route-idx" x="24" y="26" text-anchor="middle">01</text>
            <text x="24" y="74" text-anchor="middle" fill="rgba(255,255,255,.82)">开单揽收</text>
          </g>
          <g>
            <circle cx="104" cy="46" r="6" fill="#182534" stroke="rgba(255,255,255,.45)" stroke-width="1.5" />
            <circle cx="104" cy="46" r="2" fill="rgba(255,255,255,.55)" />
            <text class="route-idx" x="104" y="26" text-anchor="middle">02</text>
            <text x="104" y="74" text-anchor="middle">调度派车</text>
          </g>
          <g>
            <circle cx="184" cy="46" r="6" fill="#182534" stroke="rgba(255,255,255,.35)" stroke-width="1.5" />
            <circle cx="184" cy="46" r="2" fill="rgba(255,255,255,.4)" />
            <text class="route-idx" x="184" y="26" text-anchor="middle">03</text>
            <text x="184" y="74" text-anchor="middle">末端分流</text>
          </g>
          <g>
            <circle cx="264" cy="46" r="6" fill="#182534" stroke="rgba(255,255,255,.35)" stroke-width="1.5" />
            <circle cx="264" cy="46" r="2" fill="rgba(255,255,255,.4)" />
            <text class="route-idx" x="264" y="26" text-anchor="middle">04</text>
            <text x="264" y="74" text-anchor="middle">到货签收</text>
          </g>
          <g>
            <circle cx="344" cy="46" r="6" fill="#182534" stroke="rgba(255,255,255,.35)" stroke-width="1.5" />
            <circle cx="344" cy="46" r="2" fill="rgba(255,255,255,.4)" />
            <text class="route-idx" x="344" y="26" text-anchor="middle">05</text>
            <text x="344" y="74" text-anchor="middle">回单核销</text>
          </g>
          <g>
            <circle cx="424" cy="46" r="6" fill="#182534" stroke="rgba(255,255,255,.35)" stroke-width="1.5" />
            <circle cx="424" cy="46" r="2" fill="rgba(255,255,255,.4)" />
            <text class="route-idx" x="424" y="26" text-anchor="middle">06</text>
            <text x="424" y="74" text-anchor="middle">财务结算</text>
          </g>

          <g stroke="rgba(255,255,255,.4)" stroke-width="1.2" fill="none" stroke-linecap="round" stroke-linejoin="round">
            <path d="M60.5 43.2 L63.8 46 L60.5 48.8" />
            <path d="M140.5 43.2 L143.8 46 L140.5 48.8" />
            <path d="M220.5 43.2 L223.8 46 L220.5 48.8" />
            <path d="M300.5 43.2 L303.8 46 L300.5 48.8" />
            <path d="M380.5 43.2 L383.8 46 L380.5 48.8" />
          </g>

          <line x1="24" y1="94" x2="424" y2="94" stroke="rgba(255,255,255,.08)" stroke-width="1" />
        </svg>
      </div>

      <section class="login-card">
        <header class="login-card__head">
          <h2>登录工作台</h2>
          <p>请使用管理员分配的账号登录系统</p>
        </header>

        <div class="login-card__rule"></div>

        <el-form
          ref="formRef"
          :model="form"
          :rules="rules"
          label-position="top"
          hide-required-asterisk
          class="login-form"
          @submit.prevent
        >
          <el-form-item label="用户名" prop="username">
            <el-input
              v-model="form.username"
              placeholder="请输入用户名"
              size="large"
              :prefix-icon="User"
              autocomplete="username"
            />
          </el-form-item>

          <el-form-item label="密码" prop="password" :error="loginError">
            <el-input
              v-model="form.password"
              type="password"
              placeholder="请输入密码"
              size="large"
              :prefix-icon="Lock"
              autocomplete="current-password"
              show-password
              @keyup.enter="handleLogin"
            />
          </el-form-item>

          <el-button
            type="primary"
            class="login-submit"
            :loading="loading"
            native-type="submit"
            @click="handleLogin"
          >
            登 录
          </el-button>
        </el-form>

        <p class="login-tip">内部使用 · 账号由系统管理员分配</p>
      </section>
    </main>

    <footer class="login-foot">
      <span>© 2026 运输管理系统 · 内部使用</span>
      <span class="login-foot__mono">YUNSHU · TRANSPORT MANAGEMENT SYSTEM</span>
    </footer>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { User, Lock } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const formRef = ref<FormInstance>()
const loading = ref(false)
const form = reactive({ username: '', password: '' })
/** 登录失败原因：落在密码项的行内错误位，不弹窗也不弹 toast */
const loginError = ref('')

watch(
  () => [form.username, form.password],
  () => {
    loginError.value = ''
  }
)

const rules: FormRules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

/**
 * 登录后落地路径：redirect 参数来自进入登录页前的原始地址，可能是通配符等非法路径，
 * 原样跳转会命中 CatchAll 落到 404；非站内正常路径统一回落首页
 */
function resolveRedirect(raw?: string) {
  if (!raw) return '/dashboard'
  let path = raw
  try {
    path = decodeURIComponent(raw)
  } catch {
    return '/dashboard'
  }
  if (path === '/' || !path.startsWith('/') || path.startsWith('//') || path.includes('*')) {
    return '/dashboard'
  }
  return raw
}

async function handleLogin() {
  if (!formRef.value) return
  loginError.value = ''
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  try {
    await userStore.login(form.username, form.password)
    await router.replace(resolveRedirect(route.query.redirect as string | undefined))
    ElMessage.success('登录成功')
  } catch (error) {
    loginError.value = (error as { message?: string })?.message || '登录失败，请稍后重试'
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
/* ============================================================
 *  页面骨架：全屏实景 + 墨蓝面纱（方案 B）
 * ============================================================ */

.login-page,
.login-page * {
  box-sizing: border-box;
}

.login-page {
  position: relative;
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  isolation: isolate;
  background: #0d1621;
  color: var(--color-text-inverse);
}

.login-bg {
  position: absolute;
  inset: 0;
  z-index: -2;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: 44% 44%;
}

.login-veil {
  position: absolute;
  inset: 0;
  z-index: -1;
  background:
    linear-gradient(
      112deg,
      rgba(10, 17, 26, 0.94) 0%,
      rgba(14, 23, 35, 0.82) 40%,
      rgba(18, 29, 44, 0.52) 74%,
      rgba(18, 29, 44, 0.34) 100%
    ),
    linear-gradient(180deg, rgba(8, 14, 22, 0.52) 0%, rgba(8, 14, 22, 0) 26%),
    linear-gradient(0deg, rgba(8, 14, 22, 0.82) 0%, rgba(8, 14, 22, 0) 48%);
}

.login-grid {
  position: absolute;
  inset: 0;
  z-index: -1;
  background-image:
    linear-gradient(rgba(255, 255, 255, 0.05) 1px, transparent 1px),
    linear-gradient(90deg, rgba(255, 255, 255, 0.05) 1px, transparent 1px);
  background-size: 72px 72px;
  -webkit-mask-image: radial-gradient(circle at 22% 30%, #000 0%, transparent 70%);
  mask-image: radial-gradient(circle at 22% 30%, #000 0%, transparent 70%);
}

/* ================= 顶栏 ================= */
.login-top {
  position: relative;
  z-index: 2;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--spacing-base);
  padding: 26px clamp(24px, 4vw, 56px) 0;
}

.login-logo {
  display: flex;
  align-items: center;
  gap: var(--spacing-md);
}

.login-logo__mark {
  width: 36px;
  height: 36px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: var(--radius-sm);
  background: rgba(255, 255, 255, 0.09);
  border: 1px solid rgba(255, 255, 255, 0.22);
  font-size: var(--font-size-medium);
  font-weight: var(--font-weight-semibold);
}

.login-logo__name {
  font-size: var(--font-size-base);
  font-weight: var(--font-weight-medium);
  letter-spacing: 0.1em;
  color: rgba(255, 255, 255, 0.92);
}

.login-top__tag {
  font-family: var(--font-family-number);
  font-size: 10px;
  letter-spacing: 0.16em;
  color: rgba(255, 255, 255, 0.42);
}

/* ================= 主区 ================= */
.login-main {
  position: relative;
  z-index: 2;
  flex: 1;
  width: 100%;
  max-width: 1240px;
  margin: 0 auto;
  padding: 28px clamp(24px, 4.5vw, 64px) 24px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: clamp(28px, 5vw, 88px);
}

.login-copy {
  flex: 1 1 auto;
  min-width: 0;
  max-width: 520px;
}

.login-copy h1 {
  margin: 0;
  font-size: clamp(26px, 2.6vw, 36px);
  line-height: 1.42;
  font-weight: var(--font-weight-semibold);
  letter-spacing: var(--letter-spacing-title);
}

.login-copy p {
  margin: var(--spacing-base) 0 0;
  max-width: 410px;
  font-size: var(--font-size-small);
  line-height: 1.85;
  color: rgba(255, 255, 255, 0.64);
}

.login-route {
  width: 100%;
  max-width: 440px;
  margin-top: clamp(18px, 3vh, 30px);
}

.login-route text {
  font-family: var(--font-family-base);
  font-size: 11px;
  fill: rgba(255, 255, 255, 0.56);
  letter-spacing: 0.02em;
}

.login-route .route-idx {
  font-family: var(--font-family-number);
  font-size: 9px;
  fill: rgba(255, 255, 255, 0.32);
}

/* ================= 登录卡片 ================= */
.login-card {
  flex: 0 0 404px;
  width: 404px;
  padding: 34px 34px 24px;
  background: var(--color-white);
  border: 1px solid rgba(255, 255, 255, 0.5);
  border-radius: var(--radius-lg);
  box-shadow:
    0 24px 60px -12px rgba(6, 12, 20, 0.55),
    0 6px 16px -6px rgba(6, 12, 20, 0.35);
  color: var(--color-text-primary);
}

.login-card__head h2 {
  margin: 0;
  font-size: 21px;
  line-height: 1.3;
  font-weight: var(--font-weight-semibold);
  color: var(--color-text-primary);
}

.login-card__head p {
  margin: var(--spacing-sm) 0 0;
  font-size: var(--font-size-small);
  color: var(--color-text-secondary);
}

.login-card__rule {
  height: 1px;
  margin: 22px 0;
  background: linear-gradient(90deg, var(--color-border-base), var(--color-border-light) 70%, transparent);
}

.login-form :deep(.el-form-item) {
  margin-bottom: var(--spacing-base);
}

.login-form :deep(.el-form-item:last-of-type) {
  margin-bottom: 0;
}

.login-form :deep(.el-form-item__label) {
  margin-bottom: 6px;
  padding: 0;
  font-size: var(--font-size-small);
  line-height: 1.5;
  color: var(--color-text-regular);
}

.login-form :deep(.el-input__wrapper) {
  height: 42px;
  padding: 0 12px;
  border-radius: var(--radius-sm);
  background: var(--color-white);
  box-shadow: 0 0 0 1px var(--color-border-base) inset;
  transition:
    box-shadow var(--duration-base) var(--ease-out),
    background-color var(--duration-base) var(--ease-out);
}

.login-form :deep(.el-input__wrapper:hover) {
  box-shadow: 0 0 0 1px var(--color-border-dark) inset;
  background: #fdfdfe;
}

.login-form :deep(.el-input__wrapper.is-focus) {
  box-shadow:
    0 0 0 1px var(--color-primary-light-3) inset,
    var(--shadow-focus);
}

.login-form :deep(.el-input__inner) {
  font-size: var(--font-size-base);
  color: var(--color-text-primary);
}

.login-form :deep(.el-input__prefix) {
  color: var(--color-text-placeholder);
}

.login-form :deep(.el-input__wrapper.is-focus .el-input__prefix) {
  color: var(--color-primary);
}

.login-submit {
  width: 100%;
  height: 42px;
  margin-top: 22px;
  border-radius: var(--radius-sm);
  font-size: var(--font-size-base);
  font-weight: var(--font-weight-medium);
  letter-spacing: 0.2em;
  text-indent: 0.2em;
}

.login-tip {
  margin: 18px 0 0;
  font-size: var(--font-size-extra-small);
  color: var(--color-text-placeholder);
}

/* ================= 底栏 ================= */
.login-foot {
  position: relative;
  z-index: 2;
  width: 100%;
  max-width: 1240px;
  margin: 0 auto;
  padding: 0 clamp(24px, 4.5vw, 64px) 20px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--spacing-base);
  font-size: var(--font-size-extra-small);
  color: rgba(255, 255, 255, 0.4);
}

.login-foot__mono {
  font-family: var(--font-family-number);
  font-size: 10px;
  letter-spacing: 0.18em;
  color: rgba(255, 255, 255, 0.3);
}

/* ================= 响应式 ================= */
@media (max-width: 1024px) {
  .login-main {
    gap: 32px;
  }

  .login-card {
    flex-basis: 380px;
    width: 380px;
    padding: 30px 28px 22px;
  }
}

@media (max-width: 900px) {
  .login-main {
    flex-direction: column;
    align-items: stretch;
    justify-content: center;
    gap: 26px;
    padding-top: 20px;
  }

  .login-copy {
    max-width: none;
  }

  .login-copy h1 br,
  .login-copy p br {
    display: none;
  }

  .login-route {
    max-width: 420px;
  }

  .login-card {
    width: 100%;
    max-width: 420px;
    flex: 0 0 auto;
    align-self: center;
  }

  .login-foot {
    flex-direction: column;
    align-items: flex-start;
    gap: 6px;
  }

  .login-top__tag {
    display: none;
  }
}
</style>
