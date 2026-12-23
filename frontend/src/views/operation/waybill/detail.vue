<template>
  <div class="detail-page">
    <div class="detail-head">
      <div class="head-left">
        <el-button link :icon="ArrowLeft" @click="goBack">返回</el-button>
        <span class="detail-no">{{ waybill?.waybillNo || '运单详情' }}</span>
        <el-tag v-if="waybill" size="small" effect="light" :type="statusTagType(waybill.displayStatus ?? waybill.status)">
          {{ statusText(waybill.displayStatus ?? waybill.status) }}
        </el-tag>
        <span v-if="waybill?.isChild === 1" class="chip">子单 · 母单 {{ waybill?.parentNo || '—' }}</span>
        <span v-else-if="detail?.childCount" class="chip">母单 · {{ detail?.childCount }} 个子单</span>
      </div>

      <div class="head-right">
        <el-tooltip
          :disabled="!amendBlockedReason"
          :content="amendBlockedReason || '可改单'"
          placement="top"
        >
          <span class="btn-wrap">
            <el-button type="primary" :disabled="!waybill || !!amendBlockedReason" @click="goAmend">
              改单
            </el-button>
          </span>
        </el-tooltip>
        <el-tooltip :disabled="waybill?.status !== 900" content="该运单已作废" placement="top">
          <span class="btn-wrap">
            <el-button
              type="danger"
              plain
              :disabled="!waybill || waybill.status === 900"
              @click="openVoid"
            >
              作废
            </el-button>
          </span>
        </el-tooltip>
      </div>
    </div>

    <div v-if="waybill" class="detail-context">
      <span>开单网点：{{ waybill.deptName || '—' }}</span>
      <span>开单员：{{ waybill.createByName || '—' }}</span>
      <span>开单时间：{{ formatDateTime(waybill.createTime) }}</span>
      <span>最后更新：{{ formatDateTime(waybill.updateTime) }}</span>
    </div>

    <div v-loading="loading" class="detail-body">
      <template v-if="detail">
        <el-tabs v-model="activeTab" class="detail-tabs">
          <el-tab-pane label="运单详情" name="detail">
            <div class="tab-scroll">
              <waybill-form :model="form" :goods="detail.goods" readonly />
            </div>
          </el-tab-pane>

          <el-tab-pane
            v-if="detail.childCount > 0"
            label="子单"
            name="children"
            lazy
          >
            <div class="tab-scroll">
              <waybill-children-panel :waybill-id="idOfRoute()" />
            </div>
          </el-tab-pane>

          <el-tab-pane label="运输轨迹" name="track" lazy>
            <div class="tab-scroll">
              <waybill-track-panel :waybill-id="idOfRoute()" />
            </div>
          </el-tab-pane>

          <el-tab-pane label="核销信息" name="verify" lazy>
            <waybill-verify-panel :waybill-id="idOfRoute()" />
          </el-tab-pane>

          <el-tab-pane label="落货分成" name="landingShare" lazy>
            <div class="tab-scroll">
              <el-table
                :data="landingShare?.details || []"
                row-key="tripId"
                border
                size="small"
                empty-text="暂无落货分成（未发车或未计算）"
              >
                <el-table-column label="车次号" min-width="160">
                  <template #default="{ row }">{{ row.tripNo || '—' }}</template>
                </el-table-column>
                <el-table-column label="结算比例" width="110" align="right">
                  <template #default="{ row }">
                    {{ row.ratio === null || row.ratio === undefined ? '—' : `${row.ratio}%` }}
                  </template>
                </el-table-column>
                <el-table-column label="落货分成(元)" width="130" align="right">
                  <template #default="{ row }">
                    {{ row.amount === null || row.amount === undefined ? '—' : formatMoney(row.amount) }}
                  </template>
                </el-table-column>
                <el-table-column label="计算时间" width="170">
                  <template #default="{ row }">{{ formatDateTime(row.calcAt) }}</template>
                </el-table-column>
              </el-table>
              <div class="landing-share-total">
                合计：{{ formatMoney(landingShare?.total ?? 0) }} 元
                <span class="landing-share-tip">（发车时按网点落货分成公式计算，历史快照，以对账单为准）</span>
              </div>
            </div>
          </el-tab-pane>

          <el-tab-pane label="回单信息" name="receipt">
            <el-empty description="回单信息将在下一阶段开放" :image-size="80" />
          </el-tab-pane>

          <el-tab-pane label="签收信息" name="sign">
            <el-empty description="签收信息将在下一阶段开放" :image-size="80" />
          </el-tab-pane>

          <el-tab-pane label="改单信息" name="amend">
            <div class="tab-scroll amend-panel">
              <el-table
                :data="detail.amendLogs"
                row-key="id"
                border
                size="small"
                empty-text="暂无改单记录"
              >
                <el-table-column label="运单号" min-width="150" show-overflow-tooltip>
                  <template #default="{ row }">{{ row.waybillNo || '—' }}</template>
                </el-table-column>
                <el-table-column label="改单前后信息" min-width="240" show-overflow-tooltip>
                  <template #default="{ row }">
                    <div
                      v-for="(c, i) in row.changes"
                      :key="i"
                      class="change-line"
                      :title="`${c.label}：${c.before || '—'} → ${c.after || '—'}`"
                    >
                      <span class="change-label">{{ c.label }}：</span>
                      <span class="change-before">{{ c.before || '—' }}</span>
                      <span class="change-arrow">→</span>
                      <span class="change-after">{{ c.after || '—' }}</span>
                    </div>
                  </template>
                </el-table-column>
                <el-table-column label="改单时间" width="190" show-overflow-tooltip>
                  <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
                </el-table-column>
                <el-table-column label="修改人" width="130" show-overflow-tooltip>
                  <template #default="{ row }">{{ row.operatorName || '-' }}</template>
                </el-table-column>
              </el-table>
            </div>
          </el-tab-pane>
        </el-tabs>
      </template>

      <el-empty v-else-if="!loading" description="无权访问或运单不存在">
        <el-button type="primary" @click="goBack">返回列表</el-button>
      </el-empty>
    </div>

    <waybill-void-dialog
      v-model:visible="voidVisible"
      :waybill-id="waybill?.id"
      :waybill-no="waybill?.waybillNo"
      :status="waybill?.status"
      :version="waybill?.updateTime"
      @done="loadDetail"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, onActivated, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft } from '@element-plus/icons-vue'
