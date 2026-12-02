/* 核销管理：Tab、列表、筛选、发起核销弹窗 */
const VERIFY_TABS = {
  ALL: { label: '全部', group: 'income', entity: 'waybill', codes: ['INC01', 'INC02', 'INC03', 'INC04', 'FEE0024', 'FEE0025'], signs: { FEE0024: -1, FEE0025: -1 }, businessType: 1, direction: 1, billType: 1 },
  PREPAID: { label: '现付', group: 'income', entity: 'waybill', codes: ['INC01'], businessType: 1, direction: 1, billType: 1 },
  COLLECT: { label: '到付', group: 'income', entity: 'waybill', codes: ['INC02'], businessType: 1, direction: 1, billType: 1 },
  RETURN: { label: '回付', group: 'income', entity: 'waybill', codes: ['INC03'], businessType: 1, direction: 1, billType: 1 },
  MONTHLY: { label: '月结', group: 'income', entity: 'waybill', codes: ['INC04'], businessType: 1, direction: 1, billType: 1 },
  REBATE: { label: '返款', group: 'expense', entity: 'waybill', codes: ['FEE0024', 'FEE0025'], businessType: 2, direction: 2, billType: 1 },
  TRANSPORT: { label: '运输费', group: 'expense', entity: 'trip', codes: ['FEE0010', 'FEE0011', 'FEE0013'], businessType: 3, direction: 2, billType: 2 },
  LANDING: { label: '落货费', group: 'expense', entity: 'dest', codes: ['FEE0012', 'FEE0019', 'FEE0020'], businessType: 4, direction: 2, billType: 2 },
  TRANSFER: { label: '外转费', group: 'expense', entity: 'waybill', codes: ['FEE0023', 'FEE0027'], businessType: 5, direction: 2, billType: 1 },
  DISPATCH: { label: '派送费', group: 'expense', entity: 'waybill', codes: ['FEE0022', 'FEE0026'], businessType: 6, direction: 2, billType: 1 },
  COD: { label: '代收款', group: 'cod', entity: 'waybill', codes: ['FEE0029'], businessType: 7, direction: 1, billType: 1 }
};

const VERIFY_GROUPS = [
  { label: '收入', keys: ['ALL', 'PREPAID', 'COLLECT', 'RETURN', 'MONTHLY'] },
  { label: '支出', keys: ['REBATE', 'TRANSPORT', 'LANDING', 'TRANSFER', 'DISPATCH'] },
  { label: '代收代付', keys: ['COD'] }
];

function currentTab() { return VERIFY_TABS[state.verifyTab] || VERIFY_TABS.ALL; }

function makeRow(entity, data, cfg) {
  let items = [];
  let key, no, customer, status, arriveTime, cargo, qty, weight, volume, sub, orgId;
  if (entity === 'waybill') {
    key = 'wb:' + data.id;
    no = data.no; customer = data.customer; status = data.status; arriveTime = data.arriveTime;
    cargo = data.cargo; qty = data.qty; weight = data.weight; volume = data.volume; sub = data.route; orgId = data.orgId;
    items = cfg.codes.map(function (code) {
      const fee = FEE_INDEX['wb:' + data.id + ':' + code];
      return fee ? Object.assign({}, fee, { sign: cfg.signs && cfg.signs[code] === -1 ? -1 : 1 }) : null;
    }).filter(Boolean);
  } else if (entity === 'trip') {
    key = 'trip:' + data.id;
    no = data.no; customer = data.name; status = data.status; arriveTime = data.departTime;
    cargo = '干线运输'; qty = 0; weight = 0; volume = 0; sub = data.driver + ' · ' + data.plate; orgId = data.orgId;
    items = cfg.codes.map(function (code) {
      const fee = FEE_INDEX['trip:' + data.id + ':' + code];
      return fee ? Object.assign({}, fee, { sign: 1 }) : null;
    }).filter(Boolean);
  } else {
    key = 'dest:' + data.tripId + ':' + data.id;
    no = data.tripNo; customer = data.destName; status = data.status; arriveTime = data.arriveTime;
    cargo = '落货'; qty = 0; weight = 0; volume = 0;
    sub = data.subNo + ' · ' + data.destName; orgId = data.orgId;
    items = cfg.codes.map(function (code) {
      const fee = FEE_INDEX['dest:' + data.tripId + ':' + data.id + ':' + code];
      return fee ? Object.assign({}, fee, { sign: 1 }) : null;
    }).filter(Boolean);
  }
  const agg = aggregate(items);
  const st = verifyStatusOf(items);
  return {
    key: key, entity: entity, no: no, customer: customer, status: status, arriveTime: arriveTime,
    cargo: cargo, qty: qty, weight: weight, volume: volume, sub: sub, orgId: orgId,
    items: items, amount: agg.amount, verified: agg.verified, pending: agg.pending, remaining: agg.remaining,
    rawAmount: agg.rawAmount, statusInfo: st, selectable: agg.remaining > 0.0001 && agg.rawAmount > 0
  };
}

