<template>
  <div class="track-panel" v-loading="loading">
    <template v-if="data">
      <div class="track-scope">
        <span class="scope-icon">i</span>
        <div class="scope-text">
          <b>跟踪范围：开单揽收 → 客户签收。</b>
          开单即揽收；同名节点只出现一次，多段运输在节点内按「第一段 / 第二段」展开。
        </div>
        <span class="scope-chip">开单揽收起</span>
      </div>

      <div class="track-toolbar">
        <div class="stat"><b>{{ data.waybills.length }}</b><span>运单</span></div>
        <i class="stat-sep"></i>
        <div class="stat"><b>{{ validNodeCount }}</b><span>有效节点</span></div>
        <i class="stat-sep"></i>
        <div class="stat"><b>{{ tripCount }}</b><span>个车次</span></div>
        <i class="stat-sep"></i>
        <div class="stat"><b>{{ voidNodeCount }}</b><span>个已作废节点</span></div>
        <div class="toolbar-right">
          <el-switch v-model="showVoid" size="small" active-text="显示已作废节点" />
        </div>
      </div>

      <div class="metrics-card">
        <div class="metrics-grid">
          <div class="metric">
            <span class="metric-label">开单总量</span>
            <div class="metric-value">{{ data.metrics.totalQuantity }}<em>件</em></div>
            <div class="metric-sub">{{ weightText(data.metrics.totalWeight) }} · {{ volumeText(data.metrics.totalVolume) }}</div>
          </div>
          <div class="metric">
            <span class="metric-label">已配载</span>
            <div class="metric-value">{{ data.metrics.loadedQuantity }}<em>件</em></div>
            <div class="metric-sub">{{ weightText(data.metrics.loadedWeight) }} · {{ volumeText(data.metrics.loadedVolume) }}</div>
          </div>
          <div class="metric is-warning">
            <span class="metric-label">剩余未配载</span>
            <div class="metric-value">{{ data.metrics.unallocatedQuantity }}<em>件</em></div>
            <div class="metric-sub">{{ weightText(data.metrics.unallocatedWeight) }} · {{ volumeText(data.metrics.unallocatedVolume) }}</div>
          </div>
          <div class="metric">
            <span class="metric-label">已签收</span>
            <div class="metric-value">{{ data.metrics.signedQuantity }}<em>件</em></div>
            <div class="metric-sub">{{ weightText(data.metrics.signedWeight) }} · {{ volumeText(data.metrics.signedVolume) }}</div>
          </div>
          <div class="metric is-warning">
            <span class="metric-label">未送达</span>
            <div class="metric-value">{{ data.metrics.undeliveredQuantity }}<em>件</em></div>
            <div class="metric-sub">{{ weightText(data.metrics.undeliveredWeight) }} · {{ volumeText(data.metrics.undeliveredVolume) }}</div>
          </div>
        </div>
        <div class="metrics-note">
          口径：总量取 biz_waybill.quantity / weight / volume（母单开单量）；已配载取子单 biz_waybill.quantity 去重（多段不重复计件）；
          未配载 = 总量 − 子单件数；未送达 = 总量 − 已签收件数；重量/体积按件数比例分摊。
        </div>
      </div>

      <div class="track-card">
        <div class="card-head">
          <h3>分单轨迹总览</h3>
          <span class="card-sub">一行一个运单 · 同名多段节点显示最新一段与段数</span>
          <div class="legend">
            <span><i class="dot sys"></i>系统节点</span>
            <span><i class="dot void"></i>已作废</span>
            <span><i class="dash"></i>未发生</span>
          </div>
        </div>
        <el-table
          :data="data.waybills"
          size="small"
          border
          class="matrix-table"
          :row-class-name="matrixRowClass"
          @row-click="selectWaybill"
        >
          <el-table-column label="运单" min-width="200" fixed="left">
            <template #default="{ row }">
              <div class="wb-line">
                <span class="wb-tag" :class="{ parent: row.isChild === 0 }">{{ row.tag }}</span>
                <span class="wb-no">{{ row.waybillNo }}</span>
              </div>
              <div class="wb-sub">{{ row.quantity }} 件 · {{ weightText(row.weight) }} · {{ volumeText(row.volume) }}</div>
            </template>
          </el-table-column>
          <el-table-column label="当前状态" min-width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="statusTagType(row.status)" effect="light">{{ row.statusText }}</el-tag>
              <div class="cell-note">{{ statusNote(row) }}</div>
            </template>
          </el-table-column>
          <el-table-column
            v-for="col in nodeColumns"
            :key="col.code"
            :label="col.label"
            min-width="92"
          >
            <template #default="{ row }">
              <template v-if="cellNode(row, col.code)">
                <div class="cell-time">{{ shortTime(cellNode(row, col.code)?.time) }}</div>
                <div class="cell-op">
                  {{ cellNode(row, col.code)?.operatorName || '历史数据未记录' }}
                  <span v-if="(cellNode(row, col.code)?.segments.length || 0) > 1" class="leg-badge">
                    {{ cellNode(row, col.code)?.segments.length }}段
                  </span>
                </div>
              </template>
              <span v-else class="cell-dash">—</span>
            </template>
          </el-table-column>
          <el-table-column label="最新节点" min-width="128">
            <template #default="{ row }">
              <template v-if="latestNode(row)">
                <div class="cell-latest">{{ latestNode(row)?.name }}</div>
                <div class="cell-time">{{ shortTime(latestNode(row)?.time) }}</div>
              </template>
              <span v-else class="cell-dash">尚未装车配载</span>
            </template>
          </el-table-column>
        </el-table>
        <div class="card-foot">
          <span>节点时间 = 业务发生时间，不是记录创建时间</span>
          <span class="foot-sep">·</span>
          <span>多段节点显示最新一段，明细在下方按第一段/第二段展开</span>
          <span class="foot-right">共 {{ data.waybills.length }} 个运单</span>
        </div>
      </div>

      <div class="track-card">
        <div class="card-head">
          <h3>轨迹明细</h3>
          <span class="card-sub">按运单切换 · 同名节点合并 · 内部分段</span>
        </div>
        <div class="detail-toolbar">
          <div class="waybill-chips">
            <button
              v-for="wb in data.waybills"
              :key="wb.id"
              type="button"
              class="waybill-chip"
              :class="{ active: wb.id === selectedId }"
              @click="selectWaybill(wb)"
            >
              <i class="chip-dot" :class="statusDotClass(wb.status)"></i>
              {{ wb.isChild === 0 ? '母单' : `子单 -${String(wb.childSeq || 0).padStart(2, '0')}` }}
            </button>
          </div>
          <span class="detail-tip">装车配载/发车/到站/卸车为多段节点，卡片内按第一段、第二段展开</span>
        </div>

        <template v-if="selected">
          <div class="detail-summary">
            <span>当前查看 <b>{{ selected.waybillNo }}</b></span>
            <span class="summary-pill">{{ selected.tag }}</span>
            <span>{{ selected.quantity }} 件 / {{ weightText(selected.weight) }} / {{ volumeText(selected.volume) }}</span>
            <span class="summary-sep">·</span>
            <span>未配载 {{ selectedUnallocated }} 件 · 未送达 {{ selectedUndelivered }} 件</span>
            <span class="summary-sep">·</span>
            <span>{{ visibleNodes.length }} 个节点</span>
          </div>

          <div class="timeline" v-if="visibleNodes.length">
            <div
              v-for="(node, index) in visibleNodes"
              :key="node.code + '-' + node.time + '-' + index"
              class="tl-row"
              :class="{
                'is-first': index === 0 && !node.voided,
                'is-void': node.voided
              }"
            >
              <div class="tl-time">
                <span class="tl-date">{{ timeParts(node.time).date }}</span>
                <span class="tl-clock">{{ timeParts(node.time).clock }}</span>
              </div>
              <div class="tl-axis"><span class="tl-dot"></span></div>
              <div class="tl-card">
                <div class="tl-head">
                  <span class="tl-name">{{ node.name }}</span>
                  <span class="tl-tag sys">系统</span>
                  <span v-if="node.segments.length > 1" class="tl-tag leg">{{ node.segments.length }} 段</span>
                  <span v-if="index === 0 && !node.voided" class="tl-tag latest">最新</span>
                  <span v-if="node.voided" class="tl-tag void">已作废</span>
                  <span class="tl-op">操作人 <b>{{ node.operatorName || '历史数据未记录' }}</b></span>
                </div>

                <div v-if="node.segments.length > 1" class="seg-list">
                  <div
                    v-for="(segment, segIndex) in node.segments"
                    :key="segIndex"
                    class="seg"
                  >
                    <div class="seg-head">
                      <span v-if="showLegLabel(node, segment)" class="seg-label">第{{ cnNumber(segment.leg) }}段</span>
                      <span class="seg-time">{{ fullTime(segment.time) }}</span>
                      <span class="seg-op">操作人 <b>{{ segment.operatorName || '历史数据未记录' }}</b></span>
                      <span v-if="segIndex === node.segments.length - 1" class="seg-latest">本段最新</span>
                    </div>
                    <div v-if="segment.fields.length" class="kv-list">
                      <span v-for="field in segment.fields" :key="field.label" class="kv">
                        <span class="kv-label">{{ field.label }}</span>
                        <span class="kv-value" :class="{ mono: field.mono }">{{ field.value }}</span>
                      </span>
                    </div>
                    <div v-if="segment.remark" class="tl-remark">
                      <span class="remark-label">说明</span>{{ segment.remark }}
                    </div>
                  </div>
                </div>

                <template v-else>
                  <div v-if="node.segments[0]?.fields.length" class="kv-list">
                    <span v-for="field in node.segments[0]?.fields || []" :key="field.label" class="kv">
                      <span class="kv-label">{{ field.label }}</span>
                      <span class="kv-value" :class="{ mono: field.mono }">{{ field.value }}</span>
                    </span>
                  </div>
                  <div v-if="node.segments[0]?.remark" class="tl-remark">
                    <span class="remark-label">说明</span>{{ node.segments[0]?.remark }}
                  </div>
                </template>

                <div v-if="node.voided" class="void-info">
                  作废原因：{{ node.voidReason || '—' }}
                </div>
              </div>
            </div>
          </div>

          <div v-else class="track-empty">
            <b>当前没有可展示的节点</b>
            <p>打开上方「显示已作废节点」可以查看历史作废记录。</p>
          </div>

          <div v-if="pendingNote" class="pending-note">{{ pendingNote }}</div>
        </template>
      </div>
    </template>

    <div v-else-if="!loading" class="track-empty">
      <b>暂无跟踪数据</b>
      <p>{{ errorMessage || '该运单还没有可展示的跟踪节点。' }}</p>
      <el-button size="small" @click="load">重新加载</el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { getWaybillTrack } from '@/api/operation'
