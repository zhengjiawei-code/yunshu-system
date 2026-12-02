/* 事件委托、筛选、路由与初始化 */
function readVerifyFilters() {
  state.filters.keyword = (document.getElementById('f-keyword') || {}).value || '';
  state.filters.status = (document.getElementById('f-status') || {}).value || '';
  state.filters.dateFrom = (document.getElementById('f-from') || {}).value || '';
  state.filters.dateTo = (document.getElementById('f-to') || {}).value || '';
}

function readBillFilters() {
  state.billFilters.keyword = (document.getElementById('b-keyword') || {}).value || '';
  state.billFilters.businessType = (document.getElementById('b-business') || {}).value || '';
  state.billFilters.status = (document.getElementById('b-status') || {}).value || '';
  state.billFilters.counterparty = (document.getElementById('b-counterparty') || {}).value || '';
}

function readChannelFilters() {
  state.payOrgFilter = (document.getElementById('p-org') || {}).value || 'all';
  state.channelKeyword = (document.getElementById('p-keyword') || {}).value || '';
  state.channelStatus = (document.getElementById('p-status') || {}).value || '';
}

function applyColFilter(el) {
  const key = el.getAttribute('data-table-key');
  const col = el.getAttribute('data-col');
  const type = el.getAttribute('data-filter-type') || 'text';
  const pop = el.closest('.th-pop');
  let value;
  if (type === 'range') {
    const minEl = pop.querySelector('[data-pf="min"]');
    const maxEl = pop.querySelector('[data-pf="max"]');
    value = {
      min: minEl && minEl.value !== '' ? Number(minEl.value) : null,
      max: maxEl && maxEl.value !== '' ? Number(maxEl.value) : null
    };
  } else {
    const input = pop.querySelector('[data-pf="v"]');
    value = input ? input.value : '';
  }
  if (isFilterEmpty(value)) delete colFiltersOf(key)[col];
  else colFiltersOf(key)[col] = value;
  state.popover = null;
  render();
}

document.addEventListener('click', function (e) {
  if (state.popover && !e.target.closest('.th-pop') && !e.target.closest('[data-filter-col]')) {
    state.popover = null;
    render();
    return;
  }

  const copyBtn = e.target.closest('[data-copy-cell]');
  if (copyBtn) {
    e.stopPropagation();
    copyToClipboard(copyBtn.getAttribute('data-value') || '');
    return;
  }

  const filterBtn = e.target.closest('[data-filter-col]');
  if (filterBtn) {
    e.stopPropagation();
    const key = filterBtn.getAttribute('data-table-key');
    const col = filterBtn.getAttribute('data-filter-col');
    state.popover = (state.popover && state.popover.key === key && state.popover.col === col) ? null : { key: key, col: col };
    render();
    return;
  }

  const sortTh = e.target.closest('th[data-sort-col]');
  if (sortTh && !e.target.closest('button') && !e.target.closest('.th-pop')) {
    const key = sortTh.getAttribute('data-table-key');
    const col = sortTh.getAttribute('data-sort-col');
    const cur = state.sorts[key];
    state.sorts[key] = { col: col, dir: cur && cur.col === col ? -cur.dir : 1 };
    state.popover = null;
    render();
    return;
  }

  const viewEl = e.target.closest('[data-view]');
  if (viewEl) { switchView(viewEl.getAttribute('data-view')); return; }

  const tabEl = e.target.closest('[data-tab]');
  if (tabEl) {
    state.verifyTab = tabEl.getAttribute('data-tab');
    state.selected.clear();
    render();
    return;
  }

  const billTabEl = e.target.closest('[data-bill-tab]');
  if (billTabEl) {
    state.billTab = billTabEl.getAttribute('data-bill-tab');
    state.billFilters.status = '';
    render();
    return;
  }

  const checkAll = e.target.closest('[data-check-all]');
  if (checkAll) {
    const rows = getAllRows(state.verifyTab).filter(function (r) { return r.selectable; });
    if (checkAll.checked) rows.forEach(function (r) { state.selected.add(r.key); });
    else rows.forEach(function (r) { state.selected.delete(r.key); });
    render();
    return;
  }

  const rowCheck = e.target.closest('[data-row-check]');
  if (rowCheck) {
    const key = rowCheck.getAttribute('data-row-check');
    if (rowCheck.checked) state.selected.add(key);
    else state.selected.delete(key);
    render();
    return;
  }

  const drawerTab = e.target.closest('[data-drawer-tab]');
  if (drawerTab) {
    state.drawer.tab = drawerTab.getAttribute('data-drawer-tab');
    renderDrawerRoot();
    return;
  }

  const actionEl = e.target.closest('[data-action]');
  if (!actionEl) return;
  const action = actionEl.getAttribute('data-action');

  if (action === 'close-modal') {
    state.modal = null;
    renderModalRoot();
    return;
  }
  if (action === 'close-drawer') { closeDrawer(); return; }
  if (action === 'close-drawer-mask') {
    if (e.target === actionEl) closeDrawer();
    return;
  }
  if (action === 'start-verify') { openStartModal(); return; }
  if (action === 'start-one') { openStartModal([actionEl.getAttribute('data-row-key')]); return; }
  if (action === 'submit-verify') { submitStartVerification(); return; }
  if (action === 'query') { readVerifyFilters(); render(); return; }
  if (action === 'reset-filters') {
    state.filters = { keyword: '', status: '', dateFrom: '', dateTo: '' };
    render();
    return;
  }
  if (action === 'query-bills') { readBillFilters(); render(); return; }
  if (action === 'reset-bill-filters') {
    state.billFilters = { keyword: '', businessType: '', status: '', counterparty: '' };
    render();
    return;
  }
  if (action === 'open-bill') {
    openDrawer(actionEl.getAttribute('data-bill-id'), 'detail');
    return;
  }
  if (action === 'bill-action') {
    openBillAction(actionEl.getAttribute('data-kind'), actionEl.getAttribute('data-bill-id'));
    return;
  }
  if (action === 'submit-bill-action') { submitBillAction(); return; }
  if (action === 'pay-channel') {
    openPayChannelModal(actionEl.getAttribute('data-id'));
    return;
  }
  if (action === 'submit-pay-channel') { submitPayChannel(); return; }
  if (action === 'toggle-channel') { openToggleChannel(actionEl.getAttribute('data-id')); return; }
  if (action === 'submit-toggle-channel') { submitToggleChannel(); return; }
  if (action === 'query-channels') { readChannelFilters(); render(); return; }
  if (action === 'reset-channel-filters') {
    state.payOrgFilter = 'all';
    state.channelKeyword = '';
    state.channelStatus = '';
    render();
    return;
  }
  if (action === 'apply-col-filter') { applyColFilter(actionEl); return; }
  if (action === 'clear-col-filter') {
    const key = actionEl.getAttribute('data-table-key');
    delete colFiltersOf(key)[actionEl.getAttribute('data-col')];
    state.popover = null;
    render();
    return;
  }
  if (action === 'export') { toast('演示原型：导出功能在正式开发中接入。', 'warn'); return; }
  if (action === 'columns') { toast('演示原型：列设置入口已预留，正式开发按统一列配置接入。', 'warn'); return; }
});

