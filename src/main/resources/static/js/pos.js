(() => {
  const page = document.querySelector('.pos-page');
  if (!page) return;
  const form = document.getElementById('pos-order-form');
  const cartRoot = document.getElementById('pos-cart-lines');
  const total = document.getElementById('pos-total');
  const mobileTotal = document.getElementById('pos-mobile-total');
  const submit = document.getElementById('pos-submit');
  const mobileSubmit = document.getElementById('pos-mobile-submit');
  const storageKey = `ambergris-pos-${page.dataset.sessionId}`;
  const cart = new Map();
  const prices = new Map();
  const formatter = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 2 });
  const money = value => `${formatter.format(value)} ₫`;
  const element = (tag, className, text) => {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
  };
  const save = () => {
    try { sessionStorage.setItem(storageKey, JSON.stringify([...cart.values()])); } catch (_) { /* private mode */ }
  };

  document.querySelectorAll('.pos-add').forEach(button => {
    prices.set(button.dataset.itemId, {
      name: button.dataset.itemName,
      price: Number(button.dataset.price),
      unit: button.dataset.unit
    });
    button.addEventListener('click', () => {
      const id = button.dataset.itemId;
      const current = cart.get(id);
      if (current) current.quantity = String((Number(current.quantity) + (current.unit === 'KG' ? 0.1 : 1)).toFixed(current.unit === 'KG' ? 3 : 0));
      else cart.set(id, { id, name: button.dataset.itemName, price: Number(button.dataset.price),
        unit: button.dataset.unit, quantity: '1', note: '' });
      save();
      render();
    });
  });

  if (document.getElementById('pos-success')) {
    try { sessionStorage.removeItem(storageKey); } catch (_) { /* private mode */ }
  } else {
    try {
      const stored = JSON.parse(sessionStorage.getItem(storageKey) || '[]');
      if (Array.isArray(stored)) for (const line of stored) {
        if (line && line.id && line.unit && line.name) {
          const current = prices.get(String(line.id));
          cart.set(String(line.id), { id: String(line.id), name: current?.name || String(line.name),
            price: current?.price ?? Number(line.price), unit: current?.unit || String(line.unit),
            quantity: String(line.quantity || '1'), note: String(line.note || '') });
        }
      }
    } catch (_) { /* no valid saved draft */ }
  }

  function updateTotals() {
    const subtotal = [...cart.values()].reduce((sum, line) => sum + (Number(line.quantity) || 0) * Number(line.price), 0);
    total.textContent = money(subtotal);
    if (mobileTotal) mobileTotal.textContent = money(subtotal);
    const unavailable = submit.hasAttribute('data-readonly');
    submit.disabled = unavailable || cart.size === 0;
    if (mobileSubmit) mobileSubmit.disabled = cart.size === 0;
  }

  function render() {
    cartRoot.replaceChildren();
    if (!cart.size) cartRoot.append(element('p', 'pos-cart-empty', 'Chọn món từ thực đơn để bắt đầu đợt gọi mới.'));
    let index = 0;
    for (const line of cart.values()) {
      const row = element('div', 'pos-cart-line');
      const heading = element('div', 'pos-cart-line-heading');
      const name = element('div');
      name.append(element('strong', '', line.name), element('small', '', `${money(line.price)} / ${line.unit === 'KG' ? 'kg' : line.unit}`));
      const lineTotal = element('strong', 'pos-line-total', money(Number(line.price) * Number(line.quantity)));
      heading.append(name, lineTotal);
      const controls = element('div', 'pos-cart-controls');
      const itemId = element('input');
      itemId.type = 'hidden'; itemId.name = `items[${index}].itemId`; itemId.value = line.id;
      const qtyLabel = element('label', 'visually-hidden', `Số lượng ${line.name}`);
      const qty = element('input', 'pos-qty');
      qty.id = `pos-qty-${index}`; qty.name = `items[${index}].quantity`;
      qty.type = 'number'; qty.min = line.unit === 'KG' ? '0.001' : '1';
      qty.step = line.unit === 'KG' ? '0.001' : '1'; qty.max = '9999999.999';
      qty.required = true; qty.value = line.quantity;
      qtyLabel.htmlFor = qty.id;
      qty.addEventListener('input', () => { line.quantity = qty.value; lineTotal.textContent = money(Number(line.price) * Number(line.quantity)); save(); updateTotals(); });
      const noteLabel = element('label', 'visually-hidden', `Ghi chú ${line.name}`);
      const note = element('input', 'pos-line-note');
      note.id = `pos-note-${index}`; note.name = `items[${index}].note`;
      note.type = 'text'; note.maxLength = 500; note.placeholder = 'Ghi chú món'; note.value = line.note;
      noteLabel.htmlFor = note.id;
      note.addEventListener('input', () => { line.note = note.value; save(); });
      const remove = element('button', 'pos-remove', '×');
      remove.type = 'button'; remove.setAttribute('aria-label', `Xóa ${line.name}`);
      remove.addEventListener('click', () => { cart.delete(line.id); save(); render(); });
      controls.append(itemId, qtyLabel, qty, noteLabel, note, remove);
      row.append(heading, controls);
      cartRoot.append(row);
      index += 1;
    }
    updateTotals();
  }

  if (submit.disabled) submit.setAttribute('data-readonly', '');
  form.addEventListener('submit', event => {
    if (!cart.size) {
      event.preventDefault();
      cartRoot.scrollIntoView({ behavior: 'smooth', block: 'center' });
      return;
    }
    if (!form.checkValidity()) return;
    submit.disabled = true;
    if (mobileSubmit) mobileSubmit.disabled = true;
  });
  render();
  const updateWaits = () => {
    document.querySelectorAll('.pos-line-wait[data-ordered-at]').forEach(element => {
      const orderedAt = new Date(element.dataset.orderedAt).getTime();
      if (Number.isNaN(orderedAt)) return;
      element.textContent = `${Math.max(0, Math.floor((Date.now() - orderedAt) / 60000))} phút chờ`;
    });
  };
  updateWaits();
  setInterval(updateWaits, 30000);
  const rounds = document.getElementById('pos-rounds');
  if (rounds) {
    const refreshStatus = element('p', 'pos-refresh-status');
    refreshStatus.setAttribute('role', 'status');
    rounds.after(refreshStatus);
    let loading = false;
    const refreshRounds = async () => {
      if (loading || document.hidden || rounds.contains(document.activeElement)) return;
      loading = true;
      try {
        const response = await fetch(new URL('orders/rounds', document.baseURI), { cache: 'no-store' });
        if (!response.ok) throw new Error('Không thể cập nhật trạng thái món.');
        const fragment = new DOMParser().parseFromString(await response.text(), 'text/html');
        const next = fragment.getElementById('pos-rounds');
        if (!next) throw new Error('Phiên đăng nhập đã hết hiệu lực. Vui lòng tải lại trang.');
        if (!rounds.contains(document.activeElement)) rounds.replaceChildren(...next.children);
        refreshStatus.textContent = '';
        updateWaits();
      } catch (error) {
        refreshStatus.textContent = error.message || 'Không thể cập nhật trạng thái món.';
      } finally {
        loading = false;
      }
    };
    setInterval(refreshRounds, 15000);
    document.addEventListener('visibilitychange', () => { if (!document.hidden) refreshRounds(); });
  }
})();