import type { WaybillDetail, WaybillLandingShare } from '@/types/operation'
import { getWaybillDetail, getWaybillLandingShare } from '@/api/operation'
import {
  canAmend,
  formatDateTime,
  formatMoney,
  statusTagType,
  statusText
} from '@/utils/operationDict'
import WaybillForm, { type WaybillFormModel } from './components/WaybillForm.vue'
import WaybillChildrenPanel from './components/WaybillChildrenPanel.vue'
import WaybillTrackPanel from './components/WaybillTrackPanel.vue'
import WaybillVoidDialog from './components/WaybillVoidDialog.vue'
import WaybillVerifyPanel from './components/WaybillVerifyPanel.vue'

defineOptions({ name: 'OperationWaybillDetail' })

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const detail = ref<WaybillDetail | null>(null)
const waybill = ref<WaybillDetail['waybill'] | null>(null)
const form = reactive<WaybillFormModel>({})
const activeTab = ref('detail')
const voidVisible = ref(false)

/* ---------- 落货分成（懒加载：切到该 Tab 才请求） ---------- */
const landingShare = ref<WaybillLandingShare | null>(null)
const landingShareLoading = ref(false)

async function loadLandingShare() {
  if (landingShareLoading.value) return
  landingShareLoading.value = true
  try {
    landingShare.value = await getWaybillLandingShare(idOfRoute())
  } catch {
    landingShare.value = null
  } finally {
    landingShareLoading.value = false
  }
}

watch(activeTab, (tab) => {
  if (tab === 'landingShare' && !landingShare.value) {
    void loadLandingShare()
  }
})

/** 不允许改单的原因；为空表示可改。子单统一不开放改单。 */
const amendBlockedReason = computed(() => {
  if (!waybill.value) return ''
  if (waybill.value.isChild === 1) return '子单不允许改单，请修改所属母单'
  if (!canAmend(waybill.value.status)) return '仅 20 已揽收 ~ 90 末端到车 可改单'
  return ''
})

function idOfRoute(): number {
  return Number(route.params.id)
}

async function loadDetail() {
  loading.value = true
  try {
    const result = await getWaybillDetail(idOfRoute())
    detail.value = result
    waybill.value = result.waybill
    Object.assign(form, result.waybill)
  } catch {
    detail.value = null
    waybill.value = null
  } finally {
    loading.value = false
  }
}

function goBack() {
  router.push('/operation/waybill')
}

function goAmend() {
  if (!waybill.value || amendBlockedReason.value) return
  router.push(`/operation/waybill/${waybill.value.id}/amend`)
}

function openVoid() {
  if (!waybill.value || waybill.value.status === 900) return
  voidVisible.value = true
}

onMounted(loadDetail)

let activatedOnce = false

/** keep-alive 下从改单页返回时组件被复用，重新拉取以确保详情与改单记录为最新 */
onActivated(() => {
  if (activatedOnce) loadDetail()
  else activatedOnce = true
})
</script>

<style scoped>
.detail-page {
  display: flex;
  flex-direction: column;
  height: 100%;
  padding: 10px 12px 0;
  box-sizing: border-box;
}

.detail-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex: none;
  padding-bottom: 8px;
}

.head-left {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.detail-no {
  font-size: 16px;
  font-weight: var(--font-weight-medium);
  color: var(--color-text-primary);
  font-family: var(--font-family-number);
}

.chip {
  padding: 1px 8px;
  border-radius: 10px;
  background: var(--color-bg-subtle);
  color: var(--color-text-secondary);
  font-size: 12px;
}

.head-right {
  display: flex;
  gap: 8px;
  flex: none;
}

.btn-wrap {
  display: inline-flex;
}

.detail-context {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 18px;
  flex: none;
  padding: 6px 10px;
  margin-bottom: 8px;
  border-radius: 4px;
  background: var(--color-bg-subtle);
  color: var(--color-text-secondary);
  font-size: 12px;
}

.detail-body {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.detail-tabs {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.detail-tabs :deep(.el-tabs__content) {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

.detail-tabs :deep(.el-tab-pane) {
  height: 100%;
}

.tab-scroll {
  height: 100%;
  overflow-y: auto;
  padding-right: 4px;
}

.amend-panel {
  padding-top: 2px;
}

.landing-share-total {
  margin-top: 10px;
  font-family: var(--font-family-number);
  text-align: right;
}

.landing-share-tip {
  color: var(--color-text-placeholder);
  font-family: var(--font-family);
  font-size: 12px;
}

/* 改单信息内联展示：与 luohuo 改单信息 tab 同款（每条变更一行） */
.change-line {
  line-height: 1.9;
  /* 超长内容省略号结尾，鼠标悬浮看全文（title） */
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.change-label {
  color: var(--color-text-secondary);
}

.change-before {
  color: var(--color-text-secondary);
}

.change-arrow {
  margin: 0 6px;
  color: var(--color-text-secondary);
}

.change-after {
  color: var(--color-primary);
  font-weight: var(--font-weight-semibold);
}
</style>