function getAllRows(tabKey) {
  const cfg = VERIFY_TABS[tabKey];
  if (!cfg) return [];
  let rows = [];
  if (cfg.entity === 'waybill') {
    rows = M.WAYBILLS.filter(function (w) { return w.orgId === state.orgId; }).map(function (w) { return makeRow('waybill', w, cfg); });
  } else if (cfg.entity === 'trip') {
    rows = M.TRIPS.filter(function (t) { return t.orgId === state.orgId; }).map(function (t) { return makeRow('trip', t, cfg); });
  } else {
    M.TRIPS.filter(function (t) { return t.orgId === state.orgId; }).forEach(function (t) {
      t.dests.forEach(function (d) {
        rows.push(makeRow('dest', Object.assign({ tripId: t.id, tripNo: t.no }, d), cfg));
      });
    });
  }
  return rows.filter(function (r) {
    if (r.rawAmount <= 0) return false;
    if (state.filters.keyword) {
      const kw = state.filters.keyword.toLowerCase();
      const text = (r.no + ' ' + r.customer + ' ' + (r.sub || '') + ' ' + (r.cargo || '')).toLowerCase();
      if (text.indexOf(kw) < 0) return false;
    }
    if (state.filters.status && r.statusInfo.label !== state.filters.status) return false;
    if (state.filters.dateFrom && r.arriveTime.slice(0, 10) < state.filters.dateFrom) return false;
    if (state.filters.dateTo && r.arriveTime.slice(0, 10) > state.filters.dateTo) return false;
    return true;
  });
}

function feeHeader(code) {
  return FEE_NAMES[code] || code;
}

function buildVerifyColumns(cfg, baseRows) {
  const isWaybill = cfg.entity === 'waybill';
  const isTrip = cfg.entity === 'trip';
  const cols = [
    { col: 'no', label: isWaybill ? '运单号' : isTrip ? '车次号' : '车次 / 子车次', type: 'text', filter: true, get: function (r) { return r.no + ' ' + (r.sub || ''); } },
    { col: 'customer', label: isWaybill ? '客户' : isTrip ? '车次名称' : '目的网点', type: 'text', filter: true, get: function (r) { return r.customer; } },
    { col: 'docStatus', label: isWaybill ? '单据状态' : '状态', type: 'select', filter: true, get: function (r) { return r.status; } },
    isWaybill
      ? { col: 'arrive', label: '到车时间', type: 'text', filter: false, get: function (r) { return r.arriveTime; } }
      : { col: 'org', label: '归属机构', type: 'select', filter: true, get: function (r) { return orgName(r.orgId); } },
    { col: 'verifyStatus', label: '核销状态', type: 'select', filter: true, get: function (r) { return r.statusInfo.label; } },
    { col: 'amount', label: '核销金额', type: 'range', filter: true, align: 'num', get: function (r) { return r.amount; } },
    { col: 'remaining', label: '未核金额', type: 'range', filter: true, align: 'num', get: function (r) { return r.remaining; } },
    { col: 'pending', label: '核销中金额', type: 'range', filter: true, align: 'num', get: function (r) { return r.pending; } },
    { col: 'verified', label: '已核金额', type: 'range', filter: true, align: 'num', get: function (r) { return r.verified; } }
  ];
  cfg.codes.forEach(function (code) {
    cols.push({
      col: 'fee:' + code, label: feeHeader(code), type: 'range', filter: true, align: 'num',
      get: function (r) {
        const item = r.items.filter(function (x) { return x.code === code; })[0];
        return item ? num(item.amount) : 0;
      }
    });
  });
  cols.forEach(function (c) { if (c.type === 'select') c.options = uniqueOptions(baseRows, c.get); });
  return cols;
}

