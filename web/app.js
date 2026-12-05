/* ==========================================================================
   Expense — веб-клиент (SPA, без зависимостей)
   Роутинг, работа с API, рендер представлений.
   ========================================================================== */

'use strict';

/* ---------- утилиты ---------- */

const $ = (sel, root = document) => root.querySelector(sel);
const $$ = (sel, root = document) => [...root.querySelectorAll(sel)];

const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({
  '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
}[c]));

const fmtMoney = (v) => new Intl.NumberFormat('ru-RU', {
  style: 'currency', currency: 'RUB',
}).format(Number(v) || 0);

const fmtDate = (iso) => {
  if (!iso) return '—';
  const [y, m, d] = iso.split('-');
  return `${d}.${m}.${y}`;
};

const dateStr = (d) => {
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
};

const MONTHS_RU = ['Январь', 'Февраль', 'Март', 'Апрель', 'Май', 'Июнь',
  'Июль', 'Август', 'Сентябрь', 'Октябрь', 'Ноябрь', 'Декабрь'];

/* ---------- состояние ---------- */

const state = {
  view: 'dashboard',
  month: new Date(new Date().getFullYear(), new Date().getMonth(), 1),
  filters: { type: '', category: '', from: '', to: '' },
  categories: [],
  settings: { tax_enabled: false, tax_rate: 0.13 },
};

/* ---------- API ---------- */

async function api(path, options = {}) {
  const opts = { headers: { 'Content-Type': 'application/json' }, ...options };
  const res = await fetch(path, opts);
  let data = null;
  try { data = await res.json(); } catch { /* пустое тело */ }
  if (!res.ok) {
    const msg = data && data.detail ? data.detail : `Ошибка ${res.status}`;
    throw new Error(msg);
  }
  return data;
}

const qs = (params) => {
  const p = Object.entries(params)
    .filter(([, v]) => v !== '' && v != null)
    .map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(v)}`);
  return p.length ? '?' + p.join('&') : '';
};

/* ---------- тосты ---------- */

function toast(message, kind = 'ok') {
  const el = document.createElement('div');
  el.className = `toast toast--${kind}`;
  el.textContent = message;
  $('#toasts').appendChild(el);
  setTimeout(() => {
    el.classList.add('is-out');
    setTimeout(() => el.remove(), 250);
  }, 3200);
}

/* ---------- модалки ---------- */

function openModal(id) {
  const dlg = $(`#${id}`);
  if (!dlg.open) dlg.showModal();
}

function closeModal(id) {
  const dlg = $(`#${id}`);
  if (dlg.open) dlg.close();
}

/* Форма (транзакция / категория) */
function openFormModal({ title, fields, submitText, onSubmit }) {
  $('#modalTitle').textContent = title;
  $('#modalSubmit').textContent = submitText || 'Сохранить';
  $('#modalFields').innerHTML = fields.map((f) => {
    const label = `<span class="field__label">${esc(f.label)}</span>`;
    let control = '';
    if (f.type === 'select') {
      control = `<select class="input" data-field="${esc(f.name)}">` +
        f.options.map((o) => `<option value="${esc(o.value)}" ${String(o.value) === String(f.value) ? 'selected' : ''}>${esc(o.label)}</option>`).join('') +
        '</select>';
    } else if (f.type === 'palette') {
      const presets = ['#87A9FF', '#2E96FF', '#B2BBC5', '#FFFFFF', '#FFD966',
        '#F28B82', '#81C995', '#78D9EC', '#C58AF9', '#FF8BCB', '#FFA96A', '#A87BFF'];
      control = `<input type="hidden" data-field="${esc(f.name)}" value="${esc(f.value || presets[0])}">` +
        `<div class="palette">` +
        presets.map((c) => `<button type="button" class="palette__dot" style="background:${c}" data-color="${c}" aria-label="${c}"></button>`).join('') +
        '</div>';
    } else {
      const typeMap = { number: 'number', date: 'date', text: 'text', email: 'email' };
      const typeAttr = typeMap[f.type] || 'text';
      const step = f.step != null ? ` step="${f.step}"` : '';
      const min = f.min != null ? ` min="${f.min}"` : '';
      const max = f.max != null ? ` max="${f.max}"` : '';
      control = `<input type="${typeAttr}" class="input" data-field="${esc(f.name)}" value="${esc(f.value ?? '')}"${step}${min}${max}>`;
    }
    const cls = f.full ? ' field--full' : '';
    return `<label class="field${cls}">${label}${control}</label>`;
  }).join('');

  $('#modalForm').onsubmit = async (e) => {
    e.preventDefault();
    const values = {};
    $$('[data-field]', $('#modalFields')).forEach((el) => {
      values[el.dataset.field] = el.value;
    });
    const btn = $('#modalSubmit');
    btn.disabled = true;
    try {
      await onSubmit(values);
      closeModal('formModal');
    } catch (err) {
      toast(err.message, 'err');
    } finally {
      btn.disabled = false;
    }
  };

  // выбор цвета
  $$('.palette__dot', $('#modalFields')).forEach((dot) => {
    dot.addEventListener('click', () => {
      const hidden = $('input[data-field="color"]', $('#modalFields'));
      const prev = $('.palette__dot.is-selected', $('#modalFields'));
      if (prev) prev.classList.remove('is-selected');
      dot.classList.add('is-selected');
      hidden.value = dot.dataset.color;
    });
  });

  $('#modalClose').onclick = () => closeModal('formModal');
  $('#modalCancel').onclick = () => closeModal('formModal');

  openModal('formModal');
  const first = $('input, select', $('#modalFields'));
  if (first) first.focus();
}

