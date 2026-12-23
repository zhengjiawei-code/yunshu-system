<template>
  <div class="page-container">
    <div class="page-header">
      <div>
        <h2 class="page-header__title">系统配置</h2>
        <p class="page-header__desc">系统级基础参数与全局打印配置</p>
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

          <el-card shadow="never" class="amap-card">
            <template #header>
              <div class="card-head">
                <div>
                  <div class="card-title">高德地图</div>
                  <div class="card-desc">开单揽收录入收货地址时自动识别省市区县乡镇；未配置时回退本地区划文本识别。</div>
                </div>
                <el-tag size="small" :type="amapSourceTag.type">{{ amapSourceTag.label }}</el-tag>
              </div>
            </template>
            <div class="amap-body">
              <label class="field">
                <span class="lbl">Web 服务 key</span>
                <el-input
                  v-model="amapKeyDraft"
                  maxlength="128"
                  clearable
                  :disabled="!canEdit"
                  placeholder="请输入高德地图 Web 服务 key"
                  class="amap-input"
                  @keyup.enter="saveAmapKey"
                />
                <span class="tip">在高德开放平台创建「Web服务」类型的 key；保存后立即生效、无需重启；留空保存则清空库内配置并回退本地识别。</span>
              </label>
              <div class="amap-actions">
                <el-button
                  type="primary"
                  :disabled="!canEdit"
                  :loading="savingAmapKey"
                  @click="saveAmapKey"
                >保存 key</el-button>
                <el-button :loading="loadingAmapKey" @click="loadAmapKey">刷新</el-button>
              </div>
            </div>
          </el-card>
        </el-tab-pane>

        <el-tab-pane v-if="canViewPrint" label="打印配置" name="print">
          <div v-loading="loadingPrint" class="print-panel">
            <el-card shadow="never" class="print-card">
              <template #header>
                <div class="card-head">
                  <div>
                    <div class="card-title">标签模版（全局）</div>
                    <div class="card-desc">开单标签的纸张、份数上限与印刷抬头；保存后影响之后生成的所有标签打印任务。</div>
                  </div>
                </div>
              </template>

              <div class="print-grid">
                <label class="field">
                  <span class="lbl">标签宽（mm）</span>
                  <el-input-number v-model="form.labelWidthMm" :min="40" :max="150" :step="1" :disabled="!canEditPrint" controls-position="right" />
                </label>
                <label class="field">
                  <span class="lbl">标签高（mm）</span>
                  <el-input-number v-model="form.labelHeightMm" :min="40" :max="200" :step="1" :disabled="!canEditPrint" controls-position="right" />
                </label>
                <label class="field">
                  <span class="lbl">方向</span>
                  <el-radio-group v-model="form.labelOrientation" :disabled="!canEditPrint">
                    <el-radio value="PORTRAIT">竖向</el-radio>
                    <el-radio value="LANDSCAPE">横向</el-radio>
                  </el-radio-group>
                </label>
                <label class="field">
                  <span class="lbl">单票最大打印张数</span>
                  <el-input-number v-model="form.labelMaxCopies" :min="1" :max="200" :step="1" :disabled="!canEditPrint" controls-position="right" />
                </label>
                <label class="field">
                  <span class="lbl">公司名称</span>
                  <el-input v-model="form.companyName" maxlength="128" :disabled="!canEditPrint" placeholder="如 君达集配" />
                </label>
                <label class="field">
                  <span class="lbl">服务热线</span>
                  <el-input v-model="form.hotline" maxlength="64" :disabled="!canEditPrint" placeholder="如 4006065656" />
                </label>
              </div>

              <div class="logo-row">
                <span class="lbl">Logo</span>
                <img v-if="form.logoUrl" :src="form.logoUrl" alt="Logo" class="logo-preview" />
                <span v-else class="logo-empty">未设置</span>
                <el-upload
                  :show-file-list="false"
                  accept="image/png,image/jpeg"
                  :http-request="handleLogoUpload"
                  :disabled="!canEditPrint"
                >
                  <el-button size="small" :loading="uploadingLogo" :disabled="!canEditPrint">
                    {{ form.logoUrl ? '重新上传' : '上传 Logo' }}
                  </el-button>
                </el-upload>
                <el-button v-if="form.logoUrl" size="small" plain :disabled="!canEditPrint" @click="form.logoUrl = ''">移除</el-button>
                <span class="tip">png / jpg，≤2MB；小票模版里勾选「Logo」后才会打印。</span>
              </div>

              <div class="card-hint">版式说明：A01 库区 / 广州 运达网点 / 目的地 / 货物 / 收发货人 / 条码，均为文字说明，不提供图片预览。</div>
            </el-card>

            <el-card shadow="never" class="print-card">
              <template #header>
                <div class="card-head">
                  <div>
                    <div class="card-title">全局小票模版</div>
                    <div class="card-desc">所有登录用户只读引用；个人未设置默认时使用这里的全局默认。</div>
                  </div>
                  <div class="card-actions">
                    <el-button size="small" type="primary" :disabled="!canEditPrint" @click="newGlobalTemplate">新建</el-button>
                  </div>
                </div>
              </template>

              <div class="template-body">
                <div class="template-list">
                  <div
                    v-for="t in globalTemplates"
                    :key="t.id"
                    class="template-item"
                    :class="{ active: selectedTemplate?.id === t.id }"
                    @click="selectTemplate(t)"
                  >
                    <span class="tpl-name">{{ t.name }}</span>
                    <el-tag v-if="t.isDefault" size="small" type="success">全局默认</el-tag>
                  </div>
                  <el-empty v-if="!globalTemplates.length" description="暂无全局模版" :image-size="56" />
                </div>

                <div v-if="selectedTemplate" class="template-editor">
                  <div class="editor-row">
                    <label class="field">
                      <span class="lbl">模版名称</span>
                      <el-input v-model="selectedTemplate.name" maxlength="64" :disabled="!canEditPrint" />
                    </label>
                    <label class="field">
                      <span class="lbl">纸宽</span>
                      <el-select v-model="selectedTemplate.paperWidthMm" :disabled="!canEditPrint" style="width: 120px">
                        <el-option :value="58" label="58mm" />
                        <el-option :value="76" label="76mm" />
                        <el-option :value="80" label="80mm" />
                      </el-select>
                    </label>
                    <label class="field grow">
                      <span class="lbl">小票标题</span>
                      <el-input v-model="selectedTemplate.title" maxlength="128" :disabled="!canEditPrint" />
                    </label>
                  </div>

                  <div class="field">
                    <span class="lbl">显示字段</span>
                    <div class="check-grid">
                      <el-checkbox v-for="item in showItems" :key="item.key" v-model="selectedTemplate.show[item.key]" :disabled="!canEditPrint">
                        {{ item.label }}
                      </el-checkbox>
                    </div>
                  </div>

                  <div class="field">
                    <span class="lbl">底部说明</span>
                    <el-checkbox v-model="selectedTemplate.footerShow" :disabled="!canEditPrint">显示底部说明</el-checkbox>
                    <el-input
                      v-model="selectedTemplate.footerText"
                      type="textarea"
                      :rows="4"
                      maxlength="1000"
                      show-word-limit
                      :disabled="!canEditPrint || !selectedTemplate.footerShow"
                      placeholder="可多行，如赔偿说明、服务提醒"
                    />
                  </div>

                  <div class="editor-actions">
                    <el-button type="primary" :disabled="!canEditPrint" :loading="savingTemplate" @click="saveTemplate">保存模版</el-button>
                    <el-button v-if="selectedTemplate.id" :disabled="!canEditPrint || selectedTemplate.isDefault" @click="makeDefault">设为全局默认</el-button>
                    <el-button v-if="selectedTemplate.id" :disabled="!canEditPrint" @click="copyTemplate">复制</el-button>
                    <el-button v-if="selectedTemplate.id" type="danger" plain :disabled="!canEditPrint" @click="removeTemplate">删除</el-button>
                    <span v-if="selectedTemplate.id === 0" class="tip">新建后需保存才会生效</span>
                  </div>
                </div>
                <el-empty v-else description="选择或新建一个全局模版" />
              </div>
            </el-card>

            <el-card shadow="never" class="print-card">
              <template #header>
                <div class="card-title">清单纸张</div>
              </template>
              <div class="print-grid">
                <label class="field">
                  <span class="lbl">纸张</span>
                  <el-select v-model="form.manifestPaper" :disabled="!canEditPrint" style="width: 220px">
                    <el-option value="A4" label="A4 210 × 297mm（激光打印机）" />
                    <el-option value="A5" label="A5 148 × 210mm" />
                  </el-select>
                </label>
                <label class="field">
                  <span class="lbl">方向</span>
                  <el-radio-group v-model="form.manifestOrientation" :disabled="!canEditPrint">
                    <el-radio value="PORTRAIT">竖向</el-radio>
                    <el-radio value="LANDSCAPE">横向</el-radio>
                  </el-radio-group>
                </label>
              </div>
            </el-card>

            <div class="print-actions">
              <el-button type="primary" :disabled="!canEditPrint" :loading="savingConfig" @click="saveConfig">保存全局配置</el-button>
              <el-button :loading="loadingPrint" @click="loadPrint">刷新</el-button>
              <span class="tip">保存后立即作用于新的标签/小票打印任务；已生成的历史打印记录不回溯。</span>
            </div>
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type UploadRequestOptions } from 'element-plus'
import { getAmapKeyConfig, saveAmapKeyConfig } from '@/api/system/region'
import { getCompanyRatios, saveCompanyRatio, saveCompanyRatios } from '@/api/system/volumeRatio'
import { getWaybillPage } from '@/api/operation'
import {
  createTemplate,
  deleteTemplate,
  getPrintConfig,
  getPrintTask,
  listTemplates,
  savePrintConfig,
  setDefaultTemplate,
  updateTemplate,
  uploadPrintLogo
} from '@/api/print'
import type { AmapKeyConfig } from '@/types/region'
import type { CompanyRatioInfo, CompanyRatioRow } from '@/types/volumeRatio'
import type { PrintConfig, PrintTemplate } from '@/types/print'
import { useUserStore } from '@/stores/user'
import { formatRatioN, nToRatio, ratioToN, validateRatioN } from '@/utils/volumeRatio'

