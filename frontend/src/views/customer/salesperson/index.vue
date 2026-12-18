<template>
  <div class="page-container">
    <div class="page-header">
      <div>
        <h2 class="page-header__title">业务员管理</h2>
        <p class="page-header__desc">维护业务员姓名、电话、所属组织；列头可筛选、排序，支持列配置、导出与单元格复制</p>
      </div>
    </div>

    <div class="page-content">
      <div class="action-bar">
        <div class="action-left">
          <el-button type="primary" @click="openCreate">新增业务员</el-button>
        </div>
        <div class="action-right">
          <el-button class="tool-reset" @click="resetFilters">重置</el-button>
          <ExportActions
            :selected-count="selectedIds.length"
            :exporting="exporting"
            @export-all="handleExport()"
            @export-selected="handleExport(selectedIds)"
          />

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

      <div class="table-wrap">
        <smart-table
          ref="tableRef"
          v-loading="loading"
          :data="rows"
          row-key="id"
          height="100%"
          border
          scrollbar-always-on
          show-overflow-tooltip
          persist-key="customer:salesperson"
          :column-order="columnOrder"
          :column-hidden="hiddenKeys"
          :column-sortable="sortableMap"
          class="salesperson-table"
          empty-text="暂无匹配的业务员"
          @sort-change="handleSortChange"
          @selection-change="onSelectionChange"
        >
          <el-table-column type="index" label="序号" width="60" align="center" fixed="left" :index="indexMethod" />

          <el-table-column
            v-for="def in visibleColumns"
            :key="def.key"
            :prop="def.prop"
            :label="def.label"
            :width="def.width"
            :min-width="def.width ? undefined : 140"
            :align="def.align"
            :fixed="def.key === 'salespersonName' ? 'left' : undefined"
          >
            <template #header>
              <div class="col-head">
                <span class="col-head__label">{{ def.label }}</span>
                <column-filter
                  v-if="col(def.key).filterType !== 'none'"
                  v-model="filters[def.key]"
                  :type="col(def.key).filterType"
                  :select-multiple="col(def.key).selectMultiple ?? false"
                  :options="def.filterOptions"
                  @change="onFilterChange"
                />
              </div>
            </template>
            <template #default="{ row }">
              <el-tag v-if="def.key === 'status'" :type="row.status === 1 ? 'success' : 'danger'" size="small">
                {{ row.status === 1 ? '启用' : '停用' }}
              </el-tag>
              <span v-else-if="def.key === 'updateTime'">{{ formatDateTime(row.updateTime) }}</span>
              <span v-else>{{ cellText(row[def.key]) }}</span>
            </template>
          </el-table-column>

          <el-table-column label="操作" width="210" fixed="right" align="center">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
              <el-button link type="primary" size="small" @click="toggleStatus(row)">
                {{ row.status === 1 ? '停用' : '启用' }}
              </el-button>
              <el-button link type="danger" size="small" @click="remove(row)">删除</el-button>
            </template>
          </el-table-column>
        </smart-table>
      </div>
    </div>

    <page-drawer v-model="drawerVisible" :title="editingId ? '编辑业务员' : '新增业务员'" :size="520">
      <el-form ref="formRef" v-loading="submitting" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="业务员姓名" prop="salespersonName">
          <el-input v-model="form.salespersonName" maxlength="50" />
        </el-form-item>
        <el-form-item label="电话">
          <el-input v-model="form.phone" maxlength="20" />
        </el-form-item>
        <el-form-item label="所属组织" prop="deptId">
          <el-select v-model="form.deptId" class="full" placeholder="默认当前机构">
            <el-option v-for="item in deptOptions" :key="item.id" :label="item.label" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="3" maxlength="500" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="drawerVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </page-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import SmartTable from '@/components/base/SmartTable.vue'
import PageDrawer from '@/components/base/PageDrawer.vue'
import ExportActions from '@/components/base/ExportActions.vue'
import ColumnFilter from '@/components/base/ColumnFilter.vue'
import ColumnSettingTrigger from '@/components/base/ColumnSettingTrigger.vue'
import type { ColumnDef, ColumnItemState } from '@/composables/useColumnConfig'
import { useColumnConfig } from '@/composables/useColumnConfig'
import { useUserStore } from '@/stores/user'
import { getManageScope } from '@/api/system/dept'
import type { ManageScopeNode } from '@/types/dept'
import {
  createSalesperson,
  deleteSalesperson,
  exportSalespersons,
  getSalespersonDetail,
  getSalespersonPage,
  updateSalesperson,
  updateSalespersonStatus
} from '@/api/salesperson'
import { downloadCsv, exportStamp } from '@/utils/download'
import { formatDateTime } from '@/utils/operationDict'
import type { SalespersonRecord, SalespersonSavePayload } from '@/types/customer'

