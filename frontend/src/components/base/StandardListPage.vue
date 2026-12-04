<template>
  <div class="page-container standard-list">
    <div class="page-header">
      <div>
        <h2 class="page-header__title">
          {{ title }}
          <el-popover
            v-if="info"
            placement="bottom-start"
            :width="360"
            trigger="hover"
            :content="info"
            popper-class="standard-list-info-popper"
          >
            <template #reference>
              <el-icon class="standard-list__info-icon" aria-label="查看说明"><InfoFilled /></el-icon>
            </template>
          </el-popover>
        </h2>
        <p v-if="description" class="page-header__desc">{{ description }}</p>
      </div>
      <div v-if="$slots['header-actions']" class="page-header__actions">
        <slot name="header-actions" />
      </div>
    </div>

    <div class="page-content">
      <div v-if="tabs.length" class="standard-list__tabs">
        <template v-for="group in tabGroups" :key="group.label || '__default__'">
          <span v-if="group.label" class="standard-list__tab-group">{{ group.label }}</span>
          <button
            v-for="tab in group.items"
            :key="tab.value"
            type="button"
            class="standard-list__tab"
            :class="{ active: tab.value === activeTab }"
            @click="selectTab(tab.value)"
          >
            {{ tab.label }}
            <span v-if="tab.count !== undefined && tab.count !== null" class="standard-list__tab-count">
              {{ tab.count }}
            </span>
          </button>
        </template>
      </div>
      <slot name="tabs" />

      <div v-if="metrics.length" class="standard-list__metrics">
        <div
          v-for="metric in metrics"
          :key="metric.label"
          class="stat-card"
          :class="metric.tone ? `stat-card--${metric.tone}` : ''"
        >
          <span class="stat-card__label">{{ metric.label }}</span>
          <span class="stat-card__value" :class="{ 'stat-card__value--text': metric.text }">
            {{ metric.value }}
          </span>
        </div>
        <div v-if="$slots['metrics-extra']" class="standard-list__metrics-extra">
          <slot name="metrics-extra" />
        </div>
      </div>

      <div class="action-bar">
        <div class="action-left">
          <slot name="primaryAction" :total="total" />
        </div>
        <div class="action-right">
          <slot name="toolbar-extra" />
          <el-button class="tool-reset" @click="handleReset">重置筛选</el-button>
          <el-button class="tool-refresh" :icon="Refresh" :loading="refreshing" @click="$emit('refresh')">
            刷新
          </el-button>
          <el-button
            v-if="showExport"
            class="tool-export"
            :icon="Download"
            :loading="exporting"
            @click="$emit('export')"
          >
            导出
          </el-button>
          <span class="tool-columns">
            <column-setting-trigger
              :schema="schema"
              :states="states"
              :loading="columnLoading"
              :saving="columnSaving"
              @update:states="onStatesUpdate"
              @save="$emit('column-save')"
              @reset="$emit('column-reset')"
            />
          </span>
          <el-pagination
            v-if="paginationPosition === 'top'"
            class="standard-list__pager standard-list__pager--top"
            size="small"
            background
            :current-page="page"
            :page-size="pageSize"
            :page-sizes="pageSizes"
            :total="total"
            layout="total, sizes, prev, pager, next"
            @current-change="$emit('update:page', $event)"
            @size-change="$emit('update:pageSize', $event)"
          />
        </div>
      </div>

      <div class="standard-list__table" v-loading="loading">
        <smart-table
          :data="data"
          :row-key="rowKey"
          height="100%"
          border
          scrollbar-always-on
          show-overflow-tooltip
          :show-summary="showSummary"
          :summary-method="summaryMethod"
          :persist-key="persistKey"
          :column-order="columnOrder"
          :column-hidden="hiddenKeys"
          :empty-text="emptyText"
          @selection-change="$emit('selection-change', $event)"
        >
          <el-table-column
            v-if="showSelection"
            type="selection"
            width="46"
            align="center"
            fixed="left"
            :selectable="selectable"
            :reserve-selection="reserveSelection"
          />
          <el-table-column v-if="showIndex" type="index" label="序号" width="60" align="center" fixed="left" />

          <el-table-column
            v-for="def in displayColumns"
            :key="def.key"
            :prop="propOf(def)"
            :label="def.label"
            :width="def.width"
            :min-width="def.width ? undefined : def.minWidth || 120"
            :align="def.align || 'left'"
            :sortable="false"
          >
            <template #header>
              <div class="col-head">
                <div class="col-head__title" @click.stop="toggleSort(def)">
                  <span class="col-head__label">{{ def.label }}</span>
                  <i v-if="def.sortable !== false" class="col-head__sort">{{ sortIcon(def) }}</i>
                </div>
                <div v-if="hasFilter(def)" class="col-head__filter" @click.stop>
                  <column-filter
                    v-model="filters[def.key]"
                    :type="def.filterType"
                    :filter-mode="def.filterMode"
                    :select-multiple="def.selectMultiple ?? false"
                    :text-mode="textModes[def.key]"
                    :options="def.filterOptions"
                    @update:mode="onTextModeChange(def.key, $event)"
                    @change="emitFilters"
                  />
                </div>
              </div>
            </template>

            <template #default="{ row, $index }">
              <slot v-if="$slots[`cell-${def.key}`]" :name="`cell-${def.key}`" :row="row" :index="$index" :value="valueOf(row, def)" />
              <slot v-else name="cell" :row="row" :column="def" :index="$index" :value="valueOf(row, def)">
                {{ defaultText(valueOf(row, def)) }}
              </slot>
            </template>
          </el-table-column>

          <el-table-column
            v-if="$slots.operation"
            label="操作"
            :width="actionWidth"
            fixed="right"
            align="right"
          >
            <template #default="{ row }">
              <slot name="operation" :row="row" />
            </template>
          </el-table-column>
        </smart-table>
      </div>

      <div class="standard-list__footer">
        <span class="standard-list__updated">数据更新于 {{ updatedAt || '—' }}</span>
        <el-pagination
          v-if="paginationPosition === 'bottom'"
          size="small"
          background
          :current-page="page"
          :page-size="pageSize"
          :page-sizes="pageSizes"
          :total="total"
          layout="total, sizes, prev, pager, next"
          @current-change="$emit('update:page', $event)"
          @size-change="$emit('update:pageSize', $event)"
        />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { Download, InfoFilled, Refresh } from '@element-plus/icons-vue'