defineOptions({ name: 'SystemConfig' })

const userStore = useUserStore()
const activeTab = ref('basic')
const loading = ref(false)
const saving = ref(false)
const info = ref<CompanyRatioInfo | null>(null)

const canViewPrint = computed(
  () => userStore.hasPerm('system:config:print:view') || userStore.hasPerm('system:config:print:edit')
)
const canEditPrint = computed(() => userStore.hasPerm('system:config:print:edit'))

type EditableRow = CompanyRatioRow & { draftN: string; originalN: string }

const rows = ref<EditableRow[]>([])

const platformRatio = computed(() => info.value?.platformRatio ?? 333)
const platformNText = computed(() => (ratioToN(platformRatio.value) ?? 0).toFixed(2))

const canEdit = computed(() => userStore.hasPerm('system:config:ratio:edit'))

const amapConfig = ref<AmapKeyConfig | null>(null)
const amapKeyDraft = ref('')
const loadingAmapKey = ref(false)
const savingAmapKey = ref(false)

const amapSourceTag = computed(() => {
  const source = amapConfig.value?.source
  if (source === 'DB') return { label: '来源：系统配置', type: 'success' as const }
  if (source === 'ENV') return { label: '来源：环境变量', type: 'warning' as const }
  return { label: '未配置', type: 'info' as const }
})

