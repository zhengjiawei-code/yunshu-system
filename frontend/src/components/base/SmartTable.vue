<template>
  <el-table
    ref="tableRef"
    :key="tableKey"
    v-bind="passAttrs"
    @header-dragend="onHeaderDragend"
    @click.capture="onCellCopyClick"
  >
    <ColumnNodes />
  </el-table>
</template>

<script setup lang="ts">
import {
  Fragment,
  cloneVNode,
  computed,
  nextTick,
  onActivated,
  onBeforeUnmount,
  onMounted,
  ref,
  useAttrs,
  useSlots,
  watch,
  type VNode
} from 'vue'
import { ElMessage } from 'element-plus'
import { calcAutoColWidth, DEFAULT_MAX_COL_WIDTH, measureTextWidth } from '@/utils/colWidth'

/**
 * 表格基座（yunshu 标准列表配置）
 * 1. 列宽可拖拽：必须开启 border，Element Plus 才会启动列宽拖拽（源码 handleMouseMove 首行判断 props.border）
 * 2. 拖拽下限 80px；上限统一 DEFAULT_MAX_COL_WIDTH（320px），拖拽与自适应都受上限约束
 * 3. 未手动调整过的列自适应：max(表头宽, 当前页最宽内容 + 内边距)，不低于列 minWidth
 * 4. 用户拖动过的列以用户宽度为准，持久化到 localStorage（persistKey），自适应不再覆盖
 * 5. 重算时机：数据变化、列集合变化、容器尺寸变化、窗口缩放、字体加载完成
 * 6. 每列默认可排序：带 prop 的数据列自动获得 sortable="custom"（服务端排序），
 *    操作列没有 prop 因此天然排除；页面可用 :sortable="false" 显式关闭
 */
defineOptions({ name: 'SmartTable', inheritAttrs: false })

const slots = useSlots()

/**
 * 列节点：给带 prop 的 el-table-column 补默认 sortable="custom"。
 * 采用 cloneVNode 而不是让页面逐列声明，保证两页行为一致、后续新页面自动继承。
 * 同时按统一列设置（columnOrder / columnHidden）调整渲染顺序与显隐。
 */
const ColumnNodes = () => {
  const out: VNode[] = []
  const walk = (nodes: VNode[]) => {
    nodes.forEach((node) => {
      if (!node) return
      if (node.type === Fragment) {
        walk((node.children as VNode[]) || [])
        return
      }
      const name = (node.type as { name?: string } | null)?.name
      const columnProps = (node.props || {}) as Record<string, unknown>
      if (name === 'ElTableColumn') {
        const opProps = operationColumnProps(columnProps)
        if (columnProps.prop) {
          if (columnProps.sortable === undefined) {
            const key = String(columnProps.prop)
            const allowed = props.columnSortable?.[key] !== false
            out.push(
              cloneVNode(node, {
                ...columnProps,
                ...opProps,
                sortable: allowed ? 'custom' : false
              })
            )
            return
          }
          out.push(Object.keys(opProps).length ? cloneVNode(node, { ...columnProps, ...opProps }) : node)
          return
        }
        if (Object.keys(opProps).length) {
          out.push(cloneVNode(node, { ...columnProps, ...opProps }))
          return
        }
      }
      out.push(node)
    })
  }
  walk(slots.default?.() || [])
  return applyColumnConfig(out)
}

/** 合并 class：支持字符串、数组以及原有 className/labelClassName */
function mergeClass(...values: unknown[]): string {
  return values
    .flatMap((value) => (Array.isArray(value) ? value : [value]))
    .filter((value) => typeof value === 'string' && value.length > 0)
    .join(' ')
}

/** 操作列统一识别：label 为「操作」时补全局样式类，页面无需逐页声明 */
function operationColumnProps(columnProps: Record<string, unknown>): Record<string, unknown> {
  if (String(columnProps.label || '').trim() !== '操作') return {}
  const className = mergeClass(columnProps.className, 'smart-op-col')
  const labelClassName = mergeClass(columnProps.labelClassName, 'smart-op-col-header')
  return { className, labelClassName }
}

