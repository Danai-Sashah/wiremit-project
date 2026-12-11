'use strict';

const API_BASE = window.API_BASE || '/api';

// ---------- API client ----------

class ApiError extends Error {
  constructor(status, message, details) {
    super(message);
    this.status = status;
    this.details = details || [];
  }
}

/** Calls the API and returns parsed JSON, or throws ApiError with the server's message. */
async function api(path, options = {}) {
  let res;
  try {
    res = await fetch(API_BASE + path, {
      ...options,
      headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
    });
  } catch (e) {
    throw new ApiError(0, 'Cannot reach the API. Is the backend running?');
  }
  const text = await res.text();
  let body = null;
  try { body = text ? JSON.parse(text) : null; } catch (_) { /* not JSON */ }
  if (!res.ok) {
    const message = (body && body.message) || `Request failed (HTTP ${res.status})`;
    throw new ApiError(res.status, message, body && body.details);
  }
  return body;
}

const Api = {
  health: () => api('/health'),
  customers: () => api('/customers'),
  recipients: (customerId) => api(`/customers/${customerId}/recipients`),
  transfers: (customerId, status) =>
    api(`/customers/${customerId}/transfers` + (status ? `?status=${encodeURIComponent(status)}` : '')),
  transfer: (id) => api(`/transfers/${encodeURIComponent(id)}`),
  create: (customerId, recipientId, amount) =>
    api('/transfers', { method: 'POST', body: JSON.stringify({ customerId, recipientId, amount }) }),
  cancel: (id) => api(`/transfers/${id}/cancel`, { method: 'PATCH' }),
};

// ---------- helpers ----------

const $ = (id) => document.getElementById(id);

/** Creates an element. Text is always set with textContent, never innerHTML, so API data can't inject HTML. */
function el(tag, attrs = {}, ...children) {
  const node = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs)) {
    if (k === 'class') node.className = v;
    else if (k.startsWith('on')) node.addEventListener(k.slice(2), v);
    else node.setAttribute(k, v);
  }
  for (const c of children) {
    if (c == null || c === false) continue;
    node.append(c instanceof Node ? c : document.createTextNode(String(c)));
  }
  return node;
}

/** Small fixed SVG icons (static markup we wrote, not API data). */
function icon(name, size = 18) {
  const paths = {
    check: '<path d="M20 6 9 17l-5-5"/>',
    inbox: '<path d="M22 12h-6l-2 3h-4l-2-3H2"/><path d="M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z"/>',
    search: '<circle cx="11" cy="11" r="7"/><path d="m21 21-4.3-4.3"/>',
  };
  const span = document.createElement('span');
  span.innerHTML = `<svg viewBox="0 0 24 24" width="${size}" height="${size}" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${paths[name]}</svg>`;
  return span.firstChild;
}

const fmt = (n) => Number(n).toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const money = (n) => 'USD ' + fmt(n);
const dateTime = (iso) => new Date(iso).toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' });
const initials = (name) => (name || '?').split(/\s+/).filter(Boolean).slice(0, 2).map((w) => w[0].toUpperCase()).join('');

function statusPill(status) {
  return el('span', { class: `pill pill-${status.toLowerCase()}` }, status.charAt(0) + status.slice(1).toLowerCase());
}

function showError(container, err) {
  container.replaceChildren(
    el('div', { class: 'alert alert-error', role: 'alert' },
      el('span', { class: 'alert-icon' }, '!'),
      el('div', {},
        el('strong', {}, err.message),
        err.details && err.details.length ? el('ul', {}, ...err.details.map((d) => el('li', {}, d))) : null)));
}

// ---------- fee preview (display only: the server calculates the real fee) ----------

/** Parses "12.34" into integer cents, or null if it isn't a valid amount with at most 2 decimals. */
function toCents(value) {
  const v = value.trim().replace(/,/g, '');
  if (!/^\d+(\.\d{1,2})?$/.test(v)) return null;
  const [whole, frac = ''] = v.split('.');
  return Number(whole) * 100 + Number(frac.padEnd(2, '0'));
}

/** Same rule as the backend: 3% rounded half-up to the cent, minimum 200 cents. Integer maths, no float errors. */
function feeCents(amountCents) {
  return Math.max(200, Math.floor((amountCents * 3 + 50) / 100));
}