import type { WaybillTrack, WaybillTrackNode, WaybillTrackWaybill } from '@/types/operation'

const props = defineProps<{ waybillId: number }>()

const loading = ref(false)
const data = ref<WaybillTrack | null>(null)
const selectedId = ref<number | null>(null)
const showVoid = ref(true)
const errorMessage = ref('')

const nodeColumns = [
  { code: 'FILE', label: '开单揽收' },
  { code: 'LOAD', label: '装车配载' },
  { code: 'DEPART', label: '网点发车' },
  { code: 'ARRIVE', label: '车辆到站' },
  { code: 'UNLOAD', label: '车辆卸车' },
  { code: 'DISPATCH', label: '网点派送' },
  { code: 'TRANSFER', label: '站点转出' },
  { code: 'SIGN', label: '客户签收' }
]

const CN = ['一', '二', '三', '四', '五', '六']

const selected = computed(() => data.value?.waybills.find(item => item.id === selectedId.value) || null)

const allNodes = computed(() => data.value?.waybills.flatMap(wb => wb.nodes) || [])

const validNodeCount = computed(() => allNodes.value.filter(node => !node.voided).length)

const voidNodeCount = computed(() => allNodes.value.filter(node => node.voided).length)

const tripCount = computed(() => {
  const trips = new Set<string>()
  for (const wb of data.value?.waybills || []) {
    for (const node of wb.nodes) {
      if (node.code === 'LOAD') {
        for (const segment of node.segments) {
          const field = segment.fields.find(item => item.label === '车次')
          if (field && field.value !== '—') trips.add(field.value)
        }
      }
    }
  }
  return trips.size
})

