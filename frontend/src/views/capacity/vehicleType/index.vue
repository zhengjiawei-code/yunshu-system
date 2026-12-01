<template>
  <div class="page-container">
    <div class="page-header">
      <div>
        <h2 class="page-header__title">车型管理</h2>
        <p class="page-header__desc">维护车型名称、车长与使用范围；被车辆引用时不可删除</p>
      </div>
    </div>

    <div class="page-content">
      <div class="filter-bar">
        <el-input
          v-model="filters.keyword"
          clearable
          placeholder="车型名称"
          class="filter-input"
          @keyup.enter="handleQuery"
          @clear="handleQuery"
        />
        <el-select v-model="filters.usageScope" clearable placeholder="使用范围" class="filter-select">
          <el-option v-for="item in USAGE_SCOPE_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-select v-model="filters.status" clearable placeholder="状态" class="filter-select">
          <el-option label="启用" :value="true" />
          <el-option label="停用" :value="false" />
        </el-select>
        <el-button type="primary" @click="handleQuery">查询</el-button>
        <el-button @click="resetFilters">重置</el-button>
      </div>

      <div class="action-bar">
        <div class="action-left">
          <el-button v-if="canAdd" type="primary" @click="openCreate">新增车型</el-button>
        </div>
        <div class="action-right">
          <el-pagination
            v-model:current-page="page"
            v-model:page-size="pageSize"
            class="table-pager"
            size="small"
            background
            :total="total"
            :page-sizes="[20, 50, 100]"
            layout="total, sizes, prev, pager, next"
            @current-change="load"
            @size-change="handleSizeChange"
          />
        </div>
      </div>

      <div class="table-wrap">
        <el-table v-loading="loading" :data="rows" border stripe height="100%" empty-text="暂无车型">
          <el-table-column prop="modelName" label="车型名称" min-width="160" show-overflow-tooltip />
          <el-table-column prop="lengthM" label="车长(米)" width="100" align="right" />
          <el-table-column prop="deptName" label="归属部门" min-width="140" show-overflow-tooltip />
          <el-table-column label="使用范围" width="130">
            <template #default="{ row }">
              <el-tag size="small" effect="plain">{{ row.usageScopeText || labelOf(USAGE_SCOPE_OPTIONS, row.usageScope) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="row.status ? 'success' : 'info'" size="small">
                {{ row.status ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="sortOrder" label="排序" width="80" align="center" />
          <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
          <el-table-column label="修改人/时间" min-width="180">
            <template #default="{ row }">
              <div class="cell-stack">
                <span>{{ row.updateByName || '—' }}</span>
                <span class="cell-sub">{{ row.updateTime || '—' }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="180" fixed="right" align="center">
            <template #default="{ row }">
              <el-button v-if="canEdit" link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
              <el-button v-if="canEdit" link type="warning" size="small" @click="toggleStatus(row)">
                {{ row.status ? '停用' : '启用' }}
              </el-button>
              <el-button v-if="canRemove" link type="danger" size="small" @click="handleDelete(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑车型' : '新增车型'" width="560px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px" @submit.prevent>
        <el-form-item label="车型名称" prop="modelName">
          <el-input v-model="form.modelName" maxlength="20" show-word-limit placeholder="如 9.6 米厢车" />
        </el-form-item>
        <el-form-item label="车长(米)" prop="lengthM">
          <el-input-number v-model="form.lengthM" :min="0.1" :max="99.9" :precision="1" :controls="false" class="w-full" />
        </el-form-item>
        <el-form-item label="使用范围" prop="usageScope">
          <el-select v-model="form.usageScope" class="w-full">
            <el-option v-for="item in USAGE_SCOPE_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.usageScope === 4" label="可用机构" prop="scopeDeptIds">
          <el-select v-model="form.scopeDeptIds" multiple filterable collapse-tags class="w-full" placeholder="选择可用机构">
            <el-option v-for="item in deptOptions" :key="item.id" :label="item.deptName" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sortOrder" :min="0" :controls="false" class="w-full" />
        </el-form-item>
        <el-form-item label="状态">
          <el-switch v-model="form.status" active-text="启用" inactive-text="停用" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="3" maxlength="500" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  createVehicleModel,
  deleteVehicleModel,
  getCapacityDeptOptions,
  getVehicleModelDetail,
  getVehicleModelPage,
  updateVehicleModel,
  updateVehicleModelStatus
} from '@/api/capacity'
import type { DeptOption, VehicleModelQueryParams, VehicleModelVO } from '@/types/capacity'
import { USAGE_SCOPE_OPTIONS, labelOf } from '@/utils/capacityDict'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()
const canAdd = computed(() => userStore.hasPerm('capacity:vehicle_model:add'))
const canEdit = computed(() => userStore.hasPerm('capacity:vehicle_model:edit'))
const canRemove = computed(() => userStore.hasPerm('capacity:vehicle_model:remove'))

const filters = reactive<{ keyword: string; usageScope: number | ''; status: boolean | '' }>({
  keyword: '',
  usageScope: '',
  status: ''
})
const page = ref(1)
const pageSize = ref(20)
const total = ref(0)
const loading = ref(false)
const rows = ref<VehicleModelVO[]>([])

const dialogVisible = ref(false)
const saving = ref(false)
const formRef = ref<FormInstance>()
const deptOptions = ref<DeptOption[]>([])
const form = reactive({
  id: null as number | null,
  modelName: '',
  lengthM: 9.6,
  usageScope: 1,
  scopeDeptIds: [] as number[],
  sortOrder: 0,
  status: true,
  remark: ''
})

const rules: FormRules = {
  modelName: [{ required: true, message: '请输入车型名称', trigger: 'blur' }],
  lengthM: [{ required: true, message: '请输入车长', trigger: 'blur' }],
  usageScope: [{ required: true, message: '请选择使用范围', trigger: 'change' }],
  scopeDeptIds: [
    {
      validator: (_rule, value, callback) => {
        if (form.usageScope === 4 && (!value || value.length === 0)) {
          callback(new Error('请选择自定义可用机构'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ]
}

async function load() {
  loading.value = true
  try {
    const params: VehicleModelQueryParams = { pageNum: page.value, pageSize: pageSize.value }
    if (filters.keyword.trim()) params.keyword = filters.keyword.trim()
    if (filters.usageScope !== '') params.usageScope = filters.usageScope
    if (filters.status !== '') params.status = filters.status
    const data = await getVehicleModelPage(params)
    rows.value = data.records || []
    total.value = data.total || 0
  } catch {
    // 请求层已提示
  } finally {
    loading.value = false
  }
}

function handleQuery() {
  page.value = 1
  void load()
}

function resetFilters() {
  filters.keyword = ''
  filters.usageScope = ''
  filters.status = ''
  handleQuery()
}

function handleSizeChange() {
  page.value = 1
  void load()
}

async function ensureDeptOptions() {
  if (deptOptions.value.length) return
  try {
    deptOptions.value = await getCapacityDeptOptions()
  } catch {
    deptOptions.value = []
  }
}

function resetForm() {
  form.id = null
  form.modelName = ''
  form.lengthM = 9.6
  form.usageScope = 1
  form.scopeDeptIds = []
  form.sortOrder = 0
  form.status = true
  form.remark = ''
}

async function openCreate() {
  resetForm()
  await ensureDeptOptions()
  dialogVisible.value = true
}

async function openEdit(row: VehicleModelVO) {
  await ensureDeptOptions()
  try {
    const detail = await getVehicleModelDetail(row.id)
    form.id = detail.id
    form.modelName = detail.modelName
    form.lengthM = Number(detail.lengthM ?? 0)
    form.usageScope = detail.usageScope
    form.scopeDeptIds = detail.scopeDeptIds || []
    form.sortOrder = detail.sortOrder || 0
    form.status = detail.status !== false
    form.remark = detail.remark || ''
    dialogVisible.value = true
  } catch {
    // 请求层已提示
  }
}

async function submit() {
  if (!formRef.value) return
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  saving.value = true
  try {
    const payload = {
      modelName: form.modelName.trim(),
      lengthM: Number(form.lengthM),
      usageScope: form.usageScope,
      scopeDeptIds: form.usageScope === 4 ? form.scopeDeptIds : [],
      sortOrder: form.sortOrder || 0,
      status: form.status,
      remark: form.remark?.trim() || null
    }
    if (form.id) {
      await updateVehicleModel(form.id, payload)
      ElMessage.success('车型已更新')
    } else {
      await createVehicleModel(payload)
      ElMessage.success('车型已新增')
    }
    dialogVisible.value = false
    await load()
  } catch {
    // 请求层已提示
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row: VehicleModelVO) {
  try {
    await updateVehicleModelStatus(row.id, !row.status)
    ElMessage.success('状态已更新')
    await load()
  } catch {
    // 请求层已提示
  }
}

async function handleDelete(row: VehicleModelVO) {
  try {
    await ElMessageBox.confirm(`确认删除车型「${row.modelName}」？被车辆引用时将无法删除。`, '删除确认', {
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await deleteVehicleModel(row.id)
    ElMessage.success('已删除')
    await load()
  } catch {
    // 请求层已提示
  }
}

onMounted(load)
</script>

<style scoped>
.filter-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}

.filter-input {
  width: 220px;
}

.filter-select {
  width: 140px;
}

.table-wrap {
  flex: 1;
  min-height: 0;
}

.cell-stack {
  display: flex;
  flex-direction: column;
  line-height: 18px;
}

.cell-sub {
  color: var(--color-text-secondary);
  font-size: 12px;
}

.w-full {
  width: 100%;
}
</style>
