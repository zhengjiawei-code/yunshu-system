/* 核心状态、数据索引、通用渲染 */
const M = window.MOCK;
const ORGS = M.ORGS;
const FEE_NAMES = M.FEE_NAMES;
const FEE_INDEX = {};

const VIEW_META = {
  verification: { name: '核销管理', crumb: '财务中心 / 核销管理' },
  bills: { name: '账单中心', crumb: '财务中心 / 账单中心' },
  'pay-channels': { name: '收支方式', crumb: '财务中心 / 收支方式' }
};

const state = {
  view: 'verification',
  orgId: 1,
  verifyTab: 'ALL',
  billTab: 'audit',
  selected: new Set(),
  filters: { keyword: '', status: '', dateFrom: '', dateTo: '' },
  billFilters: { keyword: '', businessType: '', status: '', counterparty: '' },
  payOrgFilter: 'all',
  modal: null,
  drawer: null,
  sorts: {},
  colFilters: {},
  popover: null,
  billSeq: M.BILL_SEQ_START,
  settleSeq: M.SETTLE_SEQ_START,
  bills: JSON.parse(JSON.stringify(M.BILLS)),
  payChannels: JSON.parse(JSON.stringify(M.PAY_CHANNELS))
};

const AUDIT_TEXT = { 0: '待审核', 1: '已审核', 2: '已驳回' };
const AUDIT_CLASS = { 0: 'badge-warning', 1: 'badge-success', 2: 'badge-danger' };
const SETTLE_TEXT = { 0: '未结算', 1: '已结算' };
const SETTLE_CLASS = { 0: 'badge-muted', 1: 'badge-info' };
const BUSINESS_TEXT = {
  1: '运费', 2: '返款', 3: '运输费', 4: '落货费',
  5: '外转费', 6: '派送费', 7: '代收款', 8: '承运商往来', 9: '网点往来'
};
const BILL_TYPE_TEXT = { 1: '运单收付款', 2: '车次收付款', 3: '手工单据', 4: '承运商对账', 5: '网点对账' };
const DIRECTION_TEXT = { 1: '收款', 2: '付款', 3: '无需收付' };
const DIRECTION_ROLE = { 1: '付款人', 2: '收款人', 3: '往来单位' };
const PAY_TYPE_TEXT = { 1: '微信', 2: '支付宝', 3: '银行卡', 4: '其他', 5: '现金' };
const PAY_USAGE_TEXT = { 1: '仅收款', 2: '仅付款', 3: '收付款' };
const ACTION_TEXT = {
  1: '发起核销', 2: '审核通过', 3: '驳回', 4: '取消审核',
  5: '结算', 6: '取消结算', 7: '撤销'
};

function esc(v) {
  return String(v == null ? '' : v)
    .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
}
function fmt(n) {
  const v = Number(n || 0);
  return v.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}
function money(n) { return '¥ ' + fmt(n); }
function num(n) { return Number(n || 0); }
function uid(prefix) { return (prefix || 'id') + '_' + Date.now() + '_' + Math.floor(Math.random() * 1000); }
function orgName(id) {
  const o = ORGS.find(function (x) { return x.id === Number(id); });
  return o ? o.name : '—';
}
function payChannelById(id) {
  return state.payChannels.find(function (p) { return p.id === Number(id); }) || null;
}
function nowStamp() {
  const d = new Date();
  const p = function (x) { return String(x).padStart(2, '0'); };
  return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate()) + ' ' + p(d.getHours()) + ':' + p(d.getMinutes());
}
function todayCode() {
  const d = new Date();
  const p = function (x) { return String(x).padStart(2, '0'); };
  return '' + d.getFullYear() + p(d.getMonth() + 1) + p(d.getDate());
}
function nextBillNo() {
  state.billSeq += 1;
  return 'SOA' + todayCode() + String(state.billSeq).padStart(4, '0');
}
function nextSettleNo() {
  state.settleSeq += 1;
  return 'RAB' + todayCode() + String(state.settleSeq).padStart(4, '0');
}
function badge(text, cls) { return '<span class="badge ' + cls + '">' + esc(text) + '</span>'; }
function auditBadge(v) { return badge(AUDIT_TEXT[v] || '—', AUDIT_CLASS[v] || 'badge-muted'); }
function settleBadge(v) { return badge(SETTLE_TEXT[v] || '—', SETTLE_CLASS[v] || 'badge-muted'); }
function directionBadge(v) { return '<span class="tag ' + (v === 1 ? 'tag-blue' : v === 2 ? 'tag-amber' : '') + '">' + esc(DIRECTION_TEXT[v] || '—') + '</span>'; }