const visibleNodes = computed(() => {
  if (!selected.value) return []
  const nodes = selected.value.nodes.filter(node => showVoid.value || !node.voided)
  return nodes
})

const selectedUnallocated = computed(() => {
  if (!selected.value || !data.value) return 0
  if (selected.value.isChild === 0) return data.value.metrics.unallocatedQuantity
  return 0
})

const selectedUndelivered = computed(() => {
  if (!selected.value) return 0
  return Math.max(0, selected.value.quantity - (selected.value.signedQuantity || 0))
})

const pendingNote = computed(() => {
  if (!selected.value) return ''
  const latest = selected.value.nodes.find(node => !node.voided)
  if (selected.value.isChild === 0) {
    if (data.value && data.value.metrics.unallocatedQuantity > 0 && !hasTransport(selected.value)) {
      return `母单剩余 ${data.value.metrics.unallocatedQuantity} 件 / ${weightText(data.value.metrics.unallocatedWeight)} / ${volumeText(data.value.metrics.unallocatedVolume)} 仍在 ${selected.value.currentHubName || '始发网点'}，尚未装车配载。`
    }
    return ''
  }
  if (latest && latest.code === 'UNLOAD' && selected.value.status !== 130) {
    return `货物当前在 ${selected.value.currentHubName || '目的网点'}，等待下一段配载或派送。`
  }
  return ''
})