function updatePreview() {
  const raw = $('amount').value;
  const hint = $('amount-hint');
  const cents = toCents(raw);
  hint.className = 'hint';
  hint.textContent = 'Between USD 10 and USD 1,000.';

  if (raw.trim() === '' || cents === null) {
    ['preview-amount', 'preview-fee', 'preview-total'].forEach((id) => { $(id).textContent = '–'; });
    if (raw.trim() !== '') { hint.className = 'hint hint-warn'; hint.textContent = 'Enter a number with up to 2 decimals.'; }
    return;
  }
  if (cents < 1000 || cents > 100000) {
    hint.className = 'hint hint-warn';
    hint.textContent = 'Outside USD 10 – 1,000: the API will reject this.';
  }
  const fee = feeCents(cents);
  $('preview-amount').textContent = money(cents / 100);
  $('preview-fee').textContent = money(fee / 100);
  $('preview-total').textContent = money((cents + fee) / 100);
}

// ---------- state ----------

const state = { customerId: null, customers: [], recipients: [], status: '' };

// ---------- loaders ----------

async function loadHealth() {
  const box = $('health');
  const text = box.querySelector('.status-text');
  try {
    await Api.health();
    box.className = 'status-dot ok';
    text.textContent = 'API online';
  } catch (e) {
    box.className = 'status-dot down';
    text.textContent = e.status === 503 ? 'Database down' : 'API offline';
  }
}

async function loadCustomers() {
  const select = $('customer');
  try {
    state.customers = await Api.customers();
    select.replaceChildren(...state.customers.map((c) => el('option', { value: c.id }, c.fullName)));
    select.disabled = state.customers.length === 0;
    if (state.customers.length) {
      // Start with the lowest id (the first customer in the sample data has transfers to show)
      const first = state.customers.reduce((a, b) => (a.id < b.id ? a : b));
      select.value = first.id;
      await selectCustomer(first.id);
    }
  } catch (e) {
    select.replaceChildren(el('option', {}, 'Could not load customers'));
    showError($('list-error'), e);
  }
}

async function loadRecipients() {
  const select = $('recipient');
  select.replaceChildren(el('option', {}, 'Loading…'));
  try {
    state.recipients = await Api.recipients(state.customerId);
    select.replaceChildren(...(state.recipients.length
      ? state.recipients.map((r) => el('option', { value: r.id },
        `${r.fullName}${r.bankOrWallet ? ' · ' + r.bankOrWallet : ''}${r.country ? ' · ' + r.country : ''}`))
      : [el('option', { value: '' }, 'No saved recipients')]));
  } catch (e) {
    select.replaceChildren(el('option', { value: '' }, 'Could not load recipients'));
  }
}

function emptyRow(title, text, withButton) {
  return el('tr', {}, el('td', { colspan: 7, class: 'empty' },
    el('div', { class: 'empty-icon' }, icon('inbox', 22)),
    el('div', { class: 'empty-title' }, title),
    el('div', {}, text),
    withButton ? el('a', { href: '#send', class: 'btn btn-primary btn-sm' }, 'Send money') : null));
}

async function loadTransfers() {
  const body = $('transfers-body');
  $('list-error').replaceChildren();
  if (!state.customerId) return;

  body.replaceChildren(el('tr', {}, el('td', { colspan: 7, class: 'empty' }, 'Loading…')));
  try {
    const transfers = await Api.transfers(state.customerId, state.status);
    renderStats(transfers);
    if (transfers.length === 0) {
      body.replaceChildren(state.status
        ? emptyRow('Nothing here', `No ${state.status.toLowerCase()} transfers for this customer.`, false)
        : emptyRow('No transfers yet', 'This customer hasn\'t sent any money.', true));
      return;
    }
    body.replaceChildren(...transfers.map(transferRow));
  } catch (e) {
    body.replaceChildren();
    renderStats([]);
    showError($('list-error'), e);
  }
}