/* Подтверждение удаления */
let confirmCb = null;
function openConfirm(text, cb) {
  $('#confirmText').textContent = text;
  confirmCb = cb;
  openModal('confirmModal');
}
$('#confirmOk').onclick = () => {
  closeModal('confirmModal');
  if (confirmCb) confirmCb();
};
$('#confirmCancel').onclick = () => closeModal('confirmModal');

/* ---------- навигация ---------- */

function showView(name) {
  state.view = name;
  $$('.nav__item').forEach((b) => b.classList.toggle('is-active', b.dataset.view === name));
  $$('.view').forEach((s) => s.classList.toggle('is-active', s.id === `view-${name}`));
  if (name === 'dashboard') loadDashboard();
  if (name === 'transactions') loadTransactions();
  if (name === 'categories') loadCategories();
  if (name === 'settings') loadSettings();
}

$$('.nav__item').forEach((b) => b.addEventListener('click', () => showView(b.dataset.view)));

/* ---------- health ---------- */

async function checkHealth() {
  try {
    await api('/api/health');
    $('#statusDot').className = 'status-dot is-ok';
    $('#statusText').textContent = 'API работает';
    $('#statusText').classList.add('tt__text');
    document.body.dataset.api = 'ok';
  } catch {
    $('#statusDot').className = 'status-dot is-bad';
    $('#statusText').textContent = 'API недоступен';
    $('#statusText').classList.remove('tt__text');
    document.body.dataset.api = 'bad';
  }
}

/* ---------- категории (общие помощники) ---------- */

async function loadCategoriesCache() {
  try {
    state.categories = await api('/api/categories');
  } catch {
    state.categories = [];
  }
}

function categoryById(id) {
  return state.categories.find((c) => c.id === Number(id));
}

function fillCategorySelect(sel, selected = '') {
  const keep = sel.value;
  sel.innerHTML = '<option value="">Все</option>' +
    state.categories.map((c) => `<option value="${c.id}" ${Number(selected) === c.id || Number(keep) === c.id ? 'selected' : ''}>${esc(c.name)}</option>`).join('');
}

/* ---------- Обзор ---------- */

function monthRange() {
  const first = new Date(state.month);
  const last = new Date(state.month.getFullYear(), state.month.getMonth() + 1, 0);
  return { from: dateStr(first), to: dateStr(last) };
}

function renderMonthLabel() {
  $('#monthLabel').textContent = `${MONTHS_RU[state.month.getMonth()]} ${state.month.getFullYear()}`;
  const { from, to } = monthRange();
  $('#dashPeriod').textContent = `${fmtDate(from)} — ${fmtDate(to)}`;
}