/** 列的匹配键：prop 优先，无 prop 时用 label（与 useColumnConfig.renderKeyOf 一致） */
function columnNodeKey(node: VNode): string {
  const columnProps = (node.props || {}) as Record<string, unknown>
  return columnProps.prop ? String(columnProps.prop) : `label:${String(columnProps.label || '')}`
}

/** 统一列设置：序号/选择/展开等固定列保持原位，数据列按配置排序与隐藏 */
function applyColumnConfig(nodes: VNode[]): VNode[] {
  const order = props.columnOrder || []
  const hidden = new Set(props.columnHidden || [])
  if (!order.length && !hidden.size) return nodes

  const fixed: VNode[] = []
  const data: VNode[] = []
  nodes.forEach((node) => {
    const name = (node.type as { name?: string } | null)?.name
    const columnProps = (node.props || {}) as Record<string, unknown>
    if (name !== 'ElTableColumn' || columnProps.type) {
      fixed.push(node)
      return
    }
    data.push(node)
  })

  const visibleData = hidden.size
    ? data.filter((node) => !hidden.has(columnNodeKey(node)))
    : data
  if (!order.length) return [...fixed, ...visibleData]

  const orderIndex = new Map(order.map((key, index) => [key, index]))
  const sorted = visibleData
    .map((node, index) => ({
      node,
      index,
      order: orderIndex.has(columnNodeKey(node))
        ? (orderIndex.get(columnNodeKey(node)) as number)
        : Number.MAX_SAFE_INTEGER
    }))
    .sort((a, b) => (a.order === b.order ? a.index - b.index : a.order - b.order))
    .map((item) => item.node)
  return [...fixed, ...sorted]
}

const props = withDefaults(
  defineProps<{
    autoWidth?: boolean
    autoWidthMax?: number
    autoWidthExclude?: string[]
    /** 列宽持久化标识，如 system:org；不传则不持久化 */
    persistKey?: string
    /** 可见列顺序（统一列设置），元素为 prop 或 label:列名 */
    columnOrder?: string[]
    /** 隐藏列（统一列设置） */
    columnHidden?: string[]
    /** 每列是否可排序（统一列设置）；键为 prop，未声明的列默认可排序 */
    columnSortable?: Record<string, boolean>
  }>(),
  {
    autoWidth: true,
    autoWidthMax: DEFAULT_MAX_COL_WIDTH,
    autoWidthExclude: () => [],
    persistKey: '',
    columnOrder: () => [],
    columnHidden: () => [],
    columnSortable: () => ({})
  }
)

/**
 * el-table 的列顺序由列注册顺序决定，仅调整 vnode 顺序不会重排。
 * 因此只在「列注册顺序真的需要变化」时重建 el-table：
 * - 纯隐藏（新可见序列是旧序列的子序列）：卸载列即可，无需重建整表；
 * - 新增可见列（含重新勾回）或拖动排序：必须重建，保证注册顺序正确；
 * - 列是否可排序变化：沿用重建，避免表头排序态与列对象不同步。
 * 这样可以避免最频繁的「取消勾选」也付出整表销毁/重建的代价。
 */
const tableKey = ref(0)
const mountedOrder = ref<string[]>([...(props.columnOrder || [])])
const mountedSortable = ref(JSON.stringify(props.columnSortable || {}))

/** next 是否为 prev 的子序列（即只发生了隐藏，没有新增与换位） */
function isSubsequence(prev: string[], next: string[]): boolean {
  let i = 0
  for (const key of prev) {
    if (i < next.length && key === next[i]) i++
  }
  return i === next.length
}

