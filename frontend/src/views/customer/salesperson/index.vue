<template>
  <div class="page-container">
    <div class="page-header">
      <div>
        <h2 class="page-header__title">业务员管理</h2>
        <p class="page-header__desc">维护业务员姓名、电话、所属组织；客户可按线路绑定业务员，开单自动带出</p>
      </div>
    </div>

    <div class="page-content">
      <div class="action-bar">
        <div class="action-left">
          <el-input v-model="filters.keyword" class="keyword" placeholder="姓名 / 电话" clearable @keyup.enter="search" />
          <el-select v-model="filters.status" placeholder="状态" clearable class="filter">
            <el-option label="启用" :value="1" />
            <el-option label="停用" :value="0" />
          </el-select>
          <el-button type="primary" @click="search">查询</el-button>
          <el-button @click="resetFilters">重置</el-button>
        </div>
        <div class="action-right">
          <el-button type="primary" @click="openCreate">新增业务员</el-button>
        </div>
      </div>

      <el-table v-loading="loading" :data="rows" row-key="id" border stripe height="100%">
        <el-table-column prop="salespersonName" label="业务员姓名" min-width="160" />
        <el-table-column prop="phone" label="电话" min-width="150" />
        <el-table-column prop="deptName" label="所属组织" min-width="160" />
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
              {{ row.status === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="180" />
        <el-table-column prop="updateTime" label="修改时间" width="170" />
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="primary" @click="toggleStatus(row)">
              {{ row.status === 1 ? '停用' : '启用' }}
            </el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          background
          :total="total"
          :page-sizes="[20, 50, 100]"
          layout="total, sizes, prev, pager, next"
          @current-change="loadPage"
          @size-change="handleSizeChange"
        />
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
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import PageDrawer from '@/components/base/PageDrawer.vue'
import { useUserStore } from '@/stores/user'
import { getManageScope } from '@/api/system/dept'
import type { ManageScopeNode } from '@/types/dept'
import {
  createSalesperson,
  deleteSalesperson,
  getSalespersonDetail,
  getSalespersonPage,
  updateSalesperson,
  updateSalespersonStatus
} from '@/api/salesperson'
import type { SalespersonRecord, SalespersonSavePayload } from '@/types/customer'

defineOptions({ name: 'CustomerSalesperson' })

const userStore = useUserStore()
const rows = ref<SalespersonRecord[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)
const loading = ref(false)
const filters = reactive<{ keyword: string; status?: number }>({ keyword: '' })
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

function flatten(nodes: ManageScopeNode[], prefix = ''): { id: number; label: string }[] {
  const result: { id: number; label: string }[] = []
  for (const node of nodes) {
    result.push({ id: node.id, label: prefix + node.deptName })
    if (node.children?.length) result.push(...flatten(node.children, prefix + '　'))
  }
  return result
}

async function loadPage() {
  loading.value = true
  try {
    const result = await getSalespersonPage({
      keyword: filters.keyword.trim() || undefined,
      status: filters.status,
      pageNum: page.value,
      pageSize: pageSize.value
    })
    rows.value = result.records
    total.value = result.total
  } catch (error) {
    ElMessage.error((error as { message?: string })?.message || '业务员列表加载失败')
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  loadPage()
}
function resetFilters() {
  filters.keyword = ''
  filters.status = undefined
  search()
}
function handleSizeChange() {
  page.value = 1
  loadPage()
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
  try {
    const scope = await getManageScope()
    deptOptions.value = flatten(scope.tree || [])
  } catch {
    // 机构下拉失败不阻断列表
  }
  await loadPage()
})
</script>

<style scoped>
.keyword {
  width: 220px;
}
.filter {
  width: 120px;
}
.pager {
  display: flex;
  justify-content: flex-end;
  padding: 12px 0;
}
.full {
  width: 100%;
}
</style>
