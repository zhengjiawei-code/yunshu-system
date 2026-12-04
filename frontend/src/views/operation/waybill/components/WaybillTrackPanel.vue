<template>
  <div class="track-panel" v-loading="loading">
    <template v-if="data">
      <div class="track-scope">
        <span class="scope-icon">i</span>
        <div class="scope-text">
          <b>跟踪范围：开单揽收 → 客户签收。</b>
          开单即揽收；同一节点按车次分段，最新车次显示母单剩余。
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
        <div class="node-list" v-if="viewNodes.length">
          <div
            v-for="(node, index) in viewNodes"
            :key="node.code + '-' + node.time + '-' + index"
            class="tl-node"
            :class="{ 'is-void': node.voided }"
          >
            <div class="node-head">
              <span class="node-name">{{ node.name }}</span>
              <span class="node-tag sys">系统</span>
              <span v-if="node.trips.length > 1" class="node-tag count">{{ node.trips.length }}车次</span>
              <span v-if="node.voided" class="node-tag void">已作废</span>
            </div>

            <div v-if="node.trips.length > 1" class="trip-list">
              <div v-for="(trip, tripIndex) in node.trips" :key="tripIndex" class="trip">
                <div class="trip-head">
                  <span class="trip-label">第{{ cnNumber(tripIndex + 1) }}车次</span>
                  <span class="trip-meta">操作时间 <b>{{ fullTime(trip.time) }}</b></span>
                  <span class="trip-meta">操作人 <b>{{ trip.operatorName || '—' }}</b></span>
                  <span v-if="tripIndex === node.trips.length - 1" class="node-tag latest">最新</span>
                  <span class="trip-terminal">操作终端 PC</span>
                </div>
                <div class="track-kv-list">
                  <span v-for="field in trip.fields" :key="field.label" class="track-kv">
                    <span class="track-kv-label">{{ field.label }}</span>
                    <span class="track-kv-value" :class="{ mono: field.mono }">{{ field.value }}</span>
                  </span>
                </div>
                <div v-if="tripIndex === node.trips.length - 1" class="trip-remain">
                  <span class="remain-label">母单剩余</span>
                  <span class="remain-value">{{ remainingText(node) }}</span>
                </div>
              </div>
            </div>

            <div v-else class="trip">
              <div class="trip-head">
                <span class="trip-meta">操作时间 <b>{{ fullTime(node.trips[0]?.time) }}</b></span>
                <span class="trip-meta">操作人 <b>{{ node.trips[0]?.operatorName || '—' }}</b></span>
                <span class="trip-terminal">操作终端 PC</span>
              </div>
              <div class="track-kv-list">
                <span v-for="field in node.trips[0]?.fields || []" :key="field.label" class="track-kv">
                  <span class="track-kv-label">{{ field.label }}</span>
                  <span class="track-kv-value" :class="{ mono: field.mono }">{{ field.value }}</span>
                </span>
              </div>
            </div>

            <div v-if="node.voided" class="void-info">作废原因：{{ node.voidReason || '—' }}</div>
          </div>
        </div>

        <div v-else class="track-empty">
          <b>当前没有可展示的节点</b>
          <p>打开上方「显示已作废节点」可以查看历史作废记录。</p>
        </div>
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
import type { WaybillTrack, WaybillTrackField, WaybillTrackNode } from '@/types/operation'

const props = defineProps<{ waybillId: number }>()

interface TripView {
  time?: string | null
  operatorName?: string | null
  fields: WaybillTrackField[]
  qty: number | null
  weight: number | null
  volume: number | null
  key: string
}

interface NodeView {
  code: string
  name: string
  time?: string | null
  voided: boolean
  voidReason?: string | null
  trips: TripView[]
}

const TRIP_CODES = ['LOAD', 'DEPART', 'ARRIVE', 'UNLOAD']

const QTY_LABEL: Record<string, string> = {
  LOAD: '配载件数',
  DEPART: '发车件数',
  ARRIVE: '到站件数',
  UNLOAD: '卸车件数'
}

const WEIGHT_CODES = ['LOAD', 'UNLOAD']

const CN = ['一', '二', '三', '四', '五', '六']

const loading = ref(false)
const data = ref<WaybillTrack | null>(null)
const showVoid = ref(true)
const errorMessage = ref('')

const allNodes = computed(() => data.value?.waybills.flatMap(wb => wb.nodes) || [])

const validNodeCount = computed(() => allNodes.value.filter(node => !node.voided).length)

const voidNodeCount = computed(() => allNodes.value.filter(node => node.voided).length)

const tripCount = computed(() => {
  const trips = new Set<string>()
  for (const wb of data.value?.waybills || []) {
    for (const node of wb.nodes) {
      if (!TRIP_CODES.includes(node.code)) continue
      for (const segment of node.segments) {
        const tripNo = segment.fields.find(item => item.label === '车次')?.value
        if (tripNo && tripNo !== '—') trips.add(tripNo)
      }
    }
  }
  return trips.size
})