watch(
  () => [props.columnOrder || [], props.columnSortable || {}] as const,
  ([order, sortable]) => {
    const nextOrder = [...order]
    const nextSortable = JSON.stringify(sortable)
    const sortableChanged = nextSortable !== mountedSortable.value
    const pureHide = isSubsequence(mountedOrder.value, nextOrder)
    mountedOrder.value = nextOrder
    mountedSortable.value = nextSortable
    if (sortableChanged || !pureHide) {
      tableKey.value += 1
      return
    }
    // 纯隐藏：表格已就地卸载该列，只需把缓存列宽与复制按钮补齐
    nextTick(() => {
      applyAutoWidth(true)
      refreshCellCopy()
    })
  },
  { flush: 'pre' }
)

const MIN_COLUMN_WIDTH = 80

const attrs = useAttrs()
// 行高亮：同一时刻只保留一个当前行；勾选行可多行高亮
type RowKey = string | number
/** 跨表格实例共享：任一表选中当前行时，清空其他表的当前行 */
const rowHighlightInstances: Set<() => void> =
  (window as unknown as { __yunshuRowHighlight?: Set<() => void> }).__yunshuRowHighlight ?? new Set<() => void>()
;(window as unknown as { __yunshuRowHighlight?: Set<() => void> }).__yunshuRowHighlight = rowHighlightInstances
const currentKey = ref<RowKey | null>(null)
const selectedKeySet = ref<Set<RowKey>>(new Set())

function rowKeyOf(row: Record<string, unknown>): RowKey {
  // attrs 保留模板中的原始写法，row-key / rowKey 两种都要兼容
  const rk = attrs.rowKey ?? attrs['row-key']
  if (typeof rk === 'function') return (rk as (row: Record<string, unknown>) => RowKey)(row)
  if (typeof rk === 'string') return row?.[rk] as RowKey
  return row?.id as RowKey
}

/** 行内交互控件：点击时不切换当前行，也不清除已有高亮 */
function isInteractiveTarget(target: EventTarget | null): boolean {
  if (!(target instanceof Element)) return false
  return !!target.closest(
    'button, a, input, textarea, select, .el-checkbox, .el-radio, .el-switch, .el-select, .el-dropdown, .el-link, .el-button, .row-actions, .column-filter, .service-editor__value, .alias-editor__value, .el-popover, .cell-copy-btn'
  )
}

function highlightRowClass(row: Record<string, unknown>, current: RowKey | null, selected: Set<RowKey>): string {
  const key = rowKeyOf(row)
  const classes: string[] = []
  if (current !== null && key === current) classes.push('is-current-row')
  if (selected.has(key)) classes.push('is-selected-row')
  return classes.join(' ')
}

function handleRowClick(row: Record<string, unknown>, event: Event): void {
  if (isInteractiveTarget(event?.target || null)) return
  rowHighlightInstances.forEach((clear) => clear())
  currentKey.value = rowKeyOf(row)
}

function clearOwnHighlight(): void {
  currentKey.value = null
}

function clearHighlightIfBlank(event: MouseEvent): void {
  const target = event.target as HTMLElement | null
  if (!target) return
  // 表头、筛选行、浮层内的点击不影响当前行
  if (target.closest('.el-table__header-wrapper, .el-table__footer-wrapper, .el-popover, .column-setting')) return
  if (isInteractiveTarget(target)) return
  if (target.closest('.el-table__body-wrapper tr')) {
    // 本表行点击已在 row-click 中处理；其他表格行点击时清空本表当前行
    if (tableRef.value?.$el?.contains(target)) return
  }
  currentKey.value = null
}

// el-table 是泛型函数式组件，拿不到稳定的实例类型，这里按内部 store 的结构使用
const tableRef = ref<any>()

