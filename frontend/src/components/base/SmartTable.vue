<template>
  <el-table
    ref="tableRef"
    :key="tableKey"
    v-bind="passAttrs"
    @header-dragend="onHeaderDragend"
    @mouseover="onCellHover"
    @mouseleave="onCellLeave"
    @click.capture="onCellCopyClick"
  >
    <el-table-column
      v-if="selection"
      type="selection"
      width="46"
      fixed="left"
      reserve-selection
      :selectable="selectable"
      class-name="smart-selection-col"
    />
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
import { calcAutoColWidth, measureTextWidth, DEFAULT_MAX_COL_WIDTH } from '@/utils/colWidth'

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
        // 结构性列的统一样式类：操作列左对齐、序号列居中，页面无需逐列声明
        const opProps = { ...operationColumnProps(columnProps), ...indexColumnProps(columnProps) }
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

/**
 * 序号列统一规范：type="index" 的列强制表头与单元格居中，并打上统一标识类。
 * className 作用于单元格、labelClassName 作用于表头，两者都需带 smart-index-col；
 * 在列节点层注入而不是靠页面逐页写 align，页面漏写也保持一致，
 * 固定列重建（列设置改顺序/显隐）后依然生效。
 */
function indexColumnProps(columnProps: Record<string, unknown>): Record<string, unknown> {
  if (columnProps.type !== 'index') return {}
  return {
    align: 'center',
    headerAlign: 'center',
    className: mergeClass(columnProps.className, 'smart-index-col'),
    labelClassName: mergeClass(columnProps.labelClassName, 'smart-index-col')
  }
}

/** 列的匹配键：prop 优先，无 prop 时用 label（与 useColumnConfig.renderKeyOf 一致） */
function columnNodeKey(node: VNode): string {
  const columnProps = (node.props || {}) as Record<string, unknown>
  return columnProps.prop ? String(columnProps.prop) : `label:${String(columnProps.label || '')}`
}

/** 统一列设置：序号/选择/展开等固定列保持原位，数据列按配置排序与隐藏 */
function applyColumnConfig(nodes: VNode[]): VNode[] {
  const order = props.columnOrder || []
  const hidden = new Set([...(props.columnHidden || []), ...responsiveHidden.value])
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
    /** 响应式列配置：priority 控制窄屏优先级，hideBelow 控制自动收起断点 */
    columnResponsive?: Record<string, { priority?: number; hideBelow?: number }>
    /** 用户在列设置里手动强制显示的窄屏列 */
    columnForceVisible?: string[]
    /** 弹性列权重：键为列 key，数值越大分得越多剩余空间 */
    columnFlex?: Record<string, number>
    /** 弹性列最大宽度：键为列 key；不填则使用 autoWidthMax */
    columnMaxWidth?: Record<string, number>
    /**
     * 全局铺满策略（默认关闭，待逐页验收后统一开启）：
     * 1) 每列基础宽度 = max(内容实测宽, 表头宽, 列 minWidth) + 内边距 + 复制按钮预留；
     * 2) 基础宽度合计 < 容器宽时，非固定列按基础宽等比放大，正好铺满；
     * 3) 基础宽度合计 > 容器宽时保持基础宽，出现横向滚动，不压缩、不截断。
     * 固定列（序号/勾选/操作等 fixed 列）不参与放大；用户拖拽过的列视为固定。
     * 与 maxWidth 冲突时以铺满为优先（仅作为“不撑爆”的历史配置保留，不再限制铺满）。
     */
    fillWidth?: boolean
    /** 默认勾选列（含表头全选、跨页保留）；树形列表可传 false 关闭 */
    selection?: boolean
    /** 勾选列的 selectable 回调 */
    selectable?: (row: any, index: number) => boolean
  }>(),
  {
    autoWidth: true,
    autoWidthMax: DEFAULT_MAX_COL_WIDTH,
    autoWidthExclude: () => [],
    persistKey: '',
    columnOrder: () => [],
    columnHidden: () => [],
    columnSortable: () => ({}),
    columnResponsive: () => ({}),
    columnForceVisible: () => [],
    columnFlex: () => ({}),
    columnMaxWidth: () => ({}),
    fillWidth: true,
    /**
     * 默认勾选列：含表头全选、跨页保留选择（需 row-key，默认 id）。
     * 树形列表（组织架构、菜单）可显式传 :selection="false" 关闭。
     */
    selection: true,
    /** 勾选列的 selectable 回调（不可勾选的行返回 false） */
    selectable: undefined
  }
)

