<template>
  <div class="page-container print-setting">
    <div class="page-header">
      <div>
        <h2 class="page-header__title">打印机设置</h2>
        <p class="page-header__desc">个人级 · 选择这台电脑要用的打印机 + 我的小票模版</p>
      </div>
    </div>

    <div class="page-content">
      <el-card shadow="never" class="block">
        <template #header>
          <div class="block-head">
            <div>
              <div class="block-title">打印机绑定</div>
              <div class="block-desc">
                打印机列表来自本机 C-Lodop 打印插件；未安装可
                <a class="download-link" :href="CLODOP_DOWNLOAD_PAGE" target="_blank" rel="noopener noreferrer">下载打印插件</a>
                ，选好保存即可用于开单打印。
              </div>
            </div>
            <div class="block-actions">
              <span class="dot" :class="detected ? 'ok' : 'warn'" />
              <span class="conn-text">{{ connText }}</span>
              <el-button size="small" :loading="detecting" @click="refreshPrinters">重新检测</el-button>
              <el-button size="small" :disabled="!draft.labelPrinter" :loading="testing" @click="testPrintLabel">测试标签</el-button>
              <el-button size="small" :disabled="!draft.receiptPrinter" :loading="testing" @click="testPrintReceipt">测试小票</el-button>
              <el-button size="small" type="primary" :disabled="!canEdit" :loading="savingPrinters" @click="savePrinters">保存打印机</el-button>
            </div>
          </div>
        </template>

        <el-alert
          v-if="loaded && !pluginReady"
          type="warning"
          :closable="false"
          show-icon
          class="detect-hint"
        >
          <template #title>未检测到 C-Lodop 打印插件</template>
          <div class="plugin-guide">
            <p>开单打印依赖本机的 C-Lodop 打印服务，请先下载安装并保持运行，再回来重新检测。</p>
            <p v-if="installers.length > 1" class="plugin-note">未识别到操作系统，已同时列出 Windows 与 macOS 安装包。</p>
            <div class="plugin-actions">
              <el-button
                v-for="item in installers"
                :key="item.os"
                type="primary"
                size="small"
                @click="openDownload(item.url)"
              >
                {{ item.buttonText }}
              </el-button>
              <el-button size="small" :loading="detecting" @click="refreshPrinters">重新检测</el-button>
            </div>
            <div class="plugin-meta">
              <div v-for="item in installers" :key="item.os">
                {{ item.osLabel }}：{{ item.version }}；来源 lodop.net 官方下载中心；SHA-256 {{ item.sha256 }}
              </div>
            </div>
            <ol class="plugin-steps">
              <li>下载对应系统的安装包并完成安装；</li>
              <li>安装后保持打印服务运行（默认端口 8000，备用 18000）；</li>
              <li>回到本页点「重新检测」，检测到打印机后选择并保存。</li>
            </ol>
          </div>
        </el-alert>

        <el-alert
          v-if="detectHint"
          :title="detectHint"
          type="warning"
          :closable="false"
          show-icon
          class="detect-hint"
        />

        <div class="printer-grid">
          <label class="field">
            <span class="lbl">标签打印机 <em>选填</em></span>
            <el-select v-model="draft.labelPrinter" :disabled="!canEdit || !printers.length" placeholder="暂不启用" clearable filterable>
              <el-option v-for="p in printers" :key="p" :label="p" :value="p" />
            </el-select>
          </label>
          <label class="field">
            <span class="lbl">小票打印机 <em>选填</em></span>
            <el-select v-model="draft.receiptPrinter" :disabled="!canEdit || !printers.length" placeholder="暂不启用" clearable filterable>
              <el-option v-for="p in printers" :key="p" :label="p" :value="p" />
            </el-select>
          </label>
          <label class="field">
            <span class="lbl">清单打印机 <em>选填</em></span>
            <el-select v-model="draft.manifestPrinter" :disabled="!canEdit || !printers.length" placeholder="暂不启用" clearable filterable>
              <el-option v-for="p in printers" :key="p" :label="p" :value="p" />
            </el-select>
          </label>
        </div>
      </el-card>

      <el-card shadow="never" class="block">
        <template #header>
          <div class="block-head">
            <div>
              <div class="block-title">我的小票模版</div>
              <div class="block-desc">个人默认优先；未设置时用全局默认；底部文案随模版保存。</div>
            </div>
            <div class="block-actions">
              <el-dropdown trigger="click" @command="copyGlobal">
                <el-button size="small">从全局模版复制</el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item v-for="t in globalTemplates" :key="t.id" :command="t.id">{{ t.name }}</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
              <el-button size="small" type="primary" :disabled="!canEdit" @click="newTemplate">新建</el-button>
            </div>
          </div>
        </template>

        <div class="template-body">
          <div class="template-list">
            <div class="template-list__items">
              <div
                v-for="t in pagedTemplates"
                :key="t.id"
                class="template-item"
                :class="{ active: selected?.id === t.id }"
                @click="selectTemplate(t)"
              >
                <span class="tpl-name">{{ t.name }}</span>
                <el-tag v-if="t.isDefault" size="small" type="success">我的默认</el-tag>
              </div>
              <el-empty v-if="!personalTemplates.length" description="暂无个人模版" :image-size="48" />
            </div>
            <el-pagination
              v-if="personalTemplates.length > TEMPLATE_PAGE_SIZE"
              v-model:current-page="templatePage"
              class="template-pager"
              size="small"
              layout="prev, pager, next"
              :page-size="TEMPLATE_PAGE_SIZE"
              :total="personalTemplates.length"
            />
          </div>

          <div v-if="selected" class="template-editor">
            <div class="editor-row">
              <label class="field">
                <span class="lbl">模版名称</span>
                <el-input v-model="selected.name" maxlength="64" :disabled="!canEdit" />
              </label>
              <label class="field">
                <span class="lbl">纸宽</span>
                <el-select v-model="selected.paperWidthMm" :disabled="!canEdit" style="width: 110px">
                  <el-option :value="58" label="58mm" />
                  <el-option :value="76" label="76mm" />
                  <el-option :value="80" label="80mm" />
                </el-select>
              </label>
              <label class="field grow">
                <span class="lbl">小票标题</span>
                <el-input v-model="selected.title" maxlength="128" :disabled="!canEdit" />
              </label>
            </div>

            <div class="field">
              <span class="lbl">显示字段</span>
              <div class="check-grid">
                <el-checkbox v-for="item in showItems" :key="item.key" v-model="selected.show[item.key]" :disabled="!canEdit">
                  {{ item.label }}
                </el-checkbox>
              </div>
            </div>

            <div class="field footer-field">
              <div class="footer-head">
                <el-checkbox v-model="selected.footerShow" :disabled="!canEdit">显示底部说明</el-checkbox>
                <span class="footer-summary">{{ footerPreview(selected.footerText) }}</span>
                <el-button link type="primary" size="small" :disabled="!canEdit" @click="footerEditing = true">编辑文案</el-button>
              </div>
            </div>

            <div class="editor-actions">
              <el-button type="primary" :disabled="!canEdit" :loading="savingTemplate" @click="saveTemplate">保存模版</el-button>
              <el-button v-if="selected.id" :disabled="!canEdit || selected.isDefault" @click="makeDefault">设为我的默认</el-button>
              <el-button v-if="selected.id" type="danger" plain :disabled="!canEdit" @click="removeTemplate">删除</el-button>
              <span v-if="selected.id === 0" class="tip">新建后需保存才会生效</span>
            </div>
          </div>
          <el-empty v-else description="选择或新建一个模版" :image-size="56" />
        </div>
      </el-card>
    </div>

    <el-dialog v-model="footerEditing" title="编辑底部说明" width="520px" append-to-body>
      <template v-if="selected">
        <el-checkbox v-model="selected.footerShow" :disabled="!canEdit">显示底部说明</el-checkbox>
        <el-input
          v-model="selected.footerText"
          type="textarea"
          :rows="6"
          maxlength="1000"
          show-word-limit
          :disabled="!canEdit || !selected.footerShow"
          placeholder="可多行，如赔偿说明、服务提醒"
        />
      </template>
      <template #footer>
        <el-button @click="footerEditing = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  copyTemplateToPersonal,
  createTemplate,
  deleteTemplate,
  getMachineConfig,
  getPrintTask,
  listTemplates,
  saveMachineConfig,
  setDefaultTemplate,
  updateTemplate
} from '@/api/print'
import { getWaybillPage } from '@/api/operation'
import type { MachineConfig, PrintTemplate } from '@/types/print'
import { useUserStore } from '@/stores/user'
import {
  CLODOP_DOWNLOAD_PAGE,
  CLODOP_MISSING_MESSAGE,
  computeFingerprint,
  installersForClient,
  listPrinters,
  loadLodop,
  lodopVersion,
  printLabel,
  printReceipt
} from '@/utils/lodop'

