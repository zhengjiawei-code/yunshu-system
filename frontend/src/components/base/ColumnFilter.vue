<template>
  <!-- 统一交互：表头只留漏斗入口，任何筛选类型都在弹层里编辑，确认后才回写并触发查询 -->
  <el-popover
    v-if="type === 'text'"
    ref="textPopoverRef"
    placement="bottom-start"
    :width="240"
    trigger="click"
    :teleported="true"
    popper-class="col-filter-popper"
    @show="syncTextDraft"
  >
    <template #reference>
      <button type="button" class="col-filter__trigger" :class="{ 'is-active': hasText }" @click.stop>
        <el-icon><Filter /></el-icon>
        <span v-if="hasText" class="col-filter__value">{{ textLabel }}</span>
      </button>
    </template>
    <div class="col-filter__panel" @click.stop>
      <text-mode-filter
        v-if="filterMode === 'multi'"
        v-model="textDraft"
        :mode="textMode"
        :placeholder="placeholder"
        @update:mode="(value) => emit('update:mode', value)"
        @keyup.enter="confirmText"
      />
      <el-input
        v-else
        v-model="textDraft"
        size="small"
        clearable
        :placeholder="placeholder"
        @keyup.enter="confirmText"
      />
      <div class="col-filter__ops">
        <el-button link size="small" @click="clearText">清空</el-button>
        <el-button type="primary" size="small" @click="confirmText">确定</el-button>
      </div>
    </div>
  </el-popover>

  <el-popover
    v-else-if="type === 'select' || type === 'multiselect'"
    ref="selectPopoverRef"
    placement="bottom-start"
    :width="220"
    trigger="click"
    :teleported="true"
    popper-class="col-filter-popper"
    @show="syncSelectDraft"
  >
    <template #reference>
      <button type="button" class="col-filter__trigger" :class="{ 'is-active': hasSelect }" @click.stop>
        <el-icon><Filter /></el-icon>
        <span v-if="hasSelect" class="col-filter__value">{{ selectLabel }}</span>
      </button>
    </template>
    <div class="col-filter__panel" @click.stop>
      <el-select
        v-model="selectDraft"
        size="small"
        class="col-filter__select"
        :multiple="type === 'multiselect' || selectMultiple"
        :collapse-tags="type === 'multiselect' || selectMultiple"
        collapse-tags-tooltip
        clearable
        :placeholder="placeholder"
        :teleported="false"
      >
        <el-option
          v-for="item in options"
          :key="String(item.value)"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <div class="col-filter__ops">
        <el-button link size="small" @click="clearSelect">清空</el-button>
        <el-button type="primary" size="small" @click="confirmSelect">确定</el-button>
      </div>
    </div>
  </el-popover>

  <el-popover
    v-else-if="type === 'date'"
    ref="datePopoverRef"
    placement="bottom-start"
    :width="200"
    trigger="click"
    :teleported="true"
    popper-class="col-filter-popper"
    @show="syncDateDraft"
  >
    <template #reference>
      <button type="button" class="col-filter__trigger" :class="{ 'is-active': !!dateDraft }" @click.stop>
        <el-icon><Filter /></el-icon>
        <span v-if="dateDraft" class="col-filter__value">{{ dateDraft }}</span>
      </button>
    </template>
    <div class="col-filter__panel" @click.stop>
      <el-date-picker
        v-model="dateDraft"
        size="small"
        type="date"
        value-format="YYYY-MM-DD"
        :placeholder="placeholder"
        :teleported="false"
        class="col-filter__date"
      />
      <div class="col-filter__ops">
        <el-button link size="small" @click="clearDate">清空</el-button>
        <el-button type="primary" size="small" @click="confirmDate">确定</el-button>
      </div>
    </div>
  </el-popover>

  <el-popover
    v-else-if="type === 'daterange'"
    ref="rangePopoverRef"
    placement="bottom-start"
    :width="286"
    trigger="click"
    :teleported="true"
    popper-class="col-filter-popper"
    @show="syncRangeDraft"
  >
    <template #reference>
      <button type="button" class="col-filter__trigger" :class="{ 'is-active': hasRange }" @click.stop>
        <el-icon><Filter /></el-icon>
        <span v-if="hasRange" class="col-filter__value">{{ rangeLabel }}</span>
      </button>
    </template>
    <div class="col-filter__panel" @click.stop>
      <el-date-picker
        v-model="rangeDraft"
        type="daterange"
        value-format="YYYY-MM-DD"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        range-separator="~"
        unlink-panels
        clearable
        :teleported="false"
      />
      <div class="col-filter__ops">
        <el-button link size="small" @click="clearRange">清空</el-button>
        <el-button type="primary" size="small" @click="confirmRange">确定</el-button>
      </div>
    </div>
  </el-popover>

  <el-popover
    v-else-if="type === 'numberrange'"
    ref="numberPopoverRef"
    placement="bottom-start"
    :width="232"
    trigger="click"
    :teleported="true"
    popper-class="col-filter-popper"
    @show="syncNumberDraft"
  >
    <template #reference>
      <button
        type="button"
        class="col-filter__trigger"
        :class="{ 'is-active': hasNumberRange }"
        @click.stop
      >
        <el-icon><Filter /></el-icon>
        <span v-if="hasNumberRange" class="col-filter__value">{{ numberLabel }}</span>
      </button>
    </template>
    <div class="col-filter__panel" @click.stop>
      <div class="number-range">
        <el-input-number v-model="numberDraftMin" size="small" :controls="false" placeholder="最小" />
        <span class="number-range__split">~</span>
        <el-input-number v-model="numberDraftMax" size="small" :controls="false" placeholder="最大" />
      </div>
      <div class="col-filter__ops">
        <el-button link size="small" @click="clearNumber">清空</el-button>
        <el-button type="primary" size="small" @click="confirmNumber">确定</el-button>
      </div>
    </div>
  </el-popover>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { Filter } from '@element-plus/icons-vue'
