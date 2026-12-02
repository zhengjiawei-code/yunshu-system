/* 账单中心：审核/结算列表、详情抽屉、状态动作 */
function getBillsForTab() {
  const list = state.bills.filter(function (b) { return b.deleted !== 1 && b.orgId === state.orgId; })
    .filter(function (b) {
      if (state.billFilters.keyword) {
        const kw = state.billFilters.keyword.toLowerCase();
        if ((b.billNo + ' ' + b.counterparty + ' ' + b.summary).toLowerCase().indexOf(kw) < 0) return false;
      }
      if (state.billFilters.businessType && Number(state.billFilters.businessType) !== b.businessType) return false;
      if (state.billFilters.counterparty && b.counterparty.indexOf(state.billFilters.counterparty) < 0) return false;
      if (state.billFilters.status) {
        if (state.billTab === 'audit' && AUDIT_TEXT[b.auditStatus] !== state.billFilters.status) return false;
        if (state.billTab === 'settle' && SETTLE_TEXT[b.settleStatus] !== state.billFilters.status) return false;
      }
      return true;
    });
  if (state.billTab === 'settle') {
    return list.filter(function (b) { return b.auditStatus === 1; }).sort(function (a, b) { return b.verifyTime.localeCompare(a.verifyTime); });
  }
  return list.sort(function (a, b) { return b.verifyTime.localeCompare(a.verifyTime); });
}

function channelNameOf(bill) {
  if (bill.payChannelName) return bill.payChannelName;
  const p = payChannelById(bill.payChannelId);
  return p ? p.name : '—';
}

function channelAccountOf(bill) {
  const p = payChannelById(bill.payChannelId);
  if (!p) return '—';
  return (p.accountName || '—') + (p.bankName ? ' · ' + p.bankName : '') + (p.accountNo ? ' · ' + p.accountNo : '');
}

function billActionButtons(b, includeDetail) {
  let html = includeDetail === false ? '' : '<button class="btn btn-text" data-action="open-bill" data-bill-id="' + b.id + '">详情</button>';
  if (b.auditStatus === 0) {
    html += '<button class="btn btn-text" data-action="bill-action" data-bill-id="' + b.id + '" data-kind="audit">审核</button>';
    html += '<button class="btn btn-text" data-action="bill-action" data-bill-id="' + b.id + '" data-kind="revoke">撤销</button>';
  } else if (b.auditStatus === 1 && b.settleStatus === 0) {
    html += '<button class="btn btn-text" data-action="bill-action" data-bill-id="' + b.id + '" data-kind="cancel-audit">取消审核</button>';
    html += '<button class="btn btn-text" data-action="bill-action" data-bill-id="' + b.id + '" data-kind="settle">结算</button>';
  } else if (b.auditStatus === 1 && b.settleStatus === 1) {
    html += '<button class="btn btn-text" data-action="bill-action" data-bill-id="' + b.id + '" data-kind="cancel-settle">取消结算</button>';
  } else if (b.auditStatus === 2) {
    html += '<button class="btn btn-text" data-action="bill-action" data-bill-id="' + b.id + '" data-kind="revoke">撤销</button>';
  }
  return html;
}