defineOptions({ name: 'CustomerSalesperson' })

const userStore = useUserStore()

const deptFilterOptions = reactive<{ label: string; value: number }[]>([])

const schema: ColumnDef[] = [
  { key: 'salespersonName', label: '业务员姓名', prop: 'salespersonName', minWidth: 160, filterType: 'text' },
  { key: 'phone', label: '电话', prop: 'phone', minWidth: 150, filterType: 'text' },
  {
    key: 'deptName',
    label: '所属组织',
    prop: 'deptName',
    minWidth: 160,
    filterType: 'select',
    filterOptions: deptFilterOptions,
    sortable: false
  },
  {
    key: 'status',
    label: '状态',
    prop: 'status',
    width: 90,
    align: 'center',
    filterType: 'select',
    filterOptions: [
      { label: '启用', value: '1' },
      { label: '停用', value: '0' }
    ]
  },
  { key: 'remark', label: '备注', prop: 'remark', minWidth: 180, filterType: 'text', sortable: false },
  { key: 'updateTime', label: '修改时间', prop: 'updateTime', width: 170, filterType: 'daterange' }
]

const {
  states,
  loading: columnLoading,
  saving: columnSaving,
  col,
  isVisible,
  columnOrder,
  hiddenKeys,
  sortableMap,
  load: loadColumnConfig,
  save: saveColumnConfig,
  reset: resetColumnConfig
} = useColumnConfig('customer:salesperson', schema)

const tableRef = ref<InstanceType<typeof SmartTable>>()
const rows = ref<SalespersonRecord[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const loading = ref(false)
const exporting = ref(false)
const selectedIds = ref<number[]>([])
const filters = reactive<Record<string, any>>({})
const sortState = reactive<{ sortBy?: string; sortOrder?: 'asc' | 'desc' }>({
  sortBy: undefined,
  sortOrder: undefined
})

const deptOptions = ref<{ id: number; label: string }[]>([])

const drawerVisible = ref(false)
const submitting = ref(false)
const editingId = ref<number>()
const formRef = ref<FormInstance>()
const form = reactive<SalespersonSavePayload>({
  salespersonName: '',
  phone: '',
  deptId: userStore.currentOrgId || undefined,
  status: 1,
  remark: ''
})

const rules: FormRules = {
  salespersonName: [{ required: true, message: '请输入业务员姓名', trigger: 'blur' }],
  deptId: [{ required: true, message: '请选择所属组织', trigger: 'change' }]
}

const visibleColumns = computed(() => schema.filter((item) => isVisible(item.key)))

function cellText(value: unknown) {
  if (value === null || value === undefined || value === '') return '—'
  return value
}

function flatten(nodes: ManageScopeNode[], prefix = ''): { id: number; label: string }[] {
  const result: { id: number; label: string }[] = []
  for (const node of nodes) {
    result.push({ id: node.id, label: prefix + node.deptName })
    if (node.children?.length) result.push(...flatten(node.children, prefix + '　'))
  }
  return result
}

function initFilters() {
  schema.forEach((item) => {
    if (item.filterType === 'daterange' || (item.filterType === 'select' && item.selectMultiple)) {
      filters[item.key] = []
    } else {
      filters[item.key] = undefined
    }
  })
}

function buildFilterParams(): Record<string, string> {
  const params: Record<string, string> = {}
  schema.forEach((item) => {
    if (!isVisible(item.key)) return
    const value = filters[item.key]
    if (item.filterType === 'daterange') {
      const [start, end] = Array.isArray(value) ? value : []
      if (start || end) params[`f_${item.key}`] = `${start || ''}~${end || ''}`
      return
    }
    if (Array.isArray(value)) {
      if (value.length) params[`f_${item.key}`] = value.join(',')
      return
    }
    if (value !== undefined && value !== null && String(value).trim() !== '') {
      params[`f_${item.key}`] = String(value).trim()
    }
  })
  return params
}

function indexMethod(index: number): number {
  return (page.value - 1) * pageSize.value + index + 1
}

async function loadPage() {
  loading.value = true
  try {
    const result = await getSalespersonPage({
      ...buildFilterParams(),
      page: page.value,
      pageSize: pageSize.value,
      sortBy: sortState.sortBy,
      sortOrder: sortState.sortOrder
    })
    rows.value = result.records || []
    total.value = result.total || 0
  } catch (error) {
    rows.value = []
    total.value = 0
    ElMessage.error((error as { message?: string })?.message || '业务员列表加载失败')
  } finally {
    loading.value = false
  }
}

function handleSizeChange() {
  page.value = 1
  void loadPage()
}

function handleSortChange({ prop, order }: { prop?: string; order?: 'ascending' | 'descending' | null }) {
  if (!order || !prop) {
    sortState.sortBy = undefined
    sortState.sortOrder = undefined
  } else {
    sortState.sortBy = prop
    sortState.sortOrder = order === 'ascending' ? 'asc' : 'desc'
  }
  page.value = 1
  void loadPage()
}

let textTimer: ReturnType<typeof setTimeout> | undefined

function onFilterChange() {
  if (textTimer) clearTimeout(textTimer)
  textTimer = setTimeout(() => {
    page.value = 1
    void loadPage()
  }, 300)
}

function resetFilters() {
  initFilters()
  sortState.sortBy = undefined
  sortState.sortOrder = undefined
  tableRef.value?.getTable()?.clearSort()
  page.value = 1
  void loadPage()
}

function onStatesUpdate(next: ColumnItemState[]) {
  states.value = next
}

async function handleColumnSave() {
  await saveColumnConfig()
}

async function handleColumnReset() {
  await resetColumnConfig()
  tableRef.value?.resetColumnWidths()
  page.value = 1
  void loadPage()
}

/** 导出：后端按当前筛选全量导出；传 ids 时只导勾选记录 */
async function handleExport(ids?: number[]) {
  if (exporting.value) return
  exporting.value = true
  try {
    const params = buildFilterParams() as Record<string, unknown>
    if (ids && ids.length) params.ids = ids.join(',')
    const blob = await exportSalespersons(params)
    downloadCsv(blob, `业务员管理_${exportStamp()}.csv`)
  } catch (error) {
    const message = (error as { message?: string })?.message
    if (message) ElMessage.error(message)
  } finally {
    exporting.value = false
  }
}

function onSelectionChange(selection: SalespersonRecord[]) {
  selectedIds.value = selection.map((row) => row.id)
}

function resetForm() {
  form.salespersonName = ''
  form.phone = ''
  form.deptId = userStore.currentOrgId || undefined
  form.status = 1
  form.remark = ''
  editingId.value = undefined
  formRef.value?.clearValidate()
}

function openCreate() {
  resetForm()
  drawerVisible.value = true
}

async function openEdit(row: SalespersonRecord) {
  resetForm()
  editingId.value = row.id
  drawerVisible.value = true
  try {
    const detail = await getSalespersonDetail(row.id)
    form.salespersonName = detail.salespersonName
    form.phone = detail.phone || ''
    form.deptId = detail.deptId
    form.status = detail.status
    form.remark = detail.remark || ''
  } catch (error) {
    ElMessage.error((error as { message?: string })?.message || '业务员详情加载失败')
  }
}

async function submit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const payload: SalespersonSavePayload = {
      salespersonName: form.salespersonName.trim(),
      phone: form.phone?.trim() || undefined,
      deptId: form.deptId,
      status: form.status,
      remark: form.remark?.trim() || undefined
    }
    if (editingId.value) {
      await updateSalesperson(editingId.value, payload)
      ElMessage.success('保存成功')
    } else {
      await createSalesperson(payload)
      ElMessage.success('新增成功')
    }
    drawerVisible.value = false
    await loadPage()
  } catch (error) {
    ElMessage.error((error as { message?: string })?.message || '保存失败')
  } finally {
    submitting.value = false
  }
}

