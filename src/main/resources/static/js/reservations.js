(() => {
  const dialog = document.getElementById('reservation-create-dialog');
  if (!dialog) return;

  const form = document.getElementById('reservation-create-form');
  const modeInput = form.elements.namedItem('customerMode');
  const search = dialog.querySelector('[data-customer-search]');
  const customerId = form.elements.namedItem('customerId');
  const count = dialog.querySelector('[data-customer-count]');
  const picker = dialog.querySelector('[data-customer-picker]');
  const results = dialog.querySelector('[data-customer-results]');
  const selected = dialog.querySelector('[data-customer-selected]');
  const customers = [...dialog.querySelectorAll('[data-customer-result]')];
  const arrivalInput = form.elements.namedItem('arrivalTime');
  const endInput = form.elements.namedItem('expectedEndTime');
  let opener = null;

  function localDateTime(date) {
    const pad = value => String(value).padStart(2, '0');
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
  }

  function setDate(input, value) {
    if (input._flatpickr) input._flatpickr.setDate(value, false, 'Y-m-d\\TH:i');
    else input.value = value;
  }

  function setMinimum(input, date) {
    input.min = localDateTime(date);
    input._flatpickr?.set('minDate', date);
  }

  function updateTimes() {
    const earliest = new Date(Date.now() + 60_000);
    setMinimum(arrivalInput, earliest);
    if (!arrivalInput.value) setDate(arrivalInput, localDateTime(new Date(Date.now() + 30 * 60_000)));
    const endMinimum = new Date(arrivalInput.value);
    if (!Number.isNaN(endMinimum.getTime())) {
      endMinimum.setMinutes(endMinimum.getMinutes() + 1);
      setMinimum(endInput, endMinimum);
    }
    if (!endInput.value || endInput.value <= arrivalInput.value) {
      const expected = new Date(arrivalInput.value);
      if (!Number.isNaN(expected.getTime())) {
        expected.setHours(expected.getHours() + 2);
        setDate(endInput, localDateTime(expected));
      }
    }
  }

  function normalize(value) {
    return value.normalize('NFD').replace(/[\u0300-\u036f]/g, '')
      .replace(/[đĐ]/g, 'd').toLocaleLowerCase('vi').trim();
  }

  function filterCustomers() {
    count.classList.remove('field-error');
    const query = normalize(search.value);
    const matches = query ? customers.filter(customer =>
      normalize(`${customer.dataset.customerName} ${customer.dataset.customerPhone || ''}`).includes(query)) : [];
    customers.forEach(customer => {
      customer.hidden = !matches.slice(0, 8).includes(customer);
    });
    results.hidden = matches.length === 0;
    count.textContent = !query ? 'Nhập tên hoặc số điện thoại để tìm khách hàng.'
      : matches.length ? `${matches.length} khách phù hợp${matches.length > 8 ? ' · Hiển thị 8 kết quả đầu' : ''}`
        : 'Không tìm thấy khách hàng phù hợp.';
  }

  function selectCustomer(customer, focus = true) {
    customerId.value = customer.dataset.customerId;
    dialog.querySelector('[data-selected-name]').textContent = customer.dataset.customerName;
    dialog.querySelector('[data-selected-phone]').textContent =
      customer.dataset.customerPhone || 'Chưa có số điện thoại';
    picker.hidden = true;
    selected.hidden = false;
    if (focus) dialog.querySelector('[data-change-customer]').focus();
  }

  function changeCustomer() {
    customerId.value = '';
    selected.hidden = true;
    picker.hidden = false;
    filterCustomers();
    search.focus();
  }

  function setMode(mode, focus = false) {
    const next = mode === 'NEW' ? 'NEW' : 'EXISTING';
    modeInput.value = next;
    dialog.querySelectorAll('[data-customer-mode]').forEach(tab => {
      const active = tab.dataset.customerMode === next;
      tab.setAttribute('aria-selected', String(active));
      tab.tabIndex = active ? 0 : -1;
    });
    dialog.querySelectorAll('[data-customer-panel]').forEach(panel => {
      const active = panel.dataset.customerPanel === next;
      panel.hidden = !active;
      panel.querySelectorAll('input,select').forEach(input => { input.disabled = !active; });
    });
    form.elements.namedItem('newCustomerName').required = next === 'NEW';
    if (focus) (next === 'NEW' ? form.elements.namedItem('newCustomerName') : search).focus();
  }

  function openDialog(button = null) {
    opener = button;
    updateTimes();
    if (!dialog.open) dialog.showModal();
    const invalid = dialog.querySelector('.field-error, .notice-warning');
    if (invalid) invalid.scrollIntoView({ block: 'nearest' });
    else if (modeInput.value === 'NEW') form.elements.namedItem('newCustomerName').focus();
    else (selected.hidden ? search : dialog.querySelector('[data-change-customer]')).focus();
  }

  search.addEventListener('input', filterCustomers);
  arrivalInput.addEventListener('change', updateTimes);
  search.addEventListener('keydown', event => {
    if (event.key === 'ArrowDown' && !results.hidden) {
      event.preventDefault();
      results.querySelector('[data-customer-result]:not([hidden])')?.focus();
    }
    if (event.key === 'Escape' && !results.hidden) {
      event.preventDefault();
      event.stopPropagation();
      results.hidden = true;
    }
  });
  customers.forEach(customer => customer.addEventListener('click', () => selectCustomer(customer)));
  dialog.querySelector('[data-change-customer]').addEventListener('click', changeCustomer);
  form.addEventListener('submit', event => {
    if (modeInput.value !== 'EXISTING' || customerId.value) return;
    event.preventDefault();
    count.textContent = 'Vui lòng tìm và chọn một khách hàng.';
    count.classList.add('field-error');
    picker.hidden = false;
    selected.hidden = true;
    search.focus();
  }, { capture: true });
  dialog.querySelectorAll('[data-customer-mode]').forEach(tab => {
    tab.addEventListener('click', () => setMode(tab.dataset.customerMode, true));
    tab.addEventListener('keydown', event => {
      if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return;
      event.preventDefault();
      setMode(tab.dataset.customerMode === 'NEW' ? 'EXISTING' : 'NEW', true);
    });
  });
  document.querySelectorAll('[data-open-reservation]').forEach(button =>
    button.addEventListener('click', () => openDialog(button)));
  dialog.querySelectorAll('[data-close-reservation]').forEach(button =>
    button.addEventListener('click', () => dialog.close()));
  dialog.addEventListener('click', event => {
    if (event.target === dialog) dialog.close();
  });
  dialog.addEventListener('close', () => opener?.focus());

  filterCustomers();
  const initiallySelected = customers.find(customer => customer.dataset.customerId === customerId.value);
  if (initiallySelected) selectCustomer(initiallySelected, false);
  setMode(modeInput.value);
  if (dialog.dataset.openOnLoad === 'true') openDialog();
})();
