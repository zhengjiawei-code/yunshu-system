<template>
  <div v-loading="loading" class="recon-panel">
    <!-- ① 结算公式：系统内置，只读 -->
    <section class="recon-section is-locked">
      <div class="recon-head">
        <div class="recon-head__title">
          ① 结算公式（对账金额口径）
          <el-tag size="small" type="info">系统内置 · 只读</el-tag>
        </div>
        <span class="recon-head__hint">formula_type=1 · 不可编辑 / 不可删除 / 不可停用</span>
      </div>
      <div class="formula-readable">{{ settleReadable || '—' }}</div>
      <div class="formula-box">{{ settle?.expression || '—' }}</div>
      <p class="recon-note">
        上行是可读口径，下行是落库表达式（变量名）。落货分成的计算在下方「② 落货分成公式」中维护；
        本公式里的 <code>落货分成合计(RCP01)</code> 即其合计。一票一议与按比例共用这一套结算口径。
      </p>
    </section>

    <!-- ② 落货分成公式：可配置 -->
    <section class="recon-section">
      <div class="recon-head">
        <div class="recon-head__title">② 落货分成公式</div>
        <span class="recon-head__hint">
          按运单逐票计算：每票 = ROUND(基数 × 比例, 2)，账单合计 = Σ 每票
        </span>
      </div>

      <div class="recon-layout">
        <div class="flist">
          <div class="flist__head">
            <b>公式（{{ shareFormulas.length }}）</b>
            <el-button size="small" type="primary" @click="startCreate">新增</el-button>
          </div>
          <div class="flist__body">
            <div
              v-for="item in shareFormulas"
              :key="item.id"
              class="flist__item"
              :class="{ 'is-on': current?.id === item.id }"
              @click="select(item)"
            >
              <div class="flist__name">
                <span class="ellipsis">{{ item.formulaName }}</span>
                <el-tag v-if="item.isDefault" size="small" type="warning">默认</el-tag>
              </div>
              <div class="flist__meta">
                <el-tag size="small" :type="item.status === 1 ? 'success' : 'info'">
                  {{ item.status === 1 ? '启用' : '停用' }}
                </el-tag>
                <span>v{{ item.version }}</span>
                <span>· 被 {{ item.referencedDeptCount }} 个网点引用</span>
              </div>
            </div>
            <div v-if="!shareFormulas.length" class="flist__empty">
              暂无落货分成公式，点击「新增」创建
            </div>
          </div>
        </div>

        <div class="editor">
          <div class="editor__head">
            <h4 class="editor__title">
              {{ current?.formulaName || '新增落货分成公式' }}
              <el-tag v-if="current?.isDefault" size="small" type="warning">默认</el-tag>
            </h4>
            <div class="editor__actions">
              <el-button v-if="current" size="small" :disabled="current.isDefault" @click="handleSetDefault">
                设为默认
              </el-button>
              <el-button v-if="current" size="small" type="danger" plain @click="handleDelete">
                删除
              </el-button>
              <el-button size="small" type="primary" :loading="saving" :disabled="!canSubmit" @click="handleSave">
                保存公式
              </el-button>
            </div>
          </div>

          <div class="editor__grid">
            <label class="field">
              <span class="field__label">公式名称<em>*</em></span>
              <el-input v-model="draft.formulaName" size="small" maxlength="64" placeholder="如：到付×比例" />
            </label>
            <label class="field">
              <span class="field__label">基数变量<em>*</em></span>
              <el-select v-model="draft.baseVar" size="small" placeholder="用于明细 calc_base 展示">
                <el-option
                  v-for="item in amountVariables"
                  :key="item.token"
                  :label="item.display"
                  :value="item.token"
                />
              </el-select>
            </label>
            <label class="field field--wide">
              <span class="field__label">说明</span>
              <el-input v-model="draft.description" size="small" maxlength="500" placeholder="口径来源、生效范围、调整原因" />
            </label>
          </div>

          <div class="editor__line">
            <el-checkbox v-model="draft.isDefault" :disabled="current?.isDefault">
              设为默认公式（全公司唯一）
            </el-checkbox>
            <el-switch
              v-if="current"
              :model-value="current.status === 1"
              active-text="启用"
              inactive-text="停用"
              @change="handleToggleStatus"
            />
            <span class="muted">
              {{ current ? `当前 v${current.version} · 最近修改 ${current.updateByName || '—'} ${current.updateTime || ''}` : '保存后生成 v1' }}
            </span>
          </div>

          <div class="editor__label">
            表达式<em>*</em>
            <span class="muted">支持 + − × ÷ ( )、数字常量、ROUND/MAX/MIN/ABS</span>
          </div>
          <el-input
            ref="exprRef"
            v-model="draft.expression"
            type="textarea"
            :rows="3"
            class="mono-input"
            spellcheck="false"
            placeholder="ROUND(COLLECT * RATIO / 100, 2)"
          />
          <p v-if="exprError" class="inline-err">{{ exprError }}</p>
          <p v-else-if="draft.expression" class="inline-ok">
            表达式校验通过 · 引用 {{ usedVariables.length }} 个变量
          </p>

          <div class="editor__label">
            变量字典
            <span class="muted">点击插入光标处；展示为「费用名称(费用编码)」，插入的是表达式变量名</span>
          </div>
          <div class="var-grid">
            <button
              v-for="item in variables"
              :key="item.token"
              type="button"
              class="var-chip"
              :title="item.source"
              @click="insertToken(item.token)"
            >
              <b>{{ item.display }}</b>
              <span>表达式变量：{{ item.token }}</span>
            </button>
          </div>

          <div class="editor__label">公式预览（可读化）</div>
          <div class="formula-box">{{ previewText || '—' }}</div>

          <div class="editor__label">
            按票试算
            <span class="muted">选一张真实运单按本表达式试算，不落库</span>
          </div>
          <div class="trial-bar">
            <el-input
              v-model="trialWaybillNo"
              size="small"
              class="trial-bar__input"
              placeholder="样例运单号（可空）"
              clearable
            />
            <el-input v-model.number="draft.ratio" size="small" class="trial-bar__ratio" placeholder="比例 %">
              <template #append>%</template>
            </el-input>
            <el-button size="small" :loading="trialLoading" @click="runTrial">开始试算</el-button>
            <span class="muted">
              样例运单：{{ variableDisplay('COLLECT_FEE') }} {{ trialValue('COLLECT_FEE') }} ·
              {{ variableDisplay('TOTAL_FEE') }} {{ trialValue('TOTAL_FEE') }}
            </span>
          </div>
          <div v-if="trial" class="trial-result">
            <div class="trial-result__sum">
              <span>试算结果</span>
              <b>{{ trial.waybillNo || '表达式试算' }}</b>
              <strong>¥{{ formatMoney(trial.result) }}</strong>
            </div>
            <el-table :data="trial.variables" size="small" border class="recon-table">
              <el-table-column prop="display" label="项目（费用名称(编码)）" min-width="200" />
              <el-table-column label="取值" width="140" align="right">
                <template #default="{ row }">{{ formatMoney(row.value) }}</template>
              </el-table-column>
            </el-table>
          </div>

          <template v-if="current">
            <div class="editor__label">
              变更日志（最近 20 版）
              <span class="muted">以历史快照回滚会生成新版本，不覆盖</span>
            </div>
            <el-table :data="historyRows" size="small" border class="recon-table">
              <el-table-column prop="version" label="版本" width="70">
                <template #default="{ row }">v{{ row.version }}</template>
              </el-table-column>
              <el-table-column prop="changeTypeName" label="变更" width="90" />
              <el-table-column prop="changeByName" label="操作人" width="100">
                <template #default="{ row }">{{ row.changeByName || '—' }}</template>
              </el-table-column>
              <el-table-column prop="changeTime" label="时间" width="160" />
              <el-table-column prop="changeRemark" label="备注" min-width="120">
                <template #default="{ row }">{{ row.changeRemark || '—' }}</template>
              </el-table-column>
              <el-table-column label="操作" width="90" align="center">
                <template #default="{ row }">
                  <el-button
                    link
                    type="primary"
                    size="small"
                    :disabled="row.version === current?.version"
                    @click="handleRollback(row)"
                  >
                    回滚
                  </el-button>
                </template>
              </el-table-column>
              <template #empty>暂无变更记录</template>
            </el-table>
          </template>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createReconFormula,
  deleteReconFormula,
  getReconFormulaCatalog,
  getReconFormulaHistory,
  rollbackReconFormula,
  setDefaultReconFormula,
  trialReconFormula,
  updateReconFormula,
  updateReconFormulaStatus
} from '@/api/system/reconFormula'
import { getWaybillPage } from '@/api/operation'
import { formatMoney } from '@/utils/operationDict'
import type {
  ReconFormula,
  ReconFormulaCatalog,
  ReconFormulaHistory,
  ReconFormulaTrial,
  ReconFormulaVariable
} from '@/types/reconFormula'