import SmartTable from '@/components/base/SmartTable.vue'
import ColumnFilter from '@/components/base/ColumnFilter.vue'
import ColumnSettingTrigger from '@/components/base/ColumnSettingTrigger.vue'
import type { ColumnDef, ColumnItemState, FilterType } from '@/composables/useColumnConfig'
import type { TextMatchMode } from '@/utils/textFilter'

defineOptions({ name: 'StandardListPage' })

interface ListTab {
  label: string
  value: string
  count?: number
  group?: string
}

interface ListMetric {
  label: string
  value: string | number
  tone?: 'default' | 'primary' | 'success' | 'warning' | 'danger'
  text?: boolean
}

const props = withDefaults(
  defineProps<{
    title: string
    description?: string
    /** 标题旁信息图标的说明文案；传空则不显示图标 */
    info?: string
    tabs?: ListTab[]
    activeTab?: string
    metrics?: ListMetric[]
    schema: ColumnDef[]
    states: ColumnItemState[]
    columnLoading?: boolean
    columnSaving?: boolean
    data: any[]
    rowKey?: string
    loading?: boolean
    total: number
    page: number
    pageSize: number
    pageSizes?: number[]
    /** 分页位置：默认列表上方工具栏右侧，底部只保留数据更新时间 */
    paginationPosition?: 'top' | 'bottom'
    updatedAt?: string
    emptyText?: string
    persistKey?: string
    /** 是否显示行选择列；批量操作页面开启 */
    showSelection?: boolean
    /** 行是否可勾选 */
    selectable?: (row: any, index: number) => boolean
    /** 翻页/筛选后保留勾选（需 rowKey 稳定） */
    reserveSelection?: boolean
    showIndex?: boolean
    showSummary?: boolean
    summaryMethod?: (param: { columns: any[]; data: any[] }) => string[]
    showExport?: boolean
    exporting?: boolean
    refreshing?: boolean
    actionWidth?: number | string
  }>(),
  {
    description: '',
    info: '',
    tabs: () => [],
    activeTab: '',
    metrics: () => [],
    columnLoading: false,
    columnSaving: false,
    rowKey: 'id',
    loading: false,
    pageSizes: () => [20, 50, 100],
    paginationPosition: 'top',
    updatedAt: '',
    emptyText: '暂无匹配的数据',
    persistKey: '',
    showSelection: false,
    selectable: undefined,
    reserveSelection: false,
    showIndex: false,
    showSummary: false,
    summaryMethod: undefined,
    showExport: true,
    exporting: false,
    refreshing: false,
    actionWidth: 110
  }
)

