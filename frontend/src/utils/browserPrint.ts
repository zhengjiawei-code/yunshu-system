/**
 * 浏览器打印通道：把打印 HTML 放进隐藏 iframe，等资源就绪后调起系统打印。
 * 用于 macOS：Lodop7 原生版生成的 PDF 内容在页面外（整页空白），改用浏览器出纸。
 */

const PX_PER_MM = 96 / 25.4

function waitForAssets(doc: Document): Promise<void> {
  const images = Array.from(doc.images).map((img) =>
    img.complete
      ? Promise.resolve()
      : new Promise<void>((resolve) => {
          img.addEventListener('load', () => resolve(), { once: true })
          img.addEventListener('error', () => resolve(), { once: true })
        })
  )
  const fonts = doc.fonts?.ready ?? Promise.resolve()
  return Promise.all([...images, fonts]).then(() => undefined)
}

/**
 * @param pages 每个元素是一页标签/小票 HTML
 * @param widthMm 纸张宽
 * @param heightMm 纸张高；不传则按内容高度自适应（小票）
 */
export async function printHtmlInBrowser(pages: string[], widthMm: number, heightMm?: number): Promise<void> {
  if (!pages.length) return
  const iframe = document.createElement('iframe')
  iframe.setAttribute('aria-hidden', 'true')
  iframe.style.cssText = 'position:fixed;right:0;bottom:0;width:0;height:0;border:0;visibility:hidden'
  document.body.appendChild(iframe)
  const win = iframe.contentWindow
  const doc = win?.document
  if (!win || !doc) {
    iframe.remove()
    throw new Error('浏览器打印初始化失败')
  }

  const pageHeight = heightMm && heightMm > 0 ? heightMm : 0
  const pageBox = pageHeight
    ? `width:${widthMm}mm;height:${pageHeight}mm;`
    : `width:${widthMm}mm;`
  const pageCss = pageHeight
    ? `@page{size:${widthMm}mm ${pageHeight}mm;margin:0}`
    : `@page{size:${widthMm}mm 297mm;margin:0}`
  const body = pages
    .map((html) => `<div class="print-page" style="${pageBox}">${html}</div>`)
    .join('')

  doc.open()
  doc.write(
    `<!doctype html><html><head><meta charset="utf-8">` +
      `<style id="yunshu-page-size">${pageCss}</style>` +
      `<style>html,body{margin:0;padding:0;background:#fff}` +
      `.print-page{overflow:hidden;page-break-after:always}` +
      `.print-page:last-child{page-break-after:auto}` +
      `@media print{body{-webkit-print-color-adjust:exact;print-color-adjust:exact}}</style>` +
      `</head><body>${body}</body></html>`
  )
  doc.close()

  await waitForAssets(doc)
  await new Promise((resolve) => window.setTimeout(resolve, 80))

  if (!pageHeight) {
    // 小票按内容实际高度出纸，避免整页 A4 空白
    const content = Array.from(doc.querySelectorAll<HTMLElement>('.print-page'))
    const height = Math.max(...content.map((el) => el.getBoundingClientRect().height), 0)
    if (height <= 0) {
      iframe.remove()
      throw new Error('打印内容为空')
    }
    const mm = Math.ceil(height / PX_PER_MM) + 2
    const style = doc.getElementById('yunshu-page-size')
    if (style) style.textContent = `@page{size:${widthMm}mm ${mm}mm;margin:0}`
    content.forEach((el) => {
      el.style.height = `${mm}mm`
    })
  }

  const cleanup = () => iframe.remove()
  win.addEventListener('afterprint', cleanup, { once: true })
  win.focus()
  win.print()
  window.setTimeout(cleanup, 120000)
}
