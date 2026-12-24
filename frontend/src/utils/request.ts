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
 *
 * 错误提示归属：请求层是默认提示出口，调用方原则上不再重复弹。
 * 页面能就地呈现错误（表单行内、抽屉/弹窗内区块）时，对该请求传 silent:true，
 * 请求层不再弹 toast，由页面自行呈现 —— 同一次失败只出现一处提示。
 */
const service = axios.create({
  baseURL: import.meta.env.VITE_API_BASE,
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' }
})

/** silent：由调用方就地提示，请求层静默 */
export interface RequestOptions extends AxiosRequestConfig {
  silent?: boolean
}

/** 登录态失效文案：后端在会话缺失时可能返回 401，也可能经业务异常返回 403 */
const SESSION_INVALID_TEXT = /登录.*(失效|过期|超时)|请重新登录/
let authRedirecting = false

/** 同一条文案的短时间去重：并发请求同时失败时只弹一次 */
const DEDUPE_WINDOW_MS = 1200
let lastToastText = ''
let lastToastAt = 0

function isSessionInvalid(code?: number, message?: string): boolean {
  return code === 401 || SESSION_INVALID_TEXT.test(message || '')
}

function toastError(message: string) {
  const now = Date.now()
  if (message === lastToastText && now - lastToastAt < DEDUPE_WINDOW_MS) return
  lastToastText = message
  lastToastAt = now
  ElMessage.error(message)
}

/** 清理本地登录态并直接跳登录页，避免停留在原页面只弹提示 */
function redirectToLogin(message?: string) {
  localStorage.removeItem('yunshu_token')
  const notice = message || '登录已失效，请重新登录'
  if (location.pathname === '/login') {
    toastError(notice)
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

/** 失败结果是否已由请求层弹过 toast */
export function isToasted(error: unknown): boolean {
  return Boolean((error as { __toasted?: boolean } | null)?.__toasted)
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
    const silent = (response.config as RequestOptions).silent
    if (isSessionInvalid(body.code, body.message)) {
      redirectToLogin(body.message)
      return Promise.reject({ ...body, __toasted: !silent, __authRedirect: true })
    }
    if (!silent) toastError(body.message || '请求失败')
    return Promise.reject({ ...body, __toasted: !silent })
  },
  (error) => {
    const status = error.response?.status
    const body = error.response?.data as ApiResult | undefined
    const silent = (error.config as RequestOptions | undefined)?.silent
    if (isSessionInvalid(status, body?.message)) {
      redirectToLogin(body?.message)
      return Promise.reject({ ...body, code: status ?? 401, __toasted: !silent, __authRedirect: true })
    }
    const message = body?.message || error.message || '网络异常'
    if (!silent) toastError(message)
    return Promise.reject({ code: status ?? -1, message, __toasted: !silent })
  }
)

export function request<T = unknown>(config: RequestOptions): Promise<T> {
  // 响应拦截器已经把 ApiResult 解包为 data，这里的类型收窄由调用方保证
  return service.request(config) as unknown as Promise<T>
}

export default request