defineOptions({ name: 'ReconFormulaPanel' })

const WHITELIST_FUNCTIONS = new Set(['ROUND', 'MAX', 'MIN', 'ABS'])

const loading = ref(false)
const saving = ref(false)
const trialLoading = ref(false)

const catalog = ref<ReconFormulaCatalog>({
  settleFormula: null,
  shareFormulas: [],
  variables: [],
  settleVariables: []
})
const current = ref<ReconFormula | null>(null)
const historyRows = ref<ReconFormulaHistory[]>([])
const trial = ref<ReconFormulaTrial | null>(null)
const trialWaybillNo = ref('')
const exprRef = ref()

const draft = reactive({
  formulaName: '',
  expression: '',
  baseVar: '',
  description: '',
  isDefault: false,
  ratio: 3.5 as number | undefined
})

const settle = computed(() => catalog.value.settleFormula)
const shareFormulas = computed(() => catalog.value.shareFormulas)
const variables = computed<ReconFormulaVariable[]>(() => catalog.value.variables)
const settleVariables = computed<ReconFormulaVariable[]>(() => catalog.value.settleVariables)
const amountVariables = computed(() => variables.value.filter((item) => item.amount))

/** token → 「费用名称(费用编码)」：两类公式的字典合并，只读结算公式与预览共用 */
const displayMap = computed(() => {
  const map = new Map<string, string>()
  ;[...variables.value, ...settleVariables.value].forEach((item) => {
    map.set(item.token, item.display)
  })
  return map
})

