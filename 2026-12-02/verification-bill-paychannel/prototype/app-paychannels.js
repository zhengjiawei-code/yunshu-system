/* 收支方式：按机构维护、增改、停用/启用 */
function getChannels() {
  return state.payChannels.filter(function (p) {
    if (state.payOrgFilter !== 'all' && p.orgId !== Number(state.payOrgFilter)) return false;
    if (state.channelKeyword && (p.name + ' ' + p.accountName + ' ' + p.bankName + ' ' + p.accountNo).toLowerCase().indexOf(state.channelKeyword.toLowerCase()) < 0) return false;
    if (state.channelStatus !== '' && Number(state.channelStatus) !== p.status) return false;
    return true;
  });
}

function buildChannelColumns(baseRows) {
  const cols = [
    { col: 'name', label: '收支名称', type: 'text', filter: true, get: function (p) { return p.name; } },
    { col: 'type', label: '收支方式', type: 'select', filter: true, get: function (p) { return PAY_TYPE_TEXT[p.type] || ''; } },
    { col: 'usage', label: '用途', type: 'select', filter: true, get: function (p) { return PAY_USAGE_TEXT[p.usage] || ''; } },
    { col: 'accountName', label: '账户名称', type: 'text', filter: true, get: function (p) { return p.accountName; } },
    { col: 'bankName', label: '开户银行', type: 'text', filter: true, get: function (p) { return p.bankName; } },
    { col: 'accountNo', label: '账号 / 收款码', type: 'text', filter: true, get: function (p) { return p.accountNo; } },
    { col: 'org', label: '归属机构', type: 'select', filter: true, get: function (p) { return orgName(p.orgId); } },
    { col: 'status', label: '状态', type: 'select', filter: true, get: function (p) { return p.status === 1 ? '启用' : '停用'; } },
    { col: 'remark', label: '备注', type: 'text', filter: true, get: function (p) { return p.remark; } }
  ];
  cols.forEach(function (c) { if (c.type === 'select') c.options = uniqueOptions(baseRows, c.get); });
  return cols;
}