function buildBillColumns(baseRows) {
  const cols = [
    { col: 'billNo', label: '账单号 / 摘要', type: 'text', filter: true, get: function (b) { return b.billNo + ' ' + b.summary; } },
    { col: 'billType', label: '账单类型', type: 'select', filter: true, get: function (b) { return BILL_TYPE_TEXT[b.billType] || ''; } },
    { col: 'businessType', label: '业务类型', type: 'select', filter: true, get: function (b) { return BUSINESS_TEXT[b.businessType] || ''; } },
    { col: 'direction', label: '收付方向', type: 'select', filter: true, get: function (b) { return DIRECTION_TEXT[b.direction] || ''; } },
    { col: 'amount', label: '账单金额', type: 'range', filter: true, align: 'num', get: function (b) { return num(b.totalAmount); } },
    { col: 'audit', label: '审核状态', type: 'select', filter: true, get: function (b) { return AUDIT_TEXT[b.auditStatus] || ''; } },
    { col: 'settle', label: '结算状态', type: 'select', filter: true, get: function (b) { return SETTLE_TEXT[b.settleStatus] || ''; } },
    { col: 'channel', label: '收支方式', type: 'text', filter: true, get: function (b) { return channelNameOf(b); } },
    { col: 'counterparty', label: '对手方', type: 'text', filter: true, get: function (b) { return b.counterparty; } },
    { col: 'verify', label: '发起人 / 时间', type: 'text', filter: false, get: function (b) { return b.verifyBy + ' ' + b.verifyTime; } },
    { col: 'settleNo', label: '结算单号 / 时间', type: 'text', filter: false, get: function (b) { return (b.settleNo || '') + ' ' + (b.settleTime || ''); } }
  ];
  cols.forEach(function (c) { if (c.type === 'select') c.options = uniqueOptions(baseRows, c.get); });
  return cols;
}

