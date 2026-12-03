import type { LabelTask, PrintTask, ReceiptTask } from '@/types/print'
import { buildLabelHtml, buildReceiptHtml } from '@/utils/printTemplates'
import { printHtmlInBrowser } from '@/utils/browserPrint'

type Lodop = {
  SET_PRINTER_INDEX: (printer: string) => void
  SET_PRINT_PAGESIZE: (mode: number, width: number, height: number, name: string) => void
  SET_PRINT_COPIES: (copies: number) => void
  ADD_PRINT_HTM: (top: number | string, left: number | string, width: string, height: string, html: string) => void
  ADD_PRINT_BARCODE: (top: string, left: string, width: string, height: string, type: string, value: string) => void
  NewPage: () => void
  PRINT: () => boolean
  GET_PRINTER_COUNT: () => number
  GET_PRINTER_NAME: (index: number) => string
  GET_LAST_ERROR?: () => string
  Version?: string
  VERSION?: string
  CLODOP_VERSION?: string
  CVERSION?: string
  Printers?: { list?: Array<{ name: string }> }
}

declare global {
  interface Window {
    /** Windows 版 C-Lodop 暴露的入口 */
    getLodop?: () => Lodop | null
    /** macOS/Linux 版 Lodop7 暴露的入口；runing=true 时跳过就绪检查 */
    getCLodop?: (runing?: boolean) => Lodop | null
    CLODOP?: Lodop | null
    CLODOP2015_7028?: Lodop | null
    LODOP?: Lodop | null
  }
}

/** C-Lodop 官方下载中心；按访问端系统给出对应安装包，识别不出时两个都给。 */
export const CLODOP_DOWNLOAD_PAGE = 'https://www.lodop.net/download.html'

export interface LodopInstaller {
  os: 'windows' | 'mac'
  osLabel: string
  buttonText: string
  url: string
  version: string
  sha256: string
}

/** 官方安装包（2026-12-02 核对，来源 lodop.net 下载中心）。 */
export const LODOP_INSTALLERS: LodopInstaller[] = [
  {
    os: 'windows',
    osLabel: 'Windows',
    buttonText: '下载 Windows 版',
    url: 'https://www.lodop.net/download/Lodop6.226_Clodop6.647.zip',
    version: 'Lodop 6.226 + C-Lodop 6.647（含 32/64 位 Windows 安装包）',
    sha256: '628663f1bcbd7450a2617a0e266ee4d077eb3f900e94b4a338af644264733fcd'
  },
  {
    os: 'mac',
    osLabel: 'macOS',
    buttonText: '下载 macOS 版',
    url: 'https://www.lodop.net/download/Lodop7.142_MacOS_X64_CN.zip',
    version: 'Lodop7 1.142 macOS X64 中文版（Intel，Apple 芯片需 Rosetta）',
    sha256: '94662ada1f9ef363c1b5d9995f446672bbb963770fce0194c93d3724b48ca3dd'
  }
]

/** 按浏览器 UA 判断访问端系统；判断不出返回 other，由调用方展示全部安装包。 */
export function detectClientOs(): 'windows' | 'mac' | 'other' {
  const ua = navigator.userAgent.toLowerCase()
  if (ua.includes('windows')) return 'windows'
  if (ua.includes('mac os') || ua.includes('macintosh')) return 'mac'
  return 'other'
}

export function installersForClient(): LodopInstaller[] {
  const os = detectClientOs()
  return os === 'other' ? LODOP_INSTALLERS : LODOP_INSTALLERS.filter((item) => item.os === os)
}

/** 插件未安装/未启动/被浏览器拦截时的统一提示，页面可据此引导下载或授权。 */
export const CLODOP_MISSING_MESSAGE =
  '未检测到 C-Lodop 打印插件：请确认插件已安装并运行；若已运行，请在浏览器提示时允许访问本地网络，再点「重新检测」'

let lodopPromise: Promise<Lodop> | null = null

/** 从不同版本插件暴露的全局入口取实例：Windows 用 getLodop，macOS/Linux Lodop7 用 getCLodop。 */
function resolveLodopInstance(): Lodop | null {
  try {
    const win = window.getLodop?.()
    if (win) return win
  } catch {
    // 继续尝试其它入口
  }
  try {
    const cloud = window.getCLodop?.(true)
    if (cloud) return cloud
  } catch {
    // 继续尝试全局对象
  }
  return window.CLODOP || window.CLODOP2015_7028 || window.LODOP || null
}