const passAttrs = computed(() => {
  const {
    autoWidth: _aw,
    'auto-width': _aw2,
    autoWidthMax: _awm,
    'auto-width-max': _awm2,
    autoWidthExclude: _awe,
    'auto-width-exclude': _awe2,
    persistKey: _pk,
    'persist-key': _pk2,
    // 页面自带的行样式/行点击/勾选回调先取出，统一包一层后再传给 el-table，避免同名属性互相覆盖
    rowClassName: pageRowClassName,
    'row-class-name': pageRowClassNameKebab,
    onRowClick: pageRowClick,
    'on-row-click': pageRowClickKebab,
    onSelectionChange: pageSelectionChange,
    'on-selection-change': pageSelectionChangeKebab,
    ...rest
  } = attrs
  const pageRowClass = pageRowClassName ?? pageRowClassNameKebab
  const pageRowClickHandler = pageRowClick ?? pageRowClickKebab
  const pageSelectionHandler = pageSelectionChange ?? pageSelectionChangeKebab
  // 读取当前行/勾选行，使这个 computed 在高亮状态变化时重建回调，从而驱动 el-table 重新渲染行
  const current = currentKey.value
  const selectedKeys = selectedKeySet.value
  return {
    // 不开 border 时 Element Plus 不会启动列宽拖拽
    border: rest.border ?? true,
    allowDragLastColumn: rest.allowDragLastColumn ?? rest['allow-drag-last-column'] ?? true,
    ...rest,
    // Element Plus 2.x 的 rowClassName 回调入参是 { row, rowIndex }，旧式 (row, index) 一并兼容
    rowClassName: (ctx: Record<string, unknown> & { row?: Record<string, unknown> }, index?: number) => {
      const isContext = ctx && typeof ctx === 'object' && 'rowIndex' in ctx && index === undefined
      const row = (isContext ? ctx.row : ctx) as Record<string, unknown>
      const pageClass =
        typeof pageRowClass === 'function'
          ? (pageRowClass as (...args: unknown[]) => string)(ctx, index)
          : pageRowClass || ''
      return [pageClass, highlightRowClass(row, current, selectedKeys)].filter(Boolean).join(' ')
    },
    onRowClick: (row: Record<string, unknown>, column: unknown, event: Event) => {
      handleRowClick(row, event)
      if (typeof pageRowClickHandler === 'function') {
        (pageRowClickHandler as (row: unknown, column: unknown, event: Event) => void)(row, column, event)
      }
    },
    onSelectionChange: (rows: Record<string, unknown>[]) => {
      selectedKeySet.value = new Set((rows || []).map((row) => rowKeyOf(row)))
      if (typeof pageSelectionHandler === 'function') (pageSelectionHandler as (rows: unknown[]) => void)(rows)
    }
  }
})

/** 列声明原值：首次测量时记录，用户拖拽下限以此为参考 */
const decl = new Map<string, { width?: number | string; minWidth?: number | string }>()
/** 用户手动调整过的列宽 */
const userWidths = ref<Record<string, number>>(loadWidths())
/**
 * 自适应列宽缓存：键为列 key。
 * 列显隐/排序只是改变可见集合与注册顺序，单元格内容没变，列宽无需重新测量 DOM；
 * 重建表格后直接复用缓存，避免每次列操作都重排一遍整表。
 */
const widthCache = new Map<string, { width?: number; minWidth?: number }>()
let frame = 0
let applying = false

function widthStorageKey() {
  return props.persistKey ? `yunshu:table-widths:${props.persistKey}` : ''
}

function loadWidths(): Record<string, number> {
  if (!props.persistKey) return {}
  try {
    const raw = localStorage.getItem(widthStorageKey())
    return raw ? (JSON.parse(raw) as Record<string, number>) : {}
  } catch {
    return {}
  }
}

function persistWidths() {
  if (!props.persistKey) return
  try {
    localStorage.setItem(widthStorageKey(), JSON.stringify(userWidths.value))
  } catch {
    // 忽略存储失败
  }
}

function leafColumns(): any[] {
  return tableRef.value?.store?.states?.columns?.value || []
}

function columnKey(col: any): string {
  return col?.property || `label:${col?.label || ''}`
}