function renderVerification() {
  const cfg = currentTab();
  const tableKey = tableKeyOf('verification', state.verifyTab);
  const baseRows = getAllRows(state.verifyTab);
  const cols = buildVerifyColumns(cfg, baseRows);
  const rows = applyTableView(baseRows, tableKey, cols);
  const selectable = rows.filter(function (r) { return r.selectable; });
  const selectedRows = rows.filter(function (r) { return state.selected.has(r.key); });
  const totalAmount = rows.reduce(function (s, r) { return s + r.amount; }, 0);
  const totalRemaining = rows.reduce(function (s, r) { return s + Math.max(0, r.remaining); }, 0);
  const totalPending = rows.reduce(function (s, r) { return s + r.pending; }, 0);
  const allChecked = selectable.length > 0 && selectable.every(function (r) { return state.selected.has(r.key); });

  const tabsHtml = VERIFY_GROUPS.map(function (g) {
    return '<div class="tab-group"><span class="group-label">' + g.label + '</span>' + g.keys.map(function (key) {
      const c = VERIFY_TABS[key];
      const count = getAllRows(key).filter(function (r) { return r.selectable; }).length;
      return '<button class="tab ' + (state.verifyTab === key ? 'active' : '') + '" data-tab="' + key + '">' + c.label + '<span class="count">' + count + '</span></button>';
    }).join('') + '</div>';
  }).join('');

  const noticeText = state.verifyTab === 'TRANSPORT'
    ? '<strong>按车次核销：</strong>现付运输费、回付运输费、现付油卡费均为车次级费用；到站运输费已移到落货费 Tab，按子车次核销。'
    : state.verifyTab === 'LANDING'
      ? '<strong>按子车次核销：</strong>到站运输费、到站卸车费、到站其他费均落到具体目的网点；同一车次不同子车次可分别核销。'
      : state.verifyTab === 'ALL'
        ? '<strong>净额口径：</strong>核销金额 = 现付 + 到付 + 回付 + 月结 − 现返 − 欠返；返款明细按减项计入账单，净额为负时禁止提交。'
        : '<strong>收入按支付方式拆分：</strong>同一运单多笔付时，现付/到付/回付/月结可分别核销；与返款 Tab 共用同一费用余额。';

  const head = '<th style="width:36px"><input class="check" type="checkbox" data-check-all ' + (allChecked ? 'checked' : '') + '></th>'
    + cols.map(function (c) { return thCell(tableKey, c.col, c.label, c); }).join('')
    + '<th class="action-col">操作</th>';

  const body = rows.length ? rows.map(function (r) {
    const checked = state.selected.has(r.key);
    const checkbox = '<input class="check" type="checkbox" data-row-check="' + r.key + '" ' + (checked ? 'checked' : '') + ' ' + (r.selectable ? '' : 'disabled') + ' title="' + (r.selectable ? '选择该行' : '该行已无未核金额') + '">';
    const feeCells = cfg.codes.map(function (code) {
      const item = r.items.find(function (x) { return x.code === code; });
      const v = item ? item.amount : 0;
      return '<td class="num fee-col">' + (v ? fmt(v) : '<span class="muted">—</span>') + '</td>';
    }).join('');
    const action = '<button class="btn btn-text" data-action="start-one" data-row-key="' + r.key + '" ' + (r.selectable ? '' : 'disabled') + '>发起</button>';
    if (cfg.entity === 'waybill') {
      return '<tr class="' + (checked ? 'is-selected' : '') + '">' + '<td>' + checkbox + '</td>'
        + '<td><div class="col-no">' + esc(r.no) + '</div><div class="col-sub">' + esc(r.sub) + '</div></td>'
        + '<td>' + esc(r.customer) + '</td><td>' + esc(r.status) + '</td><td>' + esc(r.arriveTime) + '</td>'
        + '<td>' + badge(r.statusInfo.label, r.statusInfo.cls) + '</td>'
        + '<td class="num num-strong">' + fmt(r.amount) + '</td>'
        + '<td class="num ' + (r.remaining > 0 ? '' : 'text-muted') + '">' + fmt(r.remaining) + '</td>'
        + '<td class="num">' + fmt(r.pending) + '</td><td class="num">' + fmt(r.verified) + '</td>'
        + feeCells + '<td class="action-col">' + action + '</td></tr>';
    }
    if (cfg.entity === 'trip') {
      return '<tr class="' + (checked ? 'is-selected' : '') + '">' + '<td>' + checkbox + '</td>'
        + '<td><div class="col-no">' + esc(r.no) + '</div><div class="col-sub">' + esc(r.sub) + '</div></td>'
        + '<td>' + esc(r.customer) + '</td><td>' + esc(r.status) + '</td><td>' + esc(orgName(r.orgId)) + '</td>'
        + '<td>' + badge(r.statusInfo.label, r.statusInfo.cls) + '</td>'
        + '<td class="num num-strong">' + fmt(r.amount) + '</td>'
        + '<td class="num ' + (r.remaining > 0 ? '' : 'text-muted') + '">' + fmt(r.remaining) + '</td>'
        + '<td class="num">' + fmt(r.pending) + '</td><td class="num">' + fmt(r.verified) + '</td>'
        + feeCells + '<td class="action-col">' + action + '</td></tr>';
    }
    return '<tr class="' + (checked ? 'is-selected' : '') + '">' + '<td>' + checkbox + '</td>'
      + '<td><div class="col-no">' + esc(r.no) + '</div><div class="col-sub">' + esc(r.sub) + '</div></td>'
      + '<td>' + esc(r.customer) + '</td><td>' + esc(r.status) + '</td><td>' + esc(orgName(r.orgId)) + '</td>'
      + '<td>' + badge(r.statusInfo.label, r.statusInfo.cls) + '</td>'
      + '<td class="num num-strong">' + fmt(r.amount) + '</td>'
      + '<td class="num ' + (r.remaining > 0 ? '' : 'text-muted') + '">' + fmt(r.remaining) + '</td>'
      + '<td class="num">' + fmt(r.pending) + '</td><td class="num">' + fmt(r.verified) + '</td>'
      + feeCells + '<td class="action-col">' + action + '</td></tr>';
  }).join('') : '<tr><td colspan="' + (11 + cfg.codes.length) + '"><div class="empty"><strong>没有符合条件的记录</strong><span>调整筛选条件，或切换机构后再试。</span></div></td></tr>';

  return ''
    + '<div class="page-head"><div><h1 class="page-title">核销管理</h1><p class="page-sub">按费用明细发起核销，审核后进入账单中心结算；核销只改变核销进度，不修改运单/车次费用金额。</p></div>'
    + '<div class="page-actions"><button class="btn btn-ghost" data-action="export">导出</button><button class="btn btn-default" data-action="columns">列设置</button>'
    + '<button class="btn btn-primary" data-action="start-verify" ' + (selectedRows.length ? '' : 'disabled') + '>发起核销' + (selectedRows.length ? '（' + selectedRows.length + '）' : '') + '</button></div></div>'
    + '<div class="tab-shell"><div class="tab-groups">' + tabsHtml + '</div></div>'
    + '<div class="filter-card"><div class="filter-grid">'
    + '<div class="field"><label>单号 / 客户 / 车次</label><input class="input" id="f-keyword" placeholder="输入运单号、客户或车次号" value="' + esc(state.filters.keyword) + '"></div>'
    + '<div class="field"><label>核销状态</label><select class="select" id="f-status"><option value="">全部状态</option>' + ['未核销', '核销中', '部分核销', '已核销', '无需核销'].map(function (s) { return '<option ' + (state.filters.status === s ? 'selected' : '') + '>' + s + '</option>'; }).join('') + '</select></div>'
    + '<div class="field"><label>到车日期从</label><input class="input" type="date" id="f-from" value="' + esc(state.filters.dateFrom) + '"></div>'
    + '<div class="field"><label>到车日期至</label><input class="input" type="date" id="f-to" value="' + esc(state.filters.dateTo) + '"></div>'
    + '<div class="filter-actions"><button class="btn btn-default" data-action="reset-filters">重置</button><button class="btn btn-primary" data-action="query">查询</button></div>'
    + '</div></div>'
    + '<div class="summary-strip"><div class="metric"><span>当前 Tab</span><strong>' + esc(cfg.label) + '</strong></div>'
    + '<div class="metric"><span>可核行数</span><strong class="blue">' + selectable.length + '</strong></div>'
    + '<div class="metric"><span>核销金额合计</span><strong>' + money(totalAmount) + '</strong></div>'
    + '<div class="metric"><span>未核金额合计</span><strong class="orange">' + money(totalRemaining) + '</strong></div>'
    + '<div class="metric"><span>核销中金额合计</span><strong class="green">' + money(totalPending) + '</strong></div>'
    + '<span class="summary-note">已选 ' + selectedRows.length + ' 行 · 当前机构：' + esc(orgName(state.orgId)) + '</span></div>'
    + '<div class="notice">' + noticeText + '</div>'
    + '<div class="table-card"><div class="table-toolbar"><div class="left"><span>共 <strong>' + rows.length + '</strong> 条</span><span class="text-muted">勾选多行可合并为一张账单批量核销</span></div><div class="right">'
    + (selectedRows.length ? '<span class="batch-hint">已选 <strong>' + selectedRows.length + '</strong> 单 / 可核 ' + money(selectedRows.reduce(function (s, r) { return s + r.remaining; }, 0)) + '</span><button class="btn btn-sm btn-primary" data-action="start-verify">批量发起核销</button>' : '<button class="btn btn-sm btn-ghost" data-action="query">刷新</button>')
    + '</div></div>'
    + '<div class="table-scroll"><table class="data-table" data-table-key="' + tableKey + '"><thead><tr>' + head + '</tr></thead><tbody>' + body + '</tbody>'
    + '<tfoot><tr><td></td><td colspan="5">合计</td><td class="num">' + fmt(totalAmount) + '</td><td class="num">' + fmt(totalRemaining) + '</td><td class="num">' + fmt(totalPending) + '</td><td class="num">—</td>' + cfg.codes.map(function () { return '<td class="num">—</td>'; }).join('') + '<td></td></tr></tfoot></table></div>'
    + '<div class="table-footer"><span>已选 ' + selectedRows.length + ' 行 · 金额 ' + money(selectedRows.reduce(function (s, r) { return s + r.remaining; }, 0)) + '</span><div class="pager"><button disabled>‹</button><button class="active">1</button><button disabled>›</button></div></div></div>';
}

