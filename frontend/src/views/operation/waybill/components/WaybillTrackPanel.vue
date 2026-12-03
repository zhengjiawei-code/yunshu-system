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

      <div class="track-card">
        <div class="card-head">
          <h3>运输轨迹</h3>
          <span class="card-sub">按运单切换 · 同名节点合并 · 多段在节点内展开</span>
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
          <span class="detail-tip">装车配载/发车/到站/卸车为多段节点，节点内按第一段、第二段展开</span>
        </div>

        <template v-if="selected">
          <div class="detail-summary">
            <span>当前查看 <b>{{ selected.waybillNo }}</b></span>
            <span class="summary-pill">{{ selected.tag }}</span>
            <span>{{ selected.quantity }} 件 / {{ weightText(selected.weight) }} / {{ volumeText(selected.volume) }}</span>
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
              <div class="tl-body">
                <div class="tl-head">
                  <span class="tl-name">{{ node.name }}</span>
                  <span class="tl-tag sys">系统</span>
                  <span v-if="node.segments.length > 1" class="tl-tag leg">{{ node.segments.length }} 段</span>
                  <span v-if="index === 0 && !node.voided" class="tl-tag latest">最新</span>
                  <span v-if="node.voided" class="tl-tag void">已作废</span>
                  <span class="tl-op">操作人 <b>{{ node.operatorName || '历史数据未记录' }}</b></span>
                </div>

                <div v-if="isSegmented(node)" class="mother-line">
                  <span class="mother-label">母单</span>
                  <span class="mother-value">
                    {{ data.metrics.totalQuantity }} 件 / {{ weightText(data.metrics.totalWeight) }} / {{ volumeText(data.metrics.totalVolume) }}
                  </span>
                </div>

                <div v-if="isSegmented(node)" class="seg-list">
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
                    <div v-if="segment.fields.length" class="track-kv-list">
                      <span v-for="field in segment.fields" :key="field.label" class="track-kv">
                        <span class="track-kv-label">{{ field.label }}</span>
                        <span class="track-kv-value" :class="{ mono: field.mono }">{{ field.value }}</span>
                      </span>
                    </div>
                    <div class="seg-remain">
                      <span class="remain-label">母单剩余{{ remainLabel(node.code) }}</span>
                      <span class="remain-value">{{ remainingText(node, segIndex) }}</span>
                    </div>
                  </div>
                </div>

                <template v-else>
                  <div v-if="node.segments[0]?.fields.length" class="track-kv-list">
                    <span v-for="field in node.segments[0]?.fields || []" :key="field.label" class="track-kv">
                      <span class="track-kv-label">{{ field.label }}</span>
                      <span class="track-kv-value" :class="{ mono: field.mono }">{{ field.value }}</span>
                    </span>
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
import type { WaybillTrack, WaybillTrackNode, WaybillTrackSegment, WaybillTrackWaybill } from '@/types/operation'

const props = defineProps<{ waybillId: number }>()

const loading = ref(false)
const data = ref<WaybillTrack | null>(null)
const selectedId = ref<number | null>(null)
const showVoid = ref(true)
const errorMessage = ref('')

const CN = ['一', '二', '三', '四', '五', '六']

const SEG_QTY_LABEL: Record<string, string> = {
  LOAD: '配载件数',
  DEPART: '发车件数',
  ARRIVE: '到站件数',
  UNLOAD: '卸车件数'
}

const REMAIN_LABEL: Record<string, string> = {
  LOAD: '未配载',
  DEPART: '未发车',
  ARRIVE: '未到站',
  UNLOAD: '未卸车'
}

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

function isSegmented(node: WaybillTrackNode) {
  return node.segments.length > 1
}

function remainLabel(code: string) {
  return REMAIN_LABEL[code] || '未处理'
}

function fieldNumber(segment: WaybillTrackSegment, label: string): number | null {
  const field = segment.fields.find(item => item.label === label)
  if (!field) return null
  const parsed = Number.parseFloat(String(field.value).replace(/[^\d.-]/g, ''))
  return Number.isFinite(parsed) ? parsed : null
}

