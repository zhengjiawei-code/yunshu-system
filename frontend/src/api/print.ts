import request from '@/utils/request'
import { printMachineKey } from '@/utils/printMachine'
import type {
  EffectiveTemplate,
  MachineConfig,
  PrintConfig,
  PrintTask,
  PrintTemplate,
  ReprintLog,
  ReprintTask
} from '@/types/print'

export function getPrintConfig() {
  return request<PrintConfig>({ url: '/v1/print/config', method: 'get' })
}

export function savePrintConfig(data: PrintConfig) {
  return request<PrintConfig>({ url: '/v1/print/config', method: 'put', data })
}

export function uploadPrintLogo(file: File) {
  const data = new FormData()
  data.append('file', file)
  return request<string>({
    url: '/v1/print/logo',
    method: 'post',
    data,
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

export function getMachineConfig(params: {
  printers: string[]
  fingerprint: string
  lodopVersion: string
}) {
  return request<MachineConfig>({
    url: '/v1/print/machine-config',
    method: 'get',
    params: { ...params, machineKey: printMachineKey() }
  })
}

export function saveMachineConfig(data: {
  labelPrinter: string
  receiptPrinter: string
  manifestPrinter?: string
  fingerprint: string
  lodopVersion: string
  printers: string[]
}) {
  return request<MachineConfig>({
    url: '/v1/print/machine-config',
    method: 'put',
    data: { ...data, machineKey: printMachineKey() }
  })
}

export function listTemplates(scope: 'GLOBAL' | 'PERSONAL') {
  return request<PrintTemplate[]>({ url: '/v1/print/templates', method: 'get', params: { scope } })
}

export function getEffectiveTemplate() {
  return request<EffectiveTemplate>({ url: '/v1/print/templates/effective', method: 'get' })
}

export function createTemplate(data: Partial<PrintTemplate>) {
  return request<PrintTemplate>({ url: '/v1/print/templates', method: 'post', data })
}

export function updateTemplate(id: number, data: Partial<PrintTemplate>) {
  return request<PrintTemplate>({ url: `/v1/print/templates/${id}`, method: 'put', data })
}

export function deleteTemplate(id: number) {
  return request<void>({ url: `/v1/print/templates/${id}`, method: 'delete' })
}

export function setDefaultTemplate(id: number) {
  return request<PrintTemplate>({ url: `/v1/print/templates/${id}/default`, method: 'put' })
}

export function copyTemplateToPersonal(id: number) {
  return request<PrintTemplate>({ url: `/v1/print/templates/${id}/copy-to-personal`, method: 'post' })
}

export function getPrintTask(waybillId: number, params?: {
  templateId?: number
  labelCopies?: number
  receiptCopies?: number
}) {
  return request<PrintTask>({ url: `/v1/print/waybills/${waybillId}/task`, method: 'get', params })
}

export function createReprintTask(data: {
  waybillIds: number[]
  types: Array<'LABEL' | 'RECEIPT'>
  labelCopies?: number
  receiptCopies?: number
  templateId?: number
  fingerprint: string
  lodopVersion: string
}) {
  return request<ReprintTask>({
    url: '/v1/print/reprint/task',
    method: 'post',
    data: { ...data, machineKey: printMachineKey() }
  })
}

export function reportReprintResult(data: {
  batchNo: string
  items: Array<{ logId: number; status: 'SUCCESS' | 'FAIL'; failReason?: string }>
}) {
  return request<void>({ url: '/v1/print/reprint/result', method: 'post', data })
}

export function getReprintLogs(params: {
  page: number
  pageSize: number
  waybillNo?: string
  batchNo?: string
  type?: string
  status?: string
}) {
  return request<{ data: ReprintLog[]; total: number; page: number; pageSize: number }>({
    url: '/v1/print/reprint/logs',
    method: 'get',
    params
  })
}
