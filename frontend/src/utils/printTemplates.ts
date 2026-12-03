import qrcode from 'qrcode-generator'
import JsBarcode from 'jsbarcode'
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

/** 姓名脱敏兜底：后端已脱敏则原样返回；2 字首+*、3 字首+*+末、4 字以上首+***+末。 */
function maskName(raw: unknown): string {
  const name = String(raw ?? '').trim()
  if (!name || name.includes('*')) return name
  const chars = Array.from(name)
  if (chars.length <= 1) return name
  if (chars.length === 2) return `${chars[0]}*`
  return `${chars[0]}${chars.length === 3 ? '*' : '***'}${chars[chars.length - 1]}`
}

/** 目的地取「市/区」；后端未给 destShort 时从完整地址反推。 */
function shortDest(raw: unknown): string {
  const full = String(raw ?? '').trim()
  const parts = full.split(/[/,，]/).map((item) => item.trim()).filter(Boolean)
  if (parts.length >= 3) return `${parts[1]}/${parts[2]}`
  return parts.join('/')
}

/** 右下始发站：去掉网点后缀。 */
function shortStation(raw: unknown): string {
  let name = String(raw ?? '').trim()
  for (const suffix of ['分拨中心', '集配中心', '集配', '分公司', '营业部', '网点', '有限公司']) {
    if (name.endsWith(suffix) && name.length > suffix.length) {
      name = name.slice(0, -suffix.length)
      break
    }
  }
  return name
}

/** 二维码：SVG 输出，随容器缩放不糊。 */
function qrSvg(value: string): string {
  if (!value) return ''
  const qr = qrcode(0, 'M')
  qr.addData(value)
  qr.make()
  return qr.createSvgTag(1, 0)
}

/** Code128：SVG 输出，外层容器按 40×6.55mm 拉伸。 */
function barcodeSvg(value: string): string {
  if (!value) return ''
  const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg')
  JsBarcode(svg, value, {
    format: 'CODE128',
    width: 1,
    height: 60,
    margin: 0,
    displayValue: false,
    background: 'transparent',
    lineColor: '#000000'
  })
  return svg.outerHTML.replace('<svg ', '<svg preserveAspectRatio="none" ')
}

/**
 * 70×90mm 标签，按参考图网格重画：
 * 库区/运达网点/目的地/货物/发件人/线路/二维码/收件人/关联单号/条码。
 * 尺寸按画布宽高等比换算，字号取宽度比例，行高取高度比例。
 */
