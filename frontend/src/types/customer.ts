export type CustomerNature = 1 | 2
export type CustomerType = 1 | 2 | 3 | 4
export type MemberLevel = 0 | 1 | 2 | 3
export type UseScope = 1 | 2 | 3 | 4
export type MonthlyPeriod = 1 | 2 | 3 | 4 | 5

export interface CustomerSender {
  id?: number
  senderName: string
  senderPhone: string
  isDefault?: number
  sortOrder?: number
}

export interface CustomerSalespersonBinding {
  id?: number
  salespersonId: number
  salespersonName?: string
  phone?: string
  routeScope?: number | null
  routeId?: number | null
  routeName?: string
  sortOrder?: number
  status?: number
}

export interface CustomerContract {
  id: number
  originalName: string
  contentType?: string
  fileSize?: number
  createTime?: string
}

export interface CustomerRecord {
  id: number
  customerCode: string
  customerName: string
  customerNature: CustomerNature
  customerType: CustomerType
  memberLevel: MemberLevel
  companyName?: string
  deptId: number
  deptName?: string
  useScope: UseScope
  creditLimit?: number
  creditUsed?: number
  creditRemaining?: number
  email?: string
  contactName?: string
  contactPhone: string
  address?: string
  monthlyAllowed: number
  monthlyPeriod?: MonthlyPeriod
  signed: number
  signTime?: string
  contractValidFrom?: string
  contractValidTo?: string
  status: number
  remark?: string
  primarySenderName?: string
  primarySenderPhone?: string
  createTime?: string
  updateTime?: string
  useDeptIds?: number[]
  senders?: CustomerSender[]
  salespersons?: CustomerSalespersonBinding[]
  contracts?: CustomerContract[]
}

/** 列表查询：表头筛选使用 f_ 前缀，区间值用 ~ 分隔；分页/排序字段单独传 */
export interface CustomerQuery {
  keyword?: string
  customerNature?: number
  customerType?: number
  memberLevel?: number
  status?: number
  useScope?: number
  monthlyAllowed?: number
  signed?: number
  deptId?: number
  pageNum?: number
  pageSize?: number
  sortBy?: string
  sortOrder?: 'asc' | 'desc'
  [key: string]: unknown
}

export interface CustomerPage {
  records: CustomerRecord[]
  total: number
  summary?: { creditLimit?: number }
}

export interface CustomerSavePayload {
  customerName: string
  customerNature: CustomerNature
  customerType: CustomerType
  memberLevel: MemberLevel
  companyName?: string
  deptId?: number
  useScope: UseScope
  useDeptIds?: number[]
  creditLimit?: number
  email?: string
  contactName?: string
  contactPhone: string
  address?: string
  senders: CustomerSender[]
  monthlyAllowed: number
  monthlyPeriod?: MonthlyPeriod
  signed: number
  signTime?: string
  contractValidFrom?: string
  contractValidTo?: string
  salespersons?: CustomerSalespersonBinding[]
  status?: number
  remark?: string
}

export interface CustomerCredit {
  customerId: number
  creditLimit?: number
  used: number
  remaining?: number
  unlimited: boolean
}

export interface CustomerMatchItem {
  id: number
  customerCode?: string
  customerName: string
  contactPhone?: string
  address?: string
  customerNature?: number
  monthlyAllowed?: number
  signed?: number
  creditLimit?: number
  creditUsed?: number
  creditUnlimited?: boolean
  primarySenderName?: string
  primarySenderPhone?: string
}

export interface CustomerMatch {
  matched: boolean
  candidates: CustomerMatchItem[]
}

export interface CustomerSalespersonResolve {
  salespersonId?: number
  salespersonName?: string
  phone?: string
  locked?: boolean
}

export interface RouteOption {
  routeScope: number
  routeId: number
  routeName: string
  routeCode?: string
}

export interface SalespersonRecord {
  id: number
  salespersonName: string
  phone?: string
  deptId: number
  deptName?: string
  status: number
  remark?: string
  createTime?: string
  updateTime?: string
}

export interface SalespersonQuery {
  keyword?: string
  status?: number
  deptId?: number[]
  pageNum?: number
  pageSize?: number
}

export interface SalespersonPage {
  records: SalespersonRecord[]
  total: number
}

export interface SalespersonSavePayload {
  salespersonName: string
  phone?: string
  deptId?: number
  status?: number
  remark?: string
}