async function loadAmapKey() {
  loadingAmapKey.value = true
  try {
    const data = await getAmapKeyConfig()
    amapConfig.value = data
    amapKeyDraft.value = data.amapKey || ''
  } finally {
    loadingAmapKey.value = false
  }
}

/** 保存 key 后立即回查：回显值与来源和提交一致才算生效 */
async function saveAmapKey() {
  const submitted = amapKeyDraft.value.trim()
  savingAmapKey.value = true
  try {
    await saveAmapKeyConfig({ amapKey: submitted })
    const fresh = await getAmapKeyConfig()
    amapConfig.value = fresh
    amapKeyDraft.value = fresh.amapKey || ''
    const ok = submitted ? fresh.source === 'DB' && fresh.amapKey === submitted : fresh.source !== 'DB'
    if (ok) {
      ElMessage.success(submitted ? '高德 key 已保存并生效' : '已清空库内配置')
    } else {
      ElMessage.warning('已提交，但回查结果与提交不一致，请刷新核对')
    }
  } finally {
    savingAmapKey.value = false
  }
}

const loadingPrint = ref(false)
const savingConfig = ref(false)
const uploadingLogo = ref(false)
const globalTemplates = ref<PrintTemplate[]>([])
const selectedTemplate = ref<PrintTemplate | null>(null)
const savingTemplate = ref(false)