defineOptions({ name: 'PrintSetting' })

const userStore = useUserStore()
const canEdit = computed(() => userStore.hasPerm('print:setting:edit'))

const detecting = ref(false)
const printers = ref<string[]>([])
const pluginReady = ref(false)
const installers = installersForClient()
const lodop = ref<Awaited<ReturnType<typeof loadLodop>> | null>(null)
const fingerprint = ref('')
const version = ref('')
const machine = ref<MachineConfig | null>(null)
const draft = reactive({ labelPrinter: '', receiptPrinter: '', manifestPrinter: '' })
const savingPrinters = ref(false)
const testing = ref(false)
const loaded = ref(false)

const personalTemplates = ref<PrintTemplate[]>([])
const globalTemplates = ref<PrintTemplate[]>([])
const selected = ref<PrintTemplate | null>(null)
const savingTemplate = ref(false)
const TEMPLATE_PAGE_SIZE = 6
const templatePage = ref(1)
const footerEditing = ref(false)

const pagedTemplates = computed(() => {
  const start = (templatePage.value - 1) * TEMPLATE_PAGE_SIZE
  return personalTemplates.value.slice(start, start + TEMPLATE_PAGE_SIZE)
})

function footerPreview(text: string): string {
  const line = (text || '').split('\n')[0].trim()
  if (!line) return '未填写'
  return line.length > 36 ? `${line.slice(0, 36)}…` : line
}