export function buildLabelHtml(task: LabelTask): string {
  const f = task.fields
  const widthMm = Number(task.paper?.widthMm) || 70
  const heightMm = Number(task.paper?.heightMm) || 90
  const k = widthMm / 70
  const headH = (heightMm * 84) / 1004
  const bodyH = (heightMm * 878) / 1004
  const blankH = Math.max(0, heightMm - headH - bodyH)
  const bdMm = Math.max(0.16, 0.2 * k)
  const innerH = Math.max(0, bodyH - bdMm * 2)
  const rows = [78, 80, 58, 82, 256, 124, 74, 126]
  const rowH = (index: number) => `${((innerH * rows[index]) / 878).toFixed(2)}mm`
  const fs = (mm: number) => `${(mm * k).toFixed(2)}mm`
  const bd = `${bdMm.toFixed(2)}mm`

  const logo = logoSrc(f.logoUrl)
  const barcodeValue = task.barcodeValue || String(f.waybillNo ?? '')
  const text = (key: string) => esc(f[key])
  const routeType = String(f.routeType ?? '')
  const transit = f.transit === true || f.transit === 'true' || routeType === '外转'
  const remark = String(f.remark ?? '').trim()
  const relatedNo = String(f.relatedNo ?? '').trim()
  const dest = shortDest(f.destShort ?? f.dest)
  const routeLabel = String(f.routeLabel || (routeType === '外转' ? '外转' : '线路'))
  const station = shortStation(f.originStation || f.deptName)
  const hotline = String(f.hotline || '')
  const senderName = maskName(f.senderName)
  const receiverName = maskName(f.receiverName)
  const t1H = ((innerH * (78 + 80 + 58)) / 878).toFixed(2)
  const t2H = ((innerH * (82 + 256 + 124 + 74 + 126)) / 878).toFixed(2)

  return `<div class="lb">
  <div class="lb-head" style="height:${headH.toFixed(2)}mm;line-height:${headH.toFixed(2)}mm">
    <div class="lb-brand">${logo ? `<img src="${esc(logo)}"/>` : ''}<span>${text('companyName')}</span></div>
    <div class="lb-hot">服务热线：${esc(hotline)}</div>
  </div>
  <div class="lb-body" style="height:${bodyH.toFixed(2)}mm;border:${bd} solid #333">
    <table class="lb-t1" style="height:${t1H}mm">
      <colgroup><col style="width:12.86%"><col style="width:37.14%"><col style="width:50%"></colgroup>
      <tr style="height:${rowH(0)}">
        <td rowspan="2" class="lb-area">${text('warehouseArea')}</td>
        <td rowspan="2" class="lb-hub">${text('destHubName')}</td>
        <td class="lb-dest lb-bl">${esc(dest)}${transit ? '<span class="lb-zhuan">转</span>' : ''}</td>
      </tr>
      <tr style="height:${rowH(1)}">
        <td class="lb-goods lb-bl">${text('goodsName')} /${text('weight')}kg/${text('volume')}m³</td>
      </tr>
      <tr style="height:${rowH(2)}">
        <td colspan="2" class="lb-send"><b>【发】</b>${esc(senderName)} <span class="lb-ph">${text('senderPhone')}</span></td>
        <td class="lb-dept lb-bl">${text('deptName')}</td>
      </tr>
    </table>
    <table class="lb-t2" style="height:${t2H}mm">
      <colgroup><col style="width:28.57%"><col style="width:42.86%"><col style="width:28.57%"></colgroup>
      <tr style="height:${rowH(3)}">
        <td class="lb-copy">${task.copyIndex}/${task.copyTotal}</td>
        <td rowspan="2" class="lb-qr"><div class="lb-qr-img" style="width:${(26 * k).toFixed(2)}mm;height:${(26 * k).toFixed(2)}mm">${qrSvg(barcodeValue)}</div></td>
        <td class="lb-delivery">${text('deliveryMethod')}</td>
      </tr>
      <tr style="height:${rowH(4)}">
        <td class="lb-route">${esc(routeLabel)}</td>
        <td class="lb-remark${remark ? '' : ' lb-remark-empty'}">${remark ? esc(remark) : '备注'}</td>
      </tr>
      <tr style="height:${rowH(5)}">
        <td colspan="3" class="lb-recv"><b>【收】</b>${esc(receiverName)} <span class="lb-ph">${text('receiverPhone')}</span><span class="lb-addr">${text('receiverAddress')}</span></td>
      </tr>
      <tr style="height:${rowH(6)}">
        <td class="lb-rel-label lb-bl">关联单号</td>
        <td colspan="2" class="lb-rel-no">${relatedNo ? esc(relatedNo) : '—'}</td>
      </tr>
      <tr style="height:${rowH(7)}">
        <td colspan="3" class="lb-code">
          <table class="lb-code-in"><tr>
            <td class="lb-code-left">
              <div class="lb-barcode" style="width:${(40 * k).toFixed(2)}mm;height:${(6.55 * k).toFixed(2)}mm">${barcodeSvg(barcodeValue)}</div>
              <div class="lb-code-text">${esc(barcodeValue)}</div>
            </td>
            <td class="lb-code-right">
              <div class="lb-station">${esc(station)}</div>
              <div class="lb-time">${text('createTime')}</div>
            </td>
          </tr></table>
        </td>
      </tr>
    </table>
  </div>
  <div class="lb-blank" style="height:${blankH.toFixed(2)}mm"></div>
</div>
<style>
  .lb{box-sizing:border-box;width:${widthMm}mm;height:${heightMm}mm;font-family:"Microsoft YaHei","PingFang SC",Arial,sans-serif;color:#000;background:#fff;overflow:hidden;-webkit-print-color-adjust:exact;print-color-adjust:exact}
  .lb-head{box-sizing:border-box;padding:0 ${fs(1.2)}}
  .lb-head:after{content:"";display:block;clear:both}
  .lb-brand{float:left;font-size:${fs(3.4)};font-weight:700;white-space:nowrap}
  .lb-brand img{height:${fs(3.8)};vertical-align:middle;margin-right:${fs(1.2)}}
  .lb-brand span{vertical-align:middle}
  .lb-hot{float:right;font-size:${fs(1.9)};white-space:nowrap}
  .lb-body{box-sizing:border-box;width:100%;overflow:hidden}
  .lb-t1,.lb-t2{width:100%;border-collapse:collapse;table-layout:fixed}
  .lb-t1 td,.lb-t2 td{box-sizing:border-box;border-bottom:${bd} solid #333;padding:0 ${fs(1.0)};line-height:1.05;vertical-align:middle;overflow:hidden;word-break:break-all}
  .lb-t2 tr:last-child td{border-bottom:0}
  .lb-bl{border-left:${bd} solid #333}
  .lb-t1 td.lb-area{background:#808080;color:#fff;text-align:center;font-size:${fs(4.0)};font-weight:700;white-space:nowrap;padding:0}
  .lb-hub{text-align:center;font-size:${fs(5.0)};font-weight:700}
  .lb-dest{font-size:${fs(4.6)};font-weight:700}
  .lb-zhuan{float:right;display:inline-block;width:${fs(3.9)};height:${fs(3.9)};line-height:${fs(3.9)};border-radius:50%;background:#555;color:#fff;text-align:center;font-size:${fs(2.0)};font-weight:400;margin-top:${fs(0.6)}}
  .lb-goods{font-size:${fs(2.7)};font-weight:700;white-space:nowrap}
  .lb-send{font-size:${fs(2.8)};white-space:nowrap}
  .lb-ph{color:#777}
  .lb-dept{font-size:${fs(3.0)};color:#444;text-align:center;white-space:nowrap}
  .lb-copy{text-align:center;font-size:${fs(4.6)}}
  .lb-t2 td.lb-qr{text-align:center;padding:0}
  .lb-qr-img{display:inline-block;margin:0 auto;line-height:0}
  .lb-qr-img svg{width:100%;height:100%;display:block}
  .lb-delivery{text-align:center;font-size:${fs(4.8)}}
  .lb-route{text-align:center;font-size:${fs(5.2)}}
  .lb-remark{text-align:center;font-size:${fs(2.8)};white-space:nowrap}
  .lb-remark-empty{color:#c9c9c9}
  .lb-t2 td.lb-recv{font-size:${fs(3.0)};vertical-align:top;white-space:nowrap;padding-top:${fs(0.9)}}
  .lb-addr{font-size:${fs(2.8)};margin-left:${fs(1.2)}}
  .lb-rel-label{text-align:center;font-size:${fs(3.2)}}
  .lb-rel-no{font-size:${fs(3.6)};white-space:nowrap}
  .lb-t2 td.lb-code{padding:${fs(0.5)} ${fs(0.9)} 0}
  .lb-code-in{width:100%;border-collapse:collapse}
  .lb-code-in td{padding:0;border:0;vertical-align:top;line-height:1.05}
  .lb-code-left{width:62%}
  .lb-code-right{width:38%;text-align:right}
  .lb-barcode{line-height:0}
  .lb-barcode svg{width:100%;height:100%;display:block}
  .lb-code-text{font-size:${fs(2.0)};letter-spacing:${fs(0.35)};margin-top:${fs(0.35)};white-space:nowrap}
  .lb-station{font-size:${fs(4.2)};font-weight:700;line-height:1.1}
  .lb-time{font-size:${fs(2.2)};line-height:1.2;white-space:nowrap;margin-top:${fs(0.4)}}
  .lb-blank{width:100%}
</style>`
}

