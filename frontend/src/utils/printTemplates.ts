import type { LabelTask, ReceiptTask } from '@/types/print'

function esc(value: unknown): string {
  return String(value ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

/** 配置里的 Logo 存相对地址，打印时按当前访问端补全，保证 C-Lodop 能取到图。 */
function logoSrc(value: unknown): string {
  const url = String(value ?? '')
  if (!url) return ''
  return url.startsWith('/') ? `${window.location.origin}${url}` : url
}

/** 70×90mm 标签：库区 / 到达网点 / 目的地 / 货物 / 收发货人 / 底部条码 */
export function buildLabelHtml(task: LabelTask): string {
  const f = task.fields
  const barcode = esc(task.barcodeValue)
  const width = task.paper?.widthMm || 70
  const height = task.paper?.heightMm || 90
  const logo = logoSrc(f.logoUrl)
  return `<div class="label">
  <div class="brand">
    ${logo ? `<img class="logo" src="${esc(logo)}"/>` : ''}
    <span>${esc(f.companyName)}</span>
  </div>
  <div class="row top">
    <div class="area">${esc(f.warehouseArea) || '—'}</div>
    <div class="hub">${esc(f.destHubName) || '—'}</div>
  </div>
  <div class="dest">${esc(f.dest) || '—'}</div>
  <div class="goods">
    <span>${esc(f.goodsName) || '—'}</span>
    <span>${esc(f.weight)}kg / ${esc(f.volume)}m³</span>
  </div>
  <div class="party">
    <div><b>发</b> ${esc(f.senderName)} ${esc(f.senderPhone)}</div>
    <div class="dept">${esc(f.deptName)}</div>
    <div><b>收</b> ${esc(f.receiverName)} ${esc(f.receiverPhone)}</div>
    <div class="addr">${esc(f.receiverAddress)}</div>
  </div>
  <div class="meta">
    <span>关联单号：${esc(f.relatedNo) || '—'}</span>
    <span>${esc(f.routeType)} · ${esc(f.deliveryMethod)}</span>
  </div>
  <div class="barcode-box">
    <div class="barcode-text">${barcode}</div>
  </div>
  <div class="foot">
    <span>${esc(f.companyName)}</span>
    <span>${esc(f.createTime)}</span>
  </div>
</div>
<style>
  .label{width:${width}mm;height:${height}mm;box-sizing:border-box;padding:3mm;font-family:"Microsoft YaHei",Arial,sans-serif;color:#000;display:flex;flex-direction:column;gap:1.5mm;overflow:hidden}
  .brand{display:flex;align-items:center;justify-content:center;gap:2mm;font-size:3mm;font-weight:700}
  .brand .logo{height:6mm;max-width:28mm;object-fit:contain}
  .row.top{display:flex;align-items:center;justify-content:space-between}
  .area{font-size:10mm;font-weight:800;line-height:1}
  .hub{font-size:3.6mm;font-weight:700}
  .dest{font-size:5mm;font-weight:800;line-height:1.15;border-bottom:.4mm solid #000;padding-bottom:1.5mm}
  .goods{display:flex;justify-content:space-between;font-size:3.2mm;font-weight:700}
  .party{font-size:3mm;line-height:1.45}
  .party b{display:inline-block;width:4mm;height:4mm;line-height:4mm;text-align:center;background:#000;color:#fff;font-size:2.6mm;margin-right:1mm}
  .dept{font-size:2.8mm;margin:0 0 .8mm 5mm}
  .addr{font-size:2.9mm;line-height:1.35;max-height:8mm;overflow:hidden}
  .meta{display:flex;justify-content:space-between;font-size:2.8mm;border-top:.2mm dashed #000;padding-top:1mm}
  .barcode-box{flex:1;display:flex;flex-direction:column;justify-content:flex-end;align-items:center;min-height:16mm}
  .barcode-text{font-size:3mm;letter-spacing:.4mm;margin-top:1mm}
  .foot{display:flex;justify-content:space-between;font-size:2.4mm}
</style>`
}

/** 80mm 小票：按模版字段显隐渲染 */
export function buildReceiptHtml(task: ReceiptTask): string {
  const f = task.fields
  const s = task.show || {}
  const line = (label: string, value: unknown) =>
    `<div class="line"><span>${esc(label)}</span><span>${esc(value)}</span></div>`
  const block = (label: string, value: unknown) =>
    `<div class="block"><div class="block-label">${esc(label)}</div><div>${esc(value)}</div></div>`

  const parts: string[] = []
  const logo = logoSrc(f.logoUrl)
  if (s.showLogo !== false && logo) {
    parts.push(`<div class="logo-box"><img src="${esc(logo)}"/></div>`)
  }
  if (s.showTitle !== false) {
    parts.push(`<div class="title">${esc(task.title)}</div>`)
    if (f.hotline) parts.push(`<div class="sub">服务热线 ${esc(f.hotline)}</div>`)
  }
  parts.push(`<div class="no">运单号 ${esc(f.waybillNo)}</div>`)
  if (s.relatedNo !== false && f.relatedNo) parts.push(line('关联单号', f.relatedNo))
  if (s.dest !== false) parts.push(line('目的地', f.dest))
  if (s.sender !== false) {
    parts.push(block('发货人', `${f.senderName || ''} ${f.senderPhone || ''}`.trim()))
  }
  if (s.receiver !== false) {
    parts.push(block('收货人', `${f.receiverName || ''} ${f.receiverPhone || ''}`.trim()))
    if (f.receiverAddress) parts.push(`<div class="addr">${esc(f.receiverAddress)}</div>`)
  }
  if (s.goods !== false) parts.push(line('货物', f.goodsName))
  if (s.quantity !== false) parts.push(line('件数', f.quantity))
  if (s.weight !== false) parts.push(line('重量', `${f.weight} kg`))
  if (s.volume !== false) parts.push(line('体积', `${f.volume} m³`))
  if (s.payMethod !== false) parts.push(line('支付方式', f.payMethod))
  ;(task.feeRows || []).forEach((row) => {
    const key = row.label === '运费' ? 'freightFee'
      : row.label === '送货费' ? 'deliveryFee'
        : row.label === '代收货款' ? 'codAmount'
          : row.label === '到付合计' ? 'collectTotal' : ''
    if (key && s[key] === false) return
    parts.push(line(row.label, `¥${row.value}`))
  })
  if (s.waitNotice !== false) parts.push(line('是否等通知', f.waitNotice))
  if (s.receiptCount !== false) parts.push(line('回单数量', f.receiptCount))
  if (s.remark !== false && f.remark) parts.push(block('运单备注', f.remark))
  if (s.qrCode !== false) parts.push(`<div class="qr">▣ ${esc(f.waybillNo)}</div>`)
  if (s.signature !== false) {
    parts.push(`<div class="sign">发货人签字：____________</div><div class="sign">收货人签字：____________</div>`)
  }
  if (task.footerShow && s.showFooter !== false && task.footerText) {
    parts.push(`<div class="footer">${esc(task.footerText).replace(/\n/g, '<br/>')}</div>`)
  }
  parts.push(`<div class="foot">${esc(f.companyName)}</div>`)

  return `<div class="receipt">${parts.join('')}</div>
<style>
  .receipt{width:${task.paperWidthMm || 80}mm;font-family:"Microsoft YaHei",Arial,sans-serif;color:#000;font-size:3mm;line-height:1.5;padding:2mm 3mm;box-sizing:border-box}
  .logo-box{text-align:center;margin-bottom:1mm}
  .logo-box img{max-width:40mm;max-height:14mm;object-fit:contain}
  .title{text-align:center;font-size:5mm;font-weight:800;letter-spacing:1mm}
  .sub{text-align:center;font-size:2.6mm;margin-bottom:1mm}
  .no{text-align:center;font-size:4mm;font-weight:800;letter-spacing:.5mm;border-bottom:.3mm solid #000;padding-bottom:1.5mm;margin-bottom:1.5mm}
  .line{display:flex;justify-content:space-between;gap:2mm;padding:.4mm 0}
  .line span:first-child{color:#333;white-space:nowrap}
  .line span:last-child{text-align:right;font-weight:600}
  .block{display:flex;gap:2mm;padding:.4mm 0}
  .block-label{white-space:nowrap;color:#333}
  .addr{font-size:2.8mm;padding-left:12mm}
  .qr{text-align:center;font-size:9mm;letter-spacing:1mm;margin:2mm 0}
  .sign{margin-top:3mm;font-size:3mm}
  .footer{font-size:2.5mm;line-height:1.4;border-top:.2mm dashed #000;margin-top:2mm;padding-top:1.5mm;white-space:normal}
  .foot{text-align:center;font-size:2.4mm;margin-top:1.5mm}
</style>`
}