const detected = computed(() => pluginReady.value && printers.value.length > 0 && machine.value?.detected !== false)
const connText = computed(() => {
  if (!pluginReady.value) return '未检测到打印插件'
  if (!printers.value.length) return '插件已连接 · 未检测到打印机'
  return `已连接 · 检测到 ${printers.value.length} 台打印机`
})
const detectHint = computed(() => {
  if (!loaded.value || !pluginReady.value) return ''
  if (!printers.value.length) return '打印插件已连接，但未检测到本机打印机，请检查打印机连接与驱动后重新检测。'
  const missing = machine.value?.missingPrinters || []
  if (missing.length) return `已绑定的打印机不在本机：${missing.join('、')}，请重新选择。`
  return ''
})

const showItems = [
  { key: 'relatedNo', label: '关联单号' },
  { key: 'dest', label: '目的地' },
  { key: 'sender', label: '发货人' },
  { key: 'receiver', label: '收货人' },
  { key: 'goods', label: '货物' },
  { key: 'quantity', label: '件数' },
  { key: 'weight', label: '重量' },
  { key: 'volume', label: '体积' },
  { key: 'freightFee', label: '运费' },
  { key: 'deliveryFee', label: '送货费' },
  { key: 'totalFee', label: '合计' },
  { key: 'payMethod', label: '支付方式' },
  { key: 'codAmount', label: '代收货款' },
  { key: 'collectTotal', label: '到付合计' },
  { key: 'waitNotice', label: '是否等通知' },
  { key: 'receiptCount', label: '回单数量' },
  { key: 'remark', label: '运单备注' },
  { key: 'qrCode', label: '二维码' },
  { key: 'signature', label: '签字栏' },
  { key: 'showTitle', label: '标题' },
  { key: 'showHotline', label: '服务热线' }
]

async function refreshPrinters() {
  detecting.value = true
  try {
    const instance = await loadLodop()
    lodop.value = instance
    pluginReady.value = true
    printers.value = listPrinters(instance)
    version.value = lodopVersion(instance)
    fingerprint.value = await computeFingerprint(printers.value, version.value)
    machine.value = await getMachineConfig({
      printers: printers.value,
      fingerprint: fingerprint.value,
      lodopVersion: version.value
    })
    draft.labelPrinter = machine.value.labelPrinter || ''
    draft.receiptPrinter = machine.value.receiptPrinter || ''
    draft.manifestPrinter = machine.value.manifestPrinter || ''
    loaded.value = true
  } catch {
    printers.value = []
    lodop.value = null
    pluginReady.value = false
    loaded.value = true
    ElMessage.warning(CLODOP_MISSING_MESSAGE)
  } finally {
    detecting.value = false
  }
}