/** 80mm 小票：按模版字段显隐渲染 */
export function buildReceiptHtml(task: ReceiptTask): string {
  const f = task.fields
  const v = (key: string) => esc(f[key])
  const qr = qrSvg(String(f.waybillNo ?? ''))
  const footer = task.footerShow && task.footerText
    ? esc(task.footerText).replace(/\n/g, '<br/>')
    : ''

  return `<div class="receipt">
  <div class="title">${esc(task.title)}</div>
  <div class="sub">
    <span class="sub-date">${esc(f.createTime)}</span>
    <span class="sub-kefu">客服：${esc(f.hotline)}</span>
  </div>
  <table class="rt">
    <colgroup>
      <col class="c1"/><col class="c2"/><col class="c3"/><col class="c4"/><col class="c5"/>
    </colgroup>
    <tr class="r6"><td>单号</td><td colspan="4" class="ctr">${v('waybillNo')}</td></tr>
    <tr class="r6"><td>关联单号</td><td colspan="4" class="ctr">${v('relatedNo')}</td></tr>
    <tr class="r6"><td>目的地</td><td colspan="4" class="ctr dest">${v('dest')}</td></tr>
    <tr class="r6"><td>运达网点</td><td>${v('destHubName')}</td><td colspan="3" class="ctr"></td></tr>
    <tr class="r6"><td>始发网点</td><td></td><td colspan="3" class="ctr"></td></tr>
    <tr class="r6"><td>发货人</td><td>${v('senderName')}</td><td colspan="3" class="ctr">${v('senderPhone')}</td></tr>
    <tr class="r6"><td>收货人</td><td>${v('receiverName')}</td><td colspan="3" class="ctr">${v('receiverPhone')}</td></tr>
    <tr class="r6"><td>收货地址</td><td colspan="4" class="ctr">${v('receiverAddress')}</td></tr>
    <tr class="r6"><td>货物名称</td><td colspan="4">${v('goodsName')}</td></tr>
    <tr class="r6"><td>包装</td><td></td><td>件数</td><td colspan="2">${v('quantity')}</td></tr>
    <tr class="r6"><td>重量</td><td>${v('weight')}</td><td>体积</td><td colspan="2">${v('volume')}</td></tr>
    <tr class="r6"><td>送货方式</td><td></td><td>声明价值</td><td colspan="2"></td></tr>
    <tr class="r6"><td>付款方式</td><td>${v('payMethod')}</td><td>运费合计</td><td colspan="2">${v('totalFee')}</td></tr>
    <tr class="r6"><td>代收款</td><td>${v('codAmount')}</td><td>到付合计</td><td colspan="2">${v('collectTotal')}</td></tr>
    <tr class="r73"><td>是否等通知</td><td>${v('waitNotice')}</td><td colspan="2" rowspan="3" class="qrcell"><div class="qrimg">${qr}</div></td><td rowspan="3" class="blank"></td></tr>
    <tr class="r73"><td>回单数量</td><td>${v('receiptCount')}</td></tr>
    <tr class="rmemo"><td>运单备注</td><td>${v('remark')}</td></tr>
    <tr class="r8"><td colspan="2">客户签字：</td><td colspan="3">日期：</td></tr>
    <tr><td colspan="5" class="footer">${footer}</td></tr>
  </table>
</div>
<style>
  .receipt{width:${task.paperWidthMm || 80}mm;margin:0 auto;padding:0;box-sizing:border-box;color:#000;font-family:"Microsoft YaHei","PingFang SC",Arial,sans-serif;font-size:3.1mm;line-height:1.15}
  .title{text-align:center;font-size:4.2mm;font-weight:700;padding-top:.9mm;margin-bottom:2.1mm}
  .sub{display:flex;width:77.8mm;margin:0 auto;height:3.3mm;line-height:3.3mm;font-size:2.2mm;border-bottom:.26mm solid #000}
  .sub-date{width:20.4mm;border-right:.26mm solid #000;padding-left:.9mm;box-sizing:border-box;white-space:nowrap}
  .sub-kefu{flex:1;text-align:right;padding-right:.9mm;box-sizing:border-box}
  table.rt{width:77.8mm;margin:0 auto;border-collapse:collapse;table-layout:fixed}
  .rt td{border:.26mm solid #000;padding:0 .9mm;vertical-align:middle;box-sizing:border-box;word-break:break-all}
  .rt col.c1{width:20.4mm}.rt col.c2{width:21.6mm}.rt col.c3{width:16.9mm}.rt col.c4{width:15.5mm}.rt col.c5{width:3.4mm}
  .rt tr.r6 td{height:6mm}
  .rt tr.r73 td{height:7.3mm}
  .rt tr.rmemo td{height:19.1mm;vertical-align:top;padding-top:1mm}
  .rt tr.r8 td{height:8mm}
  .rt td.ctr{text-align:center}
  .rt td.dest{font-size:4.5mm}
  .rt td.qrcell{padding:.9mm;text-align:right;vertical-align:middle}
  .qrimg{display:inline-block;width:25mm;height:25mm}
  .qrimg svg{display:block;width:100%;height:100%}
  .rt td.footer{height:32.2mm;vertical-align:top;padding:1.2mm .9mm;font-size:3.1mm;line-height:5.2mm}
</style>`
}