document.addEventListener('change', function (e) {
  if (e.target.id === 'org-select') { setOrg(e.target.value); return; }

  if (e.target.hasAttribute('data-modal-field')) {
    const field = e.target.getAttribute('data-modal-field');
    if (!state.modal) return;
    if (field === 'payChannelId') {
      state.modal.payChannelId = e.target.value ? Number(e.target.value) : '';
      refreshModalTotals();
      return;
    }
    if (field === 'result') {
      state.modal.result = e.target.value;
      renderModalRoot();
      return;
    }
    state.modal[field] = e.target.value;
    return;
  }

  if (e.target.hasAttribute('data-item-check')) {
    const idx = Number(e.target.getAttribute('data-item-check'));
    if (!state.modal) return;
    state.modal.items[idx].checked = e.target.checked;
    if (e.target.checked && Number(state.modal.items[idx].actual) <= 0) {
      state.modal.items[idx].actual = state.modal.items[idx].remaining;
    }
    refreshModalTotals();
    return;
  }

  if (e.target.hasAttribute('data-channel-field')) {
    const field = e.target.getAttribute('data-channel-field');
    if (!state.modal) return;
    state.modal.data[field] = e.target.value;
    if (field === 'type' || field === 'usage') renderModalRoot();
    return;
  }
});

document.addEventListener('input', function (e) {
  if (e.target.hasAttribute('data-modal-field')) {
    const field = e.target.getAttribute('data-modal-field');
    if (state.modal) state.modal[field] = e.target.value;
    return;
  }

  if (e.target.hasAttribute('data-item-amount')) {
    const idx = Number(e.target.getAttribute('data-item-amount'));
    if (!state.modal) return;
    const item = state.modal.items[idx];
    let v = parseFloat(e.target.value);
    if (isNaN(v) || v < 0) v = 0;
    if (v > item.remaining) {
      v = item.remaining;
      e.target.value = v.toFixed(2);
    }
    item.actual = v;
    if (v > 0 && !item.checked) item.checked = true;
    refreshModalTotals();
    return;
  }

  if (e.target.hasAttribute('data-channel-field')) {
    const field = e.target.getAttribute('data-channel-field');
    if (state.modal) state.modal.data[field] = e.target.value;
  }
});

document.addEventListener('keydown', function (e) {
  if (e.key !== 'Enter') return;
  const pop = e.target.closest('.th-pop');
  if (pop) {
    const btn = pop.querySelector('[data-action="apply-col-filter"]');
    if (btn) applyColFilter(btn);
    return;
  }
  if (['f-keyword', 'f-from', 'f-to'].indexOf(e.target.id) >= 0) {
    readVerifyFilters();
    render();
  } else if (['b-keyword', 'b-counterparty'].indexOf(e.target.id) >= 0) {
    readBillFilters();
    render();
  } else if (e.target.id === 'p-keyword') {
    readChannelFilters();
    render();
  }
});

window.addEventListener('hashchange', function () {
  const view = location.hash.replace('#/', '');
  if (VIEW_META[view]) {
    state.view = view;
    state.selected.clear();
    render();
  }
});

(function init() {
  const view = location.hash.replace('#/', '');
  state.view = VIEW_META[view] ? view : 'verification';
  if (!location.hash) location.hash = '#/verification';
  render();
  hydrateIcons();
})();