function sideChrome(el: HTMLElement) {
  const cs = getComputedStyle(el)
  return (
    (parseFloat(cs.paddingLeft) || 0) +
    (parseFloat(cs.paddingRight) || 0) +
    (parseFloat(cs.borderLeftWidth) || 0) +
    (parseFloat(cs.borderRightWidth) || 0)
  )
}

function cellContentWidth(el: HTMLElement, font: string, chrome: number) {
  const sw = el.scrollWidth || 0
  if (sw > (el.clientWidth || 0) + 1) return Math.max(sw - chrome, 0)
  return measureTextWidth(el.textContent || '', font)
}

function applyAutoWidth(useCache = false) {
  if (!props.autoWidth || applying) return
  const root = tableRef.value?.$el as HTMLElement | undefined
  const cols = leafColumns()
  if (!root || !cols.length) return

  const bodyRows = root.querySelectorAll('.el-table__body-wrapper tbody > tr')
  const headerRow = root.querySelector('.el-table__header-wrapper thead tr')
  const sampleIndex = cols.findIndex(
    (col) => col?.property && col.type !== 'selection' && col.type !== 'index' && col.type !== 'expand'
  )
  const sampleCell =
    bodyRows[0]?.children[sampleIndex]?.querySelector('.cell') ||
    headerRow?.children[sampleIndex]?.querySelector('.cell')
  if (!sampleCell) return

  const cellFont = getComputedStyle(sampleCell).font
  const cellChrome = sideChrome(sampleCell as HTMLElement)
  const tdChrome = (sampleCell as HTMLElement).parentElement
    ? sideChrome((sampleCell as HTMLElement).parentElement as HTMLElement)
    : 0
  const pad = cellChrome + tdChrome
  const headerPad = pad

  const exclude = new Set(props.autoWidthExclude)
  const targets: Array<{ col: any; key: string; width?: number; minWidth?: number }> = []

  cols.forEach((col, index) => {
    if (!col) return
    if (col.type === 'selection' || col.type === 'index' || col.type === 'expand') return
    if (col.property && exclude.has(col.property)) return

    const key = columnKey(col)
    if (!decl.has(key)) {
      decl.set(key, { width: col.width, minWidth: col.minWidth })
    }
    const origin = decl.get(key)!

    // 用户拖过的列：以用户宽度为准，自适应不再覆盖；上限与 80px 下限兜底仍生效
    const userWidth = userWidths.value[key]
    if (userWidth != null) {
      const max = Math.max(props.autoWidthMax, MIN_COLUMN_WIDTH)
      const width = Math.min(Math.max(userWidth, MIN_COLUMN_WIDTH), max)
      targets.push({ col, key, width, minWidth: undefined })
      return
    }

    // 页面显式声明 width 的列（排序、状态、操作等）不参与自适应
    if (origin.width !== undefined && origin.width !== null && origin.width !== '') return

    // 列操作（显隐/排序）后复用上次测量结果；内容没变就不必再逐格量 DOM
    const cached = widthCache.get(key)
    if (useCache && cached) {
      targets.push({ col, key, ...cached })
      return
    }

    let maxText = 0
    bodyRows.forEach((tr) => {
      const cell = (tr as HTMLElement).children[index]?.querySelector('.cell') as HTMLElement | null
      if (!cell) return
      maxText = Math.max(maxText, cellContentWidth(cell, cellFont, cellChrome))
    })

    const computedWidth = calcAutoColWidth({
      label: col.label || '',
      font: cellFont,
      maxTextWidth: maxText,
      // 表头含筛选控件的列不能用 DOM 宽度（输入框 100% 宽会形成回环），统一按字段名测量
      headerContentWidth: 0,
      pad,
      headerPad,
      floor: Number(origin.minWidth) || 0,
      max: props.autoWidthMax
    })
    widthCache.set(key, computedWidth)
    targets.push({
      col,
      key,
      ...computedWidth
    })
  })

  applying = true
  let changed = false
  try {
    targets.forEach(({ col, key, width, minWidth }) => {
      if (width != null) {
        if (col.width !== width) {
          col.width = width
          changed = true
        }
        // 用户宽度优先：清掉自适应阶段可能抬高的最小宽，避免拖窄后被 min-width 顶回去
        if (minWidth === undefined && col.minWidth !== undefined) {
          col.minWidth = undefined
          changed = true
        }
        return
      }
      const origin = decl.get(key)!
      // 未被用户调整的列交回自适应：清理固定宽度，恢复最小宽
      if (col.width !== undefined && col.width !== null && col.width !== '') {
        col.width = undefined
        changed = true
      }
      if (minWidth != null && Number(col.minWidth) !== minWidth) {
        col.minWidth = minWidth
        changed = true
      }
      if (origin.minWidth !== undefined && Number(col.minWidth) < Number(origin.minWidth)) {
        col.minWidth = origin.minWidth
        changed = true
      }
    })
  } finally {
    applying = false
  }

  if (changed) tableRef.value?.doLayout?.()
}