const emit = defineEmits<{
  'responsive-hidden-change': [keys: string[]]
}>()

/** 断点与标准列表一致：≤1440 收起次要列，<1600 收起可隐藏列 */
const SECONDARY_HIDE_BELOW = 1441
const OPTIONAL_HIDE_BELOW = 1600

const viewportWidth = ref(typeof window === 'undefined' ? 1920 : window.innerWidth)

function hideBelowOf(cfg?: { priority?: number; hideBelow?: number }): number {
  if (!cfg) return 0
  if (typeof cfg.hideBelow === 'number') return cfg.hideBelow
  if (typeof cfg.priority !== 'number') return 0
  if (cfg.priority >= 90) return 0
  if (cfg.priority >= 50) return SECONDARY_HIDE_BELOW
  return OPTIONAL_HIDE_BELOW
}

/** 窄屏应自动收起的列（不受用户临时显示影响，用于列设置提示） */
const responsiveCandidates = computed(() => {
  const candidates = new Set<string>()
  Object.entries(props.columnResponsive || {}).forEach(([key, cfg]) => {
    const below = hideBelowOf(cfg)
    if (below > 0 && viewportWidth.value < below) {
      candidates.add(key)
    }
  })
  return candidates
})

/** 实际隐藏的列：用户手动开启的列优先显示 */
const responsiveHidden = computed(() => {
  const forced = new Set(props.columnForceVisible || [])
  return new Set([...responsiveCandidates.value].filter((key) => !forced.has(key)))
})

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
    // 纯隐藏：表格已就地卸载该列，只需重算列宽
    nextTick(() => {
      applyAutoWidth(true)
    })
  },
  { flush: 'pre' }
)

/** 响应式列集合变化时重建表格，保证列注册顺序正确 */
const responsiveHiddenSignature = computed(() => [...responsiveHidden.value].sort().join('|'))
watch(
  responsiveHiddenSignature,
  () => {
    tableKey.value += 1
    nextTick(() => applyAutoWidth(true))
  },
  { immediate: true }
)