/* ---------- 列表通用能力：表头筛选、列排序、单元格复制 ---------- */
function tableKeyOf(view, tab) { return view + ':' + tab; }
function colFiltersOf(key) { return state.colFilters[key] || (state.colFilters[key] = {}); }
function colFilterVal(key, col) { return colFiltersOf(key)[col]; }
function isFilterEmpty(f) {
  if (f == null || f === '') return true;
  if (typeof f === 'object') return (f.min == null || f.min === '') && (f.max == null || f.max === '');
  return false;
}
function hasColFilter(key, col) { return !isFilterEmpty(colFilterVal(key, col)); }
function uniqueOptions(rows, get) {
  const seen = {}, out = [];
  rows.forEach(function (r) { const v = get(r); if (v == null || v === '') return; if (!seen[v]) { seen[v] = 1; out.push(v); } });
  return out;
}
function matchColFilter(value, f, col) {
  if (isFilterEmpty(f)) return true;
  if (col.type === 'range') {
    const n = Number(value) || 0;
    if (f.min != null && f.min !== '' && n < Number(f.min)) return false;
    if (f.max != null && f.max !== '' && n > Number(f.max)) return false;
    return true;
  }
  if (col.type === 'select') return String(value) === String(f);
  return String(value == null ? '' : value).toLowerCase().indexOf(String(f).toLowerCase()) >= 0;
}
function applyTableView(rows, key, cols) {
  const filters = colFiltersOf(key);
  let out = rows.filter(function (r) {
    return cols.every(function (c) {
      if (!c.filter) return true;
      return matchColFilter(c.get(r), filters[c.col], c);
    });
  });
  const sort = state.sorts[key];
  if (sort && sort.col) {
    const col = cols.filter(function (c) { return c.col === sort.col; })[0];
    if (col) {
      out = out.slice().sort(function (a, b) {
        const av = col.get(a), bv = col.get(b), dir = sort.dir || 1;
        if (typeof av === 'number' || typeof bv === 'number') return ((Number(av) || 0) - (Number(bv) || 0)) * dir;
        return String(av == null ? '' : av).localeCompare(String(bv == null ? '' : bv), 'zh-Hans-CN') * dir;
      });
    }
  }
  return out;
}
function thCell(key, col, label, opt) {
  opt = opt || {};
  const sort = state.sorts[key];
  const dir = sort && sort.col === col ? (sort.dir > 0 ? 'asc' : 'desc') : '';
  let inner = '<span class="th-text">' + esc(label) + '</span><i class="sort-ind">' + (dir === 'asc' ? '↑' : dir === 'desc' ? '↓' : '↕') + '</i>';
  if (opt.filter) inner += '<button class="th-filter' + (hasColFilter(key, col) ? ' is-active' : '') + '" data-filter-col="' + col + '" data-table-key="' + key + '" title="筛选 ' + esc(label) + '">▾</button>';
  if (state.popover && state.popover.key === key && state.popover.col === col) inner += filterPopoverHtml(key, col, opt);
  return '<th class="th-sort' + (opt.align === 'num' ? ' num' : '') + (dir ? ' is-sorted' : '') + '" data-table-key="' + key + '" data-sort-col="' + col + '">' + inner + '</th>';
}
function filterPopoverHtml(key, col, opt) {
  const f = colFilterVal(key, col);
  let body = '';
  if (opt.type === 'range') {
    const v = f || {};
    body = '<div class="pf-range"><input class="input" data-pf="min" type="number" placeholder="最小值" value="' + (v.min != null ? v.min : '') + '"><span>—</span><input class="input" data-pf="max" type="number" placeholder="最大值" value="' + (v.max != null ? v.max : '') + '"></div>';
  } else if (opt.type === 'select') {
    body = '<select class="select" data-pf="v"><option value="">全部</option>' + (opt.options || []).map(function (o) {
      return '<option value="' + esc(o) + '" ' + (String(f) === String(o) ? 'selected' : '') + '>' + esc(o) + '</option>';
    }).join('') + '</select>';
  } else {
    body = '<input class="input" data-pf="v" placeholder="包含关键字" value="' + esc(f || '') + '">';
  }
  return '<div class="th-pop" data-popover="1"><div class="th-pop-title">筛选：' + esc(opt.label || '') + '</div>' + body
    + '<div class="th-pop-foot"><button class="btn btn-sm btn-ghost" data-action="clear-col-filter" data-table-key="' + key + '" data-col="' + col + '">清除</button><button class="btn btn-sm btn-primary" data-action="apply-col-filter" data-table-key="' + key + '" data-col="' + col + '" data-filter-type="' + (opt.type || 'text') + '">应用</button></div></div>';
}
function copyToClipboard(text) {
  const done = function () { toast('已复制：' + text, 'success'); };
  try {
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(text).then(done, function () { legacyCopy(text, done); });
      return;
    }
  } catch (e) {}
  legacyCopy(text, done);
}
function legacyCopy(text, done) {
  try {
    const ta = document.createElement('textarea');
    ta.value = text; ta.style.position = 'fixed'; ta.style.opacity = '0';
    document.body.appendChild(ta); ta.select(); document.execCommand('copy'); ta.remove();
  } catch (e) {}
  done();
}
function enhanceTables() {
  document.querySelectorAll('#content table.data-table tbody tr').forEach(function (tr) {
    if (tr.querySelector('.empty')) return;
    Array.prototype.forEach.call(tr.children, function (td) {
      if (td.classList.contains('action-col')) return;
      if (td.querySelector('input,button,select')) return;
      const value = (td.textContent || '').replace(/\s+/g, ' ').trim();
      if (!value || value === '—') return;
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'cell-copy';
      btn.setAttribute('data-copy-cell', '1');
      btn.setAttribute('title', '复制');
      btn.dataset.value = value;
      btn.innerHTML = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><rect x="9" y="9" width="12" height="12" rx="2"/><path d="M5 15V5a2 2 0 0 1 2-2h10"/></svg>';
      td.classList.add('has-copy');
      td.appendChild(btn);
    });
  });
}

