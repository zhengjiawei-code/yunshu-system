<template>
  <div class="page-container">
    <div class="page-header">
      <div>
        <h2 class="page-header__title">车辆管理</h2>
        <p class="page-header__desc">维护车辆档案、使用范围与证件；干线配载仅可选干线车，货物派送仅展示送货车</p>
      </div>
    </div>

    <div class="page-content">
      <div class="filter-bar">
        <el-input
          v-model="filters.keyword"
          clearable
          placeholder="车牌号 / 车型 / 司机"
          class="filter-input"
          @keyup.enter="handleQuery"
          @clear="handleQuery"
        />
        <el-select v-model="filters.vehicleCategory" clearable placeholder="车辆类型" class="filter-select">
          <el-option v-for="item in VEHICLE_CATEGORY_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-select v-model="filters.fleetOwnership" clearable placeholder="车队归属" class="filter-select">
          <el-option v-for="item in FLEET_OWNERSHIP_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-select v-model="filters.usageScope" clearable placeholder="使用范围" class="filter-select">
          <el-option v-for="item in USAGE_SCOPE_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-select v-model="filters.status" clearable placeholder="状态" class="filter-select-sm">
          <el-option label="启用" :value="true" />
          <el-option label="停用" :value="false" />
        </el-select>
        <el-button type="primary" @click="handleQuery">查询</el-button>
        <el-button @click="resetFilters">重置</el-button>
      </div>

      <div class="action-bar">
        <div class="action-left">
          <el-button v-if="canAdd" type="primary" @click="openCreate">新增车辆</el-button>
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
        <el-table v-loading="loading" :data="rows" border stripe height="100%" empty-text="暂无车辆">
          <el-table-column prop="plateNo" label="车牌号" width="120" fixed="left" />
          <el-table-column label="车辆类型" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="vehicleCategoryTagType(row.vehicleCategory)" size="small">
                {{ row.vehicleCategoryText || labelOf(VEHICLE_CATEGORY_OPTIONS, row.vehicleCategory) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="车型" min-width="170">
            <template #default="{ row }">
              <div class="cell-stack">
                <span>{{ row.modelName || row.vehicleType || '—' }}</span>
                <span v-if="row.modelLengthM" class="cell-sub">{{ row.modelLengthM }} 米</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column prop="vehicleLoad" label="额定重量(kg)" width="130" align="right" />
          <el-table-column prop="vehicleVolume" label="额定体积(m³)" width="130" align="right" />
          <el-table-column label="能源" width="90" align="center">
            <template #default="{ row }">{{ row.energyTypeText || labelOf(ENERGY_TYPE_OPTIONS, row.energyType) }}</template>
          </el-table-column>
          <el-table-column label="车队归属" width="100" align="center">
            <template #default="{ row }">
              {{ row.fleetOwnershipText || labelOf(FLEET_OWNERSHIP_OPTIONS, row.fleetOwnership) }}
            </template>
          </el-table-column>
          <el-table-column prop="deptName" label="归属部门" min-width="140" show-overflow-tooltip />
          <el-table-column label="使用范围" width="120">
            <template #default="{ row }">
              <el-tag size="small" effect="plain">{{ row.usageScopeText || labelOf(USAGE_SCOPE_OPTIONS, row.usageScope) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="司机" width="130">
            <template #default="{ row }">
              <div class="cell-stack">
                <span>{{ row.driverName || '—' }}</span>
                <span class="cell-sub">{{ row.driverPhone || '' }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="row.status ? 'success' : 'info'" size="small">{{ row.status ? '启用' : '停用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="修改人/时间" min-width="170">
            <template #default="{ row }">
              <div class="cell-stack">
                <span>{{ row.updateByName || '—' }}</span>
                <span class="cell-sub">{{ row.updateTime || '—' }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column prop="remark" label="备注" min-width="150" show-overflow-tooltip />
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

    <VehicleFormDrawer v-model="drawerVisible" :vehicle-id="editingId" @done="load" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import VehicleFormDrawer from './components/VehicleFormDrawer.vue'
import { deleteVehicle, getVehiclePage, updateVehicleStatus } from '@/api/capacity'
import type { VehicleQueryParams, VehicleVO } from '@/types/capacity'
import {
  ENERGY_TYPE_OPTIONS,
  FLEET_OWNERSHIP_OPTIONS,
  USAGE_SCOPE_OPTIONS,
  VEHICLE_CATEGORY_OPTIONS,
  labelOf,
  vehicleCategoryTagType
} from '@/utils/capacityDict'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()
const canAdd = computed(() => userStore.hasPerm('capacity:vehicle:add'))
const canEdit = computed(() => userStore.hasPerm('capacity:vehicle:edit'))
const canRemove = computed(() => userStore.hasPerm('capacity:vehicle:remove'))

const filters = reactive<{
  keyword: string
  vehicleCategory: number | ''
  fleetOwnership: number | ''
  usageScope: number | ''
  status: boolean | ''
}>({
  keyword: '',
  vehicleCategory: '',
  fleetOwnership: '',
  usageScope: '',
  status: ''
})

const page = ref(1)
const pageSize = ref(20)
const total = ref(0)
const loading = ref(false)
const rows = ref<VehicleVO[]>([])

const drawerVisible = ref(false)
const editingId = ref<number | null>(null)

async function load() {
  loading.value = true
  try {
    const params: VehicleQueryParams = { pageNum: page.value, pageSize: pageSize.value }
    if (filters.keyword.trim()) params.keyword = filters.keyword.trim()
    if (filters.vehicleCategory !== '') params.vehicleCategory = filters.vehicleCategory
    if (filters.fleetOwnership !== '') params.fleetOwnership = filters.fleetOwnership
    if (filters.usageScope !== '') params.usageScope = filters.usageScope
    if (filters.status !== '') params.status = filters.status
    const data = await getVehiclePage(params)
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
  filters.vehicleCategory = ''
  filters.fleetOwnership = ''
  filters.usageScope = ''
  filters.status = ''
  handleQuery()
}

function handleSizeChange() {
  page.value = 1
  void load()
}

function openCreate() {
  editingId.value = null
  drawerVisible.value = true
}

function openEdit(row: VehicleVO) {
  editingId.value = row.id
  drawerVisible.value = true
}

async function toggleStatus(row: VehicleVO) {
  try {
    await updateVehicleStatus(row.id, !row.status)
    ElMessage.success('状态已更新')
    await load()
  } catch {
    // 请求层已提示
  }
}

async function handleDelete(row: VehicleVO) {
  try {
    await ElMessageBox.confirm(`确认删除车辆「${row.plateNo}」？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteVehicle(row.id)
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
  width: 130px;
}

.filter-select-sm {
  width: 110px;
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
</style>
