import axios, { type AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import type { ApiResult } from '@/types/api'

/**
 * 统一请求层（规范 6）
 * - baseURL 取 VITE_API_BASE，开发环境经 vite proxy 转发到后端
 * - 自动注入 Bearer Token
 * - 参数归一化：剔除空值、数组转逗号分隔
 * - 业务码非 200 统一提示并 reject，401 清空登录态
 * - 页面禁止直接使用 axios
 */
const service = axios.create({
  baseURL: import.meta.env.VITE_API_BASE,
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' }
})

/** 登录态失效文案：后端在会话缺失时可能返回 401，也可能经业务异常返回 403 */
const SESSION_INVALID_TEXT = /登录.*(失效|过期|超时)|请重新登录/
let authRedirecting = false

function isSessionInvalid(code?: number, message?: string): boolean {
  return code === 401 || SESSION_INVALID_TEXT.test(message || '')
}

/** 清理本地登录态并直接跳登录页，避免停留在原页面只弹提示 */
function redirectToLogin(message?: string) {
  localStorage.removeItem('yunshu_token')
  const notice = message || '登录已失效，请重新登录'
  if (location.pathname === '/login') {
    ElMessage.error(notice)
    return
  }
  if (authRedirecting) return
  authRedirecting = true
  // 页面即将整页跳转，提示语带到登录页再展示
  sessionStorage.setItem('yunshu_auth_notice', notice)
  const redirect = encodeURIComponent(location.pathname + location.search + location.hash)
  location.replace(`/login?redirect=${redirect}`)
}

function normalizeParams(params?: Record<string, unknown>) {
  if (!params) return params
  const result: Record<string, unknown> = {}
  Object.entries(params).forEach(([key, value]) => {
    if (value === '' || value === undefined || value === null) return
    if (Array.isArray(value)) {
      if (value.length) result[key] = value.join(',')
      return
    }
    result[key] = value
  })
  return result
}

service.interceptors.request.use((config) => {
  const token = localStorage.getItem('yunshu_token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  if (config.params) config.params = normalizeParams(config.params)
  return config
})

service.interceptors.response.use(
  (response) => {
    const body = response.data as ApiResult
    // 文件流等非标准结构直接返回
    if (!body || typeof body.code === 'undefined') return response.data
    if (body.code === 200) {
      authRedirecting = false
      return body.data
    }
    if (isSessionInvalid(body.code, body.message)) {
      redirectToLogin(body.message)
      return Promise.reject({ ...body, __toasted: true, __authRedirect: true })
    }
    ElMessage.error(body.message || '请求失败')
    return Promise.reject({ ...body, __toasted: true })
  },
  (error) => {
    const status = error.response?.status
    const body = error.response?.data as ApiResult | undefined
    if (isSessionInvalid(status, body?.message)) {
      redirectToLogin(body?.message)
      return Promise.reject({ ...body, code: status ?? 401, __toasted: true, __authRedirect: true })
    }
    const message = body?.message || error.message || '网络异常'
    ElMessage.error(message)
    return Promise.reject({ code: status ?? -1, message, __toasted: true })
  }
)

export function request<T = unknown>(config: AxiosRequestConfig): Promise<T> {
  // 响应拦截器已经把 ApiResult 解包为 data，这里的类型收窄由调用方保证
  return service.request(config) as unknown as Promise<T>
}

export default request
