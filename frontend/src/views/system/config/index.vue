<template>
  <div class="page-container">
    <div class="page-header">
      <div>
        <h2 class="page-header__title">系统配置</h2>
        <p class="page-header__desc">系统级基础参数配置</p>
      </div>
    </div>

    <div class="page-content system-config">
      <el-tabs v-model="activeTab" class="config-tabs">
        <el-tab-pane label="基础配置" name="basic">
          <div class="ratio-panel">
            <div class="ratio-tip">
              <span class="ratio-tip__item">
                平台兜底重泡比：<b>1:{{ platformNText }}</b>
                <span class="ratio-tip__sub">（{{ platformRatio.toFixed(2) }} kg/m³）</span>
              </span>
              <span class="ratio-tip__item">
                1:N 表示 1 吨占 N 个方；取数顺序：线路 → 运单所属公司 → 平台兜底
              </span>
            </div>

            <el-table
              v-loading="loading"
              :data="rows"
              row-key="companyDeptId"
              border
              class="ratio-table"
              empty-text="暂无可维护的公司"
            >
              <el-table-column prop="companyName" label="公司" min-width="200" />
              <el-table-column label="重泡比(1:N)" width="220">
                <template #default="{ row }">
                  <el-input
                    v-model="row.draftN"
                    :disabled="!canEdit || !row.editable"
                    placeholder="如 4"
                    class="ratio-input"
                  >
                    <template #prepend>1:</template>
                  </el-input>
                </template>
              </el-table-column>
              <el-table-column label="生效值" width="150" align="right">
                <template #default="{ row }">
                  {{ effectiveText(row) }}
                </template>
              </el-table-column>
            </el-table>

            <div class="ratio-actions">
              <el-button
                type="primary"
                :disabled="!canEdit"
                :loading="saving"
                @click="handleSave"
              >保存</el-button>
              <el-button :loading="loading" @click="load">刷新</el-button>
              <span class="ratio-actions__hint">保存后仅影响之后的分摊重算，已落库的历史分摊不回溯</span>
            </div>
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getCompanyRatios, saveCompanyRatio, saveCompanyRatios } from '@/api/system/volumeRatio'
import type { CompanyRatioInfo, CompanyRatioRow } from '@/types/volumeRatio'
import { useUserStore } from '@/stores/user'
import { formatRatioN, nToRatio, ratioToN, validateRatioN } from '@/utils/volumeRatio'

defineOptions({ name: 'SystemConfig' })

const userStore = useUserStore()
const activeTab = ref('basic')
const loading = ref(false)
const saving = ref(false)
const info = ref<CompanyRatioInfo | null>(null)

type EditableRow = CompanyRatioRow & { draftN: string; originalN: string }

const rows = ref<EditableRow[]>([])

const platformRatio = computed(() => info.value?.platformRatio ?? 333)
const platformNText = computed(() => (ratioToN(platformRatio.value) ?? 0).toFixed(2))

const canEdit = computed(() => userStore.hasPerm('system:config:ratio:edit'))

function isDirty(row: EditableRow): boolean {
  return row.draftN.trim() !== row.originalN
}

function effectiveText(row: EditableRow): string {
  if (!isDirty(row)) return formatRatioN(row.effectiveRatio)
  return formatRatioN(nToRatio(row.draftN), '请填写')
}

/** 提交用系数：改动过的按 1:N 换算，未改动的沿用库内值 */
function ratioOf(row: EditableRow): number | null {
  if (!isDirty(row)) return row.volumeWeightRatio ?? row.effectiveRatio
  return nToRatio(row.draftN)
}

async function load() {
  loading.value = true
  try {
    const data = await getCompanyRatios()
    info.value = data
    rows.value = (data.companies || []).map((item) => {
      const n = ratioToN(item.volumeWeightRatio ?? item.effectiveRatio)
      const nText = n === null ? '' : n.toFixed(2)
      return { ...item, draftN: nText, originalN: nText }
    })
  } finally {
    loading.value = false
  }
}

async function handleSave() {
  if (!rows.value.length) return
  const editableRows = rows.value.filter((row) => row.editable)
  if (!editableRows.length) {
    ElMessage.warning('当前账号无可修改的公司')
    return
  }
  for (const row of editableRows) {
    const invalid = validateRatioN(row.draftN)
    if (invalid) {
      ElMessage.warning(`${row.companyName}：${invalid}`)
      return
    }
  }
  saving.value = true
  try {
    const payload = editableRows.map((row) => ({
      companyDeptId: row.companyDeptId,
      volumeWeightRatio: ratioOf(row) as number
    }))
    if (info.value?.scopeType === 'HQ') {
      await saveCompanyRatios(payload)
    } else {
      await saveCompanyRatio(payload[0])
    }
    ElMessage.success('已保存')
    await load()
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.system-config {
  overflow: hidden;
}

.config-tabs {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
}

.config-tabs :deep(.el-tabs__header) {
  margin-bottom: 10px;
}

.config-tabs :deep(.el-tabs__content) {
  flex: 1;
  min-height: 0;
  overflow: auto;
}

.ratio-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 2px 2px 8px;
}

.ratio-tip {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 20px;
  padding: 10px 14px;
  border-radius: var(--radius-md);
  background: var(--color-bg-page);
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
  line-height: 1.6;
}

.ratio-tip__item b {
  color: var(--color-text-primary);
}

.ratio-tip__sub {
  color: var(--color-text-secondary);
}

.ratio-input {
  width: 100%;
}

.ratio-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.ratio-actions__hint {
  color: var(--color-text-secondary);
  font-size: var(--font-size-extra-small);
}
</style>