async function toggleStatus(row: SalespersonRecord) {
  try {
    await updateSalespersonStatus(row.id, row.status === 1 ? 0 : 1)
    ElMessage.success('状态已更新')
    await loadPage()
  } catch (error) {
    ElMessage.error((error as { message?: string })?.message || '操作失败')
  }
}

async function remove(row: SalespersonRecord) {
  try {
    await ElMessageBox.confirm(`确定删除业务员「${row.salespersonName}」吗？`, '删除确认', { type: 'warning' })
    await deleteSalesperson(row.id)
    ElMessage.success('删除成功')
    await loadPage()
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error((error as { message?: string })?.message || '删除失败')
    }
  }
}

onMounted(async () => {
  initFilters()
  void loadColumnConfig()
  try {
    const scope = await getManageScope()
    const options = flatten(scope.tree || [])
    deptOptions.value = options
    deptFilterOptions.splice(0, deptFilterOptions.length,
      ...options.map((item) => ({ label: item.label, value: item.id })))
  } catch {
    // 机构下拉失败不阻断列表
  }
  await loadPage()
})
</script>

<style scoped>
.table-wrap {
  flex: 1;
  min-height: 0;
}

.salesperson-table :deep(.el-table__header th) {
  height: 61px;
  padding: 2px 0;
}

.salesperson-table :deep(.el-table__header th .cell) {
  overflow: visible;
  line-height: 1.4;
}

.col-head {
  display: flex;
  flex-direction: column;
  gap: 4px;
  align-items: stretch;
}

.col-head__label {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  font-weight: var(--font-weight-medium);
}

.table-pager {
  margin-left: 4px;
}

.full {
  width: 100%;
}
</style>