function hasTransport(wb: WaybillTrackWaybill) {
  return wb.nodes.some(node => node.code !== 'FILE')
}

async function load() {
  if (!props.waybillId) return
  loading.value = true
  errorMessage.value = ''
  try {
    const res = await getWaybillTrack(props.waybillId)
    data.value = res
    selectedId.value = res.defaultWaybillId || res.currentWaybillId || res.waybills[0]?.id || null
  } catch (error) {
    data.value = null
    errorMessage.value = error instanceof Error ? error.message : '加载失败'
  } finally {
    loading.value = false
  }
}

function selectWaybill(row: WaybillTrackWaybill) {
  selectedId.value = row.id
}

function matrixRowClass({ row }: { row: WaybillTrackWaybill }) {
  return row.id === selectedId.value ? 'is-active-row' : ''
}

function cellNode(row: WaybillTrackWaybill, code: string): WaybillTrackNode | undefined {
  return row.nodes.find(node => node.code === code && !node.voided)
}

function latestNode(row: WaybillTrackWaybill): WaybillTrackNode | undefined {
  return row.nodes.find(node => !node.voided)
}

function showLegLabel(node: WaybillTrackNode, segment: { leg?: number | null }) {
  if (!segment.leg) return false
  return node.segments.length > 1 || (selected.value?.legCount || 0) > 1
}

function statusTagType(status: number): 'success' | 'warning' | 'info' | 'primary' {
  if (status === 130) return 'success'
  if (status === 110 || status === 120 || status === 100) return 'warning'
  if (status === 900) return 'info'
  return 'primary'
}

function statusDotClass(status: number) {
  if (status === 130) return 'success'
  if (status === 110 || status === 120 || status === 100) return 'warning'
  if (status === 900) return 'info'
  return 'primary'
}

function statusNote(row: WaybillTrackWaybill) {
  if (row.isChild === 0 && !hasTransport(row)) return '未配载'
  if (row.status === 130) return '已签收'
  return `${row.legCount} 段运输`
}

function cnNumber(leg?: number | null) {
  if (!leg) return ''
  return CN[leg - 1] || String(leg)
}

function normalize(value?: string | null) {
  return value ? value.replace('T', ' ') : ''
}

function fullTime(value?: string | null) {
  const text = normalize(value)
  return text ? text.slice(0, 16) : '—'
}

function shortTime(value?: string | null) {
  const text = normalize(value)
  return text ? `${text.slice(5, 10)} ${text.slice(11, 16)}` : '—'
}

function timeParts(value?: string | null) {
  const text = normalize(value)
  return {
    date: text ? text.slice(5, 10) : '—',
    clock: text ? text.slice(11, 16) : ''
  }
}

function weightText(value?: number | null) {
  if (value === null || value === undefined) return '— kg'
  return `${trimNumber(value)} kg`
}

function volumeText(value?: number | null) {
  if (value === null || value === undefined) return '— m³'
  return `${trimNumber(value)} m³`
}

function trimNumber(value: number) {
  return Number(value).toLocaleString('zh-CN', { maximumFractionDigits: 3 })
}