/** 拖拽结束：用户宽度为准，夹在 [80, 上限]，持久化，并让该列脱离自适应 */
function onHeaderDragend(newWidth: number, _oldWidth: number, column: any) {
  if (!column) return
  const key = columnKey(column)
  const max = Math.max(props.autoWidthMax, MIN_COLUMN_WIDTH)
  // 拖拽下限固定为规范 80px，不因原 minWidth 更大而回弹
  const width = Math.min(Math.max(Math.round(newWidth), MIN_COLUMN_WIDTH), max)

  column.width = width
  column.realWidth = width
  column.minWidth = undefined
  userWidths.value[key] = width
  persistWidths()
  nextTick(() => tableRef.value?.doLayout?.())
}

/** 恢复默认列宽：清空用户宽度，所有列重新参与自适应（列设置恢复默认时调用） */
function resetColumnWidths() {
  userWidths.value = {}
  widthCache.clear()
  persistWidths()
  nextTick(() => {
    applyAutoWidth()
    tableRef.value?.doLayout?.()
  })
}

function schedule() {
  cancelAnimationFrame(frame)
  frame = requestAnimationFrame(() => {
    frame = 0
    applyAutoWidth()
  })
}

/**
 * 单元格复制（全局规范：所有列表字段值右侧悬停显示复制按钮）
 * 1. 只处理数据列：排除勾选/序号/展开列与操作列
 * 2. 排除含表单控件（输入框、按钮、开关等）的单元格与空值单元格
 * 3. 样式走 styles/common.css 的 .cell-copy-btn（16×16、absolute right:3px、hover 淡入）
 * 4. 复制内容取单元格展示文本，剔除按钮自身与「母」标记等装饰
 */
const COPY_BTN_CLASS = 'cell-copy-btn'
const COPY_SKIP_TYPES = new Set(['selection', 'index', 'expand'])
const COPY_SKIP_LABELS = ['操作']
const COPY_CONTROL_SELECTOR = [
  'input',
  'textarea',
  'select',
  'button:not(.is-link)',
  '.el-button:not(.is-link)',
  '.el-checkbox',
  '.el-radio',
  '.el-switch',
  '.el-select',
  '.el-input',
  '.el-input-number',
  '.el-date-editor',
  '.el-upload',
  '.el-dropdown',
  '.el-slider',
  '.el-rate',
  '.el-cascader',
  '.row-actions'
].join(',')
/** 空值占位：不显示复制按钮 */
const COPY_EMPTY_TEXT = new Set(['', '—', '-', '--', '/'])
const COPY_ICON =
  '<svg viewBox="0 0 1024 1024" xmlns="http://www.w3.org/2000/svg" width="12" height="12" aria-hidden="true"><path fill="currentColor" d="M128 320v576h576V320zm-32-64h640a32 32 0 0 1 32 32v640a32 32 0 0 1-32 32H96a32 32 0 0 1-32-32V288a32 32 0 0 1 32-32M960 96v704a32 32 0 0 1-32 32h-96v-64h64V128H384v64h-64V96a32 32 0 0 1 32-32h576a32 32 0 0 1 32 32M256 672h320v64H256zm0-192h320v64H256z"/></svg>'