const emit = defineEmits<{
  'update:activeTab': [value: string]
  'tab-change': [value: string]
  'update:page': [value: number]
  'update:pageSize': [value: number]
  'sort-change': [value: any]
  'filter-change': [filters: Record<string, any>]
  'refresh': []
  'export': []
  'column-save': []
  'column-reset': []
  'update:states': [value: ColumnItemState[]]
  'selection-change': [rows: any[]]
  reset: []
}>()

const filters = reactive<Record<string, any>>({})
const textModes = reactive<Record<string, TextMatchMode>>({})

const stateMap = computed(() => new Map(props.states.map((state) => [state.key, state])))

function propOf(def: ColumnDef) {
  return def.prop || def.key
}

function effectiveDef(def: ColumnDef): ColumnDef {
  const state = stateMap.value.get(def.key)
  if (!state) return def
  return {
    ...def,
    filterType: state.filterType,
    filterMode: state.filterMode ?? def.filterMode,
    selectMultiple: state.selectMultiple ?? def.selectMultiple,
    sortable: state.sortable
  }
}

const displayColumns = computed<ColumnDef[]>(() => {
  if (!props.states.length) {
    return props.schema.filter((def) => !def.ignored)
  }
  return props.states
    .filter((state) => state.visible)
    .map((state) => props.schema.find((def) => def.key === state.key))
    .filter((def): def is ColumnDef => Boolean(def) && !def!.ignored)
    .map(effectiveDef)
})

const columnOrder = computed(() => displayColumns.value.map(propOf))
const hiddenKeys = computed(() =>
  props.states.filter((state) => !state.visible).map((state) => state.key)
)

const sortProp = ref('')
const sortOrder = ref<'asc' | 'desc'>('asc')

function sortIcon(def: ColumnDef) {
  if (sortProp.value !== propOf(def)) return '↕'
  return sortOrder.value === 'asc' ? '↑' : '↓'
}

function toggleSort(def: ColumnDef) {
  if (def.sortable === false) return
  const prop = propOf(def)
  if (sortProp.value !== prop) {
    sortProp.value = prop
    sortOrder.value = 'asc'
  } else if (sortOrder.value === 'asc') {
    sortOrder.value = 'desc'
  } else {
    sortProp.value = ''
    sortOrder.value = 'asc'
  }
  emit('sort-change', {
    prop: sortProp.value || null,
    order: sortProp.value ? (sortOrder.value === 'asc' ? 'ascending' : 'descending') : null
  })
}

const tabGroups = computed(() => {
  const groups: Array<{ label: string; items: ListTab[] }> = []
  props.tabs.forEach((tab) => {
    const label = tab.group || ''
    let group = groups.find((item) => item.label === label)
    if (!group) {
      group = { label, items: [] }
      groups.push(group)
    }
    group.items.push(tab)
  })
  return groups
})

function defaultValue(type: FilterType = 'text') {
  if (type === 'numberrange') return [undefined, undefined]
  if (type === 'multiselect' || type === 'daterange') return undefined
  return ''
}

function initFilters() {
  props.schema.forEach((def) => {
    const state = stateMap.value.get(def.key)
    const type = state?.filterType ?? def.filterType ?? 'text'
    const initial = state?.defaultFilter !== undefined ? state.defaultFilter : def.defaultFilter
    filters[def.key] = initial !== undefined ? cloneValue(initial) : defaultValue(type)
  })
}

function cloneValue(value: any) {
  return Array.isArray(value) ? [...value] : value
}

function cloneFilters() {
  const result: Record<string, any> = {}
  Object.keys(filters).forEach((key) => {
    result[key] = cloneValue(filters[key])
  })
  return result
}

let filterTimer: number | null = null