function renderPayChannels() {
  state.channelKeyword = state.channelKeyword || '';
  state.channelStatus = state.channelStatus == null ? '' : state.channelStatus;
  const tableKey = 'pay-channels:all';
  const baseRows = getChannels();
  const cols = buildChannelColumns(baseRows);
  const rows = applyTableView(baseRows, tableKey, cols);
  const all = state.payChannels.filter(function (p) { return state.payOrgFilter === 'all' || p.orgId === Number(state.payOrgFilter); });
  const enabled = all.filter(function (p) { return p.status === 1; }).length;
  const disabled = all.length - enabled;
  const banks = all.filter(function (p) { return p.type === 3; }).length;

  const body = rows.length ? rows.map(function (p) {
    const typeCls = p.type === 1 ? 'wechat' : p.type === 2 ? 'alipay' : p.type === 3 ? 'bank' : p.type === 5 ? 'cash' : 'other';
    return '<tr>'
      + '<td><div class="name">' + esc(p.name) + '</div><div class="col-sub">ID ' + p.id + '</div></td>'
      + '<td><span class="channel-type"><i class="channel-dot ' + typeCls + '"></i>' + esc(PAY_TYPE_TEXT[p.type]) + '</span></td>'
      + '<td>' + esc(PAY_USAGE_TEXT[p.usage]) + '</td>'
      + '<td>' + esc(p.accountName || '—') + '</td>'
      + '<td>' + esc(p.bankName || '—') + '</td>'
      + '<td><span class="mono">' + esc(p.accountNo || '—') + '</span></td>'
      + '<td>' + esc(orgName(p.orgId)) + '</td>'
      + '<td>' + (p.status === 1 ? badge('启用', 'badge-success') : badge('停用', 'badge-muted')) + '</td>'
      + '<td class="text-muted">' + esc(p.remark || '—') + '</td>'
      + '<td class="action-col" style="width:130px"><button class="btn btn-text" data-action="pay-channel" data-id="' + p.id + '">编辑</button><button class="btn btn-text" data-action="toggle-channel" data-id="' + p.id + '">' + (p.status === 1 ? '停用' : '启用') + '</button></td></tr>';
  }).join('') : '<tr><td colspan="10"><div class="empty"><strong>没有匹配的收支方式</strong><span>调整机构/状态筛选，或新增一个收付款账户。</span></div></td></tr>';

  return ''
    + '<div class="page-head"><div><h1 class="page-title">收支方式</h1><p class="page-sub">按机构维护收付款账户；停用后不可被新核销/对账账单引用，历史账单仍保留快照。</p></div>'
    + '<div class="page-actions"><button class="btn btn-default" data-action="export">导出</button><button class="btn btn-primary" data-action="pay-channel">新增收支方式</button></div></div>'
    + '<div class="filter-card"><div class="filter-grid" style="grid-template-columns:minmax(180px,1fr) minmax(180px,1.2fr) minmax(140px,.7fr) auto">'
    + '<div class="field"><label>归属机构</label><select class="select" id="p-org"><option value="all">全部机构</option>' + ORGS.map(function (o) { return '<option value="' + o.id + '" ' + (String(state.payOrgFilter) === String(o.id) ? 'selected' : '') + '>' + esc(o.name) + '</option>'; }).join('') + '</select></div>'
    + '<div class="field"><label>收支名称 / 账户</label><input class="input" id="p-keyword" placeholder="输入名称、户名、开户行或账号" value="' + esc(state.channelKeyword) + '"></div>'
    + '<div class="field"><label>状态</label><select class="select" id="p-status"><option value="">全部状态</option><option value="1" ' + (String(state.channelStatus) === '1' ? 'selected' : '') + '>启用</option><option value="0" ' + (String(state.channelStatus) === '0' ? 'selected' : '') + '>停用</option></select></div>'
    + '<div class="filter-actions"><button class="btn btn-default" data-action="reset-channel-filters">重置</button><button class="btn btn-primary" data-action="query-channels">查询</button></div>'
    + '</div></div>'
    + '<div class="summary-strip"><div class="metric"><span>收支方式总数</span><strong class="blue">' + all.length + '</strong></div><div class="metric"><span>启用</span><strong class="green">' + enabled + '</strong></div><div class="metric"><span>停用</span><strong class="orange">' + disabled + '</strong></div><div class="metric"><span>银行卡账户</span><strong>' + banks + '</strong></div><span class="summary-note">机构：' + (state.payOrgFilter === 'all' ? '全部机构' : esc(orgName(state.payOrgFilter))) + '</span></div>'
    + '<div class="notice"><strong>引用方式：</strong>收支方式只在发起核销/对账时被账单引用，账单保存名称、户名、开户行、账号快照；运单/车次不直接挂收支方式。</div>'
    + '<div class="table-card channel-table"><div class="table-toolbar"><div class="left"><span>共 <strong>' + rows.length + '</strong> 条</span><span class="text-muted">同机构内名称不可重复；银行卡必须填写开户行与账号</span></div><div class="right"><button class="btn btn-sm btn-ghost" data-action="query-channels">刷新</button></div></div>'
    + '<div class="table-scroll"><table class="data-table" data-table-key="' + tableKey + '"><thead><tr>' + cols.map(function (c) { return thCell(tableKey, c.col, c.label, c); }).join('') + '<th class="action-col" style="width:130px">操作</th></tr></thead><tbody>' + body + '</tbody></table></div>'
    + '<div class="table-footer"><span>启用中的账户才能出现在发起核销的收支方式下拉中</span><div class="pager"><button disabled>‹</button><button class="active">1</button><button disabled>›</button></div></div></div>';
}