async function loadDashboard() {
  renderMonthLabel();
  const { from, to } = monthRange();

  const statsEl = $('#dashboardStats');
  statsEl.innerHTML = '';
  ['', '', '', ''].forEach(() => {
    const sk = document.createElement('div');
    sk.className = 'skeleton skeleton--card';
    statsEl.appendChild(sk);
  });

  try {
    const [summary, recent] = await Promise.all([
      api(`/api/reports/summary${qs({ from, to })}`),
      api(`/api/transactions${qs({ from, to, limit: 8 })}`),
    ]);

    const taxInfo = summary.tax && summary.tax.enabled
      ? `<div class="stat"><div class="stat__label">Налог (${Math.round(state.settings.tax_rate * 100)}%)</div><div class="stat__value stat__value--tax">${fmtMoney(summary.tax.amount)}</div><div class="stat__sub">за период</div></div>`
      : `<div class="stat"><div class="stat__label">Налог</div><div class="stat__value stat__value--tax">${fmtMoney(0)}</div><div class="stat__sub">расчёт отключён</div></div>`;

    statsEl.innerHTML = `
      <div class="stat"><div class="stat__label">Доходы</div><div class="stat__value stat__value--income">${fmtMoney(summary.total_income)}</div><div class="stat__sub">за период</div></div>
      <div class="stat"><div class="stat__label">Расходы</div><div class="stat__value stat__value--expense">${fmtMoney(summary.total_expense)}</div><div class="stat__sub">за период</div></div>
      <div class="stat"><div class="stat__label">Баланс</div><div class="stat__value stat__value--balance">${fmtMoney(summary.balance)}</div><div class="stat__sub">доходы − расходы</div></div>
      ${taxInfo}`;

    // расходы по категориям
    const expenses = summary.by_category.filter((c) => c.amount > 0).slice(0, 7);
    const max = Math.max(...expenses.map((c) => c.amount), 1);
    const bd = $('#categoryBreakdown');
    if (!expenses.length) {
      bd.innerHTML = '<div class="empty"><span class="empty__icon">∅</span><p>Нет расходов за период</p></div>';
    } else {
      bd.innerHTML = '<div class="breakdown">' + expenses.map((c) => {
        const cat = state.categories.find((x) => x.name === c.name);
        const color = cat ? cat.color : '#87A9FF';
        const width = Math.max(4, Math.round((c.amount / max) * 100));
        return `
          <div class="breakdown__row">
            <span class="breakdown__name"><span class="cat-chip__dot" style="background:${esc(color)}"></span>${esc(c.name)}</span>
            <div class="breakdown__bar-wrap"><div class="breakdown__bar" style="width:${width}%;background:${esc(color)}"></div></div>
            <span class="breakdown__value">${fmtMoney(c.amount)}</span>
          </div>`;
      }).join('') + '</div>';
    }

    // последние операции
    const rl = $('#recentList');
    if (!recent.length) {
      rl.innerHTML = '<div class="empty"><span class="empty__icon">∅</span><p>Пока нет операций</p></div>';
    } else {
      rl.innerHTML = '<div class="recent">' + recent.map((t) => {
        const cat = categoryById(t.category_id);
        const icon = t.type === 'income' ? '↓' : '↑';
        const cls = 'recent__icon';
        return `
          <div class="recent__item">
            <div class="${cls}" style="color:${t.type === 'income' ? 'var(--income)' : 'var(--expense)'}">${icon}</div>
            <div class="recent__info">
              <div class="recent__title">${esc(cat ? cat.name : (t.comment || (t.type === 'income' ? 'Доход' : 'Расход')))}</div>
              <div class="recent__date">${fmtDate(t.date)}${t.comment ? ' · ' + esc(t.comment) : ''}</div>
            </div>
            <span class="amount ${t.type === 'income' ? 'amount--income' : 'amount--expense'}">${t.type === 'income' ? '+' : '−'}${fmtMoney(t.amount)}</span>
          </div>`;
      }).join('') + '</div>';
    }
  } catch (err) {
    statsEl.innerHTML = `<div class="empty"><span class="empty__icon">⚠</span><p>${esc(err.message)}</p></div>`;
  }
}

$('#prevMonth').onclick = () => {
  state.month = new Date(state.month.getFullYear(), state.month.getMonth() - 1, 1);
  loadDashboard();
};
$('#nextMonth').onclick = () => {
  state.month = new Date(state.month.getFullYear(), state.month.getMonth() + 1, 1);
  loadDashboard();
};

/* ---------- Транзакции ---------- */