const form = reactive<PrintConfig>({
  labelWidthMm: 70,
  labelHeightMm: 90,
  labelOrientation: 'PORTRAIT',
  labelMaxCopies: 50,
  companyName: '',
  hotline: '',
  logoUrl: '',
  manifestPaper: 'A4',
  manifestOrientation: 'PORTRAIT'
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
  { key: 'showHotline', label: '服务热线' },
  { key: 'showLogo', label: 'Logo' }
]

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

function cloneTemplate(t: PrintTemplate): PrintTemplate {
  return JSON.parse(JSON.stringify(t)) as PrintTemplate
}

function selectTemplate(t: PrintTemplate) {
  selectedTemplate.value = cloneTemplate(t)
}

function newGlobalTemplate() {
  selectedTemplate.value = {
    id: 0,
    scope: 'GLOBAL',
    name: '全局客户联',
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
    isDefault: false,
    status: 1
  }
}

function copyTemplate() {
  if (!selectedTemplate.value) return
  selectedTemplate.value = {
    ...cloneTemplate(selectedTemplate.value),
    id: 0,
    name: `${selectedTemplate.value.name}（副本）`,
    isDefault: false,
    status: 1
  }
  ElMessage.info('已复制为草稿，保存后生成新的全局模版')
}

async function loadPrint() {
  if (!canViewPrint.value) return
  loadingPrint.value = true
  try {
    const [config, templates] = await Promise.all([getPrintConfig(), listTemplates('GLOBAL')])
    Object.assign(form, config)
    globalTemplates.value = templates
    const keep = selectedTemplate.value?.id
    const target = templates.find((t) => t.id === keep)
    const fallback = templates.find((t) => t.isDefault) || templates[0]
    selectedTemplate.value = target ? cloneTemplate(target) : fallback ? cloneTemplate(fallback) : null
  } finally {
    loadingPrint.value = false
  }
}

async function handleLogoUpload(options: UploadRequestOptions) {
  uploadingLogo.value = true
  try {
    form.logoUrl = await uploadPrintLogo(options.file as File)
    ElMessage.success('Logo 已上传，保存全局配置后生效')
  } finally {
    uploadingLogo.value = false
  }
}

/** 保存配置并立即回查：配置回显 + 实际打印任务取值一致才算生效。 */
async function saveConfig() {
  savingConfig.value = true
  try {
    const saved = await savePrintConfig({ ...form })
    Object.assign(form, saved)
    const fresh = await getPrintConfig()
    const echoed = (['labelWidthMm', 'labelHeightMm', 'labelOrientation', 'labelMaxCopies',
      'companyName', 'hotline', 'logoUrl', 'manifestPaper', 'manifestOrientation'] as const)
      .every((key) => String(fresh[key] ?? '') === String(saved[key] ?? ''))
    let linked = echoed
    let detail = ''
    if (echoed) {
      try {
        const page = await getWaybillPage({ page: 1, pageSize: 1 })
        const waybillId = page.data?.[0]?.id
        if (waybillId) {
          const task = await getPrintTask(waybillId)
          const labelOk = task.label.paper.widthMm === saved.labelWidthMm
            && task.label.paper.heightMm === saved.labelHeightMm
            && task.label.paper.orientation === saved.labelOrientation
            && String(task.label.fields.companyName ?? '') === (saved.companyName ?? '')
            && String(task.label.fields.logoUrl ?? '') === (saved.logoUrl ?? '')
          const receiptOk = String(task.receipt.fields.hotline ?? '') === (saved.hotline ?? '')
            && String(task.receipt.fields.companyName ?? '') === (saved.companyName ?? '')
            && String(task.receipt.fields.logoUrl ?? '') === (saved.logoUrl ?? '')
          linked = labelOk && receiptOk
          detail = linked ? '已核对实际打印任务' : '实际打印任务取值与配置不一致'
        }
      } catch {
        detail = '已保存，但当前账号无权读取运单，未能核对打印任务'
      }
    }
    if (linked) {
      ElMessage.success(detail ? `已保存并生效（${detail}）` : '已保存并生效')
    } else {
      ElMessage.warning(detail || '已保存，但回查结果与提交不一致，请刷新核对')
    }
  } finally {
    savingConfig.value = false
  }
}

async function saveTemplate() {
  const current = selectedTemplate.value
  if (!current) return
  if (!current.name.trim()) {
    ElMessage.warning('模版名称不能为空')
    return
  }
  savingTemplate.value = true
  try {
    const payload = {
      scope: 'GLOBAL' as const,
      name: current.name,
      paperWidthMm: current.paperWidthMm,
      title: current.title,
      show: current.show,
      footerShow: current.footerShow,
      footerText: current.footerText,
      isDefault: current.isDefault,
      status: 1
    }
    const saved = current.id
      ? await updateTemplate(current.id, payload)
      : await createTemplate(payload)
    await loadPrint()
    selectedTemplate.value = cloneTemplate(globalTemplates.value.find((t) => t.id === saved.id) || saved)
    ElMessage.success('全局模版已保存并生效')
  } finally {
    savingTemplate.value = false
  }
}

async function makeDefault() {
  if (!selectedTemplate.value?.id) return
  await setDefaultTemplate(selectedTemplate.value.id)
  const id = selectedTemplate.value.id
  await loadPrint()
  const target = globalTemplates.value.find((t) => t.id === id)
  if (target?.isDefault) {
    selectedTemplate.value = cloneTemplate(target)
    ElMessage.success('已设为全局默认')
  } else {
    ElMessage.warning('已提交，但回查未确认全局默认，请刷新核对')
  }
}

async function removeTemplate() {
  if (!selectedTemplate.value?.id) return
  await ElMessageBox.confirm('删除后不可恢复，确认删除该全局模版？', '删除模版', { type: 'warning' })
  await deleteTemplate(selectedTemplate.value.id)
  selectedTemplate.value = null
  await loadPrint()
  ElMessage.success('已删除')
}

onMounted(() => {
  load()
  loadAmapKey()
  if (canViewPrint.value) loadPrint()
})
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

.amap-card {
  margin-top: 12px;
}

.amap-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.amap-input {
  max-width: 560px;
}

.amap-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.print-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 2px 2px 8px;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.card-title {
  font-size: 14px;
  font-weight: 600;
}

.card-desc {
  margin-top: 4px;
  font-size: 12px;
  color: var(--color-text-secondary);
}

.card-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.print-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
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

.logo-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 14px;
}

.logo-preview {
  max-height: 44px;
  max-width: 160px;
  object-fit: contain;
  border: 1px solid var(--color-border-light);
  border-radius: 4px;
  padding: 2px 4px;
}

.logo-empty {
  font-size: 12px;
  color: var(--color-text-placeholder);
}

.tip {
  font-size: 12px;
  color: var(--color-text-secondary);
}

.card-hint {
  margin-top: 12px;
  padding: 8px 12px;
  border-radius: var(--radius-md);
  background: var(--color-bg-page);
  font-size: 12px;
  color: var(--color-text-secondary);
}

.template-body {
  display: grid;
  grid-template-columns: 240px minmax(0, 1fr);
  gap: 16px;
  min-height: 320px;
}

.template-list {
  border-right: 1px solid var(--color-border-light);
  padding-right: 12px;
}

.template-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 9px 10px;
  border-radius: 4px;
  cursor: pointer;
  font-size: 13px;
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
  gap: 14px;
}

.editor-row {
  display: flex;
  gap: 14px;
}

.check-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 4px 12px;
}

.editor-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.print-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}
</style>
