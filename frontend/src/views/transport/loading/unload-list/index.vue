<template>
  <div class="page-container">
    <div class="page-content">
      <div class="unload-filter-bar">
        <div class="filter-item">
          <span class="filter-label">关键字</span>
          <el-input
            v-model="filters.keyword"
            clearable
            class="filter-input"
            placeholder="车次号 / 子车次号 / 名称"
            @keyup.enter="handleQuery"
            @clear="handleQuery"
          />
        </div>
        <div class="filter-item">
          <span class="filter-label">子车次状态</span>
          <el-select
            v-model="filters.subStatus"
            clearable
            placeholder="全部"
            class="filter-select"
            @change="handleQuery"
          >
            <el-option
              v-for="item in SUB_STATUS_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </div>
        <div class="filter-item">
          <span class="filter-label">目的网点</span>
          <el-select
            v-model="filters.destDeptId"
            filterable
            clearable
            placeholder="全部"
            class="filter-select"
            @change="handleQuery"
          >
            <el-option
              v-for="item in deptOptions"
              :key="item.id"
              :label="item.name"
              :value="item.id"
            />
          </el-select>
        </div>
        <div class="filter-actions">
          <el-button type="primary" @click="handleQuery">查询</el-button>
          <el-button @click="resetFilters">重置</el-button>
        </div>
      </div>

      <div class="action-bar">
        <div class="action-left">
          <span class="action-hint">
            未发车车次只能查看只读作业页；已发车未到站点「卸车」先确认到站；取消卸车在作业页「已卸车」Tab 内操作
          </span>
        </div>
        <div class="action-right">
          <el-button :icon="Refresh" :loading="loading" @click="loadPage">刷新</el-button>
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

      <div class="unload-table-wrap">
        <smart-table
          v-loading="loading"
          :data="rows"
          row-key="destId"
          height="100%"
          border
          scrollbar-always-on
          show-overflow-tooltip
          :empty-text="loading ? ' ' : '暂无到货卸车数据'"
          @sort-change="handleSortChange"
        >
          <el-table-column type="index" label="序号" width="56" align="center" fixed="left" :index="indexMethod" />
          <el-table-column label="车次号" prop="tripNo" min-width="150" fixed="left" sortable="custom">
            <template #default="{ row }">
              <el-button link type="primary" size="small" class="mono" @click="goTripDetail(row)">
                {{ row.tripNo }}
              </el-button>
            </template>
          </el-table-column>
          <el-table-column label="子车次号" prop="subTripNo" min-width="160" sortable="custom">
            <template #default="{ row }">
              <span class="mono">{{ row.subTripNo || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="车次名称" prop="tripName" min-width="150" sortable="custom" />
          <el-table-column label="目的网点" prop="destDeptName" min-width="120" sortable="custom" />
          <el-table-column label="子车次状态" prop="subStatus" min-width="100" sortable="custom">
            <template #default="{ row }">
              <status-tag :type="subStatusTagType(row.subStatus)" :text="subStatusText(row.subStatus)" />
            </template>
          </el-table-column>
          <el-table-column label="到车时间" prop="arriveTime" min-width="150" sortable="custom">
            <template #default="{ row }">{{ formatDateTime(row.arriveTime) }}</template>
          </el-table-column>
          <el-table-column label="卸车时间" prop="unloadTime" min-width="150" sortable="custom">
            <template #default="{ row }">{{ formatDateTime(row.unloadTime) }}</template>
          </el-table-column>
          <el-table-column label="运单" prop="unitCount" min-width="88" align="right">
            <template #default="{ row }">{{ row.unitCount ?? 0 }} 票</template>
          </el-table-column>
          <el-table-column label="件数" prop="quantity" min-width="88" align="right">
            <template #default="{ row }">{{ formatQuantity(row.quantity) }}</template>
          </el-table-column>
          <el-table-column label="重量(kg)" prop="weight" min-width="104" align="right">
            <template #default="{ row }">{{ formatQuantity(row.weight) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="180" fixed="right" align="center">
            <template #default="{ row }">
              <div class="row-actions">
                <el-button link type="primary" size="small" @click="openWork(row, true)">查看</el-button>
                <el-button
                  v-if="row.canArrive"
                  link
                  type="primary"
                  size="small"
                  @click="openArrive(row)"
                >
                  到站
                </el-button>
                <el-button
                  v-if="row.canUnload"
                  link
                  type="primary"
                  size="small"
                  @click="handleUnload(row)"
                >
                  卸车
                </el-button>
                <el-button
                  v-if="row.canCancelArrive"
                  link
                  type="danger"
                  size="small"
                  @click="openCancelArrive(row)"
                >
                  取消到站
                </el-button>
                <span v-if="row.readonly" class="row-hint">
                  {{ row.tripStatus === 90 ? '已关闭' : '只读' }}
                </span>
              </div>
            </template>
          </el-table-column>
        </smart-table>
      </div>
    </div>

    <arrive-confirm-dialog v-model="arrive.visible" :row="arrive.row" @done="onArriveDone" />
    <cancel-arrive-dialog v-model="cancelArrive.visible" :row="cancelArrive.row" @done="loadPage" />
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import SmartTable from '@/components/base/SmartTable.vue'
import StatusTag from '@/components/base/StatusTag.vue'
import { getTripOptions, getUnloadList } from '@/api/transport'
import type { UnloadListRow } from '@/types/transport'
import { formatDateTime, formatQuantity } from '@/utils/operationDict'
import ArriveConfirmDialog from './components/ArriveConfirmDialog.vue'
import CancelArriveDialog from './components/CancelArriveDialog.vue'

defineOptions({ name: 'TransportUnloadList' })

const SUB_STATUS_OPTIONS = [
  { value: 10, label: '待发车' },
  { value: 20, label: '在途' },
  { value: 30, label: '已到站' },
  { value: 40, label: '完成卸车' }
]

const router = useRouter()
const loading = ref(false)
const rows = ref<UnloadListRow[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const deptOptions = ref<Array<{ id: number; name: string }>>([])
const sortState = reactive<{ sortBy?: string; sortOrder?: 'asc' | 'desc' }>({
  sortBy: undefined,
  sortOrder: undefined
})

const filters = reactive<{
  keyword: string
  subStatus: number | undefined
  destDeptId: number | undefined
}>({
  keyword: '',
  subStatus: undefined,
  destDeptId: undefined
})

const arrive = reactive<{ visible: boolean; row: UnloadListRow | null }>({
  visible: false,
  row: null
})
const cancelArrive = reactive<{ visible: boolean; row: UnloadListRow | null }>({
  visible: false,
  row: null
})
/** 从列表点「卸车」但未到站：到站确认后直接进入作业页 */
const pendingUnload = ref<UnloadListRow | null>(null)

function subStatusText(value?: number): string {
  return SUB_STATUS_OPTIONS.find((item) => item.value === value)?.label ?? '—'
}

function subStatusTagType(value?: number): 'primary' | 'success' | 'info' | 'warning' | 'danger' {
  if (value === 40) return 'success'
  if (value === 30) return 'primary'
  if (value === 20) return 'warning'
  return 'info'
}

function indexMethod(index: number): number {
  return (page.value - 1) * pageSize.value + index + 1
}

function buildQuery(): Record<string, unknown> {
  return {
    keyword: filters.keyword.trim() || undefined,
    subStatus: filters.subStatus,
    destDeptId: filters.destDeptId,
    page: page.value,
    pageSize: pageSize.value,
    sortBy: sortState.sortBy,
    sortOrder: sortState.sortOrder
  }
}

async function loadPage() {
  loading.value = true
  try {
    const result = await getUnloadList(buildQuery())
    rows.value = result.records || []
    total.value = result.total || 0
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

function handleSizeChange() {
  page.value = 1
  loadPage()
}

function resetFilters() {
  filters.keyword = ''
  filters.subStatus = undefined
  filters.destDeptId = undefined
  sortState.sortBy = undefined
  sortState.sortOrder = undefined
  page.value = 1
  loadPage()
}

function handleSortChange({
  prop,
  order
}: {
  prop?: string
  order?: 'ascending' | 'descending' | null
}) {
  if (!order || !prop) {
    sortState.sortBy = undefined
    sortState.sortOrder = undefined
  } else {
    sortState.sortBy = prop
    sortState.sortOrder = order === 'ascending' ? 'asc' : 'desc'
  }
  page.value = 1
  loadPage()
}

function goTripDetail(row: UnloadListRow) {
  router.push({ path: '/transport/loading/detail', query: { id: row.tripId } })
}

function openWork(row: UnloadListRow, readonly: boolean) {
  router.push({
    path: '/transport/loading/unload',
    query: {
      tripId: row.tripId,
      destId: row.destId,
      ...(readonly ? { readonly: '1' } : {})
    }
  })
}

function openArrive(row: UnloadListRow) {
  pendingUnload.value = null
  arrive.row = row
  arrive.visible = true
}

function onArriveDone() {
  const target = pendingUnload.value
  pendingUnload.value = null
  ElMessage.success('已确认到站')
  if (target) {
    openWork(target, false)
    return
  }
  loadPage()
}

function openCancelArrive(row: UnloadListRow) {
  cancelArrive.row = row
  cancelArrive.visible = true
}

function handleUnload(row: UnloadListRow) {
  if (row.subStatus < 30) {
    pendingUnload.value = row
    arrive.row = row
    arrive.visible = true
    return
  }
  openWork(row, false)
}

onMounted(async () => {
  try {
    const options = await getTripOptions('dept')
    deptOptions.value = options
      .filter((item) => !!item.name)
      .map((item) => ({ id: item.id, name: item.name as string }))
  } catch {
    // 下拉失败不阻断列表
  }
  loadPage()
})
</script>

<style scoped>
.unload-filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px 16px;
  padding-bottom: 12px;
  margin-bottom: 12px;
  border-bottom: 1px dashed var(--color-border-light);
}

.filter-item {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.filter-label {
  flex: none;
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
  white-space: nowrap;
}

.filter-input {
  width: 220px;
}

.filter-select {
  width: 150px;
}

.filter-actions {
  display: flex;
  align-items: center;
  gap: var(--spacing-sm);
  margin-left: auto;
}

.action-hint {
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
  line-height: 1.5;
}

.unload-table-wrap {
  flex: 1;
  min-width: 0;
  min-height: 0;
}

.mono {
  font-family: var(--font-family-number);
}

.row-actions {
  display: flex;
  justify-content: center;
  flex-wrap: nowrap;
  gap: 0;
}

.row-actions :deep(.el-button) {
  flex-shrink: 0;
}

.row-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}

.row-hint {
  margin-left: 6px;
  color: var(--color-text-placeholder);
  font-size: 11.5px;
  white-space: nowrap;
}

.table-pager {
  margin-left: 4px;
}
</style>