function renderStats(transfers) {
  // Money that is (or will be) sent: PAID and PENDING. FAILED/CANCELLED transfers move no money.
  const live = transfers.filter((t) => t.status === 'PAID' || t.status === 'PENDING');
  const sum = (list, key) => list.reduce((acc, t) => acc + Number(t[key]), 0);
  const tile = (label, value, isMoney) => el('div', { class: 'stat' },
    el('div', { class: 'stat-label' }, label),
    el('div', { class: 'stat-value' }, isMoney ? el('small', {}, 'USD') : null, isMoney ? fmt(value) : value));
  $('stats').replaceChildren(
    tile('Transfers', transfers.length),
    tile('Amount sent', sum(live, 'amount'), true),
    tile('Fees', sum(live, 'fee'), true),
    tile('Pending', transfers.filter((t) => t.status === 'PENDING').length));
}

function transferRow(t) {
  const action = t.status === 'PENDING'
    ? el('button', { class: 'btn btn-sm btn-danger', type: 'button', onclick: (ev) => cancelTransfer(t.id, ev.currentTarget) }, 'Cancel')
    : null;
  return el('tr', {},
    el('td', {},
      el('a', { href: `#find/${t.id}`, class: 'id-link', title: 'Open this transfer' }, `#${t.id}`),
      el('div', { class: 'cell-sub' }, dateTime(t.createdAt))),
    el('td', {}, el('div', { class: 'who' },
      el('span', { class: 'avatar' }, initials(t.recipientName)),
      el('span', { class: 'cell-main' }, t.recipientName))),
    el('td', { class: 'num' }, fmt(t.amount)),
    el('td', { class: 'num' }, fmt(t.fee)),
    el('td', { class: 'num strong' }, fmt(t.total)),
    el('td', {}, statusPill(t.status)),
    el('td', { class: 'actions' }, action));
}

/** A receipt-style card for one transfer. */
function receipt(t, { title, success = false, actions = [] } = {}) {
  const row = (k, v) => el('div', {}, el('dt', {}, k), el('dd', {}, v));
  return el('div', { class: 'receipt' },
    el('div', { class: 'receipt-top' + (success ? ' success' : '') },
      success ? el('div', { class: 'receipt-check' }, icon('check', 22)) : null,
      el('div', { class: 'receipt-title' }, title || `Transfer #${t.id}`),
      el('div', { class: 'receipt-amount' }, el('small', {}, 'USD'), fmt(t.total)),
      statusPill(t.status)),
    el('dl', { class: 'receipt-rows' },
      row('Transfer', `#${t.id}`),
      row('Recipient', t.recipientName),
      row('Customer', `#${t.customerId}`),
      row('Amount', money(t.amount)),
      row('Fee', money(t.fee)),
      row('Total paid', money(t.total)),
      row('Created', dateTime(t.createdAt))),
    actions.length ? el('div', { class: 'receipt-foot' }, ...actions) : null);
}

// ---------- actions ----------

async function selectCustomer(id) {
  state.customerId = Number(id);
  const c = state.customers.find((x) => x.id === state.customerId);
  $('customer-avatar').textContent = initials(c && c.fullName);
  $('create-result').replaceChildren();
  const onList = currentView() === 'transfers';
  await Promise.all([loadRecipients(), onList ? loadTransfers() : null]);
}

async function createTransfer(event) {
  event.preventDefault();
  const result = $('create-result');
  const button = $('create-btn');
  const recipientId = Number($('recipient').value) || null;
  const rawAmount = $('amount').value.trim().replace(/,/g, '');
  // Send numbers as numbers; anything else is sent as-is so the API's validation message is shown.
  const amount = rawAmount === '' ? null : (/^-?\d+(\.\d+)?$/.test(rawAmount) ? Number(rawAmount) : rawAmount);

  button.disabled = true;
  button.textContent = 'Sending…';
  try {
    const t = await Api.create(state.customerId, recipientId, amount);
    result.replaceChildren(receipt(t, {
      title: `Sent to ${t.recipientName}`,
      success: true,
      actions: [
        el('a', { href: '#transfers', class: 'btn btn-sm' }, 'View all transfers'),
        el('a', { href: `#find/${t.id}`, class: 'btn btn-sm' }, 'Open transfer'),
      ],
    }));
    $('amount').value = '';
    updatePreview();
  } catch (e) {
    showError(result, e);
  } finally {
    button.disabled = false;
    button.textContent = 'Send transfer';
    result.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
  }
}