function selectedRowsForTab() {
  return getAllRows(state.verifyTab).filter(function (r) { return state.selected.has(r.key); });
}

function openStartModal(keys) {
  const cfg = currentTab();
  let rows;
  if (keys && keys.length) {
    const all = getAllRows(state.verifyTab);
    rows = all.filter(function (r) { return keys.indexOf(r.key) >= 0; });
  } else {
    rows = selectedRowsForTab();
  }
  if (!rows.length) { toast('请先勾选要核销的单据', 'warn'); return; }
  if (rows.length > 100) { toast('单次批量核销最多 100 张单据，请缩小勾选范围。', 'warn'); return; }
  const items = [];
  rows.forEach(function (r) {
    r.items.forEach(function (fee) {
      const remain = feeRemaining(fee);
      if (num(fee.amount) <= 0) return;
      items.push({
        feeKey: fee.key, rowKey: r.key, feeCode: fee.code, feeName: fee.name, sign: fee.sign === -1 ? -1 : 1,
        feeAmount: num(fee.amount), verified: num(fee.verified), pending: num(fee.pending),
        remaining: remain, sourceNo: fee.sourceNo, customer: fee.customer,
        checked: remain > 0, actual: remain
      });
    });
  });
  if (!items.length) { toast('当前选中行没有可核销费用', 'warn'); return; }
  const channels = state.payChannels.filter(function (p) {
    return p.orgId === state.orgId && p.status === 1 && (p.usage === 3 || p.usage === cfg.direction);
  });
  state.modal = {
    type: 'start', tabKey: state.verifyTab, rows: rows, items: items,
    payChannelId: channels.length ? channels[0].id : '',
    counterparty: rows[0].customer || '', phone: '', agent: '家伟',
    summary: cfg.label + '核销 · ' + rows.length + ' 单',
    direction: cfg.direction, error: ''
  };
  renderModalRoot();
}