function renderBills() {
  const all = state.bills.filter(function (b) { return b.deleted !== 1 && b.orgId === state.orgId; });
  const auditCount = all.filter(function (b) { return b.auditStatus === 0; }).length;
  const settleCount = all.filter(function (b) { return b.auditStatus === 1 && b.settleStatus === 0; }).length;
  const tableKey = tableKeyOf('bills', state.billTab);
  const baseRows = getBillsForTab();
  const cols = buildBillColumns(baseRows);
  const rows = applyTableView(baseRows, tableKey, cols);
  const total = rows.reduce(function (s, b) { return s + num(b.totalAmount); }, 0);
  const paidTotal = rows.filter(function (b) { return b.settleStatus === 1; }).reduce(function (s, b) { return s + num(b.totalAmount); }, 0);
  const statusOptions = state.billTab === 'audit' ? ['待审核', '已审核', '已驳回'] : ['未结算', '已结算'];

  const body = rows.length ? rows.map(function (b) {
    const amount = num(b.totalAmount);
    return '<tr>'
      + '<td><div class="col-no">' + esc(b.billNo) + '</div><div class="col-sub">' + esc(b.summary) + '</div></td>'
      + '<td><span class="tag ' + (b.billType === 4 || b.billType === 5 ? 'tag-amber' : 'tag-blue') + '">' + esc(BILL_TYPE_TEXT[b.billType] || '—') + '</span></td>'
      + '<td>' + esc(BUSINESS_TEXT[b.businessType] || '—') + '</td>'
      + '<td>' + directionBadge(b.direction) + '</td>'
      + '<td class="num num-strong">' + money(amount) + (b.billType === 4 || b.billType === 5 ? '<div class="col-sub">净额 ' + fmt(b.netAmount) + '</div>' : '') + '</td>'
      + '<td>' + auditBadge(b.auditStatus) + '</td><td>' + settleBadge(b.settleStatus) + '</td>'
      + '<td>' + esc(channelNameOf(b)) + '</td><td>' + esc(b.counterparty) + '</td>'
      + '<td>' + esc(b.verifyBy) + '<div class="col-sub">' + esc(b.verifyTime) + '</div></td>'
      + '<td>' + (b.settleNo ? '<span class="mono">' + esc(b.settleNo) + '</span>' : '<span class="text-muted">—</span>') + (b.settleTime ? '<div class="col-sub">' + esc(b.settleTime) + '</div>' : '') + '</td>'
      + '<td class="action-col" style="width:150px">' + billActionButtons(b) + '</td></tr>';
  }).join('') : '<tr><td colspan="12"><div class="empty"><strong>当前 Tab 没有账单</strong><span>切换审核/结算 Tab，或到核销管理发起一笔核销。</span></div></td></tr>';

  return ''
    + '<div class="page-head"><div><h1 class="page-title">账单中心</h1><p class="page-sub">核销与对账共用一套账单；审核通过后核销中金额保留，结算后转为已核金额，驳回/撤销立即释放占用。</p></div>'
    + '<div class="page-actions"><button class="btn btn-ghost" data-action="export">导出</button><button class="btn btn-default" data-action="query-bills">刷新</button></div></div>'
    + '<div class="tab-shell"><div class="tab-groups"><div class="tab-group"><span class="group-label">账单</span>'
    + '<button class="tab ' + (state.billTab === 'audit' ? 'active' : '') + '" data-bill-tab="audit">账单审核<span class="count">' + auditCount + '</span></button>'
    + '<button class="tab ' + (state.billTab === 'settle' ? 'active' : '') + '" data-bill-tab="settle">账单结算<span class="count">' + settleCount + '</span></button>'
    + '</div></div></div>'
    + '<div class="filter-card"><div class="filter-grid">'
    + '<div class="field"><label>账单号 / 摘要</label><input class="input" id="b-keyword" placeholder="输入账单号或摘要" value="' + esc(state.billFilters.keyword) + '"></div>'
    + '<div class="field"><label>业务类型</label><select class="select" id="b-business"><option value="">全部业务类型</option>' + Object.keys(BUSINESS_TEXT).map(function (k) { return '<option value="' + k + '" ' + (String(state.billFilters.businessType) === k ? 'selected' : '') + '>' + BUSINESS_TEXT[k] + '</option>'; }).join('') + '</select></div>'
    + '<div class="field"><label>' + (state.billTab === 'audit' ? '审核状态' : '结算状态') + '</label><select class="select" id="b-status"><option value="">全部状态</option>' + statusOptions.map(function (s) { return '<option ' + (state.billFilters.status === s ? 'selected' : '') + '>' + s + '</option>'; }).join('') + '</select></div>'
    + '<div class="field"><label>对手方</label><input class="input" id="b-counterparty" placeholder="客户 / 网点 / 承运商" value="' + esc(state.billFilters.counterparty) + '"></div>'
    + '<div class="filter-actions"><button class="btn btn-default" data-action="reset-bill-filters">重置</button><button class="btn btn-primary" data-action="query-bills">查询</button></div>'
    + '</div></div>'
    + '<div class="summary-strip"><div class="metric"><span>账单金额合计</span><strong class="blue">' + money(total) + '</strong></div>'
    + '<div class="metric"><span>待审核</span><strong class="orange">' + auditCount + '</strong></div>'
    + '<div class="metric"><span>待结算</span><strong class="green">' + settleCount + '</strong></div>'
    + '<div class="metric"><span>当前 Tab 已结算金额</span><strong>' + money(paidTotal) + '</strong></div>'
    + '<span class="summary-note">当前机构：' + esc(orgName(state.orgId)) + ' · 共 ' + rows.length + ' 张账单</span></div>'
    + (state.billTab === 'audit'
      ? '<div class="notice"><strong>审核权限：</strong>Q6 不做“审核人≠发起人”运行时校验，职责分离由按钮权限控制；同一账号拥有审核权限即可审核自己发起的账单。</div>'
      : '<div class="notice"><strong>结算规则：</strong>整单全额结算（Q9 A），生成 RAB 结算单号；取消结算需填写原因，原 RAB 作废留痕。</div>')
    + '<div class="table-card"><div class="table-toolbar"><div class="left"><span>共 <strong>' + rows.length + '</strong> 张</span><span class="text-muted">账单详情含费用明细与操作日志</span></div><div class="right"><button class="btn btn-sm btn-ghost" data-action="query-bills">刷新</button></div></div>'
    + '<div class="table-scroll"><table class="data-table" data-table-key="' + tableKey + '"><thead><tr>' + cols.map(function (c) { return thCell(tableKey, c.col, c.label, c); }).join('') + '<th class="action-col" style="width:150px">操作</th></tr></thead><tbody>' + body + '</tbody>'
    + '<tfoot><tr><td colspan="4">合计</td><td class="num">' + fmt(total) + '</td><td colspan="7"></td></tr></tfoot></table></div>'
    + '<div class="table-footer"><span>账单金额合计 ' + money(total) + ' · 当前机构 ' + esc(orgName(state.orgId)) + '</span><div class="pager"><button disabled>‹</button><button class="active">1</button><button disabled>›</button></div></div></div>';
}