function buildFeeIndex() {
  Object.keys(FEE_INDEX).forEach(function (k) { delete FEE_INDEX[k]; });

  M.WAYBILLS.forEach(function (w) {
    Object.keys(w.fees).forEach(function (code) {
      const amount = num(w.fees[code]);
      if (amount <= 0) return;
      const key = 'wb:' + w.id + ':' + code;
      FEE_INDEX[key] = {
        key: key, entity: 'waybill', sourceId: w.id, parentId: w.id, code: code,
        name: FEE_NAMES[code] || code, category: M.FEE_CATEGORY[code] || 1, amount: amount,
        verified: 0, pending: 0, bills: [],
        sourceNo: w.no, customer: w.customer, orgId: w.orgId, sourceStatus: w.status,
        arriveTime: w.arriveTime, cargo: w.cargo, qty: w.qty, weight: w.weight, volume: w.volume
      };
    });
  });

  M.TRIPS.forEach(function (t) {
    Object.keys(t.fees).forEach(function (code) {
      const amount = num(t.fees[code]);
      if (amount <= 0) return;
      const key = 'trip:' + t.id + ':' + code;
      FEE_INDEX[key] = {
        key: key, entity: 'trip', sourceId: t.id, parentId: t.id, code: code,
        name: FEE_NAMES[code] || code, category: M.FEE_CATEGORY[code] || 2, amount: amount,
        verified: 0, pending: 0, bills: [],
        sourceNo: t.no, customer: t.name, orgId: t.orgId, sourceStatus: t.status,
        arriveTime: t.departTime, cargo: '干线运输', qty: 0, weight: 0, volume: 0
      };
    });
    t.dests.forEach(function (d) {
      Object.keys(d.fees).forEach(function (code) {
        const amount = num(d.fees[code]);
        if (amount <= 0) return;
        const key = 'dest:' + t.id + ':' + d.id + ':' + code;
        FEE_INDEX[key] = {
          key: key, entity: 'dest', sourceId: d.id, parentId: t.id, code: code,
          name: FEE_NAMES[code] || code, category: M.FEE_CATEGORY[code] || 2, amount: amount,
          verified: 0, pending: 0, bills: [],
          sourceNo: t.no + ' / ' + d.subNo, customer: d.destName, orgId: t.orgId, sourceStatus: d.status,
          arriveTime: d.arriveTime, cargo: '落货', qty: 0, weight: 0, volume: 0,
          tripNo: t.no, tripName: t.name, destName: d.destName, subNo: d.subNo
        };
      });
    });
  });
}

