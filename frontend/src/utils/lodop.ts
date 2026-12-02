import type { LabelTask, PrintTask, ReceiptTask } from '@/types/print'
import { buildLabelHtml, buildReceiptHtml } from '@/utils/printTemplates'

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
  CLODOP_VERSION?: string
}

declare global {
  interface Window {
    getLodop?: () => Lodop
  }
}

let lodopPromise: Promise<Lodop> | null = null

/** 加载 C-Lodop：优先 8000，失败再试 18000；不依赖后端。 */
export function loadLodop(): Promise<Lodop> {
  if (window.getLodop) {
    try {
      return Promise.resolve(window.getLodop())
    } catch {
      // 继续走脚本重载
    }
  }
  if (lodopPromise) return lodopPromise
  lodopPromise = new Promise((resolve, reject) => {
    const ports = ['8000', '18000']
    let index = 0
    const tryNext = () => {
      if (index >= ports.length) {
        reject(new Error('未检测到打印机，请确认打印插件已启动。'))
        return
      }
      const script = document.createElement('script')
      script.src = `http://localhost:${ports[index++]}/CLodopfuncs.js?priority=1`
      script.async = true
      const timer = window.setTimeout(() => {
        script.remove()
        tryNext()
      }, 3000)
      script.onload = () => {
        window.clearTimeout(timer)
        try {
          const lodop = window.getLodop?.()
          if (!lodop) throw new Error('打印插件未就绪')
          resolve(lodop)
        } catch {
          script.remove()
          tryNext()
        }
      }
      script.onerror = () => {
        window.clearTimeout(timer)
        script.remove()
        tryNext()
      }
      document.head.appendChild(script)
    }
    tryNext()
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
  return names
}

export function lodopVersion(lodop: Lodop): string {
  return lodop.Version || lodop.CLODOP_VERSION || '6.x'
}

/** 打印标签：每张不同编号，运单号后缀 -1…-N，条码/二维码同值。 */
export function printLabel(lodop: Lodop, task: PrintTask, printer: string): void {
  const label = task.label
  lodop.SET_PRINTER_INDEX(printer)
  lodop.SET_PRINT_PAGESIZE(1, label.paper.widthMm * 10, label.paper.heightMm * 10, '')
  lodop.SET_PRINT_COPIES(1)
  for (let i = 1; i <= label.copies; i += 1) {
    if (i > 1) lodop.NewPage()
    const copy: LabelTask = {
      ...label,
      copyIndex: i,
      copyTotal: label.copies,
      barcodeValue: `${task.waybillNo}-${i}`
    }
    lodop.ADD_PRINT_HTM(0, 0, '100%', '100%', buildLabelHtml(copy))
    lodop.ADD_PRINT_BARCODE('70mm', '10mm', '50mm', '9mm', '128A', copy.barcodeValue)
  }
  if (!lodop.PRINT()) {
    throw new Error(lodop.GET_LAST_ERROR?.() || '标签打印失败')
  }
}

export function printReceipt(lodop: Lodop, task: PrintTask, printer: string): void {
  const receipt: ReceiptTask = task.receipt
  lodop.SET_PRINTER_INDEX(printer)
  lodop.SET_PRINT_PAGESIZE(1, (receipt.paperWidthMm || 80) * 10, 0, '')
  lodop.ADD_PRINT_HTM(0, 0, '100%', '100%', buildReceiptHtml(receipt))
  lodop.SET_PRINT_COPIES(receipt.copies)
  if (!lodop.PRINT()) {
    throw new Error(lodop.GET_LAST_ERROR?.() || '小票打印失败')
  }
}

/** 指纹只用于后端自动匹配，不作为身份凭证。 */
export async function computeFingerprint(printers: string[], version: string): Promise<string> {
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
