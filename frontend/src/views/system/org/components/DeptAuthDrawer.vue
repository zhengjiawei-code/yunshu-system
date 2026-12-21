<template>
  <page-drawer v-model="visible" title="机构授权" :size="560">
    <div v-if="record" class="auth-head">
      <div class="auth-head__name">{{ record.deptName }}</div>
      <div class="auth-head__meta">
        <span class="mono">{{ record.deptCode }}</span>
        <span class="auth-head__dot">·</span>
        <span>{{ typeName(record.deptType) }}</span>
      </div>
    </div>

    <section class="auth-section">
      <h4 class="auth-section__title">业务能力</h4>
      <div class="auth-list">
        <div class="auth-item">
          <div class="auth-item__main">
            <div class="auth-item__title">能否发货</div>
            <div class="auth-item__desc">开启后，该机构可作为发货机构开单；开单模块保存时校验</div>
          </div>
          <el-switch v-model="form.allowShip" />
        </div>
        <div class="auth-item">
          <div class="auth-item__main">
            <div class="auth-item__title">能否到货</div>
            <div class="auth-item__desc">开启后，该机构可作为到货机构；到货卸车模块校验</div>
          </div>
          <el-switch v-model="form.allowArrival" />
        </div>
        <div class="auth-item">
          <div class="auth-item__main">
            <div class="auth-item__title">现付未付开单</div>
            <div class="auth-item__desc">开启后，客户现付运费未结清也可开单；资金风险，默认关闭</div>
          </div>
          <el-switch v-model="form.allowPrepaidUnpaid" />
        </div>
        <div class="auth-item">
          <div class="auth-item__main">
            <div class="auth-item__title">到付未付签收</div>
            <div class="auth-item__desc">开启后，到付运费未结清也可签收；资金风险，默认关闭</div>
          </div>
          <el-switch v-model="form.allowCollectUnpaidSign" />
        </div>
      </div>
    </section>

    <section class="auth-section">
      <h4 class="auth-section__title">结算配置</h4>
      <p v-if="!isOutlet" class="auth-section__placeholder">
        结算方式仅末端网点（机构类型=网点）可维护；其它类型不参与网点对账。
      </p>
      <template v-else>
        <el-radio-group v-model="form.settleMode" class="settle-mode">
          <el-radio :value="0">未配置</el-radio>
          <el-radio :value="1">一票一议</el-radio>
          <el-radio :value="2">按比例</el-radio>
        </el-radio-group>

        <div v-if="form.settleMode === 2" class="settle-fields">
          <div class="settle-field">
            <span class="settle-field__label">结算比例<em>*</em></span>
            <el-input-number
              v-model="form.settleRatio"
              :min="0.0001"
              :max="100"
              :precision="4"
              :step="0.1"
              size="small"
              controls-position="right"
            />
            <span class="settle-field__unit">%</span>
          </div>
          <div class="settle-field">
            <span class="settle-field__label">落货分成公式</span>
            <el-select
              v-model="form.landingShareFormulaId"
              size="small"
              clearable
              placeholder="留空=跟随系统默认公式"
              class="settle-field__select"
            >
              <el-option
                v-for="item in formulaOptions"
                :key="item.id"
                :label="`${item.formulaName}（v${item.version}）${item.isDefault ? ' · 默认' : ''}`"
                :value="item.id"
              />
            </el-select>
          </div>
          <p class="settle-hint">
            每票分成 = ROUND(公式 × 该票基数, 2)；留空表示跟随系统默认公式，
            <template v-if="defaultFormula">当前默认：{{ defaultFormula.formulaName }}</template>
            <template v-else>当前系统还没有可用默认公式，请先在 财务配置 → 对账公式 设置</template>。
          </p>
        </div>
        <p v-else class="settle-hint">
          {{ form.settleMode === 1
            ? '一票一议：不计算落货分成，对账时直接在费用明细里逐项确认金额。'
            : '未配置：该网点暂不参与网点对账，发起前需先补齐结算方式。' }}
        </p>
      </template>
    </section>

    <p class="auth-note">
      业务授权按机构独立生效，<strong>不随父机构自动继承</strong>；这里的开关控制“这个机构能不能做这类业务”，
      与角色的菜单/按钮功能权限是两回事，两者同时校验。
    </p>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="handleSubmit">保存</el-button>
    </template>
  </page-drawer>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { DeptNode, DeptSavePayload } from '@/types/dept'
import { updateDept } from '@/api/system/dept'
import { listReconFormulas } from '@/api/system/reconFormula'
import type { ReconFormula } from '@/types/reconFormula'
import PageDrawer from '@/components/base/PageDrawer.vue'

const props = defineProps<{
  modelValue: boolean
  record: DeptNode | null
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  saved: []
}>()

const TYPE_NAME: Record<number, string> = {
  1: '总部',
  2: '公司',
  3: '部门',
  4: '分拨中心',
  5: '网点'
}

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value)
})

const submitting = ref(false)

const form = reactive({
  allowShip: true,
  allowArrival: true,
  allowPrepaidUnpaid: false,
  allowCollectUnpaidSign: false,
  settleMode: 0 as 0 | 1 | 2,
  settleRatio: undefined as number | undefined,
  landingShareFormulaId: undefined as number | undefined
})

/** 结算配置只对网点（dept_type=5）开放 */
const isOutlet = computed(() => props.record?.deptType === 5)
const formulaOptions = ref<ReconFormula[]>([])
const defaultFormula = computed(() => formulaOptions.value.find((item) => item.isDefault) || null)

function typeName(type: number): string {
  return TYPE_NAME[type] || '—'
}