function variableDisplay(token: string): string {
  return displayMap.value.get(token) || token
}

/** 把表达式里的变量名替换为「名称(编码)」，运算符与数字原样保留 */
function readableExpression(expression: string | undefined): string {
  if (!expression) return ''
  return expression.replace(/[A-Za-z_][A-Za-z0-9_]*/g, (raw) => {
    const token = raw.toUpperCase()
    if (WHITELIST_FUNCTIONS.has(token)) return token
    return variableDisplay(token)
  })
}

const settleReadable = computed(() => readableExpression(settle.value?.expression))

const tokenSet = computed(() => new Set(variables.value.map((item) => item.token)))

/** 从表达式中提取变量 token（去掉白名单函数名） */
const usedVariables = computed(() => {
  const matched = draft.expression.match(/[A-Za-z_][A-Za-z0-9_]*/g) || []
  const tokens = new Set<string>()
  matched.forEach((raw) => {
    const token = raw.toUpperCase()
    if (!WHITELIST_FUNCTIONS.has(token)) tokens.add(token)
  })
  return [...tokens]
})

/** 前端预校验：与后端 ReconFormulaParser 口径一致，仅用于即时反馈，保存以服务端为准 */
const exprError = computed(() => {
  const text = draft.expression.trim()
  if (!text) return ''
  let depth = 0
  for (const ch of text) {
    if (ch === '(') depth += 1
    if (ch === ')') {
      depth -= 1
      if (depth < 0) return '公式语法错误：括号不配对'
    }
  }
  if (depth !== 0) return '公式语法错误：括号不配对'
  const matched = text.match(/[A-Za-z_][A-Za-z0-9_]*/g) || []
  for (const raw of matched) {
    const token = raw.toUpperCase()
    if (WHITELIST_FUNCTIONS.has(token)) continue
    if (!tokenSet.value.has(token)) return `公式包含未定义变量：${token}`
    if (token === 'LANDING_SHARE') return '落货分成公式不能引用落货分成合计（会自我循环）'
  }
  if (!usedVariables.value.length) return '公式至少引用一个费用变量'
  if (!usedVariables.value.includes('RATIO')) return '按比例结算的落货分成公式必须引用结算比例 RATIO'
  if (/\/\s*0+(\.0*)?\s*(?=[),+\-*/]|$)/.test(text)) return '公式存在除零风险'
  return ''
})