function rowTotalOf(rowKey) {
  const m = state.modal;
  if (!m || !m.items) return 0;
  return m.items.reduce(function (s, it) {
    return s + ((it.rowKey === rowKey && it.checked) ? num(it.actual) * it.sign : 0);
  }, 0);
}

function renderStartModal() {
  const m = state.modal;
  const cfg = VERIFY_TABS[m.tabKey] || currentTab();
  const role = DIRECTION_ROLE[m.direction] || '付款人';
  const channels = state.payChannels.filter(function (p) {
    return p.orgId === state.orgId && p.status === 1 && (p.usage === 3 || p.usage === cfg.direction);
  });
  const channel = payChannelById(m.payChannelId);
  const picked = m.items.filter(function (it) { return it.checked; }).length;
  const total = m.items.reduce(function (s, it) { return s + (it.checked ? num(it.actual) * it.sign : 0); }, 0);

  const headCells = '<th>单据 / 客户</th>' + cfg.codes.map(function (code) {
    return '<th class="fee-head">' + esc(feeHeader(code)) + '</th>';
  }).join('') + '<th class="num" style="width:112px">本单小计</th>';

  const pivotBody = m.rows.map(function (r, ri) {
    const cells = cfg.codes.map(function (code) {
      const idx = m.items.findIndex(function (it) { return it.rowKey === r.key && it.feeCode === code; });
      if (idx < 0) return '<td class="fee-cell is-empty">—</td>';
      const it = m.items[idx];
      const disabled = it.remaining <= 0;
      return '<td class="fee-cell' + (it.checked ? ' is-picked' : '') + '" data-row-key="' + esc(r.key) + '" data-fee-code="' + esc(code) + '">'
        + '<div class="fee-pick"><input class="check" type="checkbox" data-item-check="' + idx + '" ' + (it.checked ? 'checked' : '') + ' ' + (disabled ? 'disabled' : '') + ' title="' + esc(it.feeName) + '">'
        + '<input class="amount amount-sm" type="number" min="0" max="' + it.remaining + '" step="0.01" data-item-amount="' + idx + '" value="' + num(it.actual).toFixed(2) + '" ' + (it.checked && !disabled ? '' : 'disabled') + ' title="费用 ' + fmt(it.feeAmount) + ' / 已核 ' + fmt(it.verified) + ' / 核销中 ' + fmt(it.pending) + '"></div>'
        + '<div class="fee-cap">可核 ' + fmt(it.remaining) + '</div></td>';
    }).join('');
    return '<tr><td><div class="col-no">' + esc(r.no) + '</div><div class="col-sub">' + esc(r.customer) + (r.sub ? ' · ' + esc(r.sub) : '') + '</div></td>'
      + cells + '<td class="num row-total" data-row-total="' + ri + '">' + fmt(rowTotalOf(r.key)) + '</td></tr>';
  }).join('');
  const channelInfo = channel
    ? '<strong>' + esc(channel.name) + '</strong> · ' + esc(PAY_TYPE_TEXT[channel.type]) + ' · 户名 ' + esc(channel.accountName) + (channel.bankName ? ' · ' + esc(channel.bankName) : '') + (channel.accountNo ? ' · ' + esc(channel.accountNo) : '')
    : '<span class="text-danger">当前机构暂无匹配的收支方式，请先到「收支方式」新增或启用。</span>';

  return '<div class="modal-mask"><div class="modal modal-xl"><div class="modal-head"><div><h3>发起核销</h3><p>' + esc(cfg.label) + ' · 共 ' + m.rows.length + ' 张单据 · 已选 <span id="modal-picked">' + picked + '</span> 条费用明细 · 账单类型：' + esc(BILL_TYPE_TEXT[cfg.billType]) + '</p></div><button class="modal-close" data-action="close-modal">×</button></div>'
    + '<div class="modal-body">'
    + '<div class="form-grid">'
    + '<div class="form-field"><label>' + role + '<span class="req">*</span></label><input class="input" data-modal-field="counterparty" value="' + esc(m.counterparty) + '" placeholder="请输入' + role + '名称"></div>'
    + '<div class="form-field"><label>联系电话</label><input class="input" data-modal-field="phone" value="' + esc(m.phone) + '" placeholder="选填"></div>'
    + '<div class="form-field"><label>经办人</label><input class="input" data-modal-field="agent" value="' + esc(m.agent) + '"></div>'
    + '<div class="form-field span-2"><label>摘要<span class="req">*</span></label><input class="input" data-modal-field="summary" maxlength="200" value="' + esc(m.summary) + '" placeholder="例如：12月2日现付运费核销"></div>'
    + '<div class="form-field"><label>收支方式<span class="req">*</span></label><select class="select" data-modal-field="payChannelId"><option value="">请选择收支方式</option>' + channels.map(function (p) {
      return '<option value="' + p.id + '" ' + (Number(m.payChannelId) === p.id ? 'selected' : '') + '>' + esc(p.name) + '（' + esc(PAY_TYPE_TEXT[p.type]) + '）</option>';
    }).join('') + '</select></div>'
    + '</div>'
    + '<div class="inline-account" id="pay-account-info">' + channelInfo + '</div>'
    + '<div class="section-title"><h4>核销明细（一行一单，勾选费用项）</h4><span>每张单据一行；每个费用项独立勾选，未勾选费用项保持未核状态</span></div>'
    + '<div class="items-wrap"><table class="items-table"><thead><tr>' + headCells + '</tr></thead><tbody>' + pivotBody + '</tbody></table></div>'
    + (m.rows.length > 1
      ? '<div class="notice mt-12"><strong>批量核销：</strong>一张账单承载 ' + m.rows.length + ' 张单据、<span id="modal-picked-2">' + picked + '</span> 条明细；同一账单只能使用一个收支方式，跨机构不可混选；未勾选项不生成账单明细、不占用费用余额。</div>'
      : '')
    + '<div class="notice mt-12" id="modal-error" style="' + (m.error ? '' : 'display:none') + '">' + esc(m.error) + '</div>'
    + '</div>'
    + '<div class="modal-foot"><div class="foot-left"><div class="total-box"><span>本次核销合计</span><strong id="modal-total" class="' + (total < 0 ? 'negative' : '') + '">' + money(total) + '</strong></div><div class="hint" style="margin-top:4px">未勾选费用项保持未核；负净额禁止提交；净额为 0 时按无需收付处理。</div></div>'
    + '<div class="foot-right"><button class="btn btn-default" data-action="close-modal">取消</button><button class="btn btn-primary" data-action="submit-verify" id="modal-submit" ' + (total < 0 || (total > 0 && !m.payChannelId) ? 'disabled' : '') + '>确认发起核销</button></div></div>'
    + '</div></div>';
}

