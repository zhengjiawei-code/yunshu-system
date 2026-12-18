<template>
  <div class="fee-type-panel">
    <div class="config-filter-bar">
      <div class="filter-field filter-field--wide">
        <span class="filter-label">费用名称 / 编码</span>
        <el-input
          v-model="keyword"
          clearable
          placeholder="请输入"
          @keyup.enter="handleQuery"
          @clear="handleQuery"
        />
      </div>
      <div class="filter-field">
        <span class="filter-label">费用类型</span>
        <div class="type-chips">
          <el-button
            v-for="item in FEE_CATEGORY_OPTIONS"
            :key="item.value"
            size="small"
            :type="feeCategories.includes(item.value) ? 'primary' : 'default'"
            class="type-chip"
            @click="toggleCategory(item.value)"
          >
            {{ item.label }}
          </el-button>
        </div>
      </div>
      <div class="filter-field">
        <span class="filter-label">状态</span>
        <el-select v-model="enabledFilter" clearable placeholder="全部" class="filter-select">
          <el-option label="启用" :value="true" />
          <el-option label="停用" :value="false" />
        </el-select>
      </div>
      <div class="filter-actions">
        <el-button type="primary" @click="handleQuery">查询</el-button>
        <el-button @click="resetFilters">重置</el-button>
      </div>
    </div>

    <div class="action-bar">
      <div class="action-left">
        <el-button v-if="canEdit" type="primary" @click="openCreate">+ 新增费用类型</el-button>
        <el-button :icon="Refresh" :loading="loading" @click="loadPage">刷新</el-button>
        <span class="count-hint">
          共 {{ total }} 项
          <span class="count-split">
            收入 {{ counts.income }} / 成本 {{ counts.cost }} / 代收 {{ counts.collect }} / 代付
            {{ counts.payable }}
          </span>
        </span>
      </div>
      <div class="action-right">
        <span class="action-tip">系统内置项不可启停；自定义项可启停、编辑、删除</span>
        <column-setting-trigger
          :schema="schema"
          :states="states"
          :loading="columnLoading"
          :saving="columnSaving"
          @update:states="onStatesUpdate"
          @save="handleColumnSave"
          @reset="handleColumnReset"
        />
        <el-pagination
          v-if="total > pageSize"
          v-model:current-page="page"
          v-model:page-size="pageSize"
          class="table-pager"
          size="small"
          background
          :total="total"
          :page-sizes="[20, 50, 100]"
          layout="total, sizes, prev, pager, next"
          @current-change="loadPage"
          @size-change="handleSizeChange"
        />
      </div>
    </div>

    <div class="fee-type-table-wrap">
      <smart-table
            :selection="false"
        ref="tableRef"
        v-loading="loading"
        :data="rows"
        row-key="feeCode"
        height="100%"
        border
        :auto-width="false"
        scrollbar-always-on
        :column-order="columnOrder"
        :column-hidden="hiddenKeys"
        :column-sortable="sortableMap"
        :empty-text="loading ? ' ' : '暂无匹配的费用类型'"
      >
        <el-table-column
          v-for="def in visibleColumns"
          :key="def.key"
          :prop="def.prop"
          :label="def.label"
          :width="def.width"
          :min-width="def.minWidth"
          :align="def.align"
          :class-name="def.key === 'remark' ? 'remark-col' : undefined"
        >
          <template #default="{ row }">
            <status-tag
              v-if="def.key === 'feeCategory'"
              :type="categoryTagType(row.feeCategory)"
              :text="row.feeCategoryName"
            />
            <status-tag
              v-else-if="def.key === 'profitEnabled'"
              :type="row.profitEnabled ? 'primary' : 'info'"
              :text="row.profitEnabled ? '是' : '否'"
            />
            <template v-else-if="def.key === 'enabled'">
              <status-tag
                v-if="row.isBuiltin"
                :type="row.enabled ? 'primary' : 'info'"
                :text="row.enabled ? '启用' : '停用'"
              />
              <el-switch
                v-else
                v-model="row.enabled"
                class="enable-switch"
                :loading="statusLoadingCode === row.feeCode"
                @change="onToggleEnabled(row)"
              />
            </template>
            <span v-else-if="def.key === 'feeCode'" class="mono">{{ row.feeCode }}</span>
            <span v-else-if="def.key === 'feeName'" class="cell-strong">{{ row.feeName }}</span>
            <span v-else-if="def.key === 'sourceField'" class="cell-source">
              {{ sourceLabel(row) }}
            </span>
            <span v-else-if="def.key === 'remark'" class="remark-cell" :title="row.remark || ''">
              {{ row.remark || '—' }}
            </span>
            <span v-else>{{ row.sortOrder }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="84" fixed="right" align="center">
          <template #default="{ row }">
            <div v-if="!row.readonly && canEdit" class="op-actions">
              <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
              <el-button
                v-if="!row.isBuiltin"
                link
                type="danger"
                size="small"
                @click="handleDelete(row)"
              >
                删除
              </el-button>
            </div>
            <span v-else class="cell-muted">—</span>
          </template>
        </el-table-column>
      </smart-table>
    </div>

    <div class="fee-type-tips">
      <div class="tip-line tip-line--info">
        收入项 = 现付/到付/回付/月结运费，取运单字段按票汇总，只读、不落车次费用；代收/代付仅做台账统计，不参与毛利、不进毛利公式。
      </div>
      <div class="tip-line tip-line--warn">
        到站卸车费（FEE0019）仅干线 + 末端网点卸车时录入，按子车次落库，分摊范围排除大车直送运单。
      </div>
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增费用类型' : `编辑费用类型 · ${form.feeCode}`"
      width="520px"
      :close-on-click-modal="false"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="92px">
        <el-form-item label="费用类型" prop="feeCategory">
          <el-select v-model="form.feeCategory" :disabled="dialogMode === 'edit'" class="full-width">
            <el-option
              v-for="item in FEE_CATEGORY_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="费用名称" prop="feeName">
          <el-input
            v-model="form.feeName"
            :disabled="dialogMode === 'edit'"
            maxlength="64"
            placeholder="如：临时装卸费"
          />
        </el-form-item>
        <el-form-item label="费用编码">
          <el-input :model-value="form.feeCode || '保存后自动生成'" class="mono" disabled />
        </el-form-item>
        <el-form-item v-if="!form.isBuiltin" label="启用">
          <el-switch v-model="form.enabled" />
        </el-form-item>
        <el-form-item label="参与毛利">
          <el-switch v-model="form.profitEnabled" :disabled="profitLocked" />
          <span class="form-hint">{{ profitHint }}</span>
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sortOrder" :min="0" :max="9999" controls-position="right" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input
            v-model="form.remark"
            type="textarea"
            :rows="2"
            maxlength="500"
            show-word-limit
            placeholder="选填"
          />
        </el-form-item>
      </el-form>
      <div class="dialog-tip">
        费用类型为总部全局配置，保存后所有网点可用；编码与费用类型创建后不可修改。代收 / 代付强制不参与毛利。
      </div>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSubmit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import SmartTable from '@/components/base/SmartTable.vue'
import StatusTag from '@/components/base/StatusTag.vue'
import ColumnSettingTrigger from '@/components/base/ColumnSettingTrigger.vue'
import type { ColumnDef, ColumnItemState } from '@/composables/useColumnConfig'
import { useColumnConfig } from '@/composables/useColumnConfig'
import { useUserStore } from '@/stores/user'
import { feeSourceLabel } from '@/utils/feeSource'
import {
  changeFeeTypeStatus,
  createFeeType,
  deleteFeeType,
  getFeeTypePage,
  updateFeeType
} from '@/api/system/feeType'
import type { FeeTypeCounts, FeeTypeRow } from '@/types/transport'

defineOptions({ name: 'SystemConfigFeeType' })

const FEE_CATEGORY_OPTIONS = [
  { label: '收入', value: 1 },
  { label: '成本', value: 2 },
  { label: '代收', value: 3 },
  { label: '代付', value: 4 }
]

const userStore = useUserStore()
const canEdit = computed(() => userStore.hasPerm('system:config:fee-type:edit'))

const schema = reactive<ColumnDef[]>([
  { key: 'sortOrder', label: '排序', prop: 'sortOrder', width: 64, align: 'center', filterType: 'none', sortable: false },
  { key: 'feeCode', label: '费用编码', prop: 'feeCode', width: 110, filterType: 'none', sortable: false, locked: true },
  { key: 'feeName', label: '费用名称', prop: 'feeName', minWidth: 126, filterType: 'none', sortable: false },
  { key: 'feeCategory', label: '费用类型', prop: 'feeCategory', width: 88, align: 'center', filterType: 'none', sortable: false, locked: true },
  { key: 'sourceField', label: '取数来源', prop: 'sourceField', minWidth: 140, filterType: 'none', sortable: false },
  { key: 'profitEnabled', label: '参与毛利', prop: 'profitEnabled', width: 96, align: 'center', filterType: 'none', sortable: false },
  { key: 'enabled', label: '启用', prop: 'enabled', width: 88, align: 'center', filterType: 'none', sortable: false, locked: true },
  { key: 'remark', label: '备注', prop: 'remark', minWidth: 115, filterType: 'none', sortable: false }
])

/** 费用类型列表不支持后端排序 */
const sortableMap = computed(() => {
  const result: Record<string, boolean> = {}
  schema.forEach((item) => {
    result[item.prop || item.key] = false
  })
  return result
})

const {
  states,
  loading: columnLoading,
  saving: columnSaving,
  isVisible,
  columnOrder,
  hiddenKeys,
  load: loadColumnConfig,
  save: saveColumnConfig,
  reset: resetColumnConfig
} = useColumnConfig('transport.feeType', schema)

const visibleColumns = computed(() => schema.filter((item) => isVisible(item.key)))

const tableRef = ref<InstanceType<typeof SmartTable>>()
const loading = ref(false)
const rows = ref<FeeTypeRow[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const counts = reactive<FeeTypeCounts>({ income: 0, cost: 0, collect: 0, payable: 0 })
const statusLoadingCode = ref('')

const keyword = ref('')
const feeCategories = ref<number[]>([])
const enabledFilter = ref<boolean | undefined>(undefined)

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const saving = ref(false)
const formRef = ref<FormInstance>()
const form = reactive({
  id: null as number | null,
  feeCode: '',
  feeCategory: 2,
  feeName: '',
  enabled: true,
  profitEnabled: true,
  sortOrder: 999,
  remark: '',
  isBuiltin: false
})

const profitLocked = computed(() => form.feeCategory === 3 || form.feeCategory === 4)
const profitHint = computed(() => (profitLocked.value ? '代收 / 代付固定不参与毛利' : '关闭后该费用不进入车次分摊与毛利默认公式'))

const formRules = reactive<FormRules>({
  feeCategory: [{ required: true, message: '请选择费用类型', trigger: 'change' }],
  feeName: [{ required: true, message: '请填写费用名称', trigger: 'blur' }]
})

watch(
  () => form.feeCategory,
  (category) => {
    if (category === 3 || category === 4) form.profitEnabled = false
    else if (!form.profitEnabled) form.profitEnabled = true
  }
)

function categoryTagType(category: number) {
  if (category === 1) return 'primary'
  if (category === 2) return 'success'
  if (category === 3) return 'warning'
  return 'info'
}

/** 取数来源中文名：后端返回表.字段，页面对齐设计文档展示业务名 */
function sourceLabel(row: FeeTypeRow) {
  return feeSourceLabel(row.sourceField)
}

function toggleCategory(value: number) {
  const index = feeCategories.value.indexOf(value)
  if (index >= 0) feeCategories.value.splice(index, 1)
  else feeCategories.value.push(value)
}

async function loadPage() {
  loading.value = true
  try {
    const result = await getFeeTypePage({
      keyword: keyword.value.trim() || undefined,
      feeCategory: feeCategories.value.length ? feeCategories.value : undefined,
      enabled: enabledFilter.value,
      page: page.value,
      pageSize: pageSize.value
    })
    rows.value = result.rows || []
    total.value = result.total || 0
    Object.assign(counts, result.counts || { income: 0, cost: 0, collect: 0, payable: 0 })
  } catch {
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function handleQuery() {
  page.value = 1
  loadPage()
}

function resetFilters() {
  keyword.value = ''
  feeCategories.value = []
  enabledFilter.value = undefined
  page.value = 1
  loadPage()
}

function handleSizeChange() {
  page.value = 1
  loadPage()
}

async function onToggleEnabled(row: FeeTypeRow) {
  if (!row.id) return
  const target = row.enabled
  statusLoadingCode.value = row.feeCode
  try {
    await changeFeeTypeStatus(row.id, target)
    ElMessage.success(`${row.feeName} 已${target ? '启用' : '停用'}`)
  } catch {
    row.enabled = !target
  } finally {
    statusLoadingCode.value = ''
  }
}

function resetForm() {
  form.id = null
  form.feeCode = ''
  form.feeCategory = 2
  form.feeName = ''
  form.enabled = true
  form.profitEnabled = true
  form.sortOrder = 999
  form.remark = ''
  form.isBuiltin = false
  formRef.value?.clearValidate()
}

function openCreate() {
  dialogMode.value = 'create'
  resetForm()
  form.sortOrder = total.value + 1
  dialogVisible.value = true
}

function openEdit(row: FeeTypeRow) {
  dialogMode.value = 'edit'
  form.id = row.id
  form.feeCode = row.feeCode
  form.feeCategory = row.feeCategory
  form.feeName = row.feeName
  form.enabled = row.enabled
  form.profitEnabled = row.profitEnabled
  form.sortOrder = row.sortOrder
  form.remark = row.remark || ''
  form.isBuiltin = row.isBuiltin
  dialogVisible.value = true
}

async function handleSubmit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (valid === false) return
  if (!form.feeName.trim()) {
    ElMessage.error('请填写费用名称')
    return
  }
  saving.value = true
  try {
    if (dialogMode.value === 'create') {
      await createFeeType({
        feeCategory: form.feeCategory,
        feeName: form.feeName.trim(),
        enabled: form.enabled,
        profitEnabled: profitLocked.value ? false : form.profitEnabled,
        sortOrder: form.sortOrder,
        remark: form.remark.trim() || undefined
      })
      ElMessage.success('费用类型已新增')
    } else if (form.id) {
      await updateFeeType(form.id, {
        ...(form.isBuiltin ? {} : { enabled: form.enabled }),
        profitEnabled: profitLocked.value ? false : form.profitEnabled,
        sortOrder: form.sortOrder,
        remark: form.remark.trim()
      })
      ElMessage.success('费用类型已保存')
    }
    dialogVisible.value = false
    await loadPage()
  } catch {
    // 请求层已提示
  } finally {
    saving.value = false
  }
}

async function handleDelete(row: FeeTypeRow) {
  if (!row.id) return
  try {
    await ElMessageBox.confirm(
      `确定删除自定义费用项「${row.feeName}」吗？删除后不可恢复。`,
      '删除费用类型',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteFeeType(row.id)
    ElMessage.success('费用类型已删除')
    await loadPage()
  } catch {
    // 请求层已提示
  }
}

function onStatesUpdate(next: ColumnItemState[]) {
  states.value = next
}

async function handleColumnSave() {
  await saveColumnConfig()
  await loadPage()
}

async function handleColumnReset() {
  await resetColumnConfig()
  tableRef.value?.resetColumnWidths()
  await loadPage()
}

onMounted(async () => {
  await loadColumnConfig()
  await loadPage()
})
</script>

<style scoped>
.fee-type-panel {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.config-filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px 16px;
  padding: 2px 0 14px;
  border-bottom: 1px solid var(--color-border-light);
  margin-bottom: 14px;
}

.filter-field {
  display: flex;
  align-items: center;
  gap: 8px;
}

.filter-field--wide :deep(.el-input) {
  width: 160px;
}

.filter-label {
  color: var(--color-text-secondary);
  font-size: var(--font-size-small);
  white-space: nowrap;
}

.filter-select {
  width: 110px;
}

.filter-actions {
  display: flex;
  gap: 8px;
}

.type-chips {
  display: flex;
  gap: 6px;
}

.type-chip {
  min-width: 44px;
  padding-left: 6px;
  padding-right: 6px;
}

.action-tip {
  color: var(--color-text-placeholder);
  font-size: var(--font-size-extra-small);
  white-space: nowrap;
}

.op-actions {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
}

.op-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}

.count-hint {
  color: var(--color-text-secondary);
  font-size: var(--font-size-small);
}

.count-split {
  margin-left: 8px;
  color: var(--color-text-placeholder);
}

.fee-type-table-wrap {
  height: 520px;
  min-width: 0;
}

.fee-type-table-wrap :deep(.el-table .cell) {
  padding: 0 10px;
}

.fee-type-table-wrap :deep(.el-table__header .cell) {
  white-space: nowrap;
}

.fee-type-table-wrap :deep(.remark-col .cell) {
  white-space: normal;
  line-height: 1.5;
  padding-top: 6px;
  padding-bottom: 6px;
}

.cell-strong {
  font-weight: var(--font-weight-medium);
  color: var(--color-text-primary);
}

.cell-muted {
  color: var(--color-text-placeholder);
}

.cell-source {
  color: var(--color-text-regular);
}

.enable-switch {
  --el-switch-on-color: var(--color-primary);
}

.enable-switch.is-checked :deep(.el-switch__core) {
  background-color: var(--color-primary);
  border-color: var(--color-primary);
}

.mono {
  font-family: var(--font-family-mono, ui-monospace, SFMono-Regular, Menlo, monospace);
}

.remark-cell {
  display: block;
  white-space: normal;
  word-break: break-all;
  line-height: 1.5;
  color: var(--color-text-secondary);
}

.fee-type-tips {
  padding-top: 12px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.tip-line {
  font-size: var(--font-size-extra-small);
  line-height: 1.6;
  padding: 6px 10px;
  border-radius: var(--radius-xs);
}

.tip-line--info {
  color: var(--color-text-secondary);
  background: var(--color-bg-page);
}

.tip-line--warn {
  color: #8a5a00;
  background: #fff7e6;
}

.full-width {
  width: 100%;
}

.form-hint {
  margin-left: 10px;
  color: var(--color-text-placeholder);
  font-size: var(--font-size-extra-small);
}

.dialog-tip {
  margin-top: 4px;
  padding: 8px 10px;
  border-radius: var(--radius-xs);
  background: var(--color-bg-page);
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
  line-height: 1.6;
}
</style>