async function loadTransactions() {
  const tbody = $('#transactionsBody');
  tbody.innerHTML = '<tr><td colspan="5"><div class="skeleton"></div></td></tr>';
  fillCategorySelect($('#filterCategory'));

  const params = {
    type: state.filters.type,
    category_id: state.filters.category,
    from: state.filters.from,
    to: state.filters.to,
    limit: 200,
  };

  try {
    const items = await api(`/api/transactions${qs(params)}`);
    if (!items.length) {
      tbody.innerHTML = '<tr><td colspan="5"><div class="empty"><span class="empty__icon">∅</span><p>Ничего не найдено</p></div></td></tr>';
      return;
    }
    tbody.innerHTML = items.map((t) => {
      const cat = categoryById(t.category_id);
      const typeCls = t.type === 'income' ? 'amount--income' : 'amount--expense';
      const sign = t.type === 'income' ? '+' : '−';
      return `
        <tr data-id="${t.id}">
          <td class="nowrap">${fmtDate(t.date)}</td>
          <td>
            <span class="cat-chip">
              <span class="cat-chip__dot" style="background:${cat ? esc(cat.color) : '#787d8b'}"></span>
              <span class="cat-chip__name">${cat ? esc(cat.name) : 'Без категории'}</span>
            </span>
          </td>
          <td class="cell-comment">${esc(t.comment || '')}</td>
          <td class="ta-right"><span class="amount ${typeCls}">${sign}${fmtMoney(t.amount)}</span></td>
          <td class="ta-right">
            <div class="row-actions">
              <button class="btn btn--icon" data-action="edit" aria-label="Редактировать">
                <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><path d="M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 0 0 0-1.41l-2.34-2.34a1 1 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z" fill="currentColor"/></svg>
              </button>
              <button class="btn btn--icon" data-action="delete" aria-label="Удалить">
                <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><path d="M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z" fill="currentColor"/></svg>
              </button>
            </div>
          </td>
        </tr>`;
    }).join('');
  } catch (err) {
    tbody.innerHTML = `<tr><td colspan="5"><div class="empty"><span class="empty__icon">⚠</span><p>${esc(err.message)}</p></div></td></tr>`;
  }
}

function formFieldsForTx(tx = null) {
  const isNew = !tx;
  const categories = state.categories;
  const expenseCats = categories.filter((c) => c.type === 'expense');
  const incomeCats = categories.filter((c) => c.type === 'income');
  return [
    {
      name: 'type', label: 'Тип', type: 'select', value: tx ? tx.type : 'expense',
      options: [
        { value: 'expense', label: 'Расход' },
        { value: 'income', label: 'Доход' },
      ],
    },
    { name: 'amount', label: 'Сумма', type: 'number', value: tx ? tx.amount : '', step: '0.01', min: '0.01' },
    {
      name: 'category_id', label: 'Категория', type: 'select', value: tx ? (tx.category_id ?? '') : '',
      options: [
        { value: '', label: 'Без категории' },
        ...expenseCats.map((c) => ({ value: c.id, label: c.name })),
        ...incomeCats.map((c) => ({ value: c.id, label: c.name })),
      ],
    },
    { name: 'date', label: 'Дата', type: 'date', value: tx ? tx.date : dateStr(new Date()) },
    { name: 'comment', label: 'Комментарий', type: 'text', value: tx ? tx.comment : '', full: true },
  ];
}

function txTypeChanged() {
  const typeSel = $('[data-field="type"]', $('#modalFields'));
  const catSel = $('[data-field="category_id"]', $('#modalFields'));
  if (!typeSel || !catSel) return;
  const cats = state.categories.filter((c) => c.type === typeSel.value);
  const prev = catSel.value;
  catSel.innerHTML = '<option value="">Без категории</option>' +
    cats.map((c) => `<option value="${c.id}" ${String(c.id) === prev ? 'selected' : ''}>${esc(c.name)}</option>`).join('');
}

$('#addTransactionBtn').onclick = async () => {
  await loadCategoriesCache();
  openFormModal({
    title: 'Новая транзакция',
    submitText: 'Создать',
    fields: formFieldsForTx(),
    onSubmit: async (values) => {
      const body = {
        type: values.type,
        amount: parseFloat(values.amount),
        category_id: values.category_id ? Number(values.category_id) : null,
        date: values.date,
        comment: values.comment,
      };
      await api('/api/transactions', { method: 'POST', body: JSON.stringify(body) });
      toast('Транзакция добавлена');
      loadTransactions();
      if (state.view === 'dashboard') loadDashboard();
    },
  });
  $('[data-field="type"]', $('#modalFields')).addEventListener('change', txTypeChanged);
};