function renderBillDrawer() {
  const bill = state.bills.find(function (b) { return b.id === state.drawer.billId; });
  if (!bill) return '';
  const isRecon = bill.billType === 4 || bill.billType === 5;
  const actionTab = state.drawer.tab || 'detail';
  const detail = actionTab === 'detail' ? renderBillDetail(bill, isRecon) : renderBillLogs(bill);
  return '<div class="drawer-mask" data-action="close-drawer-mask"><div class="drawer">'
    + '<div class="drawer-head"><div><h3>' + esc(bill.billNo) + '</h3><p>' + esc(BILL_TYPE_TEXT[bill.billType]) + ' · ' + esc(BUSINESS_TEXT[bill.businessType]) + ' · ' + esc(bill.summary) + '</p></div><button class="modal-close" data-action="close-drawer">×</button></div>'
    + '<div class="drawer-tabs"><button class="drawer-tab ' + (actionTab === 'detail' ? 'active' : '') + '" data-drawer-tab="detail">账单详情</button><button class="drawer-tab ' + (actionTab === 'logs' ? 'active' : '') + '" data-drawer-tab="logs">操作日志（' + bill.oplogs.length + '）</button></div>'
    + '<div class="drawer-body">' + detail + '</div>'
    + '<div class="drawer-foot">' + billActionButtons(bill, false) + '<button class="btn btn-default" data-action="close-drawer">关闭</button></div>'
    + '</div></div>';
}