async function cancelTransfer(id, button) {
  button.disabled = true;
  button.textContent = 'Cancelling…';
  $('list-error').replaceChildren();
  try {
    await Api.cancel(id);
  } catch (e) {
    showError($('list-error'), e);
  }
  await loadTransfers();
}

function lookupTransfer(event) {
  event.preventDefault();
  const id = $('lookup-id').value.trim();
  if (!id) { showError($('lookup-result'), new ApiError(0, 'Enter a transfer ID.')); return; }
  // Put the ID in the URL (#find/12) so the result can be bookmarked or linked to
  if (location.hash === `#find/${id}`) findTransfer(id); else location.hash = `find/${id}`;
}

async function findTransfer(id) {
  const result = $('lookup-result');
  $('lookup-id').value = id;
  result.replaceChildren(el('p', { class: 'muted' }, 'Searching…'));
  try {
    const t = await Api.transfer(id);
    const actions = [];
    if (t.status === 'PENDING') {
      actions.push(el('button', {
        class: 'btn btn-sm btn-danger', type: 'button', onclick: async (ev) => {
          ev.currentTarget.disabled = true;
          ev.currentTarget.textContent = 'Cancelling…';
          try { await Api.cancel(t.id); await findTransfer(t.id); } catch (e) { showError(result, e); }
        },
      }, 'Cancel this transfer'));
    }
    result.replaceChildren(receipt(t, { actions }));
  } catch (e) {
    showError(result, e);
  }
}

// ---------- views (Send / Transfers / Find), chosen by the URL hash ----------

const VIEWS = {
  send: { title: 'Send money', subtitle: 'Send USD to one of the customer\'s saved recipients.', customer: true, narrow: true },
  transfers: { title: 'Transfers', subtitle: 'All of the customer\'s transfers, newest first.', customer: true, narrow: false },
  find: { title: 'Find a transfer', subtitle: 'Look up any transfer by its ID.', customer: false, narrow: true },
};

function currentView() {
  const name = location.hash.replace(/^#/, '').split('/')[0];
  return VIEWS[name] ? name : 'send';
}

function route() {
  const view = currentView();
  const param = location.hash.replace(/^#/, '').split('/')[1];
  const cfg = VIEWS[view];

  document.querySelectorAll('[data-view]').forEach((v) => { v.hidden = v.dataset.view !== view; });
  document.querySelectorAll('[data-tab]').forEach((t) => {
    const active = t.dataset.tab === view;
    t.classList.toggle('active', active);
    if (active) t.setAttribute('aria-current', 'page'); else t.removeAttribute('aria-current');
  });
  $('page-title').textContent = cfg.title;
  $('page-subtitle').textContent = cfg.subtitle;
  $('customer-card').hidden = !cfg.customer;
  $('container').classList.toggle('narrow', cfg.narrow);
  document.title = `${cfg.title} · Wiremit Transfers`;

  if (view === 'transfers') loadTransfers();
  if (view === 'find') {
    if (param) findTransfer(decodeURIComponent(param));
    else { $('lookup-result').replaceChildren(); $('lookup-id').value = ''; $('lookup-id').focus(); }
  }
}

// ---------- start ----------

function init() {
  $('swagger-link').href = API_BASE + '/swagger-ui/index.html';
  $('customer').addEventListener('change', (e) => selectCustomer(e.target.value));
  $('refresh-btn').addEventListener('click', () => { loadHealth(); loadTransfers(); });
  $('amount').addEventListener('input', updatePreview);
  $('create-form').addEventListener('submit', createTransfer);
  $('lookup-form').addEventListener('submit', lookupTransfer);

  document.querySelectorAll('.chip').forEach((chip) => chip.addEventListener('click', () => {
    $('amount').value = chip.dataset.amount;
    updatePreview();
    $('amount').focus();
  }));

  document.querySelectorAll('#status-filter .seg').forEach((seg) => seg.addEventListener('click', () => {
    document.querySelectorAll('#status-filter .seg').forEach((s) => {
      s.classList.toggle('active', s === seg);
      s.setAttribute('aria-checked', String(s === seg));
    });
    state.status = seg.dataset.status;
    loadTransfers();
  }));

  window.addEventListener('hashchange', route);
  route();

  loadHealth();
  setInterval(loadHealth, 15000);
  loadCustomers();
}

document.addEventListener('DOMContentLoaded', init);