function openDownload(url: string) {
  window.open(url, '_blank', 'noopener,noreferrer')
}

async function savePrinters() {
  if (!draft.labelPrinter && !draft.receiptPrinter && !draft.manifestPrinter) {
    ElMessage.warning('请至少选择一种打印机（标签 / 小票 / 清单）')
    return
  }
  savingPrinters.value = true
  try {
    machine.value = await saveMachineConfig({
      labelPrinter: draft.labelPrinter,
      receiptPrinter: draft.receiptPrinter,
      manifestPrinter: draft.manifestPrinter,
      fingerprint: fingerprint.value,
      lodopVersion: version.value,
      printers: printers.value
    })
    ElMessage.success('打印机已保存')
  } finally {
    savingPrinters.value = false
  }
}

async function firstWaybillId(): Promise<number | null> {
  const page = await getWaybillPage({ page: 1, pageSize: 1 })
  return page.data?.[0]?.id ?? null
}

async function testPrintLabel() {
  await testPrint('LABEL')
}

async function testPrintReceipt() {
  await testPrint('RECEIPT')
}

async function testPrint(type: 'LABEL' | 'RECEIPT') {
  if (!lodop.value) {
    ElMessage.warning(CLODOP_MISSING_MESSAGE)
    return
  }
  testing.value = true
  try {
    const id = await firstWaybillId()
    if (!id) {
      ElMessage.warning('暂无运单可用于测试打印')
      return
    }
    const task = await getPrintTask(id, type === 'LABEL' ? { labelCopies: 1 } : { receiptCopies: 1 })
    if (type === 'LABEL') await printLabel(lodop.value, task, draft.labelPrinter)
    else await printReceipt(lodop.value, task, draft.receiptPrinter)
    ElMessage.success('已发送测试打印')
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '测试打印失败')
  } finally {
    testing.value = false
  }
}

async function loadTemplates() {
  const [personal, global] = await Promise.all([listTemplates('PERSONAL'), listTemplates('GLOBAL')])
  personalTemplates.value = personal
  globalTemplates.value = global
  const maxPage = Math.max(1, Math.ceil(personal.length / TEMPLATE_PAGE_SIZE))
  if (templatePage.value > maxPage) templatePage.value = maxPage
  if (!selected.value || selected.value.id !== 0) {
    selected.value = personal.find((t) => t.isDefault) || personal[0] || null
  }
}

function cloneTemplate(t: PrintTemplate): PrintTemplate {
  return JSON.parse(JSON.stringify(t)) as PrintTemplate
}

function selectTemplate(t: PrintTemplate) {
  selected.value = cloneTemplate(t)
  footerEditing.value = false
}

function newTemplate() {
  footerEditing.value = false
  selected.value = {
    id: 0,
    scope: 'PERSONAL',
    name: '我的客户联',
    paperWidthMm: 80,
    title: '君达集配客户联',
    show: {
      relatedNo: true, dest: true, sender: true, receiver: true, goods: true, quantity: true,
      weight: true, volume: true, freightFee: true, deliveryFee: true, totalFee: true,
      payMethod: true, codAmount: true, collectTotal: true, waitNotice: true,
      receiptCount: true, remark: true, qrCode: true, signature: true,
      showTitle: true, showHotline: true, showLogo: false, showFooter: true
    },
    footerShow: true,
    footerText: '感谢您对君达集配的认可。\n无包装货物，保丢不保损。',
    isDefault: personalTemplates.value.length === 0,
    status: 1
  }
}

async function saveTemplate() {
  if (!selected.value) return
  if (!selected.value.name.trim()) {
    ElMessage.warning('模版名称不能为空')
    return
  }
  savingTemplate.value = true
  try {
    const payload = {
      scope: 'PERSONAL' as const,
      name: selected.value.name,
      paperWidthMm: selected.value.paperWidthMm,
      title: selected.value.title,
      show: selected.value.show,
      footerShow: selected.value.footerShow,
      footerText: selected.value.footerText,
      isDefault: selected.value.isDefault,
      status: 1
    }
    const saved = selected.value.id
      ? await updateTemplate(selected.value.id, payload)
      : await createTemplate(payload)
    selected.value = cloneTemplate(saved)
    await loadTemplates()
    ElMessage.success('模版已保存')
  } finally {
    savingTemplate.value = false
  }
}