function renderBillDetail(bill, isRecon) {
  const items = bill.items.map(function (item) {
    const fee = FEE_INDEX[item.feeKey];
    const sourceNo = item.sourceNo || (fee ? fee.sourceNo : '—');
    const customer = item.customer || (fee ? fee.customer : '—');
    const feeAmount = item.feeAmount != null ? item.feeAmount : (fee ? fee.amount : 0);
    const before = item.verifiedBefore != null ? item.verifiedBefore : (fee ? fee.verified : 0);
    const pendingBefore = item.pendingBefore != null ? item.pendingBefore : (fee ? fee.pending : 0);
    return '<tr><td><strong>' + esc(item.feeName) + '</strong><div class="col-sub">' + esc(item.feeCode) + '</div></td><td>' + esc(sourceNo) + '</td><td>' + esc(customer) + '</td>'
      + '<td class="num">' + fmt(feeAmount) + '</td><td class="num">' + fmt(before) + '</td><td class="num">' + fmt(pendingBefore) + '</td>'
      + '<td class="num num-strong">' + fmt(item.actualAmount) + '</td><td>' + (item.sign === -1 ? '<span class="sign-minus">减项</span>' : '<span class="sign-plus">加项</span>') + '</td></tr>';
  }).join('');

  return '<div class="detail-hero"><div><div class="amount">' + money(bill.totalAmount) + '<small>' + esc(DIRECTION_TEXT[bill.direction]) + '</small></div><div class="mt-8">' + auditBadge(bill.auditStatus) + ' ' + settleBadge(bill.settleStatus) + ' <span class="tag">' + esc(BILL_TYPE_TEXT[bill.billType]) + '</span></div></div>'
    + '<div style="text-align:right"><div class="text-muted" style="font-size:11px">' + (isRecon ? '净额 / 应收 / 应付' : '账单金额') + '</div><div class="mono" style="font-size:14px;margin-top:3px">' + (isRecon ? fmt(bill.netAmount) + ' / ' + fmt(bill.grossReceivable) + ' / ' + fmt(bill.grossPayable) : fmt(bill.totalAmount)) + '</div></div></div>'
    + '<div class="meta-grid">'
    + meta('业务类型', BUSINESS_TEXT[bill.businessType])
    + meta('收付方向', DIRECTION_TEXT[bill.direction])
    + meta('收支方式', channelNameOf(bill))
    + meta('账户信息', channelAccountOf(bill))
    + meta('对手方', bill.counterparty)
    + meta('经办人', bill.agentName || '—')
    + meta('发起人 / 时间', bill.verifyBy + ' · ' + bill.verifyTime)
    + meta('审核人 / 时间', bill.auditBy ? bill.auditBy + ' · ' + bill.auditTime : '—')
    + meta('结算单号 / 时间', bill.settleNo ? bill.settleNo + ' · ' + bill.settleTime : '—')
    + (isRecon ? meta('实际对账区间', (bill.periodStart || '—') + ' 至 ' + (bill.periodEnd || '—')) : '')
    + meta('归属机构', orgName(bill.orgId))
    + meta('摘要', bill.summary)
    + '</div>'
    + (bill.auditRemark ? '<div class="notice danger"><strong>审核意见：</strong>' + esc(bill.auditRemark) + '</div>' : '')
    + (bill.cancelSettleReason ? '<div class="notice warn"><strong>取消结算原因：</strong>' + esc(bill.cancelSettleReason) + '</div>' : '')
    + '<div class="detail-section"><span>费用明细</span><span class="text-muted" style="font-size:11px;font-weight:400">' + bill.items.length + ' 条</span></div>'
    + '<table class="detail-table"><thead><tr><th>费用项</th><th>来源单号</th><th>客户 / 网点</th><th class="num">费用金额</th><th class="num">已核金额（前）</th><th class="num">核销中金额（前）</th><th class="num">本次核销金额</th><th>方向</th></tr></thead><tbody>' + items + '</tbody></table>'
    + '<div class="detail-section"><span>核销/对账说明</span></div><div class="text-muted" style="font-size:12px;line-height:1.8">' + (isRecon ? '该账单由承运商/网点对账结果进入账单中心，核销/对账只占用费用余额，不修改源单据金额。' : '核销只占用费用余额，不修改运单/车次金额；驳回或撤销后占用立即释放。') + '</div>';
}

function meta(label, value) {
  return '<div class="meta-item"><span>' + esc(label) + '</span><strong>' + esc(value) + '</strong></div>';
}

function renderBillLogs(bill) {
  if (!bill.oplogs.length) return '<div class="empty"><strong>暂无操作日志</strong><span>发起核销后会自动记录。</span></div>';
  return '<div class="timeline">' + bill.oplogs.slice().reverse().map(function (log) {
    const cls = log.action === 3 ? 'reject' : log.action === 5 ? 'settle' : log.action === 7 ? 'revoke' : '';
    return '<div class="timeline-item ' + cls + '"><div class="timeline-title">' + esc(ACTION_TEXT[log.action] || '操作') + '<span class="tag">' + money(log.amount) + '</span></div><div class="timeline-time">' + esc(log.operator) + ' · ' + esc(log.time) + '</div>' + (log.remark ? '<div class="timeline-remark">' + esc(log.remark) + '</div>' : '') + '</div>';
  }).join('') + '</div>';
}

function openBillAction(kind, billId) {
  const bill = state.bills.find(function (b) { return b.id === Number(billId); });
  if (!bill) return;
  state.modal = { type: kind, billId: bill.id, remark: '', result: 'pass', error: '' };
  renderModalRoot();
}