function emitFilters(immediate = false) {
  if (filterTimer) {
    window.clearTimeout(filterTimer)
    filterTimer = null
  }
  if (immediate) {
    emit('filter-change', cloneFilters())
    return
  }
  // 文本筛选连续输入时合并请求，避免每敲一个字都打一次接口
  filterTimer = window.setTimeout(() => {
    filterTimer = null
    emit('filter-change', cloneFilters())
  }, 250)
}

function handleReset() {
  initFilters()
  emitFilters(true)
  emit('reset')
}

function selectTab(value: string) {
  if (value === props.activeTab) return
  emit('update:activeTab', value)
  emit('tab-change', value)
}

function onStatesUpdate(next: ColumnItemState[]) {
  emit('update:states', next)
}

function onTextModeChange(key: string, mode: TextMatchMode) {
  textModes[key] = mode
}

function hasFilter(def: ColumnDef) {
  return (def.filterType || 'none') !== 'none'
}

function valueOf(row: any, def: ColumnDef) {
  return row?.[propOf(def)]
}

function defaultText(value: any) {
  if (value === undefined || value === null || value === '') return '—'
  return String(value)
}

watch(
  () => props.states,
  (next, prev) => {
    if (!prev?.length) return
    next.forEach((state) => {
      const old = prev.find((item) => item.key === state.key)
      if (old && old.filterType !== state.filterType) {
        filters[state.key] = defaultValue(state.filterType)
      }
    })
  },
  { deep: true }
)

defineExpose({ resetFilters: handleReset, getFilters: cloneFilters })

onMounted(initFilters)

onBeforeUnmount(() => {
  if (filterTimer) window.clearTimeout(filterTimer)
})
</script>

<style scoped>
.standard-list__tabs {
  display: flex;
  align-items: center;
  gap: 2px;
  flex: none;
  margin-bottom: 12px;
  border-bottom: 1px solid var(--color-border-light);
  overflow-x: auto;
}

.standard-list__tab-group {
  flex: none;
  padding: 0 8px 0 4px;
  color: var(--color-text-placeholder);
  font-size: 11px;
  letter-spacing: .04em;
}

.standard-list__tab-group + .standard-list__tab-group {
  margin-left: 8px;
  padding-left: 12px;
  border-left: 1px solid var(--color-border-light);
}

.standard-list__tab {
  position: relative;
  flex: none;
  height: 38px;
  padding: 0 9px;
  border: 0;
  background: transparent;
  color: var(--color-text-secondary);
  font-size: 13px;
  cursor: pointer;
  font-family: inherit;
  white-space: nowrap;
}

.standard-list__tab:hover {
  color: var(--color-text-primary);
}

.standard-list__tab.active {
  color: var(--color-primary);
  font-weight: var(--font-weight-medium);
}

.standard-list__tab.active::after {
  content: '';
  position: absolute;
  left: 8px;
  right: 8px;
  bottom: 0;
  height: 2px;
  border-radius: 2px 2px 0 0;
  background-color: var(--color-primary);
}

.standard-list__tab-count {
  margin-left: 5px;
  padding: 1px 5px;
  border-radius: var(--radius-pill);
  background-color: var(--color-bg-subtle);
  color: var(--color-text-placeholder);
  font-size: 10.5px;
  font-weight: 400;
}

.standard-list__tab.active .standard-list__tab-count {
  background-color: var(--color-primary-light-5);
  color: var(--color-primary);
}

.standard-list__metrics {
  display: flex;
  align-items: stretch;
  flex-wrap: wrap;
  gap: 10px;
  flex: none;
  margin-bottom: 12px;
}

.stat-card {
  display: flex;
  flex-direction: column;
  flex: 0 0 auto;
  min-width: 148px;
  gap: 5px;
  padding: 10px 12px;
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-sm);
  background-color: var(--color-bg-subtle);
}

.stat-card__label {
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
}

.stat-card__value {
  color: var(--color-text-primary);
  font-family: var(--font-family-number);
  font-size: 19px;
  font-weight: var(--font-weight-semibold);
  font-variant-numeric: tabular-nums;
}

.stat-card__value--text {
  font-family: inherit;
  font-size: var(--font-size-small);
}