function remainingText(node: WaybillTrackNode, segIndex: number) {
  if (!data.value) return ''
  const metrics = data.value.metrics
  const qtyLabel = SEG_QTY_LABEL[node.code]
  let qty = 0
  let weight = 0
  let volume = 0
  let hasQty = Boolean(qtyLabel)
  let hasWeight = true
  let hasVolume = true
  for (let i = 0; i <= segIndex; i++) {
    const segment = node.segments[i]
    const segQty = qtyLabel ? fieldNumber(segment, qtyLabel) : null
    const segWeight = fieldNumber(segment, '重量')
    const segVolume = fieldNumber(segment, '体积')
    if (segQty === null) hasQty = false
    else qty += segQty
    if (segWeight === null) hasWeight = false
    else weight += segWeight
    if (segVolume === null) hasVolume = false
    else volume += segVolume
  }
  const parts: string[] = []
  if (hasQty) parts.push(`${Math.max(0, Math.round(metrics.totalQuantity - qty))} 件`)
  if (hasWeight) parts.push(weightText(Math.max(0, (metrics.totalWeight || 0) - weight)))
  if (hasVolume) parts.push(volumeText(Math.max(0, (metrics.totalVolume || 0) - volume)))
  return parts.join(' / ')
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

function showLegLabel(node: WaybillTrackNode, segment: { leg?: number | null }) {
  if (!segment.leg) return false
  return node.segments.length > 1 || (selected.value?.legCount || 0) > 1
}

function statusDotClass(status: number) {
  if (status === 130) return 'success'
  if (status === 110 || status === 120 || status === 100) return 'warning'
  if (status === 900) return 'info'
  return 'primary'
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

.track-card {
  background: var(--color-bg-card);
  border: 1px solid var(--color-border-light);
  border-radius: var(--border-radius-base);
  margin-bottom: 12px;
  overflow: hidden;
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

.timeline { padding: 4px 16px 2px; }

.tl-row {
  display: grid;
  grid-template-columns: 84px 22px minmax(0, 1fr);
  align-items: stretch;
  border-bottom: 1px solid var(--color-border-lighter);
}
.tl-row:last-child { border-bottom: 0; }
.tl-row.is-void .tl-body { background: var(--color-bg-subtle); }

.tl-time { padding: 9px 3px 0 0; text-align: right; font-family: var(--font-family-number); }
.tl-date { display: block; font-size: 9.5px; color: var(--color-text-placeholder); }
.tl-clock { display: block; margin-top: 1px; font-size: 11.5px; }

.tl-axis { position: relative; display: flex; justify-content: center; }
.tl-axis::before { content: ''; position: absolute; top: 0; bottom: 0; width: 1px; background: var(--color-border-base); }
.tl-row:first-child .tl-axis::before { top: 17px; }
.tl-row:last-child .tl-axis::before { bottom: calc(100% - 17px); }
.tl-dot {
  position: relative;
  z-index: 1;
  width: 9px;
  height: 9px;
  margin-top: 14px;
  border-radius: 50%;
  background: var(--color-primary);
  box-shadow: 0 0 0 3px var(--color-primary-light-5);
}
.tl-row.is-void .tl-dot { background: var(--color-text-disabled); box-shadow: none; }

.tl-body { min-width: 0; padding: 7px 8px 8px 10px; }

.tl-head { display: flex; align-items: center; gap: 7px; flex-wrap: wrap; }
.tl-name { font-size: var(--font-size-base); font-weight: var(--font-weight-semibold); }
.tl-row.is-first .tl-name { color: var(--color-primary-dark-2); }
.tl-row.is-void .tl-name { color: var(--color-text-secondary); text-decoration: line-through; }
.tl-tag { padding: 1px 5px; border-radius: 3px; font-size: 9.5px; line-height: 1.5; }
.tl-tag.sys { background: var(--color-info-light-3); color: var(--color-info-text); }
.tl-tag.leg { background: var(--color-primary-light-5); color: var(--color-primary-dark-2); }
.tl-tag.latest { background: var(--color-success-light-3); color: var(--color-success-text); }
.tl-tag.void { background: var(--color-danger-light-3); color: var(--color-danger-text); }
.tl-op { margin-left: auto; font-size: 10.5px; color: var(--color-text-secondary); white-space: nowrap; }
.tl-op b { color: var(--color-text-primary); font-weight: var(--font-weight-medium); }

.mother-line {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 5px;
  font-size: 11px;
  line-height: 18px;
  color: var(--color-text-secondary);
}
.mother-label { padding: 0 5px; border-radius: 2px; background: var(--color-primary-light-5); color: var(--color-primary-dark-2); font-size: 9.5px; }
.mother-value { font-family: var(--font-family-number); color: var(--color-text-primary); }

.seg-list { display: flex; flex-direction: column; gap: 4px; margin-top: 5px; }
.seg { padding: 1px 0 1px 9px; border-left: 2px solid var(--color-primary-light-3); }
.seg + .seg { margin-top: 1px; padding-top: 6px; border-top: 1px dashed var(--color-border-lighter); }
.seg-head { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.seg-label { padding: 1px 5px; border-radius: 2px; background: var(--color-primary-light-5); color: var(--color-primary-dark-2); font-size: 9px; font-weight: var(--font-weight-semibold); }
.seg-time { font-family: var(--font-family-number); font-size: 10px; color: var(--color-text-secondary); }
.seg-op { font-size: 10px; color: var(--color-text-secondary); }
.seg-op b { color: var(--color-text-primary); font-weight: var(--font-weight-medium); }
.seg-latest { padding: 1px 4px; border-radius: 2px; background: var(--color-success-light-3); color: var(--color-success-text); font-size: 8.5px; }

.track-kv-list {
  display: flex;
  flex-direction: row;
  flex-wrap: wrap;
  gap: 3px 20px;
  margin-top: 4px;
}
.track-kv { display: inline-flex; align-items: baseline; gap: 5px; font-size: 11px; line-height: 18px; white-space: nowrap; }
.track-kv-label { color: var(--color-text-secondary); }
.track-kv-value { color: var(--color-text-primary); }
.track-kv-value.mono { font-family: var(--font-family-number); }

.seg-remain { display: flex; align-items: center; gap: 8px; margin-top: 3px; font-size: 10.5px; line-height: 18px; }
.remain-label { color: var(--color-warning-text); }
.remain-value { color: var(--color-warning-text); font-family: var(--font-family-number); }

.void-info { margin-top: 5px; font-size: 10.5px; color: var(--color-danger-text); }

.pending-note {
  margin: 0 14px 12px;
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
  .detail-tip { display: none; }
}
</style>