function renderBillActionModal() {
  const m = state.modal;
  const bill = state.bills.find(function (b) { return b.id === m.billId; });
  if (!bill) return '';
  const titles = {
    audit: ['审核账单', '审核通过后核销中金额保持，驳回后立即释放占用。'],
    'cancel-audit': ['取消审核', '取消后账单回到待审核，费用占用仍保留为核销中金额。'],
    settle: ['结算账单', '整单全额结算，生成 RAB 结算单号；结算后费用从核销中金额转为已核金额。'],
    'cancel-settle': ['取消结算', '取消后回到已审核未结算，原 RAB 作废留痕。'],
    revoke: ['撤销账单', '撤销后账单逻辑删除，费用占用立即释放；账单号不复用。']
  }[m.type] || ['账单操作', ''];
  const isDanger = m.type === 'revoke' || m.type === 'cancel-settle' || m.type === 'cancel-audit';
  let body = '';
  if (m.type === 'audit') {
    body = '<div class="notice"><strong>账单：</strong>' + esc(bill.billNo) + ' · ' + esc(bill.summary) + ' · ' + money(bill.totalAmount) + '</div>'
      + '<div class="form-field"><label>审核结果<span class="req">*</span></label><div style="display:flex;gap:16px;padding-top:4px"><label style="display:flex;gap:6px;align-items:center;color:var(--text)"><input type="radio" name="audit-result" value="pass" data-modal-field="result" ' + (m.result === 'pass' ? 'checked' : '') + '> 通过</label><label style="display:flex;gap:6px;align-items:center;color:var(--text)"><input type="radio" name="audit-result" value="reject" data-modal-field="result" ' + (m.result === 'reject' ? 'checked' : '') + '> 驳回</label></div></div>'
      + '<div class="form-field mt-12"><label>审核意见' + (m.result === 'reject' ? '<span class="req">*</span>' : '') + '</label><textarea class="input" data-modal-field="remark" placeholder="' + (m.result === 'reject' ? '请填写驳回原因，必填' : '选填') + '">' + esc(m.remark) + '</textarea></div>';
  } else if (m.type === 'settle') {
    body = '<div class="detail-hero" style="margin-bottom:14px"><div><div class="amount">' + money(bill.totalAmount) + '</div><div class="text-muted mt-8">结算金额按整单全额，不支持分批结算</div></div><div>' + directionBadge(bill.direction) + '</div></div>'
      + '<div class="meta-grid">' + meta('收支方式', channelNameOf(bill)) + meta('账户信息', channelAccountOf(bill)) + meta('对手方', bill.counterparty) + '</div>'
      + '<div class="form-field"><label>结算备注</label><textarea class="input" data-modal-field="remark" placeholder="例如：网银转账，流水号 20261202173001">' + esc(m.remark) + '</textarea></div>';
  } else {
    body = '<div class="notice ' + (m.type === 'revoke' ? 'danger' : 'warn') + '"><strong>' + esc(bill.billNo) + '</strong> · ' + esc(bill.summary) + ' · ' + money(bill.totalAmount) + '</div>'
      + '<div class="form-field"><label>' + (m.type === 'revoke' ? '撤销原因' : m.type === 'cancel-settle' ? '取消结算原因' : '取消审核原因') + '<span class="req">*</span></label><textarea class="input" data-modal-field="remark" placeholder="请填写原因，提交后写入操作日志">' + esc(m.remark) + '</textarea></div>';
  }
  return '<div class="modal-mask"><div class="modal modal-sm"><div class="modal-head"><div><h3>' + titles[0] + '</h3><p>' + titles[1] + '</p></div><button class="modal-close" data-action="close-modal">×</button></div>'
    + '<div class="modal-body">' + body + (m.error ? '<div class="form-error mt-8">' + esc(m.error) + '</div>' : '') + '</div>'
    + '<div class="modal-foot"><div class="foot-left">' + (isDanger ? '<span class="text-danger">该操作会写入操作日志</span>' : '') + '</div><div class="foot-right"><button class="btn btn-default" data-action="close-modal">取消</button><button class="btn ' + (isDanger ? 'btn-danger' : 'btn-primary') + '" data-action="submit-bill-action">确认' + (m.type === 'audit' ? (m.result === 'reject' ? '驳回' : '通过') : '提交') + '</button></div></div>'
    + '</div></div>';
}