function openPayChannelModal(id) {
  const existing = id ? state.payChannels.find(function (p) { return p.id === Number(id); }) : null;
  state.modal = {
    type: 'pay-channel', mode: existing ? 'edit' : 'add', id: existing ? existing.id : null,
    data: existing ? JSON.parse(JSON.stringify(existing)) : {
      name: '', type: 3, usage: 3, accountName: '', bankName: '', accountNo: '', orgId: state.orgId, status: 1, remark: ''
    },
    error: ''
  };
  renderModalRoot();
}

function renderPayChannelModal() {
  const m = state.modal;
  const d = m.data;
  const isEdit = m.mode === 'edit';
  return '<div class="modal-mask"><div class="modal"><div class="modal-head"><div><h3>' + (isEdit ? '编辑收支方式' : '新增收支方式') + '</h3><p>按机构维护；银行卡需填写开户银行与账号，停用后不影响历史账单快照。</p></div><button class="modal-close" data-action="close-modal">×</button></div>'
    + '<div class="modal-body"><div class="form-grid">'
    + '<div class="form-field"><label>收支名称<span class="req">*</span></label><input class="input" data-channel-field="name" value="' + esc(d.name) + '" placeholder="例如：杭州工行对公账户"></div>'
    + '<div class="form-field"><label>收支方式<span class="req">*</span></label><select class="select" data-channel-field="type">' + Object.keys(PAY_TYPE_TEXT).map(function (k) { return '<option value="' + k + '" ' + (Number(d.type) === Number(k) ? 'selected' : '') + '>' + PAY_TYPE_TEXT[k] + '</option>'; }).join('') + '</select></div>'
    + '<div class="form-field"><label>用途<span class="req">*</span></label><select class="select" data-channel-field="usage">' + Object.keys(PAY_USAGE_TEXT).map(function (k) { return '<option value="' + k + '" ' + (Number(d.usage) === Number(k) ? 'selected' : '') + '>' + PAY_USAGE_TEXT[k] + '</option>'; }).join('') + '</select></div>'
    + '<div class="form-field"><label>归属机构<span class="req">*</span></label><select class="select" data-channel-field="orgId">' + ORGS.map(function (o) { return '<option value="' + o.id + '" ' + (Number(d.orgId) === o.id ? 'selected' : '') + '>' + esc(o.name) + '</option>'; }).join('') + '</select></div>'
    + '<div class="form-field"><label>账户名称</label><input class="input" data-channel-field="accountName" value="' + esc(d.accountName) + '" placeholder="户名 / 账户名称"></div>'
    + '<div class="form-field"><label>状态</label><select class="select" data-channel-field="status"><option value="1" ' + (Number(d.status) === 1 ? 'selected' : '') + '>启用</option><option value="0" ' + (Number(d.status) === 0 ? 'selected' : '') + '>停用</option></select></div>'
    + '<div class="form-field"><label>开户银行' + (Number(d.type) === 3 ? '<span class="req">*</span>' : '') + '</label><input class="input" data-channel-field="bankName" value="' + esc(d.bankName) + '" placeholder="银行卡必填"></div>'
    + '<div class="form-field"><label>账号 / 收款码' + (Number(d.type) === 3 ? '<span class="req">*</span>' : '') + '</label><input class="input" data-channel-field="accountNo" value="' + esc(d.accountNo) + '" placeholder="银行卡必填"></div>'
    + '<div class="form-field span-2"><label>备注</label><input class="input" data-channel-field="remark" value="' + esc(d.remark) + '" placeholder="选填，仅配置说明，不进账单摘要"></div>'
    + '</div>' + (m.error ? '<div class="form-error mt-8">' + esc(m.error) + '</div>' : '') + '</div>'
    + '<div class="modal-foot"><div class="foot-left"><span class="text-muted">银行卡：开户行/账号必填；名称同机构内不可重复</span></div><div class="foot-right"><button class="btn btn-default" data-action="close-modal">取消</button><button class="btn btn-primary" data-action="submit-pay-channel">' + (isEdit ? '保存修改' : '确认新增') + '</button></div></div>'
    + '</div></div>';
}