/**
 * 探测地址：HTTP 页面走 8000/18000。
 * HTTPS 页面先试 http://localhost（localhost 视为安全源，不受混合内容拦截，
 * 也兼容 macOS 版 Lodop7 只开 8000/18000 的情况），再试官方 8443。
 */
function lodopScriptUrls(): string[] {
  const httpUrls = ['localhost', '127.0.0.1'].flatMap((host) => [
    `http://${host}:8000/CLodopfuncs.js?priority=1`,
    `http://${host}:18000/CLodopfuncs.js?priority=1`
  ])
  if (window.location.protocol !== 'https:') return httpUrls
  return [
    ...httpUrls,
    'https://localhost.lodop.net:8443/CLodopfuncs.js?priority=1',
    'https://localhost.c-lodop.com:8443/CLodopfuncs.js?priority=1',
    'https://localhost:8443/CLodopfuncs.js?priority=1'
  ]
}

/**
 * 用 CORS 拉取插件脚本，再以 Blob 方式执行。
 * 公网页面访问本机插件时，浏览器会按「本地网络访问」权限拦截 no-cors 的 script 标签；
 * fetch 属于可授权的 CORS 请求，用户允许后即可拿到脚本并执行。
 */
async function injectPluginByFetch(url: string): Promise<boolean> {
  try {
    const controller = new AbortController()
    const timer = window.setTimeout(() => controller.abort(), 4000)
    let code = ''
    try {
      const response = await fetch(url, {
        mode: 'cors',
        credentials: 'omit',
        cache: 'no-store',
        signal: controller.signal
      })
      if (!response.ok) return false
      code = await response.text()
    } finally {
      window.clearTimeout(timer)
    }
    if (!code || code.length < 100) return false
    const objectUrl = URL.createObjectURL(new Blob([code], { type: 'application/javascript' }))
    try {
      await new Promise<void>((resolve, reject) => {
        const script = document.createElement('script')
        script.src = objectUrl
        script.async = true
        const timeout = window.setTimeout(() => {
          script.remove()
          reject(new Error('timeout'))
        }, 5000)
        script.onload = () => {
          window.clearTimeout(timeout)
          resolve()
        }
        script.onerror = () => {
          window.clearTimeout(timeout)
          script.remove()
          reject(new Error('load error'))
        }
        document.head.appendChild(script)
      })
    } finally {
      URL.revokeObjectURL(objectUrl)
    }
    return Boolean(resolveLodopInstance())
  } catch {
    return false
  }
}

/** 兜底：Blob/CSP 受限时直接插 script 标签。 */
function injectPluginByTag(url: string): Promise<boolean> {
  return new Promise((resolve) => {
    const script = document.createElement('script')
    script.src = url
    script.async = true
    const timer = window.setTimeout(() => {
      script.remove()
      resolve(false)
    }, 3000)
    script.onload = () => {
      window.clearTimeout(timer)
      resolve(Boolean(resolveLodopInstance()))
    }
    script.onerror = () => {
      window.clearTimeout(timer)
      script.remove()
      resolve(false)
    }
    document.head.appendChild(script)
  })
}

/** 加载打印插件：先 fetch+Blob（可触发本地网络授权），再退回 script 标签。 */
export function loadLodop(): Promise<Lodop> {
  const existing = resolveLodopInstance()
  if (existing) return Promise.resolve(existing)
  if (lodopPromise) return lodopPromise
  const urls = lodopScriptUrls()
  lodopPromise = (async () => {
    for (const url of urls) {
      if (await injectPluginByFetch(url)) {
        const instance = resolveLodopInstance()
        if (instance) return instance
      }
    }
    for (const url of urls) {
      if (await injectPluginByTag(url)) {
        const instance = resolveLodopInstance()
        if (instance) return instance
      }
    }
    console.warn('[print] 未能加载 C-Lodop 插件脚本，已尝试：', urls)
    throw new Error(CLODOP_MISSING_MESSAGE)
  })()
  lodopPromise = lodopPromise.catch((error) => {
    lodopPromise = null
    throw error
  })
  return lodopPromise
}