.stat-card--primary .stat-card__value { color: var(--color-primary); }
.stat-card--success .stat-card__value { color: var(--color-success); }
.stat-card--warning .stat-card__value { color: var(--color-warning); }
.stat-card--danger .stat-card__value { color: var(--color-danger); }

.standard-list__metrics-extra {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  color: var(--color-text-secondary);
  font-size: 12px;
}

.standard-list__table {
  flex: 1;
  min-height: 0;
}

.standard-list__footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex: none;
  padding-top: 12px;
}

.standard-list__updated {
  color: var(--color-text-placeholder);
  font-size: 12px;
}

.standard-list__pager--top {
  flex: none;
  order: 10;
  margin-left: 4px;
}

.standard-list__info-icon {
  margin-left: 6px;
  color: var(--color-text-placeholder);
  font-size: 15px;
  vertical-align: -2px;
  cursor: help;
}

.standard-list__info-icon:hover {
  color: var(--color-primary);
}

.standard-list .action-right {
  flex-wrap: wrap;
  row-gap: 8px;
}

.standard-list :deep(.col-head) {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 6px;
  min-width: 0;
}

.standard-list :deep(.col-head__title) {
  display: flex;
  align-items: center;
  gap: 3px;
  cursor: pointer;
  user-select: none;
}

.standard-list :deep(.col-head__label) {
  white-space: nowrap;
}

.standard-list :deep(.col-head__sort) {
  color: var(--color-text-placeholder);
  font-size: 10px;
  font-style: normal;
}

.standard-list :deep(.col-head__filter) {
  display: flex;
  align-items: center;
  min-width: 0;
}

.standard-list :deep(.col-head__filter .el-input),
.standard-list :deep(.col-head__filter .el-select),
.standard-list :deep(.col-head__filter .el-date-editor) {
  width: 100%;
  min-width: 0;
}

.standard-list :deep(.col-head__filter .number-range) {
  display: flex;
  align-items: center;
  gap: 3px;
  width: 100%;
}

.standard-list :deep(.col-head__filter .number-range .el-input-number) {
  width: calc(50% - 5px);
}

.standard-list :deep(.col-head__filter .number-range__split) {
  color: var(--color-text-placeholder);
  font-size: 10px;
}

.standard-list :deep(.list-cell-stack) {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.standard-list :deep(.list-cell-main) {
  overflow: hidden;
  color: var(--color-text-primary);
  font-weight: var(--font-weight-medium);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.standard-list :deep(.list-cell-sub) {
  overflow: hidden;
  color: var(--color-text-placeholder);
  font-size: 11px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.standard-list :deep(.list-amount) {
  display: inline-block;
  font-family: var(--font-family-number);
  font-variant-numeric: tabular-nums;
  text-align: right;
}

.standard-list :deep(.list-amount--strong) {
  color: var(--color-text-primary);
  font-weight: var(--font-weight-semibold);
}

.standard-list :deep(.list-amount.is-muted) {
  color: var(--color-text-placeholder);
}

/* 已选汇总：紧随 primaryAction 主按钮右侧，与按钮同基线（父级 flex 居中） */
.standard-list__selected {
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
  line-height: 20px;
  white-space: nowrap;
}

.standard-list__selected strong {
  color: var(--color-primary);
  font-weight: var(--font-weight-semibold);
}

.standard-list :deep(.list-link.el-button) {
  padding: 0 2px;
  text-underline-offset: 2px;
}

.standard-list :deep(.list-link.el-button:hover) {
  text-decoration: underline;
}

/* 操作列行内按钮：浅底描边，一眼可点，但弱于页面主操作按钮；配色沿用全局 plain 按钮 */
.standard-list :deep(.list-action-btn.el-button) {
  height: 24px;
  padding: 0 10px;
  border-radius: var(--radius-xs);
  font-size: var(--font-size-extra-small);
  font-weight: var(--font-weight-normal);
}

.standard-list :deep(.el-table__footer-wrapper td) {
  background-color: var(--color-bg-subtle);
  color: var(--color-text-primary);
  font-weight: var(--font-weight-semibold);
}

.standard-list :deep(.el-table__footer-wrapper .cell) {
  font-family: var(--font-family-number);
  font-variant-numeric: tabular-nums;
}

:global(.standard-list-info-popper) {
  max-width: 360px;
  line-height: 1.6;
  font-size: 12px;
}
</style>