const canSubmit = computed(() =>
  Boolean(draft.formulaName.trim()) && Boolean(draft.baseVar) && Boolean(draft.expression.trim()) && !exprError.value
)

const previewText = computed(() => readableExpression(draft.expression))

/* ------------------------------ 数据加载 ------------------------------ */

async function loadCatalog() {
  loading.value = true
  try {
    catalog.value = await getReconFormulaCatalog()
  } catch {
    catalog.value = { settleFormula: null, shareFormulas: [], variables: [], settleVariables: [] }
  } finally {
    loading.value = false
  }
}

function applyFormula(formula: ReconFormula) {
  draft.formulaName = formula.formulaName
  draft.expression = formula.expression
  draft.baseVar = formula.baseVar
  draft.description = formula.description || ''
  draft.isDefault = formula.isDefault
}

async function select(formula: ReconFormula) {
  current.value = formula
  applyFormula(formula)
  trial.value = null
  await loadHistory(formula.id)
}

function startCreate() {
  current.value = null
  historyRows.value = []
  trial.value = null
  draft.formulaName = ''
  draft.expression = ''
  draft.baseVar = 'COLLECT_FEE'
  draft.description = ''
  draft.isDefault = !shareFormulas.value.length
}

async function loadHistory(id: number) {
  try {
    historyRows.value = await getReconFormulaHistory(id)
  } catch {
    historyRows.value = []
  }
}

/* ------------------------------ 交互 ------------------------------ */

function insertToken(token: string) {
  const value = draft.expression || ''
  const el = exprRef.value?.$el?.querySelector('textarea') as HTMLTextAreaElement | null
  if (!el) {
    draft.expression = value ? `${value} ${token}` : token
    return
  }
  const start = el.selectionStart ?? value.length
  const end = el.selectionEnd ?? value.length
  const needSpace = start > 0 && !/\s$/.test(value.slice(0, start))
  const prefix = needSpace ? ' ' : ''
  draft.expression = `${value.slice(0, start)}${prefix}${token}${value.slice(end)}`
  const caret = start + prefix.length + token.length
  nextTick(() => {
    el.focus()
    el.setSelectionRange(caret, caret)
  })
}

function trialValue(token: string): string {
  const line = trial.value?.variables.find((item) => item.token === token)
  return line ? formatMoney(line.value) : '—'
}

async function runTrial() {
  if (exprError.value) {
    ElMessage.error(exprError.value)
    return
  }
  if (!draft.expression.trim()) {
    ElMessage.error('请先填写表达式')
    return
  }
  trialLoading.value = true
  try {
    let waybillId: number | undefined
    const waybillNo = trialWaybillNo.value.trim()
    if (waybillNo) {
      const page = await getWaybillPage({ pageNum: 1, pageSize: 1, f_waybillNo: waybillNo })
      const row = page.data?.[0]
      if (row) {
        waybillId = row.id
      } else {
        ElMessage.warning('未找到该运单号，改为仅按表达式试算（未取数变量按 0）')
      }
    }
    trial.value = await trialReconFormula({
      formulaType: 2,
      expression: draft.expression.trim(),
      ratio: draft.ratio,
      waybillId
    })
  } catch {
    trial.value = null
  } finally {
    trialLoading.value = false
  }
}

async function handleSave() {
  if (!canSubmit.value) {
    ElMessage.error(exprError.value || '请完善公式名称、基数变量与表达式')
    return
  }
  saving.value = true
  try {
    const payload = {
      formulaName: draft.formulaName.trim(),
      expression: draft.expression.trim(),
      baseVar: draft.baseVar,
      description: draft.description.trim() || undefined,
      isDefault: draft.isDefault,
      version: current.value?.version
    }
    const saved = current.value
      ? await updateReconFormula(current.value.id, payload)
      : await createReconFormula(payload)
    await loadCatalog()
    const row = shareFormulas.value.find((item) => item.id === saved.id) || null
    if (row) {
      current.value = row
      applyFormula(row)
      await loadHistory(row.id)
    }
    ElMessage.success(`公式已保存，当前 v${saved.version}`)
  } catch {
    // 请求层已提示
  } finally {
    saving.value = false
  }
}