$('#transactionsBody').onclick = async (e) => {
  const btn = e.target.closest('[data-action]');
  if (!btn) return;
  const row = btn.closest('tr');
  const id = row.dataset.id;
  const action = btn.dataset.action;

  if (action === 'edit') {
    try {
      const tx = await api(`/api/transactions/${id}`);
      await loadCategoriesCache();
      openFormModal({
        title: 'Редактирование транзакции',
        submitText: 'Сохранить',
        fields: formFieldsForTx(tx),
        onSubmit: async (values) => {
          const body = {
            type: values.type,
            amount: parseFloat(values.amount),
            category_id: values.category_id ? Number(values.category_id) : null,
            date: values.date,
            comment: values.comment,
          };
          await api(`/api/transactions/${id}`, { method: 'PUT', body: JSON.stringify(body) });
          toast('Изменения сохранены');
          loadTransactions();
        },
      });
      $('[data-field="type"]', $('#modalFields')).addEventListener('change', txTypeChanged);
    } catch (err) {
      toast(err.message, 'err');
    }
  } else if (action === 'delete') {
    openConfirm('Удалить эту транзакцию?', async () => {
      try {
        await api(`/api/transactions/${id}`, { method: 'DELETE' });
        toast('Транзакция удалена');
        loadTransactions();
        if (state.view === 'dashboard') loadDashboard();
      } catch (err) {
        toast(err.message, 'err');
      }
    });
  }
};

$('#filterType').onchange = (e) => { state.filters.type = e.target.value; loadTransactions(); };
$('#filterCategory').onchange = (e) => { state.filters.category = e.target.value; loadTransactions(); };
$('#filterFrom').onchange = (e) => { state.filters.from = e.target.value; loadTransactions(); };
$('#filterTo').onchange = (e) => { state.filters.to = e.target.value; loadTransactions(); };
$('#filterReset').onclick = () => {
  state.filters = { type: '', category: '', from: '', to: '' };
  $('#filterType').value = '';
  $('#filterCategory').value = '';
  $('#filterFrom').value = '';
  $('#filterTo').value = '';
  loadTransactions();
};

/* ---------- Категории ---------- */

async function loadCategories() {
  const grid = $('#categoriesGrid');
  grid.innerHTML = '';
  ['', '', ''].forEach(() => {
    const sk = document.createElement('div');
    sk.className = 'skeleton skeleton--card';
    grid.appendChild(sk);
  });
  try {
    state.categories = await api('/api/categories');
    if (!state.categories.length) {
      grid.innerHTML = '<div class="empty" style="grid-column:1/-1"><span class="empty__icon">∅</span><p>Категорий пока нет — создайте первую</p></div>';
      return;
    }
    grid.innerHTML = state.categories.map((c) => `
      <div class="cat-card" data-id="${c.id}">
        <div class="cat-card__swatch" style="background:${esc(c.color)}"></div>
        <div class="cat-card__info">
          <div class="cat-card__name">${esc(c.name)}</div>
          <span class="type-badge type-badge--${c.type === 'income' ? 'income' : 'expense'}">${c.type === 'income' ? 'Доход' : 'Расход'}</span>
        </div>
        <div class="row-actions">
          <button class="btn btn--icon" data-action="edit" aria-label="Редактировать">
            <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><path d="M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 0 0 0-1.41l-2.34-2.34a1 1 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z" fill="currentColor"/></svg>
          </button>
          <button class="btn btn--icon" data-action="delete" aria-label="Удалить">
            <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><path d="M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z" fill="currentColor"/></svg>
          </button>
        </div>
      </div>`).join('');
  } catch (err) {
    grid.innerHTML = `<div class="empty" style="grid-column:1/-1"><span class="empty__icon">⚠</span><p>${esc(err.message)}</p></div>`;
  }
}

$('#addCategoryBtn').onclick = () => {
  openFormModal({
    title: 'Новая категория',
    submitText: 'Создать',
    fields: [
      { name: 'name', label: 'Название', type: 'text' },
      {
        name: 'type', label: 'Тип', type: 'select', value: 'expense',
        options: [
          { value: 'expense', label: 'Расход' },
          { value: 'income', label: 'Доход' },
        ],
      },
      { name: 'color', label: 'Цвет', type: 'palette', value: '#87A9FF', full: true },
    ],
    onSubmit: async (values) => {
      await api('/api/categories', {
        method: 'POST',
        body: JSON.stringify({ name: values.name, type: values.type, color: values.color }),
      });
      toast('Категория добавлена');
      loadCategories();
    },
  });
};