function rebuildOccupancy() {
  Object.keys(FEE_INDEX).forEach(function (k) {
    FEE_INDEX[k].verified = 0;
    FEE_INDEX[k].pending = 0;
    FEE_INDEX[k].bills = [];
  });
  state.bills.forEach(function (b) {
    if (b.deleted === 1) return;
    if (b.auditStatus === 2) return;
    b.items.forEach(function (item) {
      const fee = FEE_INDEX[item.feeKey];
      if (!fee) return;
      if (b.auditStatus === 1 && b.settleStatus === 1) {
        fee.verified += num(item.actualAmount);
      } else if (b.auditStatus === 0 || b.auditStatus === 1) {
        fee.pending += num(item.actualAmount);
        if (fee.bills.indexOf(b.billNo) < 0) fee.bills.push(b.billNo);
      }
    });
  });
}

function feeRemaining(fee) {
  return Math.max(0, num(fee.amount) - num(fee.verified) - num(fee.pending));
}

function aggregate(items) {
  let amount = 0, verified = 0, pending = 0, remaining = 0;
  let rawAmount = 0, rawVerified = 0, rawPending = 0;
  items.forEach(function (fee) {
    const sign = fee.sign === -1 ? -1 : 1;
    amount += num(fee.amount) * sign;
    verified += num(fee.verified) * sign;
    pending += num(fee.pending) * sign;
    remaining += feeRemaining(fee) * sign;
    rawAmount += num(fee.amount);
    rawVerified += num(fee.verified);
    rawPending += num(fee.pending);
  });
  return { amount: amount, verified: verified, pending: pending, remaining: remaining, rawAmount: rawAmount, rawVerified: rawVerified, rawPending: rawPending };
}

function verifyStatusOf(items) {
  const a = aggregate(items);
  if (a.rawAmount === 0) return { code: 1, label: '无需核销', cls: 'badge-neutral' };
  if (a.rawPending > 0) return { code: 3, label: '核销中', cls: 'badge-info' };
  if (a.rawVerified > 0 && a.rawVerified >= a.rawAmount) return { code: 5, label: '已核销', cls: 'badge-success' };
  if (a.rawVerified > 0) return { code: 4, label: '部分核销', cls: 'badge-warning' };
  return { code: 2, label: '未核销', cls: 'badge-muted' };
}