export function listPrinters(lodop: Lodop): string[] {
  const count = Number(lodop.GET_PRINTER_COUNT?.() || 0)
  const names: string[] = []
  for (let i = 0; i < count; i += 1) {
    const name = lodop.GET_PRINTER_NAME?.(i)
    if (name) names.push(name)
  }
  if (names.length) return names
  // 部分 Lodop7 版本把打印机列表直接挂在实例的 Printers 上
  return (lodop.Printers?.list || []).map((item) => item.name).filter(Boolean)
}

export function lodopVersion(lodop: Lodop): string {
  return lodop.Version || lodop.VERSION || lodop.CLODOP_VERSION || lodop.CVERSION || '6.x'
}

/** 每张标签的 HTML：运单号后缀 -1…-N，条码/二维码同值。 */
function labelPages(task: PrintTask): string[] {
  const label = task.label
  const pages: string[] = []
  for (let i = 1; i <= label.copies; i += 1) {
    const copy: LabelTask = {
      ...label,
      copyIndex: i,
      copyTotal: label.copies,
      barcodeValue: `${task.waybillNo}-${i}`,
      // 旧接口标签字段不含热线，回退取小票配置里的同一项
      fields: { ...label.fields, hotline: label.fields.hotline ?? task.receipt?.fields?.hotline ?? '' }
    }
    pages.push(buildLabelHtml(copy))
  }
  return pages
}

/**
 * 打印标签。macOS 走浏览器打印通道（Lodop7 原生版在该系统出白纸）；
 * Windows 继续用 C-Lodop 静默打印到已绑定的打印机。
 */
export async function printLabel(lodop: Lodop | null, task: PrintTask, printer: string): Promise<void> {
  const label = task.label
  const pages = labelPages(task)
  if (detectClientOs() === 'mac') {
    await printHtmlInBrowser(pages, label.paper.widthMm, label.paper.heightMm)
    return
  }
  if (!lodop) throw new Error(CLODOP_MISSING_MESSAGE)
  lodop.SET_PRINTER_INDEX(printer)
  const orient = label.paper.orientation === 'LANDSCAPE' ? 2 : 1
  lodop.SET_PRINT_PAGESIZE(orient, label.paper.widthMm * 10, label.paper.heightMm * 10, '')
  lodop.SET_PRINT_COPIES(1)
  pages.forEach((html, index) => {
    if (index > 0) lodop.NewPage()
    lodop.ADD_PRINT_HTM(0, 0, '100%', '100%', html)
  })
  if (!lodop.PRINT()) {
    throw new Error(lodop.GET_LAST_ERROR?.() || '标签打印失败')
  }
}

export async function printReceipt(lodop: Lodop | null, task: PrintTask, printer: string): Promise<void> {
  const receipt: ReceiptTask = task.receipt
  const html = buildReceiptHtml(receipt)
  if (detectClientOs() === 'mac') {
    await printHtmlInBrowser([html], receipt.paperWidthMm || 80)
    return
  }
  if (!lodop) throw new Error(CLODOP_MISSING_MESSAGE)
  lodop.SET_PRINTER_INDEX(printer)
  lodop.SET_PRINT_PAGESIZE(1, (receipt.paperWidthMm || 80) * 10, 0, '')
  lodop.ADD_PRINT_HTM(0, 0, '100%', '100%', html)
  lodop.SET_PRINT_COPIES(receipt.copies)
  if (!lodop.PRINT()) {
    throw new Error(lodop.GET_LAST_ERROR?.() || '小票打印失败')
  }
}

/** 指纹只用于后端自动匹配，不作为身份凭证；未识别到打印机时返回空，避免用不完整指纹覆盖已有绑定。 */
export async function computeFingerprint(printers: string[], version: string): Promise<string> {
  if (!printers.length) return ''
  const raw = [
    [...printers].sort().join('|'),
    version,
    Intl.DateTimeFormat().resolvedOptions().timeZone,
    `${screen.width}x${screen.height}`,
    navigator.hardwareConcurrency || 0,
    navigator.platform
  ].join('#')
  if (crypto?.subtle) {
    const buffer = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(raw))
    return Array.from(new Uint8Array(buffer)).map((b) => b.toString(16).padStart(2, '0')).join('')
  }
  let hash = 0
  for (let i = 0; i < raw.length; i += 1) hash = ((hash << 5) - hash + raw.charCodeAt(i)) | 0
  return Math.abs(hash).toString(16).padStart(16, '0')
}