function isCopyableColumn(col: any): boolean {
  if (!col) return false
  if (col.type && COPY_SKIP_TYPES.has(String(col.type))) return false
  const label = String(col.label || '')
  return !COPY_SKIP_LABELS.some((text) => label.includes(text))
}

/** 复制文本：单元格展示文本，剔除复制按钮与「母」标记 */
function copyTextOf(cell: HTMLElement): string {
  // 绝大多数单元格没有装饰标记，直接取文本，避免每格 cloneNode 的开销
  if (!cell.querySelector('.parent-badge') && !cell.querySelector(`.${COPY_BTN_CLASS}`)) {
    return (cell.textContent || '').replace(/\s+/g, ' ').trim()
  }
  const clone = cell.cloneNode(true) as HTMLElement
  clone.querySelectorAll(`.${COPY_BTN_CLASS}, .parent-badge`).forEach((el) => el.remove())
  return (clone.textContent || '').replace(/\s+/g, ' ').trim()
}

function fallbackCopy(text: string): boolean {
  const area = document.createElement('textarea')
  area.value = text
  area.setAttribute('readonly', '')
  area.style.position = 'fixed'
  area.style.left = '-9999px'
  document.body.appendChild(area)
  area.select()
  let ok = false
  try {
    ok = document.execCommand('copy')
  } catch {
    ok = false
  }
  document.body.removeChild(area)
  return ok
}

async function copyText(text: string) {
  try {
    if (navigator.clipboard?.writeText && window.isSecureContext) {
      await navigator.clipboard.writeText(text)
    } else if (!fallbackCopy(text)) {
      throw new Error('execCommand copy failed')
    }
    ElMessage.success('已复制')
  } catch {
    if (fallbackCopy(text)) ElMessage.success('已复制')
    else ElMessage.error('复制失败')
  }
}

/** 给可复制的数据单元格补复制按钮（幂等，重复执行不会重复插入） */
function fillCellCopyButtons() {
  const root = tableRef.value?.$el as HTMLElement | undefined
  if (!root) return
  const cols = leafColumns()
  if (!cols.length) return
  root.querySelectorAll<HTMLElement>('.el-table__body-wrapper tbody > tr').forEach((tr) => {
    Array.from(tr.children).forEach((td, index) => {
      if (!(td instanceof HTMLElement) || !td.classList.contains('el-table__cell')) return
      if (!isCopyableColumn(cols[index])) return
      const cell = td.querySelector<HTMLElement>(':scope > .cell')
      if (!cell || cell.querySelector(`:scope > .${COPY_BTN_CLASS}`)) return
      if (cell.querySelector(COPY_CONTROL_SELECTOR)) return
      const text = copyTextOf(cell)
      if (COPY_EMPTY_TEXT.has(text)) return
      const btn = document.createElement('span')
      btn.className = COPY_BTN_CLASS
      btn.setAttribute('role', 'button')
      btn.setAttribute('aria-label', '复制')
      btn.title = '复制'
      btn.innerHTML = COPY_ICON
      cell.appendChild(btn)
    })
  })
}

/** 复制按钮点击：捕获阶段拦截，避免触发运单号跳转、行选中与行点击 */
function onCellCopyClick(event: MouseEvent) {
  const target = event.target as HTMLElement | null
  const btn = target?.closest(`.${COPY_BTN_CLASS}`) as HTMLElement | null
  if (!btn) return
  event.preventDefault()
  event.stopPropagation()
  const cell = btn.parentElement
  if (!cell) return
  const text = copyTextOf(cell)
  if (text) void copyText(text)
}