async function loadFormulaOptions() {
  try {
    const rows = await listReconFormulas(2)
    formulaOptions.value = rows.filter((item) => item.status === 1)
  } catch {
    formulaOptions.value = []
  }
}

watch(
  () => props.modelValue,
  (open) => {
    if (!open || !props.record) return
    form.allowShip = props.record.allowShip
    form.allowArrival = props.record.allowArrival
    form.allowPrepaidUnpaid = props.record.allowPrepaidUnpaid
    form.allowCollectUnpaidSign = props.record.allowCollectUnpaidSign
    form.settleMode = (props.record.settleMode ?? 0) as 0 | 1 | 2
    form.settleRatio = props.record.settleRatio ?? undefined
    form.landingShareFormulaId = props.record.landingShareFormulaId ?? undefined
    if (props.record.deptType === 5) loadFormulaOptions()
  }
)

async function handleSubmit() {
  const record = props.record
  if (!record) return

  // 结算配置校验：按比例必须有比例；留空公式由后端自动取默认（Q43），无可用默认时后端 400
  if (isOutlet.value && form.settleMode === 2) {
    if (!form.settleRatio || form.settleRatio <= 0) {
      ElMessage.error('按比例结算必须填写结算比例')
      return
    }
    if (!form.landingShareFormulaId && !defaultFormula.value) {
      ElMessage.error('系统还没有可用的默认落货分成公式，请先在 财务配置 → 对账公式 设置')
      return
    }
  }

  // 授权抽屉只改开关与结算配置，其余字段原样回传，避免后端校验或搜索路径缺字段
  const payload: DeptSavePayload = {
    parentId: record.parentId,
    deptType: record.deptType,
    deptNature: record.deptNature ?? 1,
    isLeaf: record.isLeaf,
    deptName: record.deptName,
    deptCode: record.deptCode,
    allowShip: form.allowShip,
    allowArrival: form.allowArrival,
    allowPrepaidUnpaid: form.allowPrepaidUnpaid,
    allowCollectUnpaidSign: form.allowCollectUnpaidSign,
    settleMode: isOutlet.value ? form.settleMode : undefined,
    settleRatio: isOutlet.value && form.settleMode === 2 ? form.settleRatio : undefined,
    landingShareFormulaId:
      isOutlet.value && form.settleMode === 2 ? form.landingShareFormulaId : undefined,
    leader: record.leader,
    phone: record.phone,
    address: record.address,
    sortOrder: record.sortOrder,
    status: record.status,
    remark: record.remark
  }

  submitting.value = true
  try {
    await updateDept(record.id, payload)
    ElMessage.success('授权已保存')
    visible.value = false
    emit('saved')
  } catch (error) {
    const message = (error as { message?: string })?.message
    if (message) ElMessage.error(message)
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.auth-head {
  padding-bottom: 12px;
  margin-bottom: 16px;
  border-bottom: 1px solid var(--color-border-light);
}

.auth-head__name {
  font-size: var(--font-size-base);
  font-weight: var(--font-weight-semibold);
  color: var(--color-text-primary);
}

.auth-head__meta {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 4px;
  font-size: var(--font-size-extra-small);
  color: var(--color-text-placeholder);
}

.auth-head__dot {
  color: var(--color-text-placeholder);
}

.mono {
  font-family: var(--font-family-number);
}

.auth-section + .auth-section {
  margin-top: 20px;
}

.auth-section__title {
  margin: 0 0 10px;
  font-size: var(--font-size-small);
  font-weight: var(--font-weight-medium);
  color: var(--color-text-primary);
}

.auth-section__placeholder {
  margin: 0;
  padding: 14px;
  font-size: var(--font-size-extra-small);
  color: var(--color-text-placeholder);
  line-height: 1.6;
  text-align: center;
  border: 1px dashed var(--color-border-light);
  border-radius: var(--radius-sm);
  background-color: var(--color-bg-subtle);
}

.auth-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.auth-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 12px 14px;
  border: 1px solid var(--color-border-light);
  border-radius: var(--radius-sm);
}

.auth-item__main {
  min-width: 0;
}

.auth-item__title {
  font-size: var(--font-size-small);
  font-weight: var(--font-weight-medium);
  color: var(--color-text-primary);
}

.auth-item__desc {
  margin-top: 2px;
  font-size: var(--font-size-extra-small);
  color: var(--color-text-placeholder);
  line-height: 1.5;
}

.auth-note {
  margin: 16px 0 0;
  padding: 10px 12px;
  font-size: var(--font-size-extra-small);
  color: var(--color-text-secondary);
  line-height: 1.6;
  background: var(--color-bg-subtle);
  border-radius: var(--radius-xs);
}

.settle-mode {
  display: flex;
  gap: 18px;
}

.settle-fields {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-top: 12px;
}

.settle-field {
  display: flex;
  align-items: center;
  gap: 8px;
}

.settle-field__label {
  width: 100px;
  flex: none;
  font-size: var(--font-size-extra-small);
  color: var(--color-text-secondary);
}

.settle-field__label em {
  margin-left: 2px;
  color: var(--color-danger);
  font-style: normal;
}

.settle-field__unit {
  font-size: var(--font-size-extra-small);
  color: var(--color-text-placeholder);
}

.settle-field__select {
  flex: 1;
  min-width: 0;
}

.settle-hint {
  margin: 10px 0 0;
  padding: 8px 10px;
  font-size: var(--font-size-extra-small);
  color: var(--color-text-secondary);
  line-height: 1.6;
  background: var(--color-bg-subtle);
  border-radius: var(--radius-xs);
}
</style>