import type { ColumnOption, FilterMode, FilterType } from '@/composables/useColumnConfig'
import { DEFAULT_TEXT_MATCH_MODE, type TextMatchMode } from '@/utils/textFilter'
import TextModeFilter from '@/components/base/TextModeFilter.vue'

/**
 * 列筛选控件：类型由列配置决定，页面只负责把 v-model 值映射到查询参数。
 * 所有控件尺寸统一为 small，保证各列表页表头高度一致。
 */
const props = withDefaults(
  defineProps<{
    type?: FilterType
    // 通用筛选控件：值类型随控件变化，统一用 any 以避免各页面重复断言
    modelValue?: any
    options?: ColumnOption[]
    placeholder?: string
    /** 文本列查询模式：single 保持普通输入框，multi 使用多模式控件 */
    filterMode?: FilterMode | null
    /** 下拉列是否多选（type=select 时生效） */
    selectMultiple?: boolean
    /** 文本多模式当前匹配方式（表头运行时状态） */
    textMode?: TextMatchMode
    /** 数值区间允许的最小值，默认 0；带符号金额列传负数 */
    numberMin?: number
  }>(),
  {
    type: 'text',
    placeholder: '请输入',
    filterMode: 'single',
    selectMultiple: false,
    textMode: DEFAULT_TEXT_MATCH_MODE,
    numberMin: 0
  }
)

const emit = defineEmits<{
  'update:modelValue': [value: any]
  'update:mode': [value: TextMatchMode]
  change: []
}>()

const options = computed(() => props.options || [])

/* 文本列：漏斗入口 + 弹层输入 */
const textPopoverRef = ref<{ hide?: () => void } | null>(null)
const textDraft = ref('')

const hasText = computed(() => String(props.modelValue ?? '').trim() !== '')
const textLabel = computed(() => {
  const text = String(props.modelValue ?? '').trim()
  return text.length > 10 ? `${text.slice(0, 10)}…` : text
})

function syncTextDraft() {
  textDraft.value = String(props.modelValue ?? '')
}

function confirmText() {
  const value = textDraft.value.trim()
  textPopoverRef.value?.hide?.()
  emit('update:modelValue', value)
  emit('change')
}

function clearText() {
  textDraft.value = ''
  textPopoverRef.value?.hide?.()
  emit('update:modelValue', '')
  emit('change')
}

/* 下拉列（含多选）：漏斗入口 + 弹层选择 */
const selectPopoverRef = ref<{ hide?: () => void } | null>(null)
const selectDraft = ref<any>('')

const isMultiSelect = computed(() => props.type === 'multiselect' || props.selectMultiple)
const hasSelect = computed(() => {
  const value = props.modelValue
  if (Array.isArray(value)) return value.length > 0
  return value !== undefined && value !== null && value !== ''
})
const selectLabel = computed(() => {
  const value = props.modelValue
  if (Array.isArray(value)) return value.length ? `已选${value.length}项` : ''
  const hit = options.value.find((item) => String(item.value) === String(value))
  return hit ? hit.label : String(value ?? '')
})

function syncSelectDraft() {
  const value = props.modelValue
  if (isMultiSelect.value) {
    selectDraft.value = Array.isArray(value) ? [...value] : value === undefined || value === null || value === '' ? [] : [value]
  } else {
    selectDraft.value = Array.isArray(value) ? value[0] ?? '' : value ?? ''
  }
}

function confirmSelect() {
  const value = isMultiSelect.value
    ? Array.isArray(selectDraft.value) ? [...selectDraft.value] : []
    : selectDraft.value ?? ''
  selectPopoverRef.value?.hide?.()
  emit('update:modelValue', value)
  emit('change')
}

