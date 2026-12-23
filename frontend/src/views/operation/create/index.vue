<template>
  <div class="op-page">
    <div class="op-top">
      <div class="op-tabs">
        <button type="button" class="op-tab" :class="{ active: activeTab === 'create' }" @click="activeTab = 'create'">
          开单揽收
        </button>
        <button type="button" class="op-tab" :class="{ active: activeTab === 'pre' }" @click="switchTab('pre')">
          预开单揽收<span v-if="preTotal" class="tab-badge">{{ preTotal }}</span>
        </button>
      </div>
      <div class="op-context">
        <span class="ctx-item">
          开单网点 <b class="ctx-org">{{ originDeptName }}</b>
        </span>
        <span class="ctx-item">开单员 <b>{{ userStore.displayName }}</b></span>
        <span class="ctx-item">开单时间 <b>{{ nowText }}</b></span>
      </div>
    </div>

    <!-- Tab2：预开单只读列表（本阶段占位） -->
    <div v-if="activeTab === 'pre'" class="pre-card">
      <div class="pre-head">
        <div class="sec-title">预开单列表</div>
        <div class="pre-tools">
          <span class="placeholder-note">本阶段只读占位：接单 / 退回 / 确认揽收在下一阶段开放</span>
          <el-button size="small" @click="loadPreOrders">刷新</el-button>
        </div>
      </div>
      <el-table v-loading="preLoading" :data="preOrders" height="360" size="small" border class="pre-table">
        <el-table-column prop="preOrderNo" label="预开单号" width="170" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="preStatusType(row.status)">{{ preStatusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="customerName" label="客户名称" min-width="150" show-overflow-tooltip />
        <el-table-column prop="destName" label="目的地" min-width="180" show-overflow-tooltip />
        <el-table-column prop="quantity" label="件数" width="90" align="right" />
        <el-table-column prop="weight" label="重量(kg)" width="110" align="right" />
        <el-table-column prop="volume" label="体积(m³)" width="110" align="right" />
        <el-table-column prop="expectPickupTime" label="期望提货时间" width="160" />
        <el-table-column prop="submitTime" label="提交时间" width="160" />
        <template #empty>暂无预开单</template>
      </el-table>
      <div class="pre-summary">
        合计：共 {{ preTotal }} 条 · 件数 {{ preSummary.quantity ?? 0 }} · 重量 {{ preSummary.weight ?? 0 }} kg · 体积
        {{ preSummary.volume ?? 0 }} m³
      </div>
    </div>

    <!-- Tab1：开单表单 -->
    <div v-show="activeTab === 'create'" ref="formAreaRef" class="op-form">
      <div v-if="errorList.length" class="form-alert">
        <b>请先修正以下问题：</b>{{ errorList.join('；') }}
      </div>

      <!-- 基本信息 -->
      <section class="card">
        <div class="sec-head">
          <div class="sec-title">基本信息</div>
          <div class="hub-tags">
            <span>始发网点 <b>{{ originHubName || selectedDeptName || '—' }}</b></span>
            <span>运达网点 <b>{{ selectedRoute?.destHubName || '—' }}</b></span>
          </div>
        </div>
        <div class="grid four">
          <label class="field"><span class="lbl">运单号</span><el-input model-value="保存后自动生成" disabled /></label>
          <label class="field"><span class="lbl">关联单号</span><el-input v-model="form.relatedNo" placeholder="客户/上游单据号" /></label>
          <label class="field"><span class="lbl">业务员</span>
            <el-input
              v-model="form.salesName"
              :disabled="salespersonLocked"
              :placeholder="salespersonLocked ? '已按客户+线路自动带出' : '选填'"
            />
            <span v-if="salespersonLocked" class="inline-hint">自动带出，不可修改</span>
          </label>
          <div class="field"><span class="lbl">业务类型</span>
            <el-radio-group v-model="form.bizType" class="seg">
              <el-radio-button :value="1">整车</el-radio-button>
              <el-radio-button :value="2">零担</el-radio-button>
            </el-radio-group>
          </div>
        </div>
        <div class="grid dest-row">
          <div ref="destFieldRef" class="field dest-field">
            <span class="lbl"><i class="star">*</i>目的地</span>
            <el-input
              v-model="form.destText"
              :class="{ 'is-empty': !form.destDistrictCode }"
              placeholder="输入街道/区县/城市关键字，如 白云"
              clearable
              @input="onDestInput"
              @focus="onDestFocus"
              @clear="clearDestination"
            />
            <div v-if="destOpen" class="pop-panel dest-panel">
              <div v-if="destLoading" class="pop-empty">匹配中…</div>
              <template v-else-if="destOptions.length">
                <div class="cand-head">
                  <span>目的地</span>
                  <span>运达网点</span>
                  <span>路由</span>
                  <span>类型·时效·里程</span>
                  <span>提供服务</span>
                </div>
                <button
                  v-for="(item, index) in destOptions"
                  :key="item.routeKeys.join('-') + index"
                  type="button"
                  class="cand-row"
                  :class="{ disabled: item.noRoute }"
                  @mousedown.prevent="pickDestination(item)"
                >
                  <span class="cand-dest" :title="item.destName">{{ item.destName }}</span>
                  <span class="cand-hub" :title="item.destHubName || '—'">{{ item.destHubName || '—' }}</span>
                  <span class="cand-route">
                    <span v-if="item.noRoute" class="cand-none">暂无可用路由</span>
                    <span v-else class="cand-chain">{{ item.chainText }}</span>
                  </span>
                  <span class="cand-type">
                    <template v-if="item.noRoute">—</template>
                    <template v-else>
                      <span class="badge" :class="item.endType === 1 ? 'badge-direct' : 'badge-out'">
                        {{ item.endType === 1 ? '直达' : '外转' }}
                      </span>
                      <span v-if="item.recommended" class="cand-recommend">推荐</span>
                      <span class="cand-meta">{{ item.totalHours ?? '—' }}h {{ item.totalMileage ?? '—' }}km</span>
                    </template>
                  </span>
                  <span class="cand-desc">
                    <span
                      v-if="!item.noRoute"
                      class="cand-service"
                      :title="'提供服务：' + (item.provideServices || '—')"
                    ><span class="svc-value">{{ item.provideServices || '—' }}</span></span>
                    <span v-else>—</span>
                  </span>
                </button>
              </template>
              <div v-else class="pop-empty">未找到匹配的目的地</div>
            </div>
          </div>

          <div ref="routeFieldRef" class="field route-field">
            <span class="lbl"><i class="star">*</i>线路</span>
            <div class="route-box" :class="{ 'is-empty': !selectedRoute }">
              <template v-if="selectedRoute">
                <span class="route-chain" :title="selectedRoute.chainText">{{ selectedRoute.chainText }}</span>
                <span class="badge" :class="selectedRoute.endType === 1 ? 'badge-direct' : 'badge-out'">
                  {{ selectedRoute.endType === 1 ? '直达' : '外转' }}
                </span>
                <span class="route-meta">{{ selectedRoute.nodeCount }} 节点 · {{ selectedRoute.totalHours ?? '—' }}h ·
                  {{ selectedRoute.totalMileage ?? '—' }}km</span>
                <button
                  v-if="routeOptions.length > 1"
                  type="button"
                  class="switch-btn"
                  @click.stop="routeOpen = !routeOpen"
                >
                  切换({{ routeOptions.length }})
                </button>
              </template>
              <span v-else class="route-placeholder">选择目的地后自动带出线路</span>
              <div v-if="routeOpen && routeOptions.length" class="pop-panel route-panel">
                <div class="cand-head">
                  <span>目的地</span>
                  <span>运达网点</span>
                  <span>路由</span>
                  <span>类型·时效·里程</span>
                  <span>提供服务</span>
                </div>
                <button
                  v-for="item in routeOptions"
                  :key="item.routeKeys.join('-')"
                  type="button"
                  class="cand-row"
                  :class="{ active: isSameRoute(item) }"
                  @mousedown.prevent="selectRoute(item)"
                >
                  <span class="cand-dest" :title="item.destName">{{ item.destName }}</span>
                  <span class="cand-hub" :title="item.destHubName || '—'">{{ item.destHubName || '—' }}</span>
                  <span class="cand-route">
                    <span class="cand-chain">{{ item.chainText }}</span>
                  </span>
                  <span class="cand-type">
                    <span class="badge" :class="item.endType === 1 ? 'badge-direct' : 'badge-out'">
                      {{ item.endType === 1 ? '直达' : '外转' }}
                    </span>
                    <span v-if="item.recommended" class="cand-recommend">推荐</span>
                    <span class="cand-meta">{{ item.totalHours ?? '—' }}h {{ item.totalMileage ?? '—' }}km</span>
                  </span>
                  <span class="cand-desc">
                    <span
                      class="cand-service"
                      :title="'提供服务：' + (item.provideServices || '—')"
                    ><span class="svc-value">{{ item.provideServices || '—' }}</span></span>
                  </span>
                </button>
              </div>
            </div>
          </div>
        </div>
      </section>

      <!-- 发货方 / 收货方 -->
      <div class="grid two">
        <section class="card">
          <div class="sec-head"><div class="sec-title">发货方</div></div>
          <div class="grid two">
            <label class="field span2"><span class="lbl">发货单位</span>
              <el-input v-model="form.senderCompany" placeholder="选填" />
            </label>
            <div ref="senderRowRef" class="sender-row span2">
              <label class="field"><span class="lbl"><i class="star">*</i>发货人</span>
                <el-input
                  v-model="form.senderName"
                  :class="{ 'is-empty': !form.senderName }"
                  @input="onSenderNameInput"
                  @focus="onSenderFocus"
                />
              </label>
              <label class="field"><span class="lbl"><i class="star">*</i>发货电话</span>
                <el-input
                  v-model="form.senderPhone"
                  :class="{ 'is-empty': !form.senderPhone }"
                  @input="onSenderPhoneInput"
                  @focus="onSenderFocus"
                />
              </label>
              <div v-if="senderDropdownOpen && customerCandidates.length" class="pop-panel sender-panel">
                <div class="sender-panel-head">
                  <span>发货人</span>
                  <span>发货人电话</span>
                  <span>客户名称</span>
                  <span>是否月结</span>
                </div>
                <button
                  v-for="item in customerCandidates"
                  :key="item.id"
                  type="button"
                  class="sender-option"
                  @click="onCustomerSelected(item.id)"
                >
                  <span class="sender-col">{{ item.primarySenderName || '—' }}</span>
                  <span class="sender-col">{{ item.primarySenderPhone || item.contactPhone || '—' }}</span>
                  <span class="sender-col sender-col-name">{{ item.customerName }}</span>
                  <span class="sender-col">
                    <el-tag :type="item.monthlyAllowed ? 'success' : 'info'" size="small">
                      {{ item.monthlyAllowed ? '月结' : '不月结' }}
                    </el-tag>
                  </span>
                </button>
              </div>
            </div>
            <label class="field span2"><span class="lbl">客户名称</span>
              <div v-if="selectedCustomerId" class="readonly-box">
                <el-input v-model="customerName" class="customer-name-input" maxlength="100" />
                <span class="matched-tag">已匹配</span>
                <el-button
                  v-if="customerCandidates.length > 1"
                  link
                  type="primary"
                  @click="clearCustomerSelection"
                >重选</el-button>
              </div>
              <div v-else class="readonly-box">
                <span v-if="customerCandidates.length > 0" class="muted">
                  匹配到 {{ customerCandidates.length }} 个已入档客户，请从下拉列表选择
                </span>
                <span v-else-if="form.senderName || form.senderPhone" class="muted">
                  未匹配，保存运单后自动建档
                </span>
                <span v-else class="muted">输入发货人或发货电话后自动匹配</span>
              </div>
              <div v-if="phoneChanged" class="customer-warn">
                发货电话已变更，将按新电话新建客户，不覆盖原客户档案
              </div>
              <div v-else-if="selectedCustomer && customerName !== selectedCustomer.customerName" class="customer-warn">
                仅本单修改客户名称，不影响客户档案
              </div>
              <div v-if="selectedCustomer" class="customer-extra">
                <span>{{ selectedCustomer.customerCode }}</span>
                <span>{{ selectedCustomer.contactPhone }}</span>
                <span>
                  授信：{{ selectedCustomer.creditUnlimited ? '不限' : moneyText(selectedCustomer.creditLimit) }}
                  <template v-if="!selectedCustomer.creditUnlimited">（已用 {{ moneyText(selectedCustomer.creditUsed) }}）</template>
                </span>
                <el-tag :type="selectedCustomer.monthlyAllowed ? 'success' : 'info'" size="small">
                  {{ selectedCustomer.monthlyAllowed ? '允许月结' : '不月结' }}
                </el-tag>
                <el-tag v-if="selectedCustomer.signed" type="success" size="small">已签约</el-tag>
              </div>
            </label>
            <label class="field span2"><span class="lbl">发货地址</span>
              <el-input v-model="form.senderAddress" />
            </label>
          </div>
        </section>
        <section class="card">
          <div class="sec-head"><div class="sec-title">收货方</div></div>
          <div class="grid two">
            <label class="field span2"><span class="lbl">收货单位</span>
              <el-input v-model="form.receiverCompany" placeholder="选填" />
            </label>
            <label class="field"><span class="lbl"><i class="star">*</i>收货人</span>
              <el-input v-model="form.receiverName" :class="{ 'is-empty': !form.receiverName }" />
            </label>
            <label class="field"><span class="lbl"><i class="star">*</i>收货电话</span>
              <el-input v-model="form.receiverPhone" :class="{ 'is-empty': !form.receiverPhone }" />
            </label>
            <div class="field span2">
              <span class="lbl">所在地区</span>
              <div class="region-selects">
                <el-select
                  v-model="form.receiverProvinceCode"
                  placeholder="省"
                  size="small"
                  clearable
                  @change="onReceiverProvinceChange"
                >
                  <el-option v-for="item in provinceOptions" :key="item.code" :label="item.name" :value="item.code" />
                </el-select>
                <el-select
                  v-model="form.receiverCityCode"
                  placeholder="市"
                  size="small"
                  clearable
                  :disabled="!form.receiverProvinceCode"
                  @change="onReceiverCityChange"
                >
                  <el-option v-for="item in cityOptions" :key="item.code" :label="item.name" :value="item.code" />
                </el-select>
                <el-select
                  v-model="form.receiverDistrictCode"
                  placeholder="区县"
                  size="small"
                  clearable
                  :disabled="!form.receiverCityCode"
                  @change="onReceiverDistrictChange"
                >
                  <el-option v-for="item in districtOptions" :key="item.code" :label="item.name" :value="item.code" />
                </el-select>
                <el-select
                  v-model="form.receiverTownCode"
                  placeholder="乡镇"
                  size="small"
                  clearable
                  :disabled="!form.receiverDistrictCode"
                  @change="onReceiverTownChange"
                >
                  <el-option v-for="item in townOptions" :key="item.code" :label="item.name" :value="item.code" />
                </el-select>
              </div>
            </div>
            <div v-if="receiverRegionHint" class="region-hint span2">{{ receiverRegionHint }}</div>
            <label class="field span2"><span class="lbl"><i v-if="receiverAddressRequired" class="star">*</i>收货地址</span>
              <el-input
                v-model="form.receiverAddress"
                placeholder="输入详细地址，自动识别省市区县乡镇"
                :class="{ 'is-empty': receiverAddressRequired && !form.receiverAddress }"
              />
            </label>
          </div>
        </section>
      </div>

      <!-- 货物明细 -->
      <section class="card goods-card">
        <div class="sec-head">
          <div class="sec-title">货物明细</div>
          <div class="goods-sum">件数 <b>{{ goodsSummary.quantity }}</b> · 重量 <b>{{ goodsSummary.weight }}</b> kg · 体积
            <b>{{ goodsSummary.volume }}</b> m³</div>
        </div>
        <table class="goods-table">
          <thead>
            <tr>
              <th class="col-idx">序号</th>
              <th class="col-name">货物名称 <i class="star">*</i></th>
              <th class="col-type">货物类型</th>
              <th class="col-pack">包装类型</th>
              <th class="col-num col-qty">件数 <i class="star">*</i></th>
              <th class="col-num col-vol">体积(m³) <i class="star">*</i></th>
              <th class="col-num col-weight">重量(kg) <i class="star">*</i></th>
              <th class="col-remark">备注</th>
              <th class="col-op">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(row, index) in form.goodsList" :key="index">
              <td class="center">{{ index + 1 }}</td>
              <td>
                <el-input v-model="row.goodsName" size="small" :class="{ 'is-empty': !row.goodsName }" />
              </td>
              <td><el-input v-model="row.goodsType" size="small" /></td>
              <td>
                <el-select v-model="row.packageType" size="small" clearable>
                  <el-option v-for="opt in PACKAGE_TYPES" :key="opt" :label="opt" :value="opt" />
                </el-select>
              </td>
              <td>
                <el-input-number
                  v-model="row.quantity"
                  size="small"
                  :min="0"
                  :precision="0"
                  :controls="false"
                  :class="{ 'is-empty': !row.quantity }"
                />
              </td>
              <td>
                <el-input-number
                  v-model="row.volume"
                  size="small"
                  :min="0"
                  :precision="3"
                  :controls="false"
                  :class="{ 'is-empty': !row.volume }"
                />
              </td>
              <td>
                <el-input-number
                  v-model="row.weight"
                  size="small"
                  :min="0"
                  :precision="3"
                  :controls="false"
                  :class="{ 'is-empty': !row.weight }"
                />
              </td>
              <td><el-input v-model="row.goodsRemark" size="small" /></td>
              <td class="center">
                <el-button link type="danger" size="small" @click="removeGoods(index)">删除</el-button>
              </td>
            </tr>
          </tbody>
        </table>
        <div class="goods-add">
          <el-button link type="primary" size="small" @click="addGoods">+ 添加一行</el-button>
        </div>
      </section>

      <!-- 费用项 / 支付与配送 -->
      <div class="grid two">
        <section class="card fee-card">
          <div class="sec-head">
            <div class="sec-title">费用项</div>
            <span class="fee-hint">金额由服务端重算</span>
          </div>
          <div class="fee-groups">
            <div class="fee-group">
              <div class="fee-group-title">运输与返款</div>
              <div class="fee-grid">
                <label class="fee-cell"><span class="fee-lbl"><i class="star">*</i>运费</span>
                  <el-input-number
                    v-model="form.freightFee"
                    size="small"
                    :min="0"
                    :precision="2"
                    :controls="false"
                    :class="{ 'is-empty': form.freightFee == null }"
                  />
                </label>
                <label class="fee-cell"><span class="fee-lbl"><i v-if="deliveryFeeRequired" class="star">*</i>送货费</span>
                  <el-input-number
                    v-model="form.deliveryFee"
                    size="small"
                    :min="0"
                    :precision="2"
                    :controls="false"
                    :class="{ 'is-empty': deliveryFeeRequired && form.deliveryFee == null }"
                  />
                </label>
                <label class="fee-cell"><span class="fee-lbl">提货费</span>
                  <el-input-number v-model="form.pickupFee" size="small" :min="0" :precision="2" :controls="false" />
                </label>
                <label class="fee-cell"><span class="fee-lbl">现返</span>
                  <el-input-number v-model="form.cashBack" size="small" :min="0" :precision="2" :controls="false" />
                </label>
                <label class="fee-cell"><span class="fee-lbl">欠返</span>
                  <el-input-number v-model="form.oweBack" size="small" :min="0" :precision="2" :controls="false" />
                </label>
              </div>
            </div>

            <div class="fee-group">
              <div class="fee-group-title">其他费用</div>
              <div class="fee-grid">
                <label class="fee-cell"><span class="fee-lbl">其他费</span>
                  <el-input-number v-model="form.otherFee" size="small" :min="0" :precision="2" :controls="false" />
                </label>
                <label class="fee-cell"><span class="fee-lbl">回单费</span>
                  <el-input-number v-model="form.receiptFee" size="small" :min="0" :precision="2" :controls="false" />
                </label>
                <label class="fee-cell"><span class="fee-lbl">制单费</span>
                  <el-input-number v-model="form.makeBillFee" size="small" :min="0" :precision="2" :controls="false" />
                </label>
                <label class="fee-cell"><span class="fee-lbl">保费</span>
                  <el-input-number v-model="form.insuranceFee" size="small" :min="0" :precision="2" :controls="false" />
                </label>
                <label class="fee-cell"><span class="fee-lbl">声明价值</span>
                  <el-input-number v-model="form.declaredValue" size="small" :min="0" :precision="2" :controls="false" />
                </label>
              </div>
            </div>
          </div>
          <div class="fee-foot">
            <span>运费合计 <b>{{ money(totalCents) }}</b></span>
            <span>返款合计 <b>{{ money(rebateCents) }}</b></span>
            <span :class="{ negative: validCents < 0 }">有效运费 <b>{{ money(validCents) }}</b>{{ validCents < 0 ? '（负值）' : '' }}</span>
          </div>
        </section>

        <section class="card pay-card">
          <div class="sec-head"><div class="sec-title">支付与配送</div></div>
          <div class="pay-block" :class="{ 'is-empty': form.payMethod == null }">
            <span class="lbl"><i class="star">*</i>支付方式</span>
            <el-radio-group v-model="form.payMethod" class="seg pay-seg" @change="applyPayMethod">
              <el-radio-button :value="1">现付</el-radio-button>
              <el-radio-button :value="2">到付</el-radio-button>
              <el-radio-button :value="3" :disabled="!monthlySelectable" :title="monthlySelectable ? '' : monthlyDisabledHint">月结</el-radio-button>
              <el-radio-button :value="4">回付</el-radio-button>
              <el-radio-button :value="5">多笔付</el-radio-button>
            </el-radio-group>
            <span v-if="!monthlySelectable" class="service-hint">{{ monthlyDisabledHint }}</span>
          </div>
          <div class="grid four pay-amounts">
            <label class="field"><span class="lbl">现付运费</span>
              <el-input-number v-model="form.prepaidFee" size="small" :min="0" :precision="2" :controls="false" :disabled="form.payMethod !== 5" />
            </label>
            <label class="field"><span class="lbl">到付运费</span>
              <el-input-number v-model="form.collectFee" size="small" :min="0" :precision="2" :controls="false" :disabled="form.payMethod !== 5" />
            </label>
            <label class="field"><span class="lbl">月结运费</span>
              <el-input-number v-model="form.monthlyFee" size="small" :min="0" :precision="2" :controls="false" :disabled="form.payMethod !== 5 || !monthlySelectable" />
            </label>
            <label class="field"><span class="lbl">回付运费</span>
              <el-input-number v-model="form.returnFee" size="small" :min="0" :precision="2" :controls="false" :disabled="form.payMethod !== 5" />
            </label>
          </div>
          <div v-if="form.payMethod === 5" class="diff-bar" :class="diffCents === 0 ? 'ok' : 'warn'">
            <template v-if="diffCents === 0">四项合计 ¥{{ money(paySumCents) }}，与运费合计一致</template>
            <template v-else>四项合计 ¥{{ money(paySumCents) }}，运费合计 ¥{{ money(totalCents) }}，差额 ¥{{ money(diffCents) }} 未分配</template>
          </div>
          <div class="pay-block" :class="{ 'is-empty': form.deliveryMethod == null }">
            <span class="lbl"><i class="star">*</i>送货方式</span>
            <el-radio-group v-model="form.deliveryMethod" class="seg">
              <el-radio-button :value="2" :disabled="!routePickupEnabled" :title="routePickupEnabled ? '' : '该线路不提供自提服务'">自提</el-radio-button>
              <el-radio-button :value="1" :disabled="!routeDeliveryEnabled" :title="routeDeliveryEnabled ? '' : '该线路不提供送货服务'">送货</el-radio-button>
              <el-radio-button :value="3">大车直送</el-radio-button>
            </el-radio-group>
            <span v-if="routeServiceHint" class="service-hint">{{ routeServiceHint }}</span>
          </div>
          <div class="grid two pay-extra">
            <div class="field"><span class="lbl">是否回单</span>
              <el-radio-group v-model="form.needReceipt" class="seg">
                <el-radio-button :value="0">否</el-radio-button>
                <el-radio-button :value="1">是</el-radio-button>
              </el-radio-group>
            </div>
            <label class="field"><span class="lbl"><i v-if="form.needReceipt === 1" class="star">*</i>回单份数</span>
              <el-input-number v-model="form.receiptCount" size="small" :min="0" :precision="0" :controls="false" :disabled="form.needReceipt !== 1" />
            </label>
            <div class="field"><span class="lbl">是否等通知</span>
              <el-radio-group v-model="form.waitNotice" class="seg">
                <el-radio-button :value="0">否</el-radio-button>
                <el-radio-button :value="1">是</el-radio-button>
              </el-radio-group>
            </div>
            <label class="field"><span class="lbl">备注</span><el-input v-model="form.remark" maxlength="100" /></label>
          </div>
        </section>
      </div>

      <!-- 增值服务 -->
      <section class="card cod-card">
        <div class="sec-head">
          <div class="sec-title">增值服务 · 代收款</div>
          <div class="cod-tip">代收货款 &gt; 0 时，收款人 / 开户行 / 银行卡号必填</div>
        </div>
        <div class="grid four">
          <label class="field"><span class="lbl">代收货款</span>
            <el-input-number v-model="form.codAmount" size="small" :min="0" :precision="2" :controls="false" />
          </label>
          <label class="field"><span class="lbl">收款人</span><el-input v-model="form.payeeName" /></label>
          <label class="field"><span class="lbl">开户行</span><el-input v-model="form.bankName" /></label>
          <label class="field"><span class="lbl">银行卡号</span><el-input v-model="form.bankCardNo" /></label>
        </div>
      </section>
    </div>

    <div v-if="activeTab === 'create'" class="op-bottom">
      <span class="bottom-tip">运费合计=运费+送货费+提货费+其他费+回单费+制单费+保费；支付分摊对象为运费合计，不含声明价值</span>
      <div class="bottom-actions">
        <el-button @click="resetForm">重置</el-button>
        <el-button :loading="saving" @click="save()">保存</el-button>
        <el-button :loading="saving" @click="save()">保存并继续开单</el-button>
        <el-button type="primary" :loading="saving" @click="save(true)">保存并打印</el-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { useRoute } from 'vue-router'
import { useUserStore } from '@/stores/user'
import {
  createWaybill,
  getDestinations,
  getPreOrders,
  getRouteCandidates,
  matchCustomer
} from '@/api/operation'
import { resolveCustomerSalesperson } from '@/api/customer'
import { getRegionChildren, recognizeAddress } from '@/api/system/region'
import { getMachineConfig, getPrintTask } from '@/api/print'
import { computeFingerprint, listPrinters, loadLodop, lodopVersion, printLabel, printReceipt } from '@/utils/lodop'
import type { AddressRecognizeResult, RegionNode } from '@/types/region'
import type { CustomerMatchItem, PreOrder, RouteCandidate, WaybillSavePayload } from '@/types/operation'

interface GoodsRow {
  goodsName: string
  goodsType: string
  packageType: string
  quantity: number | undefined
  weight: number | undefined
  volume: number | undefined
  goodsRemark: string
}

interface FormState {
  originDeptId: number | undefined
  relatedNo: string
  salesId: number | undefined
  salesName: string
  bizType: number
  destText: string
  destDistrictCode: string
  senderName: string
  senderPhone: string
  senderCompany: string
  senderAddress: string
  receiverName: string
  receiverPhone: string
  receiverCompany: string
  receiverProvinceCode: string
  receiverCityCode: string
  receiverDistrictCode: string
  receiverTownCode: string
  receiverAddress: string
  goodsList: GoodsRow[]
  payMethod: number | undefined
  freightFee: number | undefined
  deliveryFee: number | undefined
  pickupFee: number | undefined
  otherFee: number | undefined
  receiptFee: number | undefined
  makeBillFee: number | undefined
  insuranceFee: number | undefined
  declaredValue: number | undefined
  cashBack: number | undefined
  oweBack: number | undefined
  prepaidFee: number | undefined
  collectFee: number | undefined
  monthlyFee: number | undefined
  returnFee: number | undefined
  deliveryMethod: number | undefined
  codAmount: number | undefined
  payeeName: string
  bankName: string
  bankCardNo: string
  needReceipt: number
  receiptCount: number | undefined
  waitNotice: number
  remark: string
}

const userStore = useUserStore()
const route = useRoute()

const activeTab = ref<'create' | 'pre'>('create')
const formAreaRef = ref<HTMLElement>()
const destFieldRef = ref<HTMLElement>()
const routeFieldRef = ref<HTMLElement>()
const senderRowRef = ref<HTMLElement>()

/* ---------- 表单行间距自适应（仅本页生效） ----------
 * 规则：按可用高度把富余高度摊到“字段行间距”和“区块间距”上，
 * 两者都 clamp 在项目表单规范内（字段间距 16–20px、区块间距 8–16px、标签与控件 8px）；
 * 内容超出可用高度时只保留最小值，交给 .op-form 滚动，不硬挤。
 * 只改间距变量，不动字号、控件高度、字段顺序与校验逻辑。
 */
const ROW_GAP_MIN = 16
const ROW_GAP_MAX = 20
const SEC_GAP_MIN = 8
const SEC_GAP_MAX = 16
let fillRaf = 0
let fillResizeObserver: ResizeObserver | null = null
let fillMutationObserver: MutationObserver | null = null

function setFormGaps(area: HTMLElement, rowGap: number, secGap: number) {
  area.style.setProperty('--row-gap', `${rowGap.toFixed(2)}px`)
  area.style.setProperty('--sec-gap', `${secGap.toFixed(2)}px`)
}

/** 量当前间距下表单内容的自然高度（首个子元素顶 → 最后一个子元素底），不受滚动条影响 */
function measureFormContent(area: HTMLElement) {
  const children = Array.from(area.children).filter(
    (child) => (child as HTMLElement).offsetParent !== null
  ) as HTMLElement[]
  if (children.length === 0) return { height: 0, count: 0 }
  return {
    height:
      children[children.length - 1].getBoundingClientRect().bottom -
      children[0].getBoundingClientRect().top,
    count: children.length
  }
}

function applyFormSpacing() {
  const area = formAreaRef.value
  if (!area || area.clientHeight === 0) return
  // 预留 1px：刚好撑满时不出现滚动条，避免出现/消失来回抖动
  const available = area.clientHeight - 1

  // 第一遍：最小间距，量自然高度；内容已经超出就保持最小值，由 .op-form 滚动
  setFormGaps(area, ROW_GAP_MIN, SEC_GAP_MIN)
  const minState = measureFormContent(area)
  if (minState.count === 0 || minState.height >= available) return

  // 第二遍：行间距顶到上限，实测放大效率（并排卡片会互相吸收，不能用理论行数推算）
  setFormGaps(area, ROW_GAP_MAX, SEC_GAP_MIN)
  const rowMaxState = measureFormContent(area)
  const rowScale = (rowMaxState.height - minState.height) / (ROW_GAP_MAX - ROW_GAP_MIN)

  let rowGap = ROW_GAP_MAX
  let secGap = SEC_GAP_MIN
  if (rowMaxState.height < available) {
    // 行间距已到上限，剩余富余摊给区块间距
    const secUnits = Math.max(1, rowMaxState.count - 1)
    secGap = Math.min(SEC_GAP_MAX, SEC_GAP_MIN + (available - rowMaxState.height) / secUnits)
  } else if (rowScale > 0) {
    // 富余高度只够放大一部分行间距：按实测斜率插值
    const fillRatio = (available - minState.height) / rowScale
    rowGap = Math.min(ROW_GAP_MAX, Math.max(ROW_GAP_MIN, ROW_GAP_MIN + fillRatio))
  }
  setFormGaps(area, rowGap, secGap)

  // 第三遍兜底：插值后若仍略微超出，回收区块间距，避免多余的滚动条
  const finalState = measureFormContent(area)
  if (finalState.height > available) {
    const secUnits = Math.max(1, finalState.count - 1)
    const nextSec = Math.max(SEC_GAP_MIN, secGap - (finalState.height - available) / secUnits)
    setFormGaps(area, rowGap, nextSec)
  }
}

/** 同一帧内只算一次，resize / 字段行变化 / 区块展开收起都走这里 */
function scheduleFormSpacing() {
  if (fillRaf) return
  fillRaf = requestAnimationFrame(() => {
    fillRaf = 0
    applyFormSpacing()
  })
}

function startFormSpacingWatchers() {
  const area = formAreaRef.value
  if (!area) return
  applyFormSpacing()
  // 可用高度变化（窗口 resize、顶栏/底栏变化）
  fillResizeObserver = new ResizeObserver(scheduleFormSpacing)
  fillResizeObserver.observe(area)
  // 字段行增减、区块展开收起、提示行出现
  fillMutationObserver = new MutationObserver(scheduleFormSpacing)
  fillMutationObserver.observe(area, { childList: true, subtree: true })
}

const submitted = ref(false)
const saving = ref(false)
const errorList = ref<string[]>([])

const now = new Date()
const nowText = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())} ${pad(now.getHours())}:${pad(now.getMinutes())}`

function pad(value: number) {
  return String(value).padStart(2, '0')
}

/** 包装类型预设（顺序固定；存文本，可清空，非必填） */
const PACKAGE_TYPES = ['袋装', '纸箱', '桶装', '托盘', '木箱', '编织袋', '卷装', '裸装', '其他']

function createGoodsRow(): GoodsRow {
  return {
    goodsName: '',
    goodsType: '',
    packageType: '',
    quantity: undefined,
    weight: undefined,
    volume: undefined,
    goodsRemark: ''
  }
}

function createForm(): FormState {
  return {
    originDeptId: undefined,
    relatedNo: '',
    salesId: undefined,
    salesName: '',
    bizType: 2,
    destText: '',
    destDistrictCode: '',
    senderName: '',
    senderPhone: '',
    senderCompany: '',
    senderAddress: '',
    receiverName: '',
    receiverPhone: '',
    receiverCompany: '',
    receiverProvinceCode: '',
    receiverCityCode: '',
    receiverDistrictCode: '',
    receiverTownCode: '',
    receiverAddress: '',
    goodsList: [createGoodsRow()],
    payMethod: undefined,
    freightFee: undefined,
    deliveryFee: undefined,
    pickupFee: undefined,
    otherFee: undefined,
    receiptFee: undefined,
    makeBillFee: undefined,
    insuranceFee: undefined,
    declaredValue: undefined,
    cashBack: undefined,
    oweBack: undefined,
    prepaidFee: undefined,
    collectFee: undefined,
    monthlyFee: undefined,
    returnFee: undefined,
    deliveryMethod: undefined,
    codAmount: undefined,
    payeeName: '',
    bankName: '',
    bankCardNo: '',
    needReceipt: 0,
    receiptCount: undefined,
    waitNotice: 0,
    remark: ''
  }
}

const form = reactive<FormState>(createForm())

/* ---------- 目的地与线路 ---------- */
const destOpen = ref(false)
const destLoading = ref(false)
const destOptions = ref<RouteCandidate[]>([])
const routeOpen = ref(false)
const routeOptions = ref<RouteCandidate[]>([])
const selectedRoute = ref<RouteCandidate | null>(null)
let destTimer: number | undefined

const selectedDeptName = computed(() => userStore.currentOrgName || '—')
const originDeptName = selectedDeptName
const originHubName = computed(() => selectedRoute.value?.nodes?.[0]?.fromDeptName)

/** 送货(1)/大车直送(3) 时送货费必填；自提(2) 与未选不要求 */
const deliveryFeeRequired = computed(() => form.deliveryMethod === 1 || form.deliveryMethod === 3)

/** 收货地址仅送货(1)/大车直送(3) 必填；自提(2) 不要求（发货地址非必填） */
const receiverAddressRequired = computed(() => form.deliveryMethod === 1 || form.deliveryMethod === 3)

/** 切换送货方式后立即按新规则重算错误态（表单无 el-form 校验，错误态由类名驱动，这里同步错误条） */
watch(
  () => form.deliveryMethod,
  () => {
    if (submitted.value) errorList.value = collectErrors()
  }
)

/** 选中线路的服务能力；未选或字段缺省（兜底直达）视为都可选 */
const routePickupEnabled = computed(() => selectedRoute.value?.pickupEnabled !== false)
const routeDeliveryEnabled = computed(() => selectedRoute.value?.deliveryEnabled !== false)
const routeServiceHint = computed(() => {
  if (!selectedRoute.value) return ''
  const parts: string[] = []
  if (selectedRoute.value.pickupEnabled === false) parts.push('该线路不提供自提服务')
  if (selectedRoute.value.deliveryEnabled === false) parts.push('该线路不提供送货服务')
  return parts.join('；')
})

/** 切换线路后重算可用性；已选值不再可用时清空并提示，不能静默保留 */
function applyRouteServiceLimits() {
  if (!selectedRoute.value) return
  const method = form.deliveryMethod
  if (method === 2 && selectedRoute.value.pickupEnabled === false) {
    form.deliveryMethod = undefined
    ElMessage.warning('该线路不提供自提服务，请重新选择送货方式')
  } else if ((method === 1 || method === 3) && selectedRoute.value.deliveryEnabled === false) {
    form.deliveryMethod = undefined
    ElMessage.warning('该线路不提供送货服务，请重新选择送货方式')
  }
}

function resetRouteSelection() {
  selectedRoute.value = null
  routeOptions.value = []
  form.destDistrictCode = ''
  form.destText = ''
  destOptions.value = []
  if (formAreaRef.value) formAreaRef.value.scrollTop = 0
}

// 开单网点固定取当前机构（顶部机构切换后自动跟随），不缓存旧值
watch(
  () => userStore.currentOrgId,
  (id) => {
    form.originDeptId = id ?? undefined
    resetRouteSelection()
  },
  { immediate: true }
)

function onDestInput() {
  selectedRoute.value = null
  routeOptions.value = []
  form.destDistrictCode = ''
  destOpen.value = true
  if (destTimer) window.clearTimeout(destTimer)
  destTimer = window.setTimeout(searchDestinations, 250)
}

function onDestFocus() {
  if (form.destText.trim()) {
    destOpen.value = true
    searchDestinations()
  }
}

async function searchDestinations() {
  const keyword = form.destText.trim()
  if (!keyword) {
    destOptions.value = []
    return
  }
  destLoading.value = true
  try {
    destOptions.value = await getDestinations({ keyword, originDeptId: form.originDeptId })
  } catch {
    destOptions.value = []
  } finally {
    destLoading.value = false
  }
}

function pickDestination(item: RouteCandidate) {
  if (item.noRoute || !item.districtCode) {
    ElMessage.warning('该目的地暂无可用路由')
    return
  }
  form.destDistrictCode = item.districtCode
  // 输入框展示别名，落库仍用 destDistrictCode；程序赋值不触发 onDestInput，避免清空线路
  form.destText = item.destAlias || item.destName || `${item.cityName || ''}${item.districtName || ''}`
  destOpen.value = false
  // 用户点选的就是最终线路，先落选中态，再补全“切换”列表，不能被推荐项覆盖
  selectedRoute.value = item
  routeOptions.value = [item]
  applyRouteServiceLimits()
  loadRoutes(item.districtCode, item)
}

async function loadRoutes(districtCode: string, keep?: RouteCandidate) {
  try {
    const list = await getRouteCandidates({
      destDistrictCode: districtCode,
      originDeptId: form.originDeptId
    })
    routeOptions.value = list
    if (keep) {
      const matched = list.find(
        (item) => (item.routeKeys || []).join(',') === (keep.routeKeys || []).join(',')
      )
      selectedRoute.value = matched || keep
      if (!matched) {
        routeOptions.value = [keep, ...list]
      }
    } else {
      selectedRoute.value = list.find((item) => item.recommended) || list[0] || null
    }
    routeOpen.value = false
  } catch {
    routeOptions.value = keep ? [keep] : []
    selectedRoute.value = keep || null
  }
}

function clearDestination() {
  form.destDistrictCode = ''
  form.destText = ''
  destOptions.value = []
  routeOptions.value = []
  selectedRoute.value = null
  destOpen.value = false
}

function selectRoute(item: RouteCandidate) {
  selectedRoute.value = item
  routeOpen.value = false
  applyRouteServiceLimits()
}

function isSameRoute(item: RouteCandidate) {
  return (item.routeKeys || []).join(',') === (selectedRoute.value?.routeKeys || []).join(',')
}

/* ---------- 收货地区（省/市/区县/乡镇；输入地址经高德自动识别，识别不到乡镇可手动选择） ---------- */
const provinceOptions = ref<RegionNode[]>([])
const cityOptions = ref<RegionNode[]>([])
const districtOptions = ref<RegionNode[]>([])
const townOptions = ref<RegionNode[]>([])
const receiverRegionHint = ref('')
let regionTimer: number | undefined
let regionSeq = 0
/** 最近一次自动识别对应的地址文本，避免高德已识别时仍误报“地址未包含所选地区” */
let recognizedAddress = ''

async function loadRegionChildren(code: string): Promise<RegionNode[]> {
  if (!code) return []
  try {
    return await getRegionChildren(code)
  } catch {
    return []
  }
}

async function loadProvinces() {
  try {
    provinceOptions.value = await getRegionChildren('0')
  } catch {
    provinceOptions.value = []
  }
}

async function onReceiverProvinceChange(code: string) {
  recognizedAddress = ''
  form.receiverCityCode = ''
  form.receiverDistrictCode = ''
  form.receiverTownCode = ''
  cityOptions.value = []
  districtOptions.value = []
  townOptions.value = []
  receiverRegionHint.value = ''
  if (code) {
    cityOptions.value = await loadRegionChildren(code)
  }
}

async function onReceiverCityChange(code: string) {
  recognizedAddress = ''
  form.receiverDistrictCode = ''
  form.receiverTownCode = ''
  districtOptions.value = []
  townOptions.value = []
  receiverRegionHint.value = ''
  if (code) {
    districtOptions.value = await loadRegionChildren(code)
  }
}

async function onReceiverDistrictChange(code: string) {
  recognizedAddress = ''
  form.receiverTownCode = ''
  townOptions.value = []
  receiverRegionHint.value = ''
  if (code) {
    townOptions.value = await loadRegionChildren(code)
  }
}

function onReceiverTownChange() {
  recognizedAddress = ''
  receiverRegionHint.value = ''
}

/** 输入地址防抖识别（450ms）：后端接高德识别省市区县乡镇，识别不到乡镇时留空由用户手动选择 */
function scheduleReceiverRecognize(address: string) {
  if (regionTimer) window.clearTimeout(regionTimer)
  const text = address.trim()
  if (text.length < 4 || text === recognizedAddress) return
  regionTimer = window.setTimeout(() => runReceiverRecognize(text), 450)
}

async function runReceiverRecognize(text: string) {
  const seq = ++regionSeq
  let result: AddressRecognizeResult
  try {
    result = await recognizeAddress(text)
  } catch {
    return
  }
  if (seq !== regionSeq || form.receiverAddress.trim() !== text) return
  // 完全识别不出时保留用户手动选择，不主动清空已填地区
  if (!result.matched || result.ambiguous) return
  recognizedAddress = text
  await applyRecognizedRegion(result, seq)
}

async function applyRecognizedRegion(result: AddressRecognizeResult, seq: number) {
  if (result.provinceCode && result.provinceCode !== form.receiverProvinceCode) {
    form.receiverProvinceCode = result.provinceCode
    form.receiverCityCode = ''
    form.receiverDistrictCode = ''
    form.receiverTownCode = ''
    cityOptions.value = await loadRegionChildren(result.provinceCode)
    districtOptions.value = []
    townOptions.value = []
  }
  if (seq !== regionSeq) return
  if (result.cityCode && result.cityCode !== form.receiverCityCode) {
    form.receiverCityCode = result.cityCode
    form.receiverDistrictCode = ''
    form.receiverTownCode = ''
    districtOptions.value = await loadRegionChildren(result.cityCode)
    townOptions.value = []
  }
  if (seq !== regionSeq) return
  if (result.districtCode && result.districtCode !== form.receiverDistrictCode) {
    form.receiverDistrictCode = result.districtCode
    form.receiverTownCode = ''
    townOptions.value = await loadRegionChildren(result.districtCode)
  }
  if (seq !== regionSeq) return
  if (result.townCode) {
    if (!townOptions.value.length && form.receiverDistrictCode) {
      townOptions.value = await loadRegionChildren(form.receiverDistrictCode)
    }
    if (seq !== regionSeq) return
    form.receiverTownCode = townOptions.value.some((item) => item.code === result.townCode)
      ? result.townCode
      : ''
  }
  // 乡镇未识别（或识别结果不在本地区划）时提示手动选择；已选乡镇则清掉提示
  receiverRegionHint.value =
    form.receiverDistrictCode && !form.receiverTownCode ? '已识别省市区县，请手动选择乡镇' : ''
}

function updateRegionHint() {
  const address = form.receiverAddress.trim()
  if (!form.receiverDistrictCode || !address) {
    receiverRegionHint.value = ''
    return
  }
  if (address === recognizedAddress) return
  const district = districtOptions.value.find((item) => item.code === form.receiverDistrictCode)?.name || ''
  const city = cityOptions.value.find((item) => item.code === form.receiverCityCode)?.name || ''
  const matched = (district && address.includes(district)) || (city && address.includes(city))
  receiverRegionHint.value = matched
    ? ''
    : '收货地址未包含所选城市/区县名称，请确认（仅提示，不影响保存）'
}

watch(
  () => form.receiverAddress,
  (value) => {
    updateRegionHint()
    scheduleReceiverRecognize(value || '')
  }
)

/* ---------- 客户匹配 ---------- */
const customerCandidates = ref<CustomerMatchItem[]>([])
const selectedCustomerId = ref<number>()
const customerName = ref('')
const customerMatched = ref(false)
const salespersonLocked = ref(false)
const phoneChanged = ref(false)
const senderDropdownOpen = ref(false)
let customerTimer: number | undefined
let customerMatchSeq = 0

const selectedCustomer = computed(() =>
  customerCandidates.value.find((item) => item.id === selectedCustomerId.value)
)

/** 月结授权：仅已选中且档案授权月结的客户可选月结，后端仍会二次校验 */
const monthlySelectable = computed(() => selectedCustomer.value?.monthlyAllowed === 1)
const monthlyDisabledHint = '仅已匹配且授权月结的客户可选择月结'

watch(monthlySelectable, (allowed) => {
  if (allowed) return
  if (form.payMethod === 3) {
    form.payMethod = undefined
    applyPayMethod(undefined)
    ElMessage.warning('该客户未授权月结，支付方式不可选择月结')
  }
  if (form.payMethod === 5 && Number(form.monthlyFee ?? 0) > 0) {
    form.monthlyFee = 0
    ElMessage.warning('该客户未授权月结，月结运费不可填写')
  }
})

function moneyText(value?: number) {
  return Number(value || 0).toFixed(2)
}

function scheduleCustomerMatch() {
  if (customerTimer) window.clearTimeout(customerTimer)
  customerTimer = window.setTimeout(runCustomerMatch, 250)
}

function onSenderFocus() {
  if (!selectedCustomerId.value && customerCandidates.value.length > 0) {
    senderDropdownOpen.value = true
  }
}

function onSenderNameInput() {
  if (selectedCustomerId.value) {
    // 已加载客户后修改发货人姓名不重新匹配；客户名称是否修改以客户名称输入框为准
    return
  }
  phoneChanged.value = false
  scheduleCustomerMatch()
}

function onSenderPhoneInput() {
  if (selectedCustomerId.value) {
    const phone = form.senderPhone.trim()
    const archivedPhones = [selectedCustomer.value?.contactPhone, selectedCustomer.value?.primarySenderPhone]
      .filter((item): item is string => !!item)
    if (!archivedPhones.includes(phone)) {
      // 电话变了就是另一个客户：清空当前选择，保存时按新电话匹配或自动建档
      selectedCustomerId.value = undefined
      customerMatched.value = false
      customerName.value = ''
      customerCandidates.value = []
      senderDropdownOpen.value = false
      phoneChanged.value = true
      if (salespersonLocked.value) form.salesName = ''
      salespersonLocked.value = false
    } else {
      return
    }
  }
  scheduleCustomerMatch()
}

function clearCustomerSelection() {
  selectedCustomerId.value = undefined
  customerName.value = ''
  customerMatched.value = false
  senderDropdownOpen.value = customerCandidates.value.length > 0
}

async function runCustomerMatch() {
  const senderName = form.senderName.trim()
  const senderPhone = form.senderPhone.trim()
  const seq = ++customerMatchSeq
  if (!senderName && !senderPhone) {
    customerCandidates.value = []
    selectedCustomerId.value = undefined
    customerMatched.value = false
    customerName.value = ''
    senderDropdownOpen.value = false
    return
  }
  try {
    const result = await matchCustomer({
      senderName: senderName || undefined,
      senderPhone: senderPhone || undefined
    })
    if (seq !== customerMatchSeq) return
    customerCandidates.value = result.candidates || []
    if (customerCandidates.value.length > 0) {
      // 已有入档信息：弹出下拉框交由开单员选择，不自动套用第一个候选
      if (selectedCustomerId.value && !customerCandidates.value.some((item) => item.id === selectedCustomerId.value)) {
        selectedCustomerId.value = undefined
        customerMatched.value = false
        customerName.value = ''
        if (salespersonLocked.value) form.salesName = ''
        salespersonLocked.value = false
      }
      senderDropdownOpen.value = !selectedCustomerId.value
    } else {
      senderDropdownOpen.value = false
      selectedCustomerId.value = undefined
      customerMatched.value = false
      customerName.value = ''
      if (salespersonLocked.value) form.salesName = ''
      salespersonLocked.value = false
    }
  } catch {
    if (seq !== customerMatchSeq) return
    customerCandidates.value = []
    senderDropdownOpen.value = false
    customerMatched.value = false
    customerName.value = ''
  }
}

function onCustomerSelected(id: number) {
  const item = customerCandidates.value.find((candidate) => candidate.id === id)
  if (!item) return
  selectedCustomerId.value = item.id
  customerName.value = item.customerName
  customerMatched.value = true
  phoneChanged.value = false
  senderDropdownOpen.value = false
  // 自动填充档案中的发货人/发货电话（输入姓名补电话，输入电话补姓名）
  if (item.primarySenderName) form.senderName = item.primarySenderName
  if (item.primarySenderPhone) form.senderPhone = item.primarySenderPhone
  applyAutoSalesperson(item.id)
}

async function applyAutoSalesperson(customerId: number) {
  try {
    const result = await resolveCustomerSalesperson(customerId, selectedRoute.value?.routeKeys || [])
    if (result?.locked && result.salespersonId) {
      form.salesName = result.salespersonName || ''
      salespersonLocked.value = true
    } else {
      if (salespersonLocked.value) form.salesName = ''
      salespersonLocked.value = false
    }
  } catch {
    salespersonLocked.value = false
  }
}

watch(selectedRoute, () => {
  if (selectedCustomerId.value) {
    applyAutoSalesperson(selectedCustomerId.value)
  }
})

/* ---------- 金额（按分计算） ---------- */
function cents(value: number | undefined) {
  return Math.round(Number(value ?? 0) * 100)
}

function money(value: number) {
  return (value / 100).toFixed(2)
}

const totalCents = computed(() =>
  ['freightFee', 'deliveryFee', 'pickupFee', 'otherFee', 'receiptFee', 'makeBillFee', 'insuranceFee']
    .map((key) => cents(form[key as keyof FormState] as number | undefined))
    .reduce((sum, value) => sum + value, 0)
)
const rebateCents = computed(() => cents(form.cashBack) + cents(form.oweBack))
const validCents = computed(() => totalCents.value - rebateCents.value)
const paySumCents = computed(
  () => cents(form.prepaidFee) + cents(form.collectFee) + cents(form.monthlyFee) + cents(form.returnFee)
)
const diffCents = computed(() => totalCents.value - paySumCents.value)

watch(totalCents, (total) => {
  if (form.payMethod && form.payMethod >= 1 && form.payMethod <= 4) {
    form.prepaidFee = form.payMethod === 1 ? total / 100 : 0
    form.collectFee = form.payMethod === 2 ? total / 100 : 0
    form.monthlyFee = form.payMethod === 3 ? total / 100 : 0
    form.returnFee = form.payMethod === 4 ? total / 100 : 0
  }
})

function applyPayMethod(value: number | string | boolean | undefined) {
  const method = Number(value)
  if (!method) {
    form.prepaidFee = 0
    form.collectFee = 0
    form.monthlyFee = 0
    form.returnFee = 0
    return
  }
  if (method >= 1 && method <= 4) {
    form.prepaidFee = method === 1 ? totalCents.value / 100 : 0
    form.collectFee = method === 2 ? totalCents.value / 100 : 0
    form.monthlyFee = method === 3 ? totalCents.value / 100 : 0
    form.returnFee = method === 4 ? totalCents.value / 100 : 0
  } else {
    form.prepaidFee = form.prepaidFee ?? 0
    form.collectFee = form.collectFee ?? 0
    form.monthlyFee = form.monthlyFee ?? 0
    form.returnFee = form.returnFee ?? 0
  }
}

/* ---------- 货物 ---------- */
const goodsSummary = computed(() => {
  let quantity = 0
  let weight = 0
  let volume = 0
  form.goodsList.forEach((row) => {
    quantity += Number(row.quantity ?? 0)
    weight += Number(row.weight ?? 0)
    volume += Number(row.volume ?? 0)
  })
  return { quantity, weight: weight.toFixed(3), volume: volume.toFixed(3) }
})

function addGoods() {
  form.goodsList.push(createGoodsRow())
}

function removeGoods(index: number) {
  if (form.goodsList.length <= 1) {
    ElMessage.warning('至少保留一行货物')
    return
  }
  form.goodsList.splice(index, 1)
}

/* ---------- 预开单占位列表 ---------- */
const preLoading = ref(false)
const preOrders = ref<PreOrder[]>([])
const preTotal = ref(0)
const preSummary = ref<Record<string, number>>({})

async function loadPreOrders() {
  preLoading.value = true
  try {
    const result = await getPreOrders({ page: 1, pageSize: 10 })
    preOrders.value = result.data
    preTotal.value = result.total
    preSummary.value = result.summary || {}
  } finally {
    preLoading.value = false
  }
}

function switchTab(tab: 'create' | 'pre') {
  activeTab.value = tab
  if (tab === 'pre') loadPreOrders()
}

function preStatusText(status: number) {
  return ({ 10: '待接单', 20: '已接单', 30: '已揽收', 90: '已撤单' } as Record<number, string>)[status] || '—'
}

function preStatusType(status: number) {
  return ({ 10: 'warning', 20: 'info', 30: 'success', 90: 'danger' } as Record<number, string>)[status] || 'info'
}

/* ---------- 校验与保存 ---------- */
function collectErrors(): string[] {
  const errors: string[] = []
  if (!form.senderName.trim()) errors.push('发货人不能为空')
  if (!form.senderPhone.trim()) errors.push('发货电话不能为空')
  if (!form.receiverName.trim()) errors.push('收货人不能为空')
  if (!form.receiverPhone.trim()) errors.push('收货电话不能为空')
  if (receiverAddressRequired.value && !form.receiverAddress.trim()) errors.push('收货地址不能为空')
  const receiverRegionCount = [form.receiverProvinceCode, form.receiverCityCode, form.receiverDistrictCode]
    .filter(Boolean).length
  // 收货省市区县：送货/大车直送时必填到区县；自提不校验
  if (receiverAddressRequired.value && receiverRegionCount < 3) errors.push('收货省、市、区县需同时选择')
  if (!form.destDistrictCode) errors.push('请从候选列表中选择唯一目的地')
  if (!selectedRoute.value) errors.push('请选择线路')
  if (form.payMethod == null) errors.push('请选择支付方式')
  if (!monthlySelectable.value
      && (form.payMethod === 3 || (form.payMethod === 5 && Number(form.monthlyFee ?? 0) > 0))) {
    errors.push('该客户未授权月结，支付方式不可选择月结')
  }
  if (form.freightFee == null) {
    errors.push('运费不能为空')
  } else if (form.freightFee < 0) {
    errors.push('运费不能小于0')
  }
  if (form.deliveryMethod == null) {
    // 未选送货方式只报这一条，不叠加送货费报错
    errors.push('请选择送货方式')
  } else if (deliveryFeeRequired.value) {
    if (form.deliveryFee == null) {
      errors.push('送货方式为送货或大车直送时，送货费不能为空')
    } else if (form.deliveryFee < 0) {
      errors.push('送货费不能小于0')
    }
  }
  form.goodsList.forEach((row, index) => {
    const prefix = `第${index + 1}行货物`
    if (!row.goodsName.trim()) errors.push(`${prefix}名称不能为空`)
    if (!row.quantity || row.quantity < 1) errors.push(`${prefix}件数必须≥1`)
    if (!row.weight || row.weight <= 0) errors.push(`${prefix}重量必须>0`)
    if (!row.volume || row.volume <= 0) errors.push(`${prefix}体积必须>0`)
  })
  if (form.needReceipt === 1 && (!form.receiptCount || form.receiptCount < 1)) {
    errors.push('是否回单为是时，回单份数必须≥1')
  }
  if (cents(form.codAmount) > 0) {
    if (!form.payeeName.trim()) errors.push('代收货款大于0时，收款人不能为空')
    if (!form.bankName.trim()) errors.push('代收货款大于0时，开户行不能为空')
    if (!form.bankCardNo.trim()) errors.push('代收货款大于0时，银行卡号不能为空')
  }
  if (form.payMethod === 5 && diffCents.value !== 0) {
    errors.push(`多笔付四项合计与运费合计不一致，差额 ${money(diffCents.value)} 未分配`)
  }
  return errors
}

function buildPayload(): WaybillSavePayload {
  return {
    originDeptId: form.originDeptId,
    relatedNo: form.relatedNo.trim() || undefined,
    salesId: form.salesId,
    salesName: form.salesName.trim() || undefined,
    customerId: selectedCustomerId.value,
    customerName: selectedCustomerId.value ? customerName.value.trim() || undefined : undefined,
    bizType: form.bizType,
    destDistrictCode: form.destDistrictCode,
    routeKeys: selectedRoute.value?.routeKeys || [],
    senderName: form.senderName.trim(),
    senderPhone: form.senderPhone.trim(),
    senderCompany: form.senderCompany.trim() || undefined,
    senderAddress: form.senderAddress.trim(),
    receiverName: form.receiverName.trim(),
    receiverPhone: form.receiverPhone.trim(),
    receiverCompany: form.receiverCompany.trim() || undefined,
    receiverProvinceCode: form.receiverProvinceCode || undefined,
    receiverCityCode: form.receiverCityCode || undefined,
    receiverDistrictCode: form.receiverDistrictCode || undefined,
    receiverTownCode: form.receiverTownCode || undefined,
    receiverAddress: form.receiverAddress.trim(),
    goodsList: form.goodsList.map((row) => ({
      goodsName: row.goodsName.trim(),
      goodsType: row.goodsType.trim() || undefined,
      packageType: row.packageType.trim() || undefined,
      quantity: Number(row.quantity ?? 0),
      weight: Number(row.weight ?? 0),
      volume: Number(row.volume ?? 0),
      goodsRemark: row.goodsRemark.trim() || undefined
    })),
    payMethod: form.payMethod,
    freightFee: form.freightFee == null ? undefined : Number(form.freightFee),
    deliveryFee: form.deliveryFee == null ? undefined : Number(form.deliveryFee),
    pickupFee: Number(form.pickupFee ?? 0),
    otherFee: Number(form.otherFee ?? 0),
    receiptFee: Number(form.receiptFee ?? 0),
    makeBillFee: Number(form.makeBillFee ?? 0),
    insuranceFee: Number(form.insuranceFee ?? 0),
    declaredValue: Number(form.declaredValue ?? 0),
    cashBack: Number(form.cashBack ?? 0),
    oweBack: Number(form.oweBack ?? 0),
    prepaidFee: Number(form.prepaidFee ?? 0),
    collectFee: Number(form.collectFee ?? 0),
    monthlyFee: Number(form.monthlyFee ?? 0),
    returnFee: Number(form.returnFee ?? 0),
    deliveryMethod: form.deliveryMethod,
    codAmount: Number(form.codAmount ?? 0),
    payeeName: form.payeeName.trim() || undefined,
    bankName: form.bankName.trim() || undefined,
    bankCardNo: form.bankCardNo.trim() || undefined,
    needReceipt: form.needReceipt,
    receiptCount: form.needReceipt === 1 ? Number(form.receiptCount ?? 0) : 0,
    waitNotice: form.waitNotice,
    remark: form.remark.trim() || undefined
  }
}

async function save(printAfter = false) {
  submitted.value = true
  errorList.value = collectErrors()
  if (errorList.value.length) {
    if (formAreaRef.value) formAreaRef.value.scrollTop = 0
    return
  }
  saving.value = true
  try {
    const result = await createWaybill(buildPayload())
    ElMessage.success(`运单 ${result.waybillNo} 已生成`)
    if (printAfter) {
      await printWaybill(result.id, result.waybillNo)
    }
    resetForm()
  } finally {
    saving.value = false
  }
}

/** 保存成功后才会走到这里；未检测到打印机只提示，不影响已保存运单。 */
async function printWaybill(waybillId: number, waybillNo: string) {
  let lodop
  try {
    lodop = await loadLodop()
  } catch {
    ElMessage.warning('运单已保存，但未检测到 C-Lodop 打印插件；请到「打印机设置」下载安装后补打')
    return
  }
  try {
    const printers = listPrinters(lodop)
    const fingerprint = await computeFingerprint(printers, lodopVersion(lodop))
    const machine = await getMachineConfig({ printers, fingerprint, lodopVersion: lodopVersion(lodop) })
    if (!machine.detected) {
      ElMessage.warning('运单已保存，但本机未检测到打印机；请到「打印机设置」检查后补打')
      return
    }
    const missingTypes: string[] = []
    if (!machine.labelPrinter) missingTypes.push('标签')
    if (!machine.receiptPrinter) missingTypes.push('小票')
    if (missingTypes.length === 2) {
      ElMessage.warning('运单已保存，本机未配置标签/小票打印机，未发送打印任务；请到「打印机设置」选择后补打')
      return
    }
    const quantity = form.goodsList.reduce((sum, row) => sum + Number(row.quantity ?? 0), 0)
    const task = await getPrintTask(waybillId, { labelCopies: Math.max(1, quantity), receiptCopies: 1 })
    const failures: string[] = []
    if (machine.labelPrinter) {
      try {
        await printLabel(lodop, task, machine.labelPrinter)
      } catch {
        failures.push('标签')
      }
    }
    if (machine.receiptPrinter) {
      try {
        await printReceipt(lodop, task, machine.receiptPrinter)
      } catch {
        failures.push('小票')
      }
    }
    const notConfigured = missingTypes.join('/')
    if (failures.length) {
      const extra = missingTypes.length ? `，本机未配置${notConfigured}打印机` : ''
      ElMessage.warning(`运单 ${waybillNo} 已保存，${failures.join('/')}打印失败${extra}，可到运单管理补打`)
    } else if (missingTypes.length) {
      ElMessage.warning(`运单 ${waybillNo} 已保存，本机未配置${notConfigured}打印机，未打印${notConfigured}；请到「打印机设置」选择后补打`)
    } else {
      ElMessage.success(`运单 ${waybillNo} 已保存并发送打印`)
    }
  } catch {
    ElMessage.warning('运单已保存，但打印数据获取失败，未发送打印任务')
  }
}

function resetForm() {
  const originDeptId = form.originDeptId
  Object.assign(form, createForm())
  form.originDeptId = originDeptId
  submitted.value = false
  errorList.value = []
  selectedRoute.value = null
  routeOptions.value = []
  destOptions.value = []
  cityOptions.value = []
  districtOptions.value = []
  townOptions.value = []
  receiverRegionHint.value = ''
  if (regionTimer) window.clearTimeout(regionTimer)
  regionSeq++
  recognizedAddress = ''
  customerName.value = ''
  customerMatched.value = false
  selectedCustomerId.value = undefined
  customerCandidates.value = []
  senderDropdownOpen.value = false
  salespersonLocked.value = false
  phoneChanged.value = false
  if (customerTimer) window.clearTimeout(customerTimer)
  customerMatchSeq++
}

/* ---------- 初始化与点击外部关闭 ---------- */
function onDocumentClick(event: MouseEvent) {
  const target = event.target as Node
  if (destFieldRef.value && !destFieldRef.value.contains(target)) {
    destOpen.value = false
  }
  if (routeFieldRef.value && !routeFieldRef.value.contains(target)) {
    routeOpen.value = false
  }
  if (senderRowRef.value && !senderRowRef.value.contains(target)) {
    senderDropdownOpen.value = false
  }
}

onMounted(async () => {
  document.addEventListener('mousedown', onDocumentClick)
  loadProvinces()
  if (route.query.tab === 'pre') {
    switchTab('pre')
  }
  startFormSpacingWatchers()
})

onBeforeUnmount(() => {
  document.removeEventListener('mousedown', onDocumentClick)
  if (destTimer) window.clearTimeout(destTimer)
  if (customerTimer) window.clearTimeout(customerTimer)
  if (regionTimer) window.clearTimeout(regionTimer)
  if (fillRaf) cancelAnimationFrame(fillRaf)
  fillResizeObserver?.disconnect()
  fillMutationObserver?.disconnect()
})
</script>

<style scoped>
.op-page {
  height: calc(100vh - var(--header-height));
  min-width: 980px;
  box-sizing: border-box;
  padding: 6px 10px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  overflow: hidden;
  background: var(--color-bg-page);
  font-size: 12px;
}

.op-top {
  height: 34px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.op-tabs {
  display: flex;
  gap: 4px;
  align-items: center;
}

.op-tab {
  height: 28px;
  padding: 0 14px;
  border: 1px solid var(--color-border-base);
  border-radius: 5px;
  background: var(--color-white);
  color: var(--color-text-regular);
  font-size: 13px;
  cursor: pointer;
}

.op-tab.active {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #fff;
}

.tab-badge {
  display: inline-block;
  margin-left: 6px;
  min-width: 16px;
  padding: 0 4px;
  border-radius: 8px;
  background: var(--color-warning-light-4);
  color: var(--color-warning-text);
  font-size: 10px;
  line-height: 15px;
}

.op-context {
  display: flex;
  align-items: center;
  gap: 16px;
  color: var(--color-text-secondary);
  white-space: nowrap;
}

.ctx-item b {
  color: var(--color-text-primary);
  font-weight: 600;
}

.ctx-item .muted {
  color: var(--color-text-placeholder);
  font-weight: 400;
}

.op-form {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  /* 区块间距由本页脚本按可用高度写入，clamp 8–16px */
  gap: var(--sec-gap, 8px);
  padding-right: 2px;
}

.card {
  background: var(--color-white);
  border: 1px solid var(--color-border-base);
  border-radius: 6px;
  padding: 5px 10px 7px;
}

.sec-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 4px;
}

.sec-title {
  position: relative;
  padding-left: 8px;
  font-size: 13px;
  font-weight: 600;
  color: var(--color-text-primary);
  line-height: 18px;
}

.sec-title::before {
  content: '';
  position: absolute;
  left: 0;
  top: 2px;
  bottom: 2px;
  width: 3px;
  border-radius: 2px;
  background: var(--color-primary);
}

.hub-tags {
  display: flex;
  gap: 18px;
  color: var(--color-text-secondary);
  font-size: 12px;
}

.hub-tags b {
  color: var(--color-primary-dark-1);
  font-weight: 600;
}

.grid {
  display: grid;
  /* 行间距由本页脚本按可用高度写入，clamp 16–20px；列间距固定 */
  gap: var(--row-gap, 16px) 10px;
}

.grid.two {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.grid.four {
  grid-template-columns: repeat(4, minmax(0, 1fr));
}

.grid.two > .card {
  min-width: 0;
}

.span2 {
  grid-column: span 2;
}

.field {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.lbl {
  flex: 0 0 62px;
  text-align: right;
  color: var(--color-text-regular);
  font-size: 12px;
  white-space: nowrap;
}

.star {
  color: var(--color-danger);
  font-style: normal;
  margin-right: 1px;
}

.field :deep(.el-input),
.field :deep(.el-input-number) {
  flex: 1;
  min-width: 0;
}

.op-page :deep(.el-input__wrapper) {
  min-height: 28px;
  padding: 1px 8px;
  background: #fff;
}

.op-page :deep(.el-input-number .el-input__inner) {
  text-align: left;
}

.op-page :deep(.is-empty .el-input__wrapper),
.op-page :deep(.el-input.is-empty .el-input__wrapper) {
  background: #fdf7f5;
  box-shadow: 0 0 0 1px #f0d9d4 inset;
}

/* 锁定态统一灰底：跟着 disabled 走，不逐个控件写 */
.op-page :deep(.el-input.is-disabled .el-input__wrapper),
.op-page :deep(.el-select.is-disabled .el-select__wrapper),
.op-page :deep(.el-select__wrapper.is-disabled),
.op-page :deep(.el-textarea.is-disabled .el-textarea__inner) {
  background: #f5f7fa;
  box-shadow: 0 0 0 1px #e4e7ed inset;
  cursor: not-allowed;
}

.op-page :deep(.el-input.is-disabled .el-input__inner),
.op-page :deep(.el-select.is-disabled .el-select__selected-item),
.op-page :deep(.el-select.is-disabled .el-select__placeholder),
.op-page :deep(.el-select__wrapper.is-disabled .el-select__selected-item),
.op-page :deep(.el-select__wrapper.is-disabled .el-select__selected-item span),
.op-page :deep(.el-select__wrapper.is-disabled .el-select__placeholder),
.op-page :deep(.el-select__wrapper.is-disabled .el-select__placeholder span) {
  color: var(--color-text-disabled) !important;
  -webkit-text-fill-color: var(--color-text-disabled) !important;
  cursor: not-allowed;
}

.op-page :deep(.el-textarea.is-disabled .el-textarea__inner) {
  color: var(--color-text-disabled);
  -webkit-text-fill-color: var(--color-text-disabled);
  cursor: not-allowed;
}

.op-page :deep(.el-radio-button.is-disabled .el-radio-button__inner) {
  background: #f5f7fa;
  color: var(--color-text-disabled);
  cursor: not-allowed;
}

.region-selects {
  flex: 1;
  min-width: 0;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 6px;
}

.region-selects :deep(.el-select__wrapper) {
  min-height: 28px;
  padding: 1px 8px;
  background: #fff;
}

.region-hint {
  padding-left: 68px;
  color: var(--color-warning-text);
  font-size: 11px;
  line-height: 16px;
}

.readonly-box {
  flex: 1;
  min-width: 0;
  height: 28px;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 0 8px;
  border-radius: 4px;
  background: #f5f7fa;
  border: 1px dashed var(--color-border-base);
  color: var(--color-text-disabled);
  cursor: not-allowed;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.readonly-box .matched {
  color: var(--color-text-disabled);
  font-weight: 600;
}

.matched-tag {
  padding: 0 5px;
  border-radius: 3px;
  background: var(--color-success-light-5);
  color: var(--color-success-text);
  font-size: 10px;
}

.muted {
  color: var(--color-text-placeholder);
}

.customer-select {
  width: 100%;
}

/* 发货人/发货电话 + 已入档客户下拉 */
.sender-row {
  position: relative;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 10px;
}

.sender-panel {
  top: calc(100% + 4px);
  width: 560px;
  max-width: calc(100vw - 170px);
  max-height: 240px;
  overflow-y: auto;
}

/* 单行四列：发货人 | 发货人电话 | 客户名称 | 是否月结 */
.sender-panel-head,
.sender-option {
  display: grid;
  grid-template-columns: 88px 112px minmax(0, 1fr) 60px;
  align-items: center;
  column-gap: 8px;
  width: 100%;
  box-sizing: border-box;
  padding: 0 6px;
}

.sender-panel-head {
  height: 24px;
  background: #f5f7fa;
  border-radius: 4px;
  color: var(--color-text-secondary);
  font-size: 11px;
  font-weight: 500;
  white-space: nowrap;
}

.sender-option {
  height: 28px;
  border: 0;
  border-radius: 4px;
  background: transparent;
  text-align: left;
  font-size: 12px;
  color: var(--color-text-regular);
  cursor: pointer;
}

.sender-option:hover {
  background: #f5f7fa;
}

.sender-col {
  min-width: 0;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.sender-col-name {
  font-weight: 500;
}

.customer-name-input {
  flex: 1;
  min-width: 0;
}

.customer-name-input :deep(.el-input__wrapper) {
  padding: 0;
  background: transparent;
  box-shadow: none;
}

.customer-name-input :deep(.el-input__inner) {
  font-weight: 700;
  color: var(--color-text-primary);
}

.customer-warn {
  margin-top: 4px;
  color: var(--color-warning-text);
  font-size: 12px;
  line-height: 1.4;
  white-space: normal;
}

.customer-extra {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 4px;
  color: var(--color-text-secondary);
  font-size: 12px;
  white-space: normal;
}

.inline-hint {
  margin-top: 2px;
  color: var(--color-text-placeholder);
  font-size: 11px;
  line-height: 1.4;
}

.seg :deep(.el-radio-button__inner) {
  padding: 5px 10px;
  font-size: 12px;
}

.dest-row {
  grid-template-columns: 1fr 3fr;
  /* 目的地/线路是基本信息里的第二行字段，同样走行间距变量 */
  margin-top: var(--row-gap, 16px);
}

.dest-field,
.route-field {
  position: relative;
  align-items: center;
}

.route-box {
  flex: 1;
  min-width: 0;
  height: 32px;
  box-sizing: border-box;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 8px;
  border-radius: 4px;
  border: 1px solid var(--color-border-base);
  background: #fbfcfd;
  overflow: hidden;
}

.route-box.is-empty {
  background: #fdf7f5;
  border-color: #f0d9d4;
}

.route-chain {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
  font-weight: 600;
  color: var(--color-primary-dark-1);
}

.route-meta {
  color: var(--color-text-secondary);
  white-space: nowrap;
}

.route-placeholder {
  color: var(--color-text-placeholder);
}

.switch-btn {
  border: none;
  background: none;
  color: var(--color-primary);
  cursor: pointer;
  font-size: 12px;
  white-space: nowrap;
}

.badge {
  padding: 0 5px;
  border-radius: 3px;
  font-size: 10px;
  line-height: 16px;
  white-space: nowrap;
}

.badge-direct {
  background: var(--color-success-light-5);
  color: var(--color-success-text);
}

.badge-out {
  background: var(--color-warning-light-5);
  color: var(--color-warning-text);
}

.pop-panel {
  position: absolute;
  left: 68px;
  top: 31px;
  z-index: 30;
  background: var(--color-white);
  border: 1px solid var(--color-border-base);
  border-radius: 6px;
  box-shadow: var(--shadow-medium);
  padding: 4px;
}

.dest-panel {
  width: 940px;
  max-width: calc(100vw - 170px);
  max-height: 392px;
  overflow-y: auto;
}

.route-panel {
  right: 0;
  left: auto;
  width: 940px;
  max-width: calc(100vw - 170px);
  max-height: 300px;
  overflow-y: auto;
}

/* 候选表格：目的地 | 运达网点 | 路由 | 类型·时效·里程 | 提供服务 */
.cand-head,
.cand-row {
  display: grid;
  grid-template-columns: 190px 84px minmax(0, 1fr) 150px 120px;
  align-items: center;
  column-gap: 8px;
  width: 100%;
  box-sizing: border-box;
}

.cand-head {
  height: 26px;
  padding: 0 8px;
  background: #f5f7fa;
  border-bottom: 1px solid var(--color-border-light);
  color: var(--color-text-secondary);
  font-size: 11px;
  font-weight: 500;
  white-space: nowrap;
}

.cand-row {
  min-height: 34px;
  padding: 4px 8px;
  border: 0;
  border-bottom: 1px solid var(--color-border-light);
  background: #fff;
  text-align: left;
  cursor: pointer;
  font-size: 12px;
  color: var(--color-text-regular);
}

.cand-row:last-child {
  border-bottom: 0;
}

.cand-row:hover,
.cand-row.active {
  background: var(--color-bg-active);
}

.cand-row.disabled {
  cursor: not-allowed;
  opacity: 0.7;
}

/* 目的地要完整显示省市区（含四级乡镇全称），超长换行不截断 */
.cand-dest {
  min-width: 0;
  overflow: visible;
  white-space: normal;
  word-break: break-word;
  line-height: 18px;
}

.cand-hub {
  min-width: 0;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.cand-hub {
  color: var(--color-text-secondary);
}

.cand-route {
  min-width: 0;
}

/* 链路是开单判断依据：完整展示，超长时换行，不省略 */
.cand-chain {
  display: block;
  white-space: normal;
  overflow: visible;
  word-break: break-word;
  line-height: 18px;
  font-weight: 600;
  color: var(--color-primary-dark-1);
}

.cand-recommend {
  flex: 0 0 auto;
  padding: 0 5px;
  border-radius: 3px;
  background: var(--color-primary-light-5);
  color: var(--color-primary);
  font-size: 10px;
  line-height: 16px;
}

.cand-row .badge {
  flex: 0 0 auto;
}

/* 类型·时效·里程独立成列，不参与链路宽度竞争 */
.cand-type {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px 6px;
  min-width: 0;
  font-size: 11px;
  color: var(--color-text-secondary);
}

.cand-desc {
  display: flex;
  align-items: center;
  min-width: 0;
  font-size: 11px;
  color: var(--color-text-secondary);
  white-space: nowrap;
}

.cand-meta {
  flex: 0 0 auto;
}

/* 列头已是“提供服务”，单元格只显示值，不再重复标签 */
.cand-service {
  flex: 0 1 auto;
  min-width: 0;
}

.svc-value {
  color: var(--color-text-regular);
  font-size: 12px;
}

.cand-none {
  color: var(--color-danger);
  font-size: 11px;
  font-weight: 400;
  flex: 0 0 auto;
}

.pop-empty {
  padding: 12px;
  color: var(--color-text-placeholder);
  text-align: center;
}

.goods-sum {
  color: var(--color-text-secondary);
}

.goods-sum b {
  color: var(--color-text-primary);
}

.goods-table {
  width: 100%;
  border-collapse: collapse;
  table-layout: fixed;
}

.goods-table th {
  height: 24px;
  padding: 0 2px;
  background: var(--color-bg-subtle);
  color: var(--color-text-secondary);
  font-weight: 500;
  font-size: 11px;
  white-space: nowrap;
  overflow: hidden;
  border: 1px solid var(--color-border-light);
}

.goods-table td {
  border: 1px solid var(--color-border-light);
  padding: 2px 4px;
}

.goods-table .col-idx {
  width: 4%;
}

.goods-table .col-name {
  width: 19%;
}

.goods-table .col-type {
  width: 11%;
}

.goods-table .col-pack {
  width: 12%;
}

.goods-table .col-num {
  width: 9.5%;
}

.goods-table .col-qty {
  width: 8%;
}

.goods-table .col-remark {
  width: 22%;
}

.goods-table .col-op {
  width: 5%;
  white-space: nowrap;
}

.goods-table .center {
  text-align: center;
}

.goods-table :deep(.el-input) {
  width: 100%;
}

.goods-table :deep(.el-input__wrapper) {
  min-height: 24px;
  padding: 0 6px;
}

/* 数值控件默认 150px 宽，会把相邻列压住；改为跟随列宽 */
.goods-table :deep(.el-input-number) {
  width: 100%;
  min-width: 0;
}

.goods-table :deep(.el-select) {
  width: 100%;
}

.goods-table :deep(.el-select__wrapper) {
  min-height: 24px;
  padding: 0 6px;
}

.goods-table :deep(.el-button) {
  white-space: nowrap;
}

.goods-add {
  margin-top: var(--row-gap, 16px);
}

.fee-hint {
  font-size: 11px;
  color: var(--color-text-placeholder);
  white-space: nowrap;
}

.fee-groups {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.fee-group {
  min-width: 0;
}

.fee-group-title {
  height: 16px;
  line-height: 16px;
  font-size: 11px;
  color: var(--color-text-placeholder);
}

.fee-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--row-gap, 16px) 10px;
}

.fee-cell {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  height: 28px;
}

.fee-lbl {
  flex: 0 0 54px;
  text-align: right;
  color: var(--color-text-regular);
  font-size: 12px;
  white-space: nowrap;
}

.fee-cell :deep(.el-input-number) {
  flex: 1;
  min-width: 0;
}

.fee-cell :deep(.el-input__wrapper) {
  background: #fff;
  border-radius: 4px;
}

.fee-foot {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 26px;
  margin-top: 6px;
  padding-top: 6px;
  border-top: 1px dashed var(--color-border-light);
  color: var(--color-text-secondary);
  font-size: 12px;
  white-space: nowrap;
}

.fee-foot b {
  color: var(--color-text-primary);
  font-family: var(--font-family-number);
}

.fee-foot .negative b {
  color: var(--color-danger);
}

/* 支付与配送：内部所有字段行（单选组、金额行、成对字段行）统一走行间距变量，
   与左侧费用项同一节奏；第一块保持标题下 4px，与其它卡片一致 */
.pay-card > :not(.sec-head) + :not(.sec-head) {
  margin-top: var(--row-gap, 16px);
}

.pay-block {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 3px 6px;
  border-radius: 4px;
  background: #f6f9fd;
  border-left: 3px solid var(--color-primary-light-5);
}

.pay-block.is-empty {
  background: #fdf7f5;
  border-left-color: #e2b3ab;
  box-shadow: 0 0 0 1px #f0d9d4;
}

.service-hint {
  font-size: 11px;
  color: var(--color-warning);
  white-space: nowrap;
}

.pay-seg {
  flex: 1;
}

.diff-bar {
  padding: 4px 10px;
  border-radius: 4px;
  font-size: 11px;
}

.diff-bar.ok {
  background: var(--color-success-light-5);
  color: var(--color-success-text);
}

.diff-bar.warn {
  background: var(--color-warning-light-5);
  color: var(--color-warning-text);
  border-left: 3px solid var(--color-warning);
}

.cod-tip {
  color: var(--color-text-placeholder);
  font-size: 11px;
}

.op-bottom {
  flex-shrink: 0;
  height: 40px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 0 10px;
  background: var(--color-white);
  border: 1px solid var(--color-border-base);
  border-radius: 6px;
}

.bottom-tip {
  color: var(--color-text-placeholder);
  font-size: 11px;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.bottom-actions {
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}

.form-alert {
  padding: 6px 10px;
  border-radius: 4px;
  background: #fbe7e3;
  border: 1px solid #d98b83;
  color: #8f4444;
  font-size: 12px;
}

.pre-card {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  background: var(--color-white);
  border: 1px solid var(--color-border-base);
  border-radius: 6px;
  padding: 8px 10px;
}

.pre-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}

.pre-tools {
  display: flex;
  align-items: center;
  gap: 10px;
}

.placeholder-note {
  color: var(--color-warning-text);
  font-size: 12px;
}

.pre-table {
  flex: 0 0 382px;
}

.pre-summary {
  margin-top: 6px;
  color: var(--color-text-secondary);
}
</style>