watch(() => props.waybillId, load)

onMounted(load)
</script>

<style scoped>
.track-panel {
  padding: 4px 0 12px;
  color: var(--color-text-primary);
}

.track-scope {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 12px;
  margin-bottom: 10px;
  background: var(--color-primary-light-5);
  border: 1px solid var(--color-primary-light-3);
  border-radius: var(--border-radius-base);
  color: var(--color-text-regular);
  font-size: var(--font-size-small);
  line-height: 1.7;
}

.scope-icon {
  width: 18px;
  height: 18px;
  flex: none;
  display: grid;
  place-items: center;
  border-radius: 50%;
  background: var(--color-primary-light-3);
  color: var(--color-primary-dark-2);
  font-size: 11px;
  font-weight: var(--font-weight-bold);
}

.scope-text { flex: 1; }
.scope-text b { color: var(--color-primary-dark-2); }

.scope-chip {
  flex: none;
  padding: 1px 8px;
  border: 1px solid var(--color-primary-light-3);
  border-radius: 10px;
  background: var(--color-bg-card);
  color: var(--color-primary-dark-2);
  font-size: var(--font-size-extra-small);
}

.track-toolbar {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 10px;
  flex-wrap: wrap;
}

.stat { display: flex; align-items: baseline; gap: 4px; }
.stat b { font-family: var(--font-family-number); font-size: 16px; line-height: 1; }
.stat span { font-size: var(--font-size-extra-small); color: var(--color-text-secondary); }
.stat-sep { width: 1px; height: 12px; background: var(--color-border-base); }
.toolbar-right { margin-left: auto; }

.metrics-card,
.track-card {
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--border-radius-base);
  margin-bottom: 12px;
  overflow: hidden;
}

.metrics-grid {
  display: grid;
  grid-template-columns: repeat(5, minmax(130px, 1fr));
}

.metric {
  padding: 9px 14px;
  border-right: 1px solid var(--color-border-lighter);
}

.metric:last-child { border-right: 0; }
.metric-label { display: block; font-size: var(--font-size-extra-small); color: var(--color-text-secondary); }
.metric-value { margin-top: 3px; font-family: var(--font-family-number); font-size: 15px; line-height: 1; }
.metric-value em { margin-left: 2px; font-family: var(--font-family-base); font-style: normal; font-size: var(--font-size-extra-small); color: var(--color-text-secondary); }
.metric-sub { margin-top: 3px; font-family: var(--font-family-number); font-size: 10px; color: var(--color-text-placeholder); white-space: nowrap; }
.metric.is-warning .metric-value { color: var(--color-warning-text); }

.metrics-note {
  padding: 6px 14px;
  border-top: 1px solid var(--color-border-lighter);
  background: var(--color-bg-subtle);
  font-size: 10px;
  line-height: 1.7;
  color: var(--color-text-placeholder);
}

.card-head {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 9px 14px;
  border-bottom: 1px solid var(--color-border-lighter);
  flex-wrap: wrap;
}

.card-head h3 { margin: 0; font-size: var(--font-size-base); font-weight: var(--font-weight-semibold); }
.card-sub { font-size: var(--font-size-extra-small); color: var(--color-text-secondary); }
.legend { margin-left: auto; display: flex; align-items: center; gap: 12px; font-size: 10px; color: var(--color-text-secondary); }
.legend .dot { display: inline-block; width: 7px; height: 7px; margin-right: 4px; border-radius: 50%; }
.legend .dot.sys { background: var(--color-primary); }
.legend .dot.void { background: var(--color-text-disabled); }
.legend .dash { display: inline-block; width: 8px; height: 1px; margin-right: 4px; background: var(--color-text-disabled); vertical-align: 3px; }

.matrix-table { width: 100%; }
.matrix-table :deep(.is-active-row) > td { background: var(--color-primary-light-5) !important; }
.matrix-table :deep(th.el-table__cell) { background: var(--color-bg-subtle); font-weight: var(--font-weight-medium); font-size: 10.5px; }
.matrix-table :deep(td.el-table__cell) { padding-top: 6px; padding-bottom: 6px; vertical-align: top; }
.matrix-table :deep(.el-table__row) { cursor: pointer; }