function hydrateIcons() {
  const icons = {
    verify: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M9 5h9a1 1 0 0 1 1 1v14l-3-2-3 2-3-2-3 2V6a1 1 0 0 1 1-1Z"/><path d="M9 9h6M9 12h6M9 15h3"/></svg>',
    bill: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M6 3h12a1 1 0 0 1 1 1v17l-3.5-2-3.5 2-3.5-2L5 21V4a1 1 0 0 1 1-1Z"/><path d="M9 8h6M9 12h6M9 16h4"/></svg>',
    wallet: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><rect x="3" y="6" width="18" height="13" rx="2"/><path d="M3 10h18M16 14h2"/></svg>',
    branch: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><circle cx="6" cy="6" r="2"/><circle cx="18" cy="6" r="2"/><circle cx="12" cy="18" r="2"/><path d="M8 6h8M7 8v3a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2V8"/></svg>',
    truck: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><path d="M3 7h11v9H3zM14 10h4l3 3v3h-7z"/><circle cx="7" cy="18" r="2"/><circle cx="18" cy="18" r="2"/></svg>'
  };
  document.querySelectorAll('[data-icon]').forEach(function (el) {
    const name = el.getAttribute('data-icon');
    if (icons[name]) el.innerHTML = icons[name];
  });
}

function renderOrgSelect() {
  const sel = document.getElementById('org-select');
  if (!sel) return;
  sel.innerHTML = ORGS.map(function (o) {
    return '<option value="' + o.id + '"' + (o.id === state.orgId ? ' selected' : '') + '>' + esc(o.name) + '</option>';
  }).join('');
}

function switchView(view) {
  if (!VIEW_META[view]) return;
  state.view = view;
  state.selected.clear();
  if (location.hash !== '#/' + view) location.hash = '#/' + view;
  render();
}

function setOrg(id) {
  state.orgId = Number(id);
  state.selected.clear();
  state.filters.keyword = '';
  state.filters.status = '';
  state.filters.dateFrom = '';
  state.filters.dateTo = '';
  state.payOrgFilter = 'all';
  state.channelKeyword = '';
  state.channelStatus = '';
  render();
}

function render() {
  const meta = VIEW_META[state.view] || VIEW_META.verification;
  document.getElementById('crumb').textContent = meta.crumb;
  document.querySelectorAll('.nav-item[data-view]').forEach(function (el) {
    el.classList.toggle('active', el.getAttribute('data-view') === state.view);
  });
  renderOrgSelect();
  const content = document.getElementById('content');
  if (state.view === 'verification') content.innerHTML = renderVerification();
  else if (state.view === 'bills') content.innerHTML = renderBills();
  else content.innerHTML = renderPayChannels();
  renderModalRoot();
  renderDrawerRoot();
  hydrateIcons();
  enhanceTables();
}

function renderModalRoot() {
  const root = document.getElementById('modal-root');
  if (!state.modal) { root.innerHTML = ''; return; }
  const map = {
    start: renderStartModal,
    audit: renderBillActionModal,
    'cancel-audit': renderBillActionModal,
    settle: renderBillActionModal,
    'cancel-settle': renderBillActionModal,
    revoke: renderBillActionModal,
    'pay-channel': renderPayChannelModal,
    'toggle-channel': renderToggleChannelModal
  };
  const fn = map[state.modal.type];
  root.innerHTML = fn ? fn() : '';
}

function renderDrawerRoot() {
  const root = document.getElementById('drawer-root');
  if (!state.drawer) { root.innerHTML = ''; return; }
  root.innerHTML = renderBillDrawer();
}

function openDrawer(billId, tab) {
  state.drawer = { billId: Number(billId), tab: tab || 'detail' };
  renderDrawerRoot();
  hydrateIcons();
}

function closeDrawer() {
  state.drawer = null;
  document.getElementById('drawer-root').innerHTML = '';
}

function toast(message, type) {
  const root = document.getElementById('toast-root');
  const el = document.createElement('div');
  el.className = 'toast ' + (type || '');
  el.innerHTML = '<span class="toast-mark">' + (type === 'error' ? '!' : type === 'warn' ? '!' : '✓') + '</span><span>' + esc(message) + '</span>';
  root.appendChild(el);
  setTimeout(function () { el.remove(); }, 3200);
}

buildFeeIndex();
rebuildOccupancy();