let copyObserver: MutationObserver | null = null
let copyFrame = 0

function scheduleCellCopy() {
  cancelAnimationFrame(copyFrame)
  copyFrame = requestAnimationFrame(() => {
    copyFrame = 0
    fillCellCopyButtons()
  })
}

/** 表格重绘（换页、排序、筛选、列变更）后重新补齐按钮 */
function observeCellCopy() {
  copyObserver?.disconnect()
  copyObserver = null
  const root = tableRef.value?.$el as HTMLElement | undefined
  const body = root?.querySelector('.el-table__body-wrapper')
  if (!body) return
  copyObserver = new MutationObserver(scheduleCellCopy)
  copyObserver.observe(body, { childList: true, subtree: true })
}

function refreshCellCopy() {
  nextTick(() => {
    observeCellCopy()
    // 在浏览器绘制前同步补齐，避免表格重建后再多刷一帧
    fillCellCopyButtons()
  })
}

let observer: ResizeObserver | null = null

function onWindowResize() {
  schedule()
}

onMounted(() => {
  userWidths.value = loadWidths()
  nextTick(schedule)
  refreshCellCopy()
  const root = tableRef.value?.$el as HTMLElement | undefined
  if (root && typeof ResizeObserver !== 'undefined') {
    observer = new ResizeObserver(() => schedule())
    observer.observe(root)
  }
  window.addEventListener('resize', onWindowResize)
  document.addEventListener('click', clearHighlightIfBlank)
  rowHighlightInstances.add(clearOwnHighlight)
  // 字体加载完成后中英文宽度会变化，需重新测量
  document.fonts?.ready?.then(() => {
    widthCache.clear()
    schedule()
  })
})

onActivated(() => {
  nextTick(schedule)
  refreshCellCopy()
})

onBeforeUnmount(() => {
  cancelAnimationFrame(frame)
  cancelAnimationFrame(copyFrame)
  copyObserver?.disconnect()
  copyObserver = null
  observer?.disconnect()
  observer = null
  window.removeEventListener('resize', onWindowResize)
  document.removeEventListener('click', clearHighlightIfBlank)
  rowHighlightInstances.delete(clearOwnHighlight)
})

watch(
  () => attrs.data,
  () => {
    // 数据变化后单元格内容可能改变，列宽缓存失效
    widthCache.clear()
    nextTick(schedule)
    refreshCellCopy()
  }
)

watch(tableKey, () => {
  // 重建后列对象是新的：直接套用缓存列宽，再补齐复制按钮，避免多刷一帧
  nextTick(() => {
    applyAutoWidth(true)
    refreshCellCopy()
  })
})

watch(
  () => leafColumns().length,
  () => {
    nextTick(() => {
      applyAutoWidth(true)
      refreshCellCopy()
    })
  }
)

defineExpose({
  getTable: () => tableRef.value,
  resetColumnWidths
})
</script>

<style scoped>
/* 全局行高亮：当前行与勾选行共用同一底色 */
:deep(.el-table__body tr.is-current-row > td.el-table__cell),
:deep(.el-table__body tr.is-selected-row > td.el-table__cell) {
  background-color: var(--el-color-primary-light-9) !important;
}

/* 全局规范：SmartTable 操作列统一左对齐，按钮间距固定 8px */
:deep(.smart-op-col-header .cell),
:deep(.smart-op-col .cell) {
  display: flex;
  align-items: center;
  justify-content: flex-start;
  text-align: left;
}

:deep(.smart-op-col .cell) {
  gap: 8px;
  white-space: nowrap;
}

:deep(.smart-op-col .cell > *) {
  margin-left: 0 !important;
}

/* 按钮包裹层（如 .row-actions）内部也保持左对齐与统一间距 */
:deep(.smart-op-col .cell > div) {
  display: flex;
  align-items: center;
  justify-content: flex-start;
  gap: 8px;
}
</style>