const viewNodes = computed<NodeView[]>(() => {
  if (!data.value) return []
  const groups = new Map<string, { node: WaybillTrackNode; isChild: boolean }[]>()
  for (const unit of data.value.waybills) {
    for (const node of unit.nodes) {
      const list = groups.get(node.code) || []
      list.push({ node, isChild: unit.isChild === 1 })
      groups.set(node.code, list)
    }
  }

  const result: NodeView[] = []
  for (const [code, entries] of groups) {
    const trips = TRIP_CODES.includes(code) ? buildTrips(code, entries) : buildSingleTrips(code, entries)
    if (!trips.length) continue
    const latestNode = entries.reduce((acc, item) =>
      normalize(item.node.time) > normalize(acc.node.time) ? item : acc, entries[0]).node
    result.push({
      code,
      name: resolveNodeName(code, latestNode),
      time: latestNode.time,
      voided: entries.every(item => item.node.voided),
      voidReason: entries.find(item => item.node.voidReason)?.node.voidReason,
      trips
    })
  }
  result.sort((a, b) => normalize(b.time).localeCompare(normalize(a.time)))
  return result.filter(node => showVoid.value || !node.voided)
})

function buildTrips(code: string, entries: { node: WaybillTrackNode; isChild: boolean }[]): TripView[] {
  const map = new Map<string, TripView>()
  for (const entry of entries) {
    for (const segment of entry.node.segments) {
      const key = segmentKey(segment.fields)
      if (map.has(key)) continue
      map.set(key, {
        time: segment.time,
        operatorName: segment.operatorName,
        fields: buildTripFields(code, segment.fields),
        qty: fieldNumber(segment.fields, QTY_LABEL[code] || '件数'),
        weight: WEIGHT_CODES.includes(code) ? fieldNumber(segment.fields, '重量') : null,
        volume: WEIGHT_CODES.includes(code) ? fieldNumber(segment.fields, '体积') : null,
        key
      })
    }
  }
  return [...map.values()].sort((a, b) => normalize(a.time).localeCompare(normalize(b.time)))
}

function buildSingleTrips(code: string, entries: { node: WaybillTrackNode; isChild: boolean }[]): TripView[] {
  const preferred = entries.find(item => !item.isChild) || entries[0]
  const segment = preferred.node.segments[preferred.node.segments.length - 1]
  if (!segment) return []
  return [{
    time: preferred.node.time,
    operatorName: preferred.node.operatorName,
    fields: segment.fields,
    qty: null,
    weight: null,
    volume: null,
    key: code
  }]
}

function segmentKey(fields: WaybillTrackField[]) {
  const tripNo = fields.find(item => item.label === '车次')?.value || ''
  const subTripNo = fields.find(item => item.label === '子车次')?.value || ''
  return `${tripNo}|${subTripNo}`
}

function buildTripFields(code: string, fields: WaybillTrackField[]): WaybillTrackField[] {
  const get = (label: string) => fields.find(item => item.label === label)?.value ?? '—'
  const route = get('线路')
  const [fromHub, toHub] = splitRoute(route)
  if (code === 'LOAD') {
    return [
      kv('配载网点', fromHub),
      kv('车次号', get('车次'), true),
      kv('配载件数', get('配载件数')),
      kv('配载重量', get('重量')),
      kv('配载体积', get('体积'))
    ]
  }
  if (code === 'DEPART') {
    return [
      kv('发车网点', fromHub),
      kv('车次号', get('车次'), true),
      kv('发车件数', get('发车件数')),
      kv('车牌号', get('车牌'), true),
      kv('司机', get('司机')),
      kv('下一目的地', toHub)
    ]
  }
  if (code === 'ARRIVE') {
    return [
      kv('到站网点', get('到站网点')),
      kv('车次号', get('车次'), true),
      kv('到站件数', get('到站件数'))
    ]
  }
  if (code === 'UNLOAD') {
    return [
      kv('卸车网点', get('卸车网点')),
      kv('车次号', get('车次'), true),
      kv('卸车件数', get('卸车件数')),
      kv('卸车重量', get('重量')),
      kv('卸车体积', get('体积'))
    ]
  }
  return fields
}

function resolveNodeName(code: string, node: WaybillTrackNode) {
  const segment = node.segments[node.segments.length - 1]
  if (!segment) return node.name
  const get = (label: string) => segment.fields.find(item => item.label === label)?.value || ''
  let hub = ''
  if (code === 'ARRIVE') hub = get('到站网点')
  else if (code === 'LOAD' || code === 'DEPART') hub = splitRoute(get('线路'))[0]
  if (!hub || hub === '—') return node.name
  const prefix = hub.includes('分拨') ? '分拨' : '网点'
  if (code === 'LOAD') return `${prefix}装车`
  if (code === 'DEPART') return `${prefix}发车`
  if (code === 'ARRIVE') return hub.includes('分拨') ? '分拨到车' : '车辆到站'
  return node.name
}

function splitRoute(route?: string | null): [string, string] {
  if (!route || route === '—') return ['—', '—']
  const parts = String(route).split('→')
  if (parts.length < 2) return [String(route).trim(), '—']
  return [parts[0].trim(), parts[1].trim()]
}