function refreshModalTotals() {
  const m = state.modal;
  if (!m || m.type !== 'start') return;
  const total = m.items.reduce(function (s, it) { return s + (it.checked ? num(it.actual) * it.sign : 0); }, 0);
  const totalEl = document.getElementById('modal-total');
  if (totalEl) {
    totalEl.textContent = money(total);
    totalEl.classList.toggle('negative', total < 0);
  }
  const picked = m.items.filter(function (it) { return it.checked; }).length;
  const pickedEl = document.getElementById('modal-picked');
  if (pickedEl) pickedEl.textContent = picked;
  const picked2 = document.getElementById('modal-picked-2');
  if (picked2) picked2.textContent = picked;
  document.querySelectorAll('#modal-root [data-row-total]').forEach(function (el) {
    const row = m.rows[Number(el.getAttribute('data-row-total'))];
    if (row) el.textContent = fmt(rowTotalOf(row.key));
  });
  document.querySelectorAll('#modal-root .fee-cell').forEach(function (td) {
    const cb = td.querySelector('[data-item-check]');
    if (cb) td.classList.toggle('is-picked', cb.checked);
  });
  const channel = payChannelById(m.payChannelId);
  const info = document.getElementById('pay-account-info');
  if (info) {
    if (channel) {
      info.innerHTML = '<strong>' + esc(channel.name) + '</strong> · ' + esc(PAY_TYPE_TEXT[channel.type]) + ' · 户名 ' + esc(channel.accountName) + (channel.bankName ? ' · ' + esc(channel.bankName) : '') + (channel.accountNo ? ' · ' + esc(channel.accountNo) : '');
    } else {
      info.innerHTML = '<span class="text-danger">当前机构暂无匹配的收支方式，请先到「收支方式」新增或启用。</span>';
    }
  }
  const submit = document.getElementById('modal-submit');
  if (submit) submit.disabled = total < 0 || (total > 0 && !m.payChannelId);
  const err = document.getElementById('modal-error');
  if (err && m.error) {
    err.style.display = '';
    err.textContent = m.error;
  }
}