function clearSelect() {
  selectDraft.value = isMultiSelect.value ? [] : ''
  selectPopoverRef.value?.hide?.()
  emit('update:modelValue', isMultiSelect.value ? [] : '')
  emit('change')
}

/* 单日期：与区间同交互 */
const datePopoverRef = ref<{ hide?: () => void } | null>(null)
const dateDraft = ref('')

function syncDateDraft() {
  dateDraft.value = String(props.modelValue ?? '')
}

function confirmDate() {
  datePopoverRef.value?.hide?.()
  emit('update:modelValue', dateDraft.value || '')
  emit('change')
}

function clearDate() {
  dateDraft.value = ''
  datePopoverRef.value?.hide?.()
  emit('update:modelValue', '')
  emit('change')
}

const numberRange = computed<[number | undefined, number | undefined]>(() => {
  const value = props.modelValue
  if (Array.isArray(value)) return [value[0] as number, value[1] as number]
  return [undefined, undefined]
})

/* 日期区间：表头只留漏斗入口，区间在弹出层里选，确认后才回写并触发查询 */
const rangePopoverRef = ref<{ hide?: () => void } | null>(null)
const rangeDraft = ref<[string, string] | null>(null)

const currentRange = computed<[string, string] | null>(() => {
  const value = props.modelValue
  if (!Array.isArray(value) || value.length !== 2) return null
  const [start, end] = value
  return start || end ? [start ?? '', end ?? ''] : null
})

const hasRange = computed(() => currentRange.value !== null)

const rangeLabel = computed(() => {
  const range = currentRange.value
  if (!range) return ''
  const short = (value: string) => (value ? value.slice(5) : '')
  return `${short(range[0])}~${short(range[1])}`
})

function syncRangeDraft() {
  const range = currentRange.value
  rangeDraft.value = range && range[0] && range[1] ? [range[0], range[1]] : null
}

function confirmRange() {
  const draft = rangeDraft.value
  rangePopoverRef.value?.hide?.()
  if (!draft || (!draft[0] && !draft[1])) {
    emit('update:modelValue', [])
  } else {
    emit('update:modelValue', [draft[0] ?? '', draft[1] ?? ''])
  }
  emit('change')
}

function clearRange() {
  rangeDraft.value = null
  rangePopoverRef.value?.hide?.()
  emit('update:modelValue', [])
  emit('change')
}

/* 数值区间：与日期区间同一交互，表头只留漏斗入口 */
const numberPopoverRef = ref<{ hide?: () => void } | null>(null)
const numberDraftMin = ref<number | undefined>(undefined)
const numberDraftMax = ref<number | undefined>(undefined)

const hasNumberRange = computed(() => {
  const [min, max] = numberRange.value
  return min != null || max != null
})

const numberLabel = computed(() => {
  const [min, max] = numberRange.value
  return `${min ?? ''}~${max ?? ''}`
})

function syncNumberDraft() {
  const [min, max] = numberRange.value
  numberDraftMin.value = min ?? undefined
  numberDraftMax.value = max ?? undefined
}

function confirmNumber() {
  const min = numberDraftMin.value ?? undefined
  const max = numberDraftMax.value ?? undefined
  numberPopoverRef.value?.hide?.()
  emit('update:modelValue', min == null && max == null ? [] : [min, max])
  emit('change')
}

function clearNumber() {
  numberDraftMin.value = undefined
  numberDraftMax.value = undefined
  numberPopoverRef.value?.hide?.()
  emit('update:modelValue', [])
  emit('change')
}
</script>

<style scoped>
.number-range {
  display: flex;
  align-items: center;
  gap: 4px;
  width: 100%;
  min-width: 0;
}

/* 数值区间：两个输入框必须能被压缩进列宽，覆盖 el-input-number 默认 150px 固定宽 */
.number-range :deep(.el-input-number) {
  flex: 1 1 0;
  width: auto;
  min-width: 0;
}

.number-range :deep(.el-input-number .el-input__inner) {
  padding: 0 4px;
  text-align: center;
}

.number-range__split {
  flex: none;
  font-size: var(--font-size-extra-small);
  color: var(--color-text-placeholder);
}

.col-filter__trigger {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  max-width: 100%;
  height: 24px;
  padding: 0 6px;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: var(--color-text-placeholder);
  font-size: var(--font-size-extra-small);
  line-height: 1;
  cursor: pointer;
}

.col-filter__trigger:hover {
  background: var(--el-fill-color-light);
  color: var(--color-text-secondary);
}

.col-filter__trigger.is-active {
  color: var(--el-color-primary);
}

.col-filter__value {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.col-filter__panel {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.col-filter__panel :deep(.el-date-editor) {
  width: 100%;
}

.col-filter__select,
.col-filter__date {
  width: 100%;
}

.col-filter__ops {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
}
</style>
