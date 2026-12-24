<template>
  <el-dialog
    :model-value="modelValue"
    :title="type === 'LABEL' ? '补打标签' : '补打小票'"
    width="620px"
    destroy-on-close
    :close-on-click-modal="false"
    @update:model-value="(v: boolean) => !running && emit('update:modelValue', v)"
    @open="onOpen"
  >
    <div v-if="!results.length" class="rp-form">
      <div class="rp-row">
        <span class="rp-label">已选</span>
        <span class="rp-value">{{ waybills.length }} 票</span>
      </div>
      <div class="rp-row">
        <span class="rp-label">每票份数</span>
        <el-input-number v-model="copies" :min="1" :max="maxCopies" :disabled="running" />
        <span class="rp-value">张</span>
      </div>
      <div class="rp-row" v-if="type === 'RECEIPT'">
        <span class="rp-label">小票模版</span>
        <el-select v-model="templateId" :disabled="running" placeholder="默认模版" clearable style="width: 300px">
          <el-option v-for="t in templates" :key="t.id" :label="`${t.name}${t.scope === 'PERSONAL' && t.isDefault ? '（默认）' : ''}`" :value="t.id" />
        </el-select>
      </div>
      <div class="rp-estimate">
        <div>预估：{{ waybills.length }} 票 × {{ copies }} 张 = <b>{{ waybills.length * copies }} 张</b></div>
        <div v-if="type === 'LABEL'" class="rp-sub">
          编号示例：{{ waybills[0]?.waybillNo }}-1<span v-if="copies > 1"> … {{ waybills[0]?.waybillNo }}-{{ copies }}</span>（不补零）
        </div>
        <div v-else class="rp-sub">小票运单号不加后缀。</div>
        <div class="rp-sub">打印机：{{ (type === 'LABEL' ? labelPrinter : receiptPrinter) || '未配置' }}</div>
      </div>
      <div v-if="hint" class="rp-hint-row">
        <el-alert
          :title="hint"
          type="warning"
          :closable="false"
          show-icon
          class="rp-hint"
        />
        <el-button v-if="!pluginMissing" link type="primary" @click="goSetting">去「打印机设置」</el-button>
      </div>
      <div v-if="pluginMissing" class="rp-install">
        <el-button
          v-for="item in installers"
          :key="item.os"
          type="primary"
          size="small"
          @click="openDownload(item.url)"
        >
          {{ item.buttonText }}
        </el-button>
        <span class="rp-install-tip">安装并启动 C-Lodop 后，请重新打开本弹窗。</span>
      </div>
    </div>

    <div v-else class="rp-result">
      <div class="rp-summary">
        成功 {{ successCount }} 票 / 失败 {{ failCount }} 票 / 共 {{ results.length }} 张
        <span class="rp-batch">批次 {{ batchNo }}</span>
      </div>
      <el-table :data="results" size="small" border max-height="320">
        <el-table-column label="编号" min-width="180">
          <template #default="{ row }">
            {{ type === 'LABEL' ? (row.copies > 1 ? `${row.waybillNo}-1 ~ -${row.copies}` : `${row.waybillNo}-1`) : row.waybillNo }}
          </template>
        </el-table-column>
        <el-table-column prop="printer" label="打印机" min-width="140" />
        <el-table-column prop="copies" label="份数" width="70" align="right" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 'SUCCESS' ? 'success' : 'danger'" size="small">
              {{ row.status === 'SUCCESS' ? '成功' : '失败' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="failReason" label="说明" min-width="140" />
      </el-table>
    </div>

    <template #footer>
      <template v-if="!results.length">
        <el-button :disabled="running" @click="emit('update:modelValue', false)">取消</el-button>
        <el-button type="primary" :loading="running" @click="run(waybills.map((w) => w.id))">开始补打</el-button>
      </template>
      <template v-else>
        <el-button :disabled="running" @click="close">关闭</el-button>
        <el-button v-if="failCount" type="primary" :loading="running" @click="retryFailed">只重试失败票</el-button>
      </template>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { createReprintTask, getEffectiveTemplate, getMachineConfig, listTemplates, reportReprintResult } from '@/api/print'
import { isToasted } from '@/utils/request'
import type { PrintTemplate, ReprintItem } from '@/types/print'
import type { WaybillRecord } from '@/types/operation'
import { computeFingerprint, installersForClient, listPrinters, loadLodop, lodopVersion, printLabel, printReceipt, CLODOP_MISSING_MESSAGE } from '@/utils/lodop'

const props = defineProps<{
  modelValue: boolean
  type: 'LABEL' | 'RECEIPT'
  waybills: WaybillRecord[]
}>()

const router = useRouter()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  done: []
}>()

interface ResultRow extends ReprintItem {
  status: 'SUCCESS' | 'FAIL'
  failReason?: string
}

const running = ref(false)
const copies = ref(1)
const maxCopies = ref(50)
const templateId = ref<number | undefined>()
const templates = ref<PrintTemplate[]>([])
const results = ref<ResultRow[]>([])
const batchNo = ref('')
const labelPrinter = ref('')
const receiptPrinter = ref('')
const hint = ref('')
const pluginMissing = ref(false)
const installers = installersForClient()

const successCount = computed(() => results.value.filter((r) => r.status === 'SUCCESS').length)
const failCount = computed(() => results.value.filter((r) => r.status === 'FAIL').length)

async function onOpen() {
  results.value = []
  batchNo.value = ''
  copies.value = 1
  hint.value = ''
  pluginMissing.value = false
  try {
    const instance = await loadLodop()
    const printers = listPrinters(instance)
    const fp = await computeFingerprint(printers, lodopVersion(instance))
    const machine = await getMachineConfig({ printers, fingerprint: fp, lodopVersion: lodopVersion(instance) })
    labelPrinter.value = machine.labelPrinter || ''
    receiptPrinter.value = machine.receiptPrinter || ''
    maxCopies.value = 50
    if (!machine.detected) hint.value = '未检测到打印机，请确认打印插件已启动。'
    else if (props.type === 'LABEL' && !machine.labelPrinter) hint.value = '本机未配置标签打印机，补打标签前请先到「打印机设置」选择标签打印机。'
    else if (props.type === 'RECEIPT' && !machine.receiptPrinter) hint.value = '本机未配置小票打印机，补打小票前请先到「打印机设置」选择小票打印机。'
    if (props.type === 'RECEIPT') {
      const [effective, personal, global] = await Promise.all([
        getEffectiveTemplate(),
        listTemplates('PERSONAL'),
        listTemplates('GLOBAL')
      ])
      templates.value = [...personal, ...global]
      templateId.value = effective.template.id || undefined
    }
  } catch {
    pluginMissing.value = true
    hint.value = CLODOP_MISSING_MESSAGE
  }
}

function openDownload(url: string) {
  window.open(url, '_blank', 'noopener,noreferrer')
}

function goSetting() {
  emit('update:modelValue', false)
  router.push('/print/setting')
}

async function run(ids: number[]) {
  if (!ids.length) return
  if (hint.value) {
    ElMessage.warning(hint.value)
    return
  }
  running.value = true
  try {
    const instance = await loadLodop()
    const printers = listPrinters(instance)
    const version = lodopVersion(instance)
    const fingerprint = await computeFingerprint(printers, version)
    const task = await createReprintTask({
      waybillIds: ids,
      types: [props.type],
      labelCopies: props.type === 'LABEL' ? copies.value : undefined,
      receiptCopies: props.type === 'RECEIPT' ? copies.value : undefined,
      templateId: templateId.value,
      fingerprint,
      lodopVersion: version
    })
    batchNo.value = task.batchNo
    const rows: ResultRow[] = []
    for (const item of task.items) {
      try {
        if (item.type === 'LABEL') await printLabel(instance, item.task, item.printer)
        else await printReceipt(instance, item.task, item.printer)
        rows.push({ ...item, status: 'SUCCESS' })
      } catch (e) {
        rows.push({ ...item, status: 'FAIL', failReason: e instanceof Error ? e.message : '打印失败' })
      }
    }
    results.value = rows
    await reportReprintResult({
      batchNo: task.batchNo,
      items: rows.map((r) => ({ logId: r.logId, status: r.status, failReason: r.failReason }))
    })
    emit('done')
  } catch (e) {
    if (!isToasted(e)) ElMessage.error(e instanceof Error ? e.message : '补打失败')
  } finally {
    running.value = false
  }
}

function retryFailed() {
  const ids = [...new Set(results.value.filter((r) => r.status === 'FAIL').map((r) => r.waybillId))]
  results.value = []
  run(ids)
}

function close() {
  results.value = []
  emit('update:modelValue', false)
}
</script>

<style scoped>
.rp-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.rp-row {
  display: flex;
  align-items: center;
  gap: 10px;
}
.rp-label {
  width: 70px;
  font-size: 13px;
  color: var(--color-text-secondary);
}
.rp-value {
  font-size: 13px;
}
.rp-estimate {
  padding: 10px 12px;
  border-radius: 4px;
  background: var(--color-fill-light);
  font-size: 13px;
  line-height: 1.7;
}
.rp-sub {
  font-size: 12px;
  color: var(--color-text-secondary);
}
.rp-hint-row {
  display: flex;
  align-items: center;
  gap: 8px;
}
.rp-hint {
  flex: 1;
  margin-top: 4px;
}
.rp-install {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 10px;
}
.rp-install-tip {
  font-size: 12px;
  color: var(--color-text-secondary);
}
.rp-summary {
  display: flex;
  justify-content: space-between;
  margin-bottom: 10px;
  font-size: 13px;
}
.rp-batch {
  color: var(--color-text-secondary);
  font-size: 12px;
}
</style>