function submitStartVerification() {
  const m = state.modal;
  if (!m || m.type !== 'start') return;
  const chosen = m.items.filter(function (it) { return it.checked && num(it.actual) > 0; });
  const total = chosen.reduce(function (s, it) { return s + num(it.actual) * it.sign; }, 0);
  if (!chosen.length) { m.error = '请至少勾选一个费用项并填写核销金额；全部不勾选无法生成账单。'; renderModalRoot(); return; }
  if (total < 0) { m.error = '核销明细净额不能为负，请调整返款/欠返金额。'; renderModalRoot(); return; }
  if (total > 0 && !m.payChannelId) { m.error = '请选择收支方式。'; renderModalRoot(); return; }
  if (!m.counterparty.trim()) { m.error = '请填写对手方名称。'; renderModalRoot(); return; }
  if (!m.summary.trim()) { m.error = '请填写摘要。'; renderModalRoot(); return; }
  for (let i = 0; i < chosen.length; i++) {
    if (num(chosen[i].actual) > num(chosen[i].remaining) + 0.0001) {
      m.error = '单据 ' + chosen[i].sourceNo + ' 的「' + chosen[i].feeName + '」核销金额不能超过可核金额 ' + fmt(chosen[i].remaining) + '。';
      renderModalRoot(); return;
    }
  }
  const cfg = VERIFY_TABS[m.tabKey];
  const channel = payChannelById(m.payChannelId);
  const bill = {
    id: Date.now(),
    billNo: nextBillNo(),
    orgId: state.orgId,
    billType: cfg.billType,
    businessType: cfg.businessType,
    direction: total === 0 ? 3 : cfg.direction,
    totalAmount: total,
    netAmount: total,
    grossReceivable: 0,
    grossPayable: 0,
    periodStart: '',
    periodEnd: '',
    counterparty: m.counterparty.trim(),
    counterpartyPhone: m.phone.trim(),
    agentName: m.agent.trim(),
    summary: m.summary.trim(),
    auditStatus: 0,
    settleStatus: 0,
    payChannelId: channel ? channel.id : null,
    payChannelName: channel ? channel.name : '',
    payChannelType: channel ? channel.type : null,
    accountName: channel ? channel.accountName : '',
    bankName: channel ? channel.bankName : '',
    accountNo: channel ? channel.accountNo : '',
    verifyBy: '家伟',
    verifyTime: nowStamp(),
    auditBy: '', auditTime: '', auditRemark: '',
    settleNo: '', settleBy: '', settleTime: '', settleRemark: '',
    deleted: 0,
    items: chosen.map(function (it) {
      return {
        feeKey: it.feeKey, feeCode: it.feeCode, feeName: it.feeName, sign: it.sign,
        actualAmount: num(it.actual), feeAmount: it.feeAmount, verifiedBefore: it.verified, pendingBefore: it.pending,
        sourceNo: it.sourceNo, customer: it.customer
      };
    }),
    oplogs: [{ action: 1, operator: '家伟', time: nowStamp(), remark: '发起核销，生成账单', amount: total }]
  };
  state.bills.unshift(bill);
  rebuildOccupancy();
  state.modal = null;
  state.selected.clear();
  render();
  toast('已生成账单 ' + bill.billNo + '，可在账单中心审核。', 'success');
}