function submitPayChannel() {
  const m = state.modal;
  const d = m.data;
  const name = (d.name || '').trim();
  if (!name) { m.error = '请填写收支名称。'; renderModalRoot(); return; }
  if (!d.orgId) { m.error = '请选择归属机构。'; renderModalRoot(); return; }
  const dup = state.payChannels.find(function (p) {
    return p.id !== m.id && p.orgId === Number(d.orgId) && p.name === name && p.deleted !== 1;
  });
  if (dup) { m.error = '同机构内已存在同名收支方式。'; renderModalRoot(); return; }
  if (Number(d.type) === 3 && (!String(d.bankName || '').trim() || !String(d.accountNo || '').trim())) {
    m.error = '银行卡方式必须填写开户银行和账号。'; renderModalRoot(); return;
  }
  const payload = {
    name: name, type: Number(d.type), usage: Number(d.usage), accountName: (d.accountName || '').trim(),
    bankName: (d.bankName || '').trim(), accountNo: (d.accountNo || '').trim(),
    orgId: Number(d.orgId), status: Number(d.status), remark: (d.remark || '').trim()
  };
  if (m.mode === 'edit') {
    const target = state.payChannels.find(function (p) { return p.id === m.id; });
    Object.assign(target, payload);
    toast('已保存「' + payload.name + '」的修改。', 'success');
  } else {
    const maxId = state.payChannels.reduce(function (mx, p) { return Math.max(mx, p.id); }, 0);
    state.payChannels.push(Object.assign({ id: maxId + 1, deleted: 0 }, payload));
    toast('已新增收支方式「' + payload.name + '」。', 'success');
  }
  state.modal = null;
  render();
}

function openToggleChannel(id) {
  const p = state.payChannels.find(function (x) { return x.id === Number(id); });
  if (!p) return;
  state.modal = { type: 'toggle-channel', id: p.id };
  renderModalRoot();
}

function renderToggleChannelModal() {
  const m = state.modal;
  const p = state.payChannels.find(function (x) { return x.id === m.id; });
  if (!p) return '';
  const disabling = p.status === 1;
  return '<div class="modal-mask"><div class="modal modal-sm"><div class="modal-head"><div><h3>' + (disabling ? '停用收支方式' : '启用收支方式') + '</h3><p>' + (disabling ? '停用后新核销/对账账单不可再选择该账户，历史账单快照不受影响。' : '启用后可在发起核销/对账时选择该账户。') + '</p></div><button class="modal-close" data-action="close-modal">×</button></div>'
    + '<div class="modal-body"><div class="notice ' + (disabling ? 'warn' : '') + '"><strong>' + esc(p.name) + '</strong> · ' + esc(PAY_TYPE_TEXT[p.type]) + ' · ' + esc(orgName(p.orgId)) + (p.accountNo ? ' · ' + esc(p.accountNo) : '') + '</div><div class="text-muted" style="font-size:12px;line-height:1.7">' + (disabling ? '停用不会删除历史账单中的账户快照。' : '请确认账户信息仍然有效。') + '</div></div>'
    + '<div class="modal-foot"><div></div><div class="foot-right"><button class="btn btn-default" data-action="close-modal">取消</button><button class="btn ' + (disabling ? 'btn-danger' : 'btn-primary') + '" data-action="submit-toggle-channel">' + (disabling ? '确认停用' : '确认启用') + '</button></div></div></div></div>';
}

function submitToggleChannel() {
  const m = state.modal;
  const p = state.payChannels.find(function (x) { return x.id === m.id; });
  if (!p) return;
  p.status = p.status === 1 ? 0 : 1;
  state.modal = null;
  render();
  toast((p.status === 1 ? '已启用' : '已停用') + '「' + p.name + '」。', p.status === 1 ? 'success' : 'warn');
}