.wb-line { display: flex; align-items: center; gap: 6px; }
.wb-tag {
  flex: none;
  padding: 1px 5px;
  border-radius: 3px;
  background: var(--color-info-light-3);
  color: var(--color-info-text);
  font-size: 9.5px;
  line-height: 1.4;
}
.wb-tag.parent { background: var(--color-primary-light-5); color: var(--color-primary-dark-2); }
.wb-no { font-family: var(--font-family-number); font-size: 11.5px; white-space: nowrap; }
.wb-sub { margin-top: 3px; font-size: 10px; color: var(--color-text-secondary); white-space: nowrap; }

.cell-time { font-family: var(--font-family-number); font-size: 10.5px; white-space: nowrap; }
.cell-op { margin-top: 3px; font-size: 9.5px; color: var(--color-text-secondary); white-space: nowrap; }
.cell-note { margin-top: 3px; font-size: 9.5px; color: var(--color-text-secondary); white-space: nowrap; }
.cell-latest { font-size: 11px; white-space: nowrap; }
.cell-dash { color: var(--color-text-disabled); }
.leg-badge {
  margin-left: 3px;
  padding: 1px 3px;
  border-radius: 2px;
  background: var(--color-primary-light-5);
  color: var(--color-primary-dark-2);
  font-size: 8.5px;
}

.card-foot {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 7px 14px;
  border-top: 1px solid var(--color-border-lighter);
  background: var(--color-bg-subtle);
  font-size: 10px;
  color: var(--color-text-placeholder);
}
.foot-sep { color: var(--color-border-base); }
.foot-right { margin-left: auto; }

.detail-toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 14px;
  border-bottom: 1px solid var(--color-border-lighter);
  flex-wrap: wrap;
}
.waybill-chips { display: flex; gap: 6px; flex-wrap: wrap; }
.waybill-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 26px;
  padding: 0 10px;
  border: 1px solid var(--color-border-base);
  border-radius: 14px;
  background: var(--color-bg-card);
  color: var(--color-text-secondary);
  font-size: var(--font-size-small);
  cursor: pointer;
}
.waybill-chip:hover { border-color: var(--color-primary-light-3); color: var(--color-primary); }
.waybill-chip.active {
  border-color: var(--color-primary);
  background: var(--color-primary-light-5);
  color: var(--color-primary-dark-2);
  font-weight: var(--font-weight-medium);
}
.chip-dot { width: 6px; height: 6px; border-radius: 50%; background: var(--color-text-disabled); }
.chip-dot.primary { background: var(--color-primary); }
.chip-dot.success { background: var(--color-success); }
.chip-dot.warning { background: var(--color-warning); }
.chip-dot.info { background: var(--color-info); }
.detail-tip { margin-left: auto; font-size: 10px; color: var(--color-text-placeholder); }

.detail-summary {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  padding: 8px 14px;
  background: var(--color-bg-subtle);
  border-bottom: 1px solid var(--color-border-lighter);
  font-size: var(--font-size-small);
  color: var(--color-text-secondary);
}
.detail-summary b { color: var(--color-text-primary); font-family: var(--font-family-number); font-weight: var(--font-weight-medium); }
.summary-pill { padding: 1px 6px; border-radius: 8px; background: var(--color-info-light-3); color: var(--color-info-text); font-size: 10px; }
.summary-sep { color: var(--color-border-base); }