function fieldNumber(fields: WaybillTrackField[], label: string): number | null {
  const field = fields.find(item => item.label === label)
  if (!field) return null
  const parsed = Number.parseFloat(String(field.value).replace(/[^\d.-]/g, ''))
  return Number.isFinite(parsed) ? parsed : null
}

function remainingText(node: NodeView) {
  if (!data.value) return ''
  const metrics = data.value.metrics
  let qty = 0
  let weight = 0
  let volume = 0
  let hasQty = true
  let hasWeight = true
  let hasVolume = true
  for (const trip of node.trips) {
    if (trip.qty === null) hasQty = false
    else qty += trip.qty
    if (trip.weight === null) hasWeight = false
    else weight += trip.weight
    if (trip.volume === null) hasVolume = false
    else volume += trip.volume
  }
  const parts: string[] = []
  if (hasQty) parts.push(`${Math.max(0, Math.round(Number(metrics.totalQuantity || 0) - qty))}件`)
  if (hasWeight) parts.push(`${trimNumber(Math.max(0, Number(metrics.totalWeight || 0) - weight))}kg`)
  if (hasVolume) parts.push(`${trimNumber(Math.max(0, Number(metrics.totalVolume || 0) - volume))}m³`)
  return parts.join(' ')
}

function kv(label: string, value?: string | null, mono = false): WaybillTrackField {
  return { label, value: value && value !== '' ? value : '—', mono }
}

async function load() {
  if (!props.waybillId) return
  loading.value = true
  errorMessage.value = ''
  try {
    data.value = await getWaybillTrack(props.waybillId)
  } catch (error) {
    data.value = null
    errorMessage.value = error instanceof Error ? error.message : '加载失败'
  } finally {
    loading.value = false
  }
}

function cnNumber(value: number) {
  return CN[value - 1] || String(value)
}

function normalize(value?: string | null) {
  return value ? String(value).replace('T', ' ') : ''
}

function fullTime(value?: string | null) {
  const text = normalize(value)
  return text ? text.slice(0, 19) : '—'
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
  border-radius: var(--border-radius-base);
  padding: 4px 18px 10px;
}

.node-list { display: flex; flex-direction: column; }

.tl-node { padding: 10px 0 9px; border-bottom: 1px solid var(--color-border-lighter); }
.tl-node:last-child { border-bottom: 0; }
.tl-node.is-void { opacity: 0.75; }

.node-head { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.node-name { font-size: 14px; font-weight: var(--font-weight-semibold); }
.tl-node.is-void .node-name { color: var(--color-text-secondary); text-decoration: line-through; }
.node-tag { padding: 1px 5px; border-radius: 3px; font-size: 9.5px; line-height: 15px; }
.node-tag.sys { background: var(--color-info-light-3); color: var(--color-info-text); }
.node-tag.count { background: var(--color-success-light-3); color: var(--color-success-text); }
.node-tag.latest { background: var(--color-success-light-3); color: var(--color-success-text); }
.node-tag.void { background: var(--color-danger-light-3); color: var(--color-danger-text); }
.node-terminal { margin-left: auto; font-size: 10.5px; color: var(--color-text-secondary); }

.trip-list { display: flex; flex-direction: column; gap: 6px; margin-top: 6px; }
.trip { margin-top: 4px; }
.trip-head { display: flex; align-items: center; gap: 14px; flex-wrap: wrap; }
.trip-label {
  padding: 1px 7px;
  border-radius: 2px;
  background: var(--color-border-lighter);
  color: var(--color-text-secondary);
  font-size: 10px;
  font-weight: var(--font-weight-semibold);
}
.trip-meta { font-size: 11px; color: var(--color-text-secondary); }
.trip-meta b { color: var(--color-text-primary); font-weight: var(--font-weight-medium); font-family: var(--font-family-number); }
.trip-terminal { margin-left: auto; font-size: 10.5px; color: var(--color-text-placeholder); }

.track-kv-list {
  display: flex;
  flex-direction: row;
  flex-wrap: wrap;
  gap: 3px 22px;
  margin-top: 4px;
}
.track-kv { display: inline-flex; align-items: baseline; gap: 5px; font-size: 11.5px; line-height: 20px; white-space: nowrap; }
.track-kv-label { color: var(--color-text-secondary); }
.track-kv-value { color: var(--color-text-primary); }
.track-kv-value.mono { font-family: var(--font-family-number); }

.trip-remain { display: inline-flex; align-items: center; gap: 8px; margin-top: 4px; padding: 2px 6px; border-radius: 2px; background: var(--color-warning-light-5); font-size: 10.5px; line-height: 18px; }
.remain-label { color: var(--color-warning-text); }
.remain-value { color: var(--color-warning-text); font-family: var(--font-family-number); }

.void-info { margin-top: 5px; font-size: 10.5px; color: var(--color-danger-text); }

.track-empty { padding: 36px 20px; text-align: center; color: var(--color-text-secondary); }
.track-empty b { display: block; margin-bottom: 5px; font-size: var(--font-size-base); color: var(--color-text-primary); }
.track-empty p { margin: 0 0 10px; font-size: var(--font-size-small); }
</style>