async function handleSetDefault() {
  const target = current.value
  if (!target) return
  try {
    await ElMessageBox.confirm(
      `确定把「${target.formulaName}」设为默认落货分成公式？全公司只能有一个默认公式，原默认会自动取消。`,
      '设为默认',
      { type: 'warning', confirmButtonText: '确认设置', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await setDefaultReconFormula(target.id)
    await loadCatalog()
    const row = shareFormulas.value.find((item) => item.id === target.id) || null
    if (row) {
      current.value = row
      applyFormula(row)
      await loadHistory(row.id)
    }
    ElMessage.success('已设为默认公式')
  } catch {
    // 请求层已提示
  }
}

async function handleToggleStatus(value: boolean | string | number) {
  const target = current.value
  if (!target) return
  const status = value ? 1 : 0
  const wasDefault = target.isDefault
  const dependents = target.dependentDeptCount ?? 0
  try {
    await updateReconFormulaStatus(target.id, status)
    await loadCatalog()
    const row = shareFormulas.value.find((item) => item.id === target.id) || null
    if (row) current.value = row
    if (status === 0 && wasDefault) {
      ElMessage.warning(
        `当前有 ${dependents} 个按比例网点依赖默认公式，停用后需重新指定默认公式，否则这些网点无法发起对账与保存配置`
      )
    } else {
      ElMessage.success(status === 1 ? '公式已启用' : '公式已停用')
    }
  } catch {
    // 请求层已提示
  }
}

async function handleDelete() {
  const target = current.value
  if (!target) return
  const tip = target.referencedDeptCount > 0
    ? `该公式已被 ${target.referencedDeptCount} 个网点引用，需先解除引用才能删除。仍要尝试？`
    : `确定删除「${target.formulaName}」？删除后历史版本仍可追溯。`
  try {
    await ElMessageBox.confirm(tip, '删除公式', {
      type: 'warning',
      confirmButtonText: '确认删除',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  try {
    await deleteReconFormula(target.id)
    ElMessage.success('公式已删除')
    current.value = null
    historyRows.value = []
    trial.value = null
    startCreate()
    await loadCatalog()
  } catch {
    // 请求层已提示（被引用时为 409）
  }
}

async function handleRollback(row: ReconFormulaHistory) {
  const target = current.value
  if (!target) return
  try {
    await ElMessageBox.confirm(
      `确定回滚到 v${row.version}？系统会以该版本快照生成新版本 v${target.version + 1}，历史版本保留。`,
      '版本回滚',
      { type: 'warning', confirmButtonText: '确认回滚', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    const saved = await rollbackReconFormula(target.id, {
      targetVersion: row.version,
      version: target.version
    })
    await loadCatalog()
    const latest = shareFormulas.value.find((item) => item.id === saved.id) || null
    if (latest) {
      current.value = latest
      applyFormula(latest)
      await loadHistory(latest.id)
    }
    ElMessage.success(`已回滚到 v${row.version}，生成新版本 v${saved.version}`)
  } catch {
    // 请求层已提示
  }
}

onMounted(async () => {
  await loadCatalog()
  const first = shareFormulas.value.find((item) => item.isDefault) || shareFormulas.value[0]
  if (first) {
    await select(first)
  } else {
    startCreate()
  }
})
</script>

<style scoped>
.recon-panel {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-width: 0;
}

.recon-section {
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-sm);
  padding: 14px 16px;
  background: var(--color-white);
}

.recon-section.is-locked {
  background: var(--color-bg-subtle);
}

.recon-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 10px;
}

.recon-head__title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: var(--font-size-small);
  font-weight: var(--font-weight-semibold);
  color: var(--color-text-primary);
}

.recon-head__hint {
  font-size: var(--font-size-extra-small);
  color: var(--color-text-placeholder);
}

.formula-readable {
  padding: 10px 12px;
  margin-bottom: 6px;
  border-radius: var(--radius-xs);
  background: var(--color-white);
  border: 1px dashed var(--color-border-light);
  font-size: var(--font-size-extra-small);
  line-height: 1.9;
  color: var(--color-text-primary);
  word-break: break-all;
}

.formula-box {
  padding: 10px 12px;
  border-radius: var(--radius-xs);
  background: var(--color-bg-page);
  border: 1px solid var(--color-border-light);
  font-family: var(--font-family-number);
  font-size: var(--font-size-extra-small);
  line-height: 1.8;
  color: var(--color-text-primary);
  word-break: break-all;
}

.recon-note {
  margin: 10px 0 0;
  font-size: var(--font-size-extra-small);
  color: var(--color-text-secondary);
  line-height: 1.6;
}

.recon-layout {
  display: grid;
  grid-template-columns: 264px minmax(0, 1fr);
  gap: 16px;
  min-width: 0;
  align-items: start;
}

.flist {
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-sm);
  overflow: hidden;
}

.flist__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 12px;
  border-bottom: 1px solid var(--color-border-light);
  font-size: var(--font-size-extra-small);
  color: var(--color-text-primary);
}

.flist__body {
  max-height: 420px;
  overflow-y: auto;
}

.flist__item {
  padding: 10px 12px;
  border-bottom: 1px solid var(--color-border-light);
  cursor: pointer;
  transition: background-color 0.15s;
}

.flist__item:hover {
  background: var(--color-bg-hover);
}

.flist__item.is-on {
  background: var(--color-primary-light-5);
}

.flist__name {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: var(--font-size-small);
  font-weight: var(--font-weight-medium);
  color: var(--color-text-primary);
}

.flist__meta {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 6px;
  font-size: var(--font-size-extra-small);
  color: var(--color-text-placeholder);
}

.flist__empty {
  padding: 24px 12px;
  text-align: center;
  font-size: var(--font-size-extra-small);
  color: var(--color-text-placeholder);
}

.editor {
  min-width: 0;
}

.editor__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.editor__title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0;
  font-size: var(--font-size-small);
  font-weight: var(--font-weight-semibold);
  color: var(--color-text-primary);
}

.editor__actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.editor__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 14px;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.field--wide {
  grid-column: 1 / -1;
}

.field__label {
  font-size: var(--font-size-extra-small);
  color: var(--color-text-secondary);
}

.field__label em,
.editor__label em {
  margin-left: 2px;
  color: var(--color-danger);
  font-style: normal;
}

.editor__line {
  display: flex;
  align-items: center;
  gap: 16px;
  flex-wrap: wrap;
  margin: 12px 0 4px;
}

.editor__label {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 16px 0 8px;
  font-size: var(--font-size-extra-small);
  font-weight: var(--font-weight-medium);
  color: var(--color-text-primary);
}

.muted {
  font-weight: normal;
  color: var(--color-text-placeholder);
}

.mono {
  font-family: var(--font-family-number);
}

.ellipsis {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.mono-input :deep(textarea) {
  font-family: var(--font-family-number);
  font-size: var(--font-size-extra-small);
  line-height: 1.7;
}

.inline-err {
  margin: 6px 0 0;
  font-size: var(--font-size-extra-small);
  color: var(--color-danger);
}

.inline-ok {
  margin: 6px 0 0;
  font-size: var(--font-size-extra-small);
  color: var(--color-success);
}

.var-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(168px, 1fr));
  gap: 6px;
}

.var-chip {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
  padding: 6px 8px;
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-xs);
  background: var(--color-white);
  cursor: pointer;
  text-align: left;
  transition: border-color 0.15s, background-color 0.15s;
}

.var-chip:hover {
  border-color: var(--color-primary);
  background: var(--color-primary-light-5);
}

.var-chip b {
  font-family: var(--font-family-number);
  font-size: var(--font-size-extra-small);
  color: var(--color-text-primary);
}

.var-chip span {
  font-size: var(--font-size-extra-small);
  color: var(--color-text-placeholder);
}

.trial-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.trial-bar__input {
  width: 200px;
}

.trial-bar__ratio {
  width: 130px;
}

.trial-result {
  margin-top: 10px;
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-xs);
  padding: 10px;
}

.trial-result__sum {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
  font-size: var(--font-size-extra-small);
  color: var(--color-text-secondary);
}

.trial-result__sum strong {
  margin-left: auto;
  font-family: var(--font-family-number);
  font-size: var(--font-size-base);
  color: var(--color-text-primary);
}

.recon-table {
  width: 100%;
}
</style>