const responsiveCandidateSignature = computed(() => [...responsiveCandidates.value].sort().join('|'))
watch(
  responsiveCandidateSignature,
  () => emit('responsive-hidden-change', [...responsiveCandidates.value]),
  { immediate: true }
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
    // 勾选列跨页保留依赖 row-key，页面未显式声明时默认按 id
    rowKey: rest.rowKey ?? rest['row-key'] ?? 'id',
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
/** 各列实测需求宽缓存（只增不减，规避重排抖动）；按表格实例隔离 */
const fillNeedCache = new Map<string, number>()/** 用户手动调整过的列宽 */
const userWidths = ref<Record<string, number>>(loadWidths())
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

/**
 * 弹性列分配：固定列保持声明宽度，剩余空间按 flex 权重分给弹性列，
 * 每列受 minWidth / maxWidth 约束；某个弹性列到上限后，余量继续分给其它弹性列。
 */
function applyFlexWidths(cols: any[]) {
  const flexMap = props.columnFlex || {}
  const maxMap = props.columnMaxWidth || {}
  const containerWidth = tableContentWidth()
  if (!containerWidth) return

  type FlexEntry = { col: any; key: string; min: number; max: number; weight: number; width: number }
  const flexEntries: FlexEntry[] = []
  let fixedTotal = 0

  cols.forEach((col) => {
    if (!col) return
    if (col.type === 'selection' || col.type === 'expand') return
    if (col.type === 'index') {
      fixedTotal += Number(col.width) || Number(col.realWidth) || 60
      return
    }

    const key = columnKey(col)
    if (!decl.has(key)) {
      decl.set(key, { width: col.width, minWidth: col.minWidth })
    }
    const origin = decl.get(key)!
    const userWidth = userWidths.value[key]
    const weight = Number(flexMap[key] || 0)

    if (weight > 0 && userWidth == null) {
      const min = Math.max(MIN_COLUMN_WIDTH, Number(origin.minWidth) || Number(col.minWidth) || 0)
      const configuredMax = Number(maxMap[key] ?? props.autoWidthMax)
      const max = Math.max(min, Math.min(configuredMax, props.autoWidthMax))
      flexEntries.push({ col, key, min, max, weight, width: min })
      return
    }

    let fixedWidth = userWidth
    if (fixedWidth == null) {
      const declared = Number(col.width ?? origin.width)
      if (Number.isFinite(declared) && declared > 0) fixedWidth = declared
    }
    if (fixedWidth == null) fixedWidth = Number(col.realWidth) || MIN_COLUMN_WIDTH
    fixedTotal += fixedWidth
  })

  if (!flexEntries.length) return

  const available = Math.max(containerWidth - fixedTotal, flexEntries.reduce((sum, item) => sum + item.min, 0))
  const baseTotal = flexEntries.reduce((sum, item) => sum + item.min, 0)
  let remaining = available - baseTotal
  flexEntries.forEach((item) => (item.width = item.min))

  while (remaining > 0.5) {
    const active = flexEntries.filter((item) => item.width < item.max - 0.01)
    if (!active.length) break
    const totalWeight = active.reduce((sum, item) => sum + item.weight, 0)
    if (totalWeight <= 0) break
    let distributed = 0
    active.forEach((item) => {
      const add = Math.min(item.max - item.width, (remaining * item.weight) / totalWeight)
      if (add > 0) {
        item.width += add
        distributed += add
      }
    })
    if (distributed <= 0.01) break
    remaining -= distributed
  }

  const rounded = flexEntries.map((item) => Math.round(item.width))
  const roundedTotal = rounded.reduce((sum, width) => sum + width, 0)
  let diff = Math.round(containerWidth - fixedTotal) - roundedTotal
  for (let i = flexEntries.length - 1; i >= 0 && diff !== 0; i -= 1) {
    const entry = flexEntries[i]
    if (diff > 0) {
      const room = Math.floor(entry.max) - rounded[i]
      const add = Math.min(room, diff)
      if (add > 0) {
        rounded[i] += add
        diff -= add
      }
    } else {
      const room = rounded[i] - Math.ceil(entry.min)
      const cut = Math.min(room, -diff)
      if (cut > 0) {
        rounded[i] -= cut
        diff += cut
      }
    }
  }

  applying = true
  let changed = false
  try {
    flexEntries.forEach((entry, index) => {
      const width = rounded[index]
      if (entry.col.width !== width) {
        entry.col.width = width
        changed = true
      }
      if (entry.col.minWidth !== undefined) {
        entry.col.minWidth = undefined
        changed = true
      }
    })
  } finally {
    applying = false
  }
  if (changed) tableRef.value?.doLayout?.()
}

function tableContentWidth(): number {
  const root = tableRef.value?.$el as HTMLElement | undefined
  if (!root) return 0
  const wrap = root.querySelector<HTMLElement>('.el-table__body-wrapper .el-scrollbar__wrap')
  return wrap?.clientWidth || root.clientWidth || 0
}

/* -------------------------- 全局铺满列宽（默认策略） -------------------------- */

/**
 * 列宽测量常量。注意两点（踩过的坑，别回头）：
 * 1. 表头需求宽的余量是按「控件类型」分档的，不要为了消掉某个 +10px 溢出就整体调大常量，
 *    那会让所有短列名（车长、状态、备注）一起被撑宽，用户会直接看出来。
 * 2. 第一个固定列 scrollWidth 比 clientWidth 多 10px 是 Element 固定列阴影伪元素的统计现象，
 *    不是文字被裁，不要拿它当裁切来加余量。
 */
/** 单元格左右内边距 + 复制按钮占位合计（td 16 + .cell 34） */
const FILL_CELL_PAD = 50
/** 表头内联筛选控件（输入框/下拉）额外余量 */
const FILL_HEADER_EXTRA = 24
/** 表头只有筛选漏斗/排序入口时的余量：漏斗不占横向，仅给排序箭头留位 */
const FILL_HEADER_ICON_EXTRA = 20
/** 测量安全余量，规避亚像素取整与徽标外边距导致的省略号 */
const FILL_SAFETY = 12
/** 徽标/标签/状态列额外安全量 */
const FILL_BADGE_EXTRA = 8
/** 单次测量最多读取的行数，避免大数据量下反复抖动 */
const FILL_MEASURE_ROWS = 80
/** 列宽硬下限 */
const FILL_MIN_WIDTH = 80

function fillHeaderCell(index: number): HTMLElement | null {
  const root = tableRef.value?.$el as HTMLElement | undefined
  if (!root) return null
  return root.querySelectorAll<HTMLElement>('.el-table__header-wrapper thead th')[index] || null
}

function fillBodyRows(): HTMLElement[] {
  const root = tableRef.value?.$el as HTMLElement | undefined
  if (!root) return []
  return Array.from(root.querySelectorAll<HTMLElement>('.el-table__body-wrapper tbody tr')).slice(0, FILL_MEASURE_ROWS)
}

/** 表头需求宽：列名按真实字体测量 + 内边距 + 筛选/排序箭头 */
function fillHeaderNeed(col: any, index: number, th = fillHeaderCell(index)): number {
  if (!th) return 0
  const labelEl = th.querySelector<HTMLElement>('.col-head__label') || th.querySelector<HTMLElement>('.cell')
  const label = col?.label || labelEl?.textContent || ''
  let textWidth = 0
  if (labelEl) {
    const cs = getComputedStyle(labelEl)
    const font = `${cs.fontStyle} ${cs.fontWeight} ${cs.fontSize} ${cs.fontFamily}`
    textWidth = measureTextWidth(label, font)
  } else {
    textWidth = measureTextWidth(label, '12px sans-serif')
  }
  const hasInlineFilter = !!th.querySelector(
    '.col-head input, .col-head .el-select, .col-head .el-date-editor, .col-head .el-input-number'
  )
  if (hasInlineFilter) {
    return Math.ceil(textWidth + FILL_CELL_PAD + FILL_HEADER_EXTRA)
  }
  // 无内联控件时列宽只跟列名走：左右留白取表头真实内边距，避免为一对输入框买单
  const cell = th.querySelector<HTMLElement>('.cell')
  const cellStyle = cell ? getComputedStyle(cell) : null
  const sidePad = cellStyle
    ? parseFloat(cellStyle.paddingLeft) + parseFloat(cellStyle.paddingRight)
    : 24
  const hasCaret = !!th.querySelector('.caret-wrapper')
  return Math.ceil(textWidth + sidePad + 4 + (hasCaret ? FILL_HEADER_ICON_EXTRA : 0))
}

/** 内容需求宽：当前页最长内容（文本用 Range，徽标/按钮按子元素右边界量，均取真实字体） */
function fillBodyNaturalWidths(rows: HTMLElement[], count: number): { widths: number[]; badge: boolean[] } {
  const widths = new Array(count).fill(0)
  const badge = new Array(count).fill(false)
  if (!rows.length) return { widths, badge }
  rows.forEach((tr) => {
    Array.from(tr.children).forEach((td, index) => {
      if (index >= count) return
      const cell = td.querySelector<HTMLElement>('.cell')
      if (!cell) return
      if (cell.querySelector('.status-badge, .el-tag, [class*="badge"], [class*="tag"]')) badge[index] = true
      const range = document.createRange()
      range.selectNodeContents(cell)
      let width = range.getBoundingClientRect().width
      // 已被裁剪的单元格以 scrollWidth 兜底，保证按钮/徽标等复杂内容不被漏量
      if (cell.scrollWidth > cell.clientWidth + 1) {
        width = Math.max(width, cell.scrollWidth - 34)
      }
      const cs = getComputedStyle(cell)
      const contentLeft = cell.getBoundingClientRect().left + (parseFloat(cs.paddingLeft) || 0)
      cell.querySelectorAll<HTMLElement>(':scope > *').forEach((child) => {
        const rect = child.getBoundingClientRect()
        if (rect.width > 0) width = Math.max(width, rect.right - contentLeft)
      })
      if (width > 0) widths[index] = Math.max(widths[index], Math.ceil(width))
    })
  })
  return { widths, badge }
}

/** 数据已到但行未渲染时的延迟重试，避免按空表头宽度计算 */
let retryTimer: ReturnType<typeof setTimeout> | null = null
let retryCount = 0

function scheduleRetry() {
  if (retryTimer || retryCount >= 10) return
  retryCount += 1
  retryTimer = setTimeout(() => {
    retryTimer = null
    schedule()
  }, 80)
}

/**
 * 铺满列宽（全局默认）：
 * - 固定列（勾选/序号/展开/带 fixed 的列/用户拖拽过/显式排除）不参与放大，保持声明宽度；
 * - 其余列按 max(内容, 表头, minWidth) 求基础宽；
 * - 合计小于容器 -> 等比放大到精确铺满（忽略 maxWidth，避免右侧留白）；
 * - 合计大于容器 -> 保持基础宽并横向滚动，不压缩。
 */
function applyFillWidths(cols: any[]) {
  const containerWidth = tableContentWidth()
  if (!containerWidth) return
  const exclude = new Set(props.autoWidthExclude)
  type Item = { col: any; key: string; fixed: boolean; need: number; width: number; min: number }
  const items: Item[] = []
  let fixedTotal = 0
  const rows = fillBodyRows()
  const dataLen = Array.isArray(attrs.data) ? (attrs.data as unknown[]).length : 0
  // 数据已下发但行还没渲染：推迟一帧再量，避免按空表头宽度算错
  if (dataLen > 0 && rows.length < dataLen) {
    scheduleRetry()
    return
  }
  // 无行且没有“暂无数据”空态，说明仍在渲染/刷新，等稳定后再量
  const rootEl = tableRef.value?.$el as HTMLElement | undefined
  if (!rows.length && !rootEl?.querySelector('.el-table__empty-block')) {
    scheduleRetry()
    return
  }
  retryCount = 0
  const headerCells = Array.from(
    (tableRef.value?.$el as HTMLElement | undefined)?.querySelectorAll<HTMLElement>(
      '.el-table__header-wrapper thead th'
    ) || []
  )
  const bodyMeasure = fillBodyNaturalWidths(rows, cols.length)
  const bodyWidths = bodyMeasure.widths
  // 行已渲染但内容量不到（加载遮罩/重绘中）：同样重试，避免用表头宽当内容宽
  if (rows.length > 0 && bodyWidths.every((width) => width === 0)) {
    scheduleRetry()
    return
  }

  let domIndex = 0
  cols.forEach((col) => {
    if (!col || col.isHidden) return
    // DOM 里只渲染可见列，索引必须按可见列顺延，否则需求会错配到别的列
    const index = domIndex
    domIndex += 1
    const key = columnKey(col)
    if (!decl.has(key)) {
      decl.set(key, { width: col.width, minWidth: col.minWidth })
    }
    const origin = decl.get(key)!
    const declared = Number(col.width ?? origin.width)
    const declaredWidth = Number.isFinite(declared) && declared > 0 ? declared : 0

    // 勾选/序号/展开列是结构性列，保持声明宽度
    if (col.type === 'selection' || col.type === 'expand' || col.type === 'index') {
      const width = userWidths.value[key] ?? (declaredWidth || FILL_MIN_WIDTH)
      fixedTotal += width
      items.push({ col, key, fixed: true, need: width, width, min: width })
      return
    }

    const declaredMin = Math.max(FILL_MIN_WIDTH, Number(origin.minWidth) || 0)
    const userWidth = userWidths.value[key]
    const badgeExtra = bodyMeasure.badge[index] ? FILL_BADGE_EXTRA : 0
    const measured = Math.max(
      declaredMin,
      fillHeaderNeed(col, index, headerCells[index]),
      Math.ceil((bodyWidths[index] || 0) + FILL_CELL_PAD + FILL_SAFETY + badgeExtra)
    )
    // 只增不减，避免“裁剪测量→放宽→不再裁剪→又缩回”的来回抖动
    const need = Math.max(measured, fillNeedCache.get(key) || 0)
    fillNeedCache.set(key, need)

    // 固定列只固定位置：宽度同样按 max(内容, 列名) 计算，但不参与放大分配
    const isFixed = !!col.fixed || !col.property || userWidth != null || exclude.has(key)

    if (isFixed) {
      const width = userWidth ?? need
      fixedTotal += width
      items.push({ col, key, fixed: true, need, width, min: width })
      return
    }

    items.push({ col, key, fixed: false, need, width: need, min: declaredMin })
  })

  const fluid = items.filter((item) => !item.fixed)
  if (!fluid.length) return

  const naturalTotal = fluid.reduce((sum, item) => sum + item.need, 0)
  const available = Math.max(containerWidth - fixedTotal, 0)
  // 仅在基础宽小于容器时放大；超宽保持原宽交给横向滚动
  const scale = available > naturalTotal && naturalTotal > 0 ? available / naturalTotal : 1

  let allocated = 0
  fluid.forEach((item) => {
    item.width = Math.max(item.min, Math.floor(item.need * scale))
    allocated += item.width
  })

  // 放大后的取整余数按列回填，保证列合计精确等于容器宽度
  let diff = scale > 1 ? Math.round(available) - allocated : 0
  let cursor = fluid.length - 1
  while (diff !== 0 && fluid.length) {
    const item = fluid[cursor]
    if (diff > 0) {
      item.width += 1
      diff -= 1
    } else if (item.width > item.min) {
      item.width -= 1
      diff += 1
    }
    cursor = (cursor - 1 + fluid.length) % fluid.length
  }

  applying = true
  let changed = false
  try {
    fluid.forEach((item) => {
      if (item.col.width !== item.width) {
        item.col.width = item.width
        changed = true
      }
      if (item.col.minWidth !== undefined) {
        item.col.minWidth = undefined
        changed = true
      }
    })
  } finally {
    applying = false
  }
  if (changed) {
    tableRef.value?.doLayout?.()
    // 兜底：对仍被裁剪的可见列按实际溢出量补宽（固定列/复杂插槽列也能覆盖）
    fixOverflowWidths()
  }
}

/** 兜底修正：DOM 已渲染但单元格仍溢出时，按溢出像素给对应列补宽（只增不减） */
function fixOverflowWidths() {
  if (applying) return
  const root = tableRef.value?.$el as HTMLElement | undefined
  if (!root) return
  const cols = leafColumns().filter((col: any) => col && !col.isHidden)
  const ths = Array.from(root.querySelectorAll<HTMLElement>('.el-table__header-wrapper thead th'))
  const rows = fillBodyRows()
  if (!cols.length || !ths.length || !rows.length) return
  let changed = false
  ths.forEach((th, index) => {
    const col = cols[index]
    if (!col) return
    let overflow = 0
    rows.forEach((tr) => {
      const cell = tr.children[index]?.querySelector<HTMLElement>('.cell')
      if (!cell) return
      overflow = Math.max(overflow, cell.scrollWidth - cell.clientWidth)
    })
    if (overflow > 0) {
      const current = Number(col.width) || Math.round(th.getBoundingClientRect().width)
      col.width = current + overflow + 4
      changed = true
    }
  })
  if (changed) tableRef.value?.doLayout?.()
}


/**
 * 自适应列宽：只按表头文本估算最小宽度，不再逐格读取单元格 DOM。
 * 数据内容超宽时由 el-table 的省略号 + tooltip 兜底。
 */
function applyAutoWidth(_useCache = false) {
  if (!props.autoWidth || applying) return
  const cols = leafColumns()
  if (!cols.length) return

  if (props.fillWidth) {
    applyFillWidths(cols)
    return
  }

  if (Object.keys(props.columnFlex || {}).length) {
    applyFlexWidths(cols)
    return
  }

  const exclude = new Set(props.autoWidthExclude)
  const targets: Array<{ col: any; key: string; width?: number; minWidth?: number }> = []

  cols.forEach((col) => {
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

    const computedWidth = calcAutoColWidth({
      label: col.label || '',
      maxTextWidth: 0,
      pad: 0,
      headerPad: 24,
      floor: Number(origin.minWidth) || 0,
      max: props.autoWidthMax
    })
    targets.push({ col, key, ...computedWidth })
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
    markIndexColumn()
  })
}

/**
 * 全局规范：序号列（表头与单元格）统一居中。
 * 序号列由各页声明为 type="index" / label="序号"，这里按表头文本定位并打标记，
 * 只加类不改其它列，数据刷新后重新标记。
 */
function markIndexColumn() {
  const root = tableRef.value?.$el as HTMLElement | undefined
  if (!root) return
  const headers = Array.from(
    root.querySelectorAll<HTMLElement>('.el-table__header-wrapper thead th')
  )
  let index = -1
  headers.forEach((th, i) => {
    if (index < 0 && th.innerText.trim() === '序号') index = i
  })
  if (index < 0) return
  headers[index].classList.add('smart-index-col')
  root.querySelectorAll<HTMLElement>('.el-table__body-wrapper tbody tr').forEach((tr) => {
    const cell = tr.children[index] as HTMLElement | undefined
    cell?.classList.add('smart-index-col')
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

/**
 * 复制按钮改为「单元格悬停时按需插入单个按钮」：
 * 不再给每个单元格常驻 DOM 节点，也不再监听 tbody 的 MutationObserver。
 */
let copyBtnEl: HTMLSpanElement | null = null
let copyCellEl: HTMLElement | null = null

function hideCopyButton() {
  copyBtnEl?.remove()
  copyBtnEl = null
  copyCellEl = null
}

function onCellHover(event: MouseEvent) {
  const td = (event.target as HTMLElement | null)?.closest<HTMLElement>('td.el-table__cell')
  if (!td) return
  if (td === copyCellEl) return
  const root = tableRef.value?.$el as HTMLElement | undefined
  if (!root || !root.contains(td)) return
  const tr = td.parentElement
  const index = tr ? Array.from(tr.children).indexOf(td) : -1
  const cols = leafColumns()
  if (index < 0 || !isCopyableColumn(cols[index])) {
    hideCopyButton()
    return
  }
  const cell = td.querySelector<HTMLElement>(':scope > .cell')
  if (!cell || cell.querySelector(COPY_CONTROL_SELECTOR)) {
    hideCopyButton()
    return
  }
  const text = copyTextOf(cell)
  if (COPY_EMPTY_TEXT.has(text)) {
    hideCopyButton()
    return
  }
  hideCopyButton()
  const btn = document.createElement('span')
  btn.className = COPY_BTN_CLASS
  btn.setAttribute('role', 'button')
  btn.setAttribute('aria-label', '复制')
  btn.title = '复制'
  btn.innerHTML = COPY_ICON
  cell.appendChild(btn)
  copyBtnEl = btn
  copyCellEl = td
}

function onCellLeave(event: MouseEvent) {
  const related = event.relatedTarget as Node | null
  if (copyCellEl && related && copyCellEl.contains(related)) return
  hideCopyButton()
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

let observer: ResizeObserver | null = null

function onWindowResize() {
  viewportWidth.value = window.innerWidth
  schedule()
}

onMounted(() => {
  userWidths.value = loadWidths()
  nextTick(schedule)
  const root = tableRef.value?.$el as HTMLElement | undefined
  if (root && typeof ResizeObserver !== 'undefined') {
    observer = new ResizeObserver(() => schedule())
    observer.observe(root)
  }
  window.addEventListener('resize', onWindowResize)
  document.addEventListener('click', clearHighlightIfBlank)
  rowHighlightInstances.add(clearOwnHighlight)
  // 字体加载完成后表头文本宽度会变化，需要重新估算
  document.fonts?.ready?.then(() => schedule())
})

onActivated(() => {
  nextTick(schedule)
})

onBeforeUnmount(() => {
  cancelAnimationFrame(frame)
  if (retryTimer) {
    clearTimeout(retryTimer)
    retryTimer = null
  }
  hideCopyButton()
  observer?.disconnect()
  observer = null
  window.removeEventListener('resize', onWindowResize)
  document.removeEventListener('click', clearHighlightIfBlank)
  rowHighlightInstances.delete(clearOwnHighlight)
})

watch(
  () => attrs.data,
  () => {
    hideCopyButton()
    retryCount = 0
    nextTick(() => {
      schedule()
      scheduleRetry()
    })
  }
)

watch(tableKey, () => {
  nextTick(() => applyAutoWidth(true))
})

watch(
  () => leafColumns().length,
  () => {
    nextTick(() => applyAutoWidth(true))
  }
)

defineExpose({
  getTable: () => tableRef.value,
  resetColumnWidths
})
</script>

<style scoped>
/* 列表合计行统一格式：贴底固定、高度/底色/字重/数字字体全项目一份，页面不再各自声明 */
:deep(.el-table__footer-wrapper) {
  position: sticky;
  bottom: 0;
  z-index: 2;
}

:deep(.el-table__footer-wrapper td.el-table__cell) {
  height: 36px;
  background-color: var(--color-bg-subtle);
  color: var(--color-text-primary);
  font-weight: var(--font-weight-semibold);
}

:deep(.el-table__footer-wrapper .cell) {
  font-family: var(--font-family-number);
  font-variant-numeric: tabular-nums;
}

/* 合计标签落在首个数据列（序号列或首列），窄列下文字需越过相邻固定列完整显示，故提高其层叠层级 */
:deep(.el-table__footer-wrapper tr > td.el-table__cell:first-child:not(.el-table-column--selection)),
:deep(.el-table__footer-wrapper tr:has(> td.el-table__cell.el-table-column--selection:first-child) > td.el-table__cell:nth-child(2)) {
  z-index: 4;
}

:deep(.el-table__footer-wrapper tr > td.el-table__cell:first-child:not(.el-table-column--selection):not(.el-table-fixed-column--left)),
:deep(.el-table__footer-wrapper tr:has(> td.el-table__cell.el-table-column--selection:first-child) > td.el-table__cell:nth-child(2):not(.el-table-fixed-column--left)) {
  position: relative;
}

/* 全局行高亮：当前行与勾选行共用同一底色 */
:deep(.el-table__body tr.is-current-row > td.el-table__cell),
:deep(.el-table__body tr.is-selected-row > td.el-table__cell) {
  background-color: var(--el-color-primary-light-9) !important;
}

/* 表头列名统一规范（全项目一份）：居中、不换行。
   页面自带 #header 插槽时列名写作 .col-head__label，没有插槽时是 .cell 里的纯文本，
   两条规则都落在 SmartTable，页面不再各自声明对齐方式。
   列宽仍由 width / minWidth / maxWidth / columnFlex 决定，居中只改文本对齐不改盒模型。 */
:deep(th.el-table__cell > .cell) {
  text-align: center;
}

:deep(th.el-table__cell .col-head__label) {
  text-align: center;
  white-space: nowrap;
}

/* 全局规范：SmartTable 操作列行内按钮左对齐，按钮间距固定 8px；列名随统一规则居中 */
/* 固定列表头（左/右固定、操作列、序号）列名统一居中，与其它列一致；只改表头，不动列内对齐 */
:deep(th.el-table__cell.smart-op-col-header > .cell),
:deep(th.el-table__cell.el-table-fixed-column--left > .cell),
:deep(th.el-table__cell.el-table-fixed-column--right > .cell) {
  justify-content: center !important;
  text-align: center !important;
}

/* 全局规范：序号列表头与单元格统一居中（仅作用于标记出的序号列） */
:deep(th.el-table__cell.smart-index-col > .cell) {
  justify-content: center !important;
  text-align: center !important;
}

:deep(td.el-table__cell.smart-index-col > .cell) {
  text-align: center !important;
}

:deep(.el-table__body .smart-op-col .cell) {
  display: flex;
  align-items: center;
  justify-content: flex-start;
  text-align: left;
}

:deep(.el-table__body .smart-op-col .cell) {
  gap: 8px;
  white-space: nowrap;
}

:deep(.el-table__body .smart-op-col .cell > *) {
  margin-left: 0 !important;
}

/* 按钮包裹层（如 .row-actions）内部也保持左对齐与统一间距 */
:deep(.el-table__body .smart-op-col .cell > div) {
  display: flex;
  align-items: center;
  justify-content: flex-start;
  gap: 8px;
  flex-wrap: nowrap;
  white-space: nowrap;
}

:deep(.el-table__body .smart-op-col .cell .el-button) {
  flex: 0 0 auto;
  margin-left: 0;
}

/* 固定列分隔：右侧固定操作列滚动时保持阴影与不透明底色，避免内容压到文字下面 */
:deep(.el-table-fixed-column--right.is-first-column::before) {
  box-shadow: -8px 0 10px -8px rgba(0, 0, 0, 0.28) !important;
}

:deep(.el-table__body .el-table-fixed-column--right) {
  background-color: var(--el-table-tr-bg-color);
}

:deep(.el-table__body tr.el-table__row--striped .el-table-fixed-column--right) {
  background-color: var(--el-fill-color-lighter);
}

:deep(.el-table__body tr:hover > .el-table-fixed-column--right) {
  background-color: var(--el-table-row-hover-bg-color);
}

:deep(.el-table__header-wrapper .el-table-fixed-column--right) {
  background-color: var(--el-table-header-bg-color);
}
</style>