async function makeDefault() {
  if (!selected.value?.id) return
  await setDefaultTemplate(selected.value.id)
  await loadTemplates()
  ElMessage.success('已设为我的默认')
}

async function removeTemplate() {
  if (!selected.value?.id) return
  await ElMessageBox.confirm('删除后不可恢复，确认删除该模版？', '删除模版', { type: 'warning' })
  await deleteTemplate(selected.value.id)
  selected.value = null
  await loadTemplates()
  ElMessage.success('已删除')
}

async function copyGlobal(id: number) {
  const t = await copyTemplateToPersonal(id)
  await loadTemplates()
  selected.value = cloneTemplate(t)
  ElMessage.success('已复制为我的模版')
}

onMounted(async () => {
  await refreshPrinters()
  await loadTemplates()
})
</script>

<style scoped>
/* 固定一屏：外层不滚动，两张卡片按剩余高度分配，超出内容就地收纳 */
.print-setting {
  height: 100%;
  overflow: hidden;
}
.print-setting :deep(.page-header) {
  flex: none;
  margin-bottom: 6px;
}
.print-setting :deep(.page-header__title) {
  font-size: 18px;
  line-height: 24px;
}
.print-setting :deep(.page-header__desc) {
  margin-top: 2px;
  font-size: 12px;
  line-height: 16px;
}
.print-setting :deep(.page-content) {
  flex: 1;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 10px;
}
.print-setting :deep(.el-card__header) {
  padding: 6px 12px;
}
.print-setting :deep(.el-card__body) {
  padding: 8px 12px;
}
.block {
  flex: none;
}
.block:last-child {
  flex: 1 1 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.block:last-child :deep(.el-card__body) {
  flex: 1;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}
.block-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.block-title {
  font-size: 14px;
  font-weight: 600;
  line-height: 20px;
}
.block-desc {
  margin-top: 1px;
  font-size: 11px;
  line-height: 15px;
  color: var(--color-text-secondary);
}
.block-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 6px;
}
.dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--color-text-placeholder);
}
.dot.ok {
  background: var(--color-success);
}
.dot.warn {
  background: var(--color-warning);
}
.conn-text {
  font-size: 12px;
  color: var(--color-text-secondary);
}
.detect-hint {
  margin-bottom: 8px;
}
.download-link {
  color: var(--color-primary);
  text-decoration: none;
}
.download-link:hover {
  text-decoration: underline;
}
.plugin-guide {
  line-height: 1.7;
}
.plugin-guide p {
  margin: 0 0 8px;
}
.plugin-note {
  color: var(--color-warning, #b88230);
}
.plugin-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 8px;
}
.plugin-meta {
  margin-bottom: 8px;
  font-size: 12px;
  color: var(--color-text-secondary);
  word-break: break-all;
}
.plugin-steps {
  margin: 0;
  padding-left: 18px;
  font-size: 12px;
  color: var(--color-text-secondary);
}
.plugin-steps li {
  margin: 2px 0;
}
.printer-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}
.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.field.grow {
  flex: 1;
}
.lbl {
  font-size: 12px;
  color: var(--color-text-regular);
}
.lbl em {
  font-style: normal;
  color: var(--color-text-placeholder);
}
.block-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 10px;
}
.tip {
  font-size: 12px;
  color: var(--color-text-secondary);
}
.template-body {
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-columns: 220px minmax(0, 1fr);
  gap: 12px;
}
.template-list {
  display: flex;
  flex-direction: column;
  min-height: 0;
  border-right: 1px solid var(--color-border-light);
  padding-right: 10px;
}
.template-list__items {
  flex: 1;
  min-height: 0;
}
.template-pager {
  flex: none;
  justify-content: center;
  padding-top: 4px;
}
.template-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 7px 9px;
  border-radius: 4px;
  cursor: pointer;
  font-size: 12px;
}
.template-item:hover,
.template-item.active {
  background: var(--color-fill-light);
}
.tpl-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.template-editor {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-height: 0;
  overflow: hidden;
}
.editor-row {
  display: flex;
  gap: 10px;
}
.check-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(92px, 1fr));
  gap: 2px 10px;
}
.check-grid :deep(.el-checkbox) {
  height: 22px;
  margin-right: 0;
}
.footer-field {
  gap: 4px;
}
.footer-head {
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 24px;
}
.footer-summary {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 12px;
  color: var(--color-text-secondary);
}
.editor-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
