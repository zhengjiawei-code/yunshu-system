export interface PrintConfig {
  labelWidthMm: number
  labelHeightMm: number
  labelOrientation: 'PORTRAIT' | 'LANDSCAPE'
  labelMaxCopies: number
  companyName: string
  hotline: string
  logoUrl: string
  manifestPaper: string
  manifestOrientation: 'PORTRAIT' | 'LANDSCAPE'
}

export interface PrintTemplate {
  id: number
  scope: 'GLOBAL' | 'PERSONAL'
  ownerUserId?: number | null
  name: string
  paperWidthMm: number
  title: string
  show: Record<string, boolean>
  footerShow: boolean
  footerText: string
  isDefault: boolean
  status: number
}

export interface EffectiveTemplate {
  template: PrintTemplate
  source: 'PERSONAL' | 'GLOBAL' | 'BUILTIN'
}

export interface MachineConfig {
  labelPrinter: string | null
  receiptPrinter: string | null
  manifestPrinter: string | null
  detected: boolean
  missingPrinters: string[]
}

export interface LabelTask {
  copies: number
  copyIndex: number
  copyTotal: number
  barcodeValue: string
  paper: { widthMm: number; heightMm: number; orientation: string }
  fields: Record<string, string | number | boolean>
}

export interface ReceiptTask {
  copies: number
  paperWidthMm: number
  title: string
  footerShow: boolean
  footerText: string
  show: Record<string, boolean>
  fields: Record<string, string | number>
  feeRows: Array<{ label: string; value: string }>
}

export interface PrintTask {
  waybillId: number
  waybillNo: string
  label: LabelTask
  receipt: ReceiptTask
}

export interface ReprintItem {
  logId: number
  waybillId: number
  waybillNo: string
  type: 'LABEL' | 'RECEIPT'
  copies: number
  printer: string
  task: PrintTask
}

export interface ReprintTask {
  batchNo: string
  items: ReprintItem[]
}

export interface ReprintLog {
  id: number
  batchNo: string
  waybillId: number
  waybillNo: string
  type: string
  templateName?: string
  printer?: string
  copies: number
  status: string
  failReason?: string
  operatorName?: string
  createTime: string
}
