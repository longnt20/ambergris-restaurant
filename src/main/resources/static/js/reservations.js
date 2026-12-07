(() => {
  const dialog = document.getElementById('reservation-create-dialog');
  if (!dialog) return;

  const form = document.getElementById('reservation-create-form');
  const modeInput = form.elements.namedItem('customerMode');
  const search = dialog.querySelector('[data-customer-search]');
  const select = dialog.querySelector('[data-customer-select]');
  const count = dialog.querySelector('[data-customer-count]');
  const customers = [...select.options].slice(1).map(option => ({
    value: option.value,
    label: option.textContent
  }));
  let opener = null;

  function normalize(value) {
    return value.normalize('NFD').replace(/[\u0300-\u036f]/g, '')
      .replace(/[đĐ]/g, 'd').toLocaleLowerCase('vi').trim();
  }

  function filterCustomers() {
    const query = normalize(search.value);
    const selected = select.value;
    const matches = customers.filter(customer => normalize(customer.label).includes(query));
    select.replaceChildren(new Option('Chọn khách hàng', ''));
    matches.forEach(customer => select.add(new Option(customer.label, customer.value)));
    select.value = matches.some(customer => customer.value === selected) ? selected : '';
    count.textContent = matches.length ? `${matches.length} khách phù hợp` : 'Không tìm thấy khách hàng phù hợp';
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
    select.required = next === 'EXISTING';
    form.elements.namedItem('newCustomerName').required = next === 'NEW';
    if (focus) (next === 'NEW' ? form.elements.namedItem('newCustomerName') : search).focus();
  }

  function openDialog(button = null) {
    opener = button;
    if (!dialog.open) dialog.showModal();
    const invalid = dialog.querySelector('.field-error, .notice-warning');
    if (invalid) invalid.scrollIntoView({ block: 'nearest' });
    else search.focus();
  }

  search.addEventListener('input', filterCustomers);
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
  setMode(modeInput.value);
  if (dialog.dataset.openOnLoad === 'true') openDialog();
})();