function submitBillAction() {
  const m = state.modal;
  const bill = state.bills.find(function (b) { return b.id === m.billId; });
  if (!bill) return;
  const remark = (m.remark || '').trim();
  const now = nowStamp();
  if (m.type === 'audit') {
    if (m.result === 'reject' && !remark) { m.error = '驳回必须填写审核意见。'; renderModalRoot(); return; }
    if (m.result === 'pass') {
      bill.auditStatus = 1; bill.auditBy = '家伟'; bill.auditTime = now; bill.auditRemark = remark;
      bill.oplogs.push({ action: 2, operator: '家伟', time: now, remark: remark || '审核通过', amount: num(bill.totalAmount) });
      toast('账单 ' + bill.billNo + ' 审核通过。', 'success');
    } else {
      bill.auditStatus = 2; bill.auditBy = '家伟'; bill.auditTime = now; bill.auditRemark = remark;
      bill.oplogs.push({ action: 3, operator: '家伟', time: now, remark: '驳回：' + remark, amount: num(bill.totalAmount) });
      toast('账单 ' + bill.billNo + ' 已驳回，占用已释放。', 'warn');
    }
  } else if (m.type === 'cancel-audit') {
    if (!remark) { m.error = '取消审核必须填写原因。'; renderModalRoot(); return; }
    bill.auditStatus = 0; bill.auditBy = ''; bill.auditTime = ''; bill.auditRemark = '';
    bill.oplogs.push({ action: 4, operator: '家伟', time: now, remark: '取消审核：' + remark, amount: num(bill.totalAmount) });
    toast('已取消审核，账单回到待审核。', 'success');
  } else if (m.type === 'settle') {
    if (bill.auditStatus !== 1 || bill.settleStatus === 1) { m.error = '当前账单不满足结算条件。'; renderModalRoot(); return; }
    bill.settleStatus = 1; bill.settleNo = nextSettleNo(); bill.settleBy = '家伟'; bill.settleTime = now; bill.settleRemark = remark;
    bill.oplogs.push({ action: 5, operator: '家伟', time: now, remark: remark || '结算完成，生成 ' + bill.settleNo, amount: num(bill.totalAmount) });
    toast('结算完成，结算单号 ' + bill.settleNo + '。', 'success');
  } else if (m.type === 'cancel-settle') {
    if (!remark) { m.error = '取消结算必须填写原因。'; renderModalRoot(); return; }
    bill.lastSettleNo = bill.settleNo;
    bill.settleStatus = 0; bill.settleNo = ''; bill.settleBy = ''; bill.settleTime = ''; bill.settleRemark = '';
    bill.cancelSettleReason = remark;
    bill.oplogs.push({ action: 6, operator: '家伟', time: now, remark: '取消结算：' + remark + '（原 ' + (bill.lastSettleNo || 'RAB') + ' 作废）', amount: num(bill.totalAmount) });
    toast('已取消结算，原 RAB 作废留痕。', 'warn');
  } else if (m.type === 'revoke') {
    if (!remark) { m.error = '撤销必须填写原因。'; renderModalRoot(); return; }
    bill.deleted = 1;
    bill.oplogs.push({ action: 7, operator: '家伟', time: now, remark: '撤销：' + remark, amount: num(bill.totalAmount) });
    toast('账单已撤销，费用占用已释放。', 'warn');
  }
  rebuildOccupancy();
  state.modal = null;
  if (state.drawer && state.drawer.billId === bill.id && bill.deleted === 1) state.drawer = null;
  render();
}