.timeline { padding: 14px 16px 6px; }
.tl-row { display: grid; grid-template-columns: 84px 22px minmax(0, 1fr); align-items: stretch; }
.tl-time { padding: 10px 3px 0 0; text-align: right; font-family: var(--font-family-number); }
.tl-date { display: block; font-size: 9.5px; color: var(--color-text-placeholder); }
.tl-clock { display: block; margin-top: 1px; font-size: 11.5px; }
.tl-axis { position: relative; display: flex; justify-content: center; }
.tl-axis::before { content: ''; position: absolute; top: 0; bottom: 0; width: 1px; background: var(--color-border-base); }
.tl-row:first-child .tl-axis::before { top: 18px; }
.tl-row:last-child .tl-axis::before { bottom: calc(100% - 18px); }
.tl-dot {
  position: relative;
  z-index: 1;
  width: 9px;
  height: 9px;
  margin-top: 15px;
  border-radius: 50%;
  background: var(--color-primary);
  box-shadow: 0 0 0 3px var(--color-primary-light-5);
}
.tl-row.is-void .tl-dot { background: var(--color-text-disabled); box-shadow: none; }
.tl-card {
  margin: 0 0 10px 10px;
  padding: 9px 12px 10px;
  border: 1px solid var(--color-border-light);
  border-radius: var(--border-radius-base);
  background: var(--color-bg-card);
}
.tl-row.is-first .tl-card { border-color: var(--color-primary-light-3); background: linear-gradient(180deg, var(--color-primary-light-5), var(--color-bg-card)); }
.tl-row.is-void .tl-card { border-style: dashed; background: var(--color-bg-subtle); }
.tl-head { display: flex; align-items: center; gap: 7px; flex-wrap: wrap; }
.tl-name { font-size: var(--font-size-base); font-weight: var(--font-weight-semibold); }
.tl-row.is-void .tl-name { color: var(--color-text-secondary); text-decoration: line-through; }
.tl-tag { padding: 1px 5px; border-radius: 3px; font-size: 9.5px; line-height: 1.5; }
.tl-tag.sys { background: var(--color-info-light-3); color: var(--color-info-text); }
.tl-tag.leg { background: var(--color-primary-light-5); color: var(--color-primary-dark-2); }
.tl-tag.latest { background: var(--color-success-light-3); color: var(--color-success-text); }
.tl-tag.void { background: var(--color-danger-light-3); color: var(--color-danger-text); }
.tl-op { margin-left: auto; font-size: 10.5px; color: var(--color-text-secondary); white-space: nowrap; }
.tl-op b { color: var(--color-text-primary); font-weight: var(--font-weight-medium); }

.seg-list { display: flex; flex-direction: column; gap: 6px; margin-top: 7px; }
.seg { padding: 1px 0 1px 9px; border-left: 2px solid var(--color-primary-light-3); }
.seg + .seg { margin-top: 1px; padding-top: 6px; border-top: 1px dashed var(--color-border-lighter); }
.seg-head { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.seg-label { padding: 1px 5px; border-radius: 2px; background: var(--color-primary-light-5); color: var(--color-primary-dark-2); font-size: 9px; font-weight: var(--font-weight-semibold); }
.seg-time { font-family: var(--font-family-number); font-size: 10px; color: var(--color-text-secondary); }
.seg-op { font-size: 10px; color: var(--color-text-secondary); }
.seg-op b { color: var(--color-text-primary); font-weight: var(--font-weight-medium); }
.seg-latest { padding: 1px 4px; border-radius: 2px; background: var(--color-success-light-3); color: var(--color-success-text); font-size: 8.5px; }

.kv-list { display: flex; flex-wrap: wrap; gap: 3px 18px; margin-top: 6px; }
.kv { display: inline-flex; gap: 5px; font-size: 10.5px; line-height: 18px; }
.kv-label { color: var(--color-text-secondary); }
.kv-value { color: var(--color-text-primary); }
.kv-value.mono { font-family: var(--font-family-number); }

.tl-remark { margin-top: 6px; padding: 5px 8px; border-radius: 3px; background: var(--color-bg-subtle); font-size: 10.5px; line-height: 1.7; color: var(--color-text-regular); }
.remark-label { margin-right: 5px; color: var(--color-text-secondary); }
.void-info { margin-top: 6px; font-size: 10.5px; color: var(--color-danger-text); }

.pending-note {
  margin: 0 0 12px 10px;
  padding: 9px 12px;
  border: 1px dashed var(--color-border-base);
  border-radius: var(--border-radius-base);
  background: var(--color-bg-subtle);
  font-size: 10.5px;
  line-height: 1.8;
  color: var(--color-text-secondary);
}

.track-empty { padding: 36px 20px; text-align: center; color: var(--color-text-secondary); }
.track-empty b { display: block; margin-bottom: 5px; font-size: var(--font-size-base); color: var(--color-text-primary); }
.track-empty p { margin: 0 0 10px; font-size: var(--font-size-small); }

@media (max-width: 1100px) {
  .metrics-grid { grid-template-columns: repeat(3, minmax(130px, 1fr)); }
  .detail-tip { display: none; }
}
</style>