$('#categoriesGrid').onclick = (e) => {
  const btn = e.target.closest('[data-action]');
  if (!btn) return;
  const card = btn.closest('.cat-card');
  const id = card.dataset.id;
  const action = btn.dataset.action;

  if (action === 'edit') {
    const cat = state.categories.find((c) => c.id === Number(id));
    if (!cat) return;
    openFormModal({
      title: 'Редактирование категории',
      submitText: 'Сохранить',
      fields: [
        { name: 'name', label: 'Название', type: 'text', value: cat.name },
        {
          name: 'type', label: 'Тип', type: 'select', value: cat.type,
          options: [
            { value: 'expense', label: 'Расход' },
            { value: 'income', label: 'Доход' },
          ],
        },
        { name: 'color', label: 'Цвет', type: 'palette', value: cat.color, full: true },
      ],
      onSubmit: async (values) => {
        await api(`/api/categories/${id}`, {
          method: 'PUT',
          body: JSON.stringify({
            name: values.name,
            type: values.type,
            color: values.color || cat.color,
          }),
        });
        toast('Категория обновлена');
        loadCategories();
      },
    });
  } else if (action === 'delete') {
    openConfirm('Удалить категорию? Транзакции останутся без категории.', async () => {
      try {
        await api(`/api/categories/${id}`, { method: 'DELETE' });
        toast('Категория удалена');
        loadCategories();
      } catch (err) {
        toast(err.message, 'err');
      }
    });
  }
};

/* ---------- Настройки ---------- */

async function loadSettings() {
  try {
    state.settings = await api('/api/settings');
  } catch (err) {
    toast(err.message, 'err');
    return;
  }
  $('#taxEnabledInput').checked = state.settings.tax_enabled;
  $('#taxEnabledLabel').textContent = state.settings.tax_enabled ? 'Включено' : 'Выключено';
  $('#taxRateInput').value = Math.round(state.settings.tax_rate * 100 * 10) / 10;
  const today = new Date();
  const first = new Date(today.getFullYear(), today.getMonth(), 1);
  $('#taxFrom').value = dateStr(first);
  $('#taxTo').value = dateStr(today);
}

$('#taxEnabledInput').onchange = (e) => {
  const on = e.target.checked;
  $('#taxEnabledLabel').textContent = on ? 'Включено' : 'Выключено';
};

$('#saveSettingsBtn').onclick = async () => {
  const ratePct = parseFloat($('#taxRateInput').value);
  if (!(ratePct >= 0) || ratePct > 100) {
    toast('Ставка должна быть от 0 до 100%', 'err');
    return;
  }
  try {
    state.settings = await api('/api/settings', {
      method: 'PUT',
      body: JSON.stringify({
        tax_enabled: $('#taxEnabledInput').checked,
        tax_rate: ratePct / 100,
      }),
    });
    $('#taxRateInput').value = Math.round(state.settings.tax_rate * 100 * 10) / 10;
    toast('Настройки сохранены');
  } catch (err) {
    toast(err.message, 'err');
  }
};

$('#calcTaxBtn').onclick = async () => {
  const from = $('#taxFrom').value;
  const to = $('#taxTo').value;
  if (!from || !to) {
    toast('Укажите период', 'err');
    return;
  }
  const resultEl = $('#taxResult');
  resultEl.hidden = false;
  resultEl.innerHTML = '<div class="skeleton" style="grid-column:1/-1"></div>';
  try {
    const r = await api(`/api/taxes/calculate${qs({ from, to })}`);
    if (r.enabled) {
      resultEl.innerHTML = `
        <div><div class="tax-result__label">Доходы за период</div><div class="tax-result__value">${fmtMoney(r.total_income)}</div></div>
        <div><div class="tax-result__label">Ставка</div><div class="tax-result__value">${Math.round(r.tax_rate * 100)}%</div></div>
        <div><div class="tax-result__label">Налог</div><div class="tax-result__value" style="color:var(--primary)">${fmtMoney(r.tax_amount)}</div></div>`;
    } else {
      resultEl.innerHTML = `<div style="grid-column:1/-1;color:var(--text-muted)">${esc(r.message || 'Расчёт налогов отключён')}</div>`;
    }
  } catch (err) {
    resultEl.innerHTML = `<div style="grid-column:1/-1;color:var(--expense)">${esc(err.message)}</div>`;
  }
};

/* ---------- запуск ---------- */

(async function init() {
  renderMonthLabel();
  checkHealth();
  await loadCategoriesCache();
  await loadSettings();
  showView('dashboard');
})();
