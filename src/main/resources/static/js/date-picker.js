(() => {
  if (typeof window.flatpickr !== 'function') return;

  const dateTimeFormat = 'Y-m-d\\TH:i';
  const locale = window.flatpickr.l10ns.vn;

  function positionInDialog(instance) {
    if (!instance.altInput || !instance.calendarContainer.classList.contains('open')) return;
    const calendar = instance.calendarContainer;
    const input = instance.altInput.getBoundingClientRect();
    const width = calendar.offsetWidth || 308;
    const height = calendar.offsetHeight || 340;
    const edge = 10;
    if (window.innerWidth <= 640) {
      calendar.style.setProperty('--calendar-left', `${Math.max(edge, (window.innerWidth - width) / 2)}px`);
      calendar.style.setProperty('--calendar-top', `${Math.max(edge, window.innerHeight - height - edge)}px`);
      return;
    }
    const left = Math.max(edge, Math.min(input.left, window.innerWidth - width - edge));
    const below = input.bottom + 8;
    const top = below + height <= window.innerHeight - edge
      ? below : Math.max(edge, input.top - height - 8);
    calendar.style.setProperty('--calendar-left', `${left}px`);
    calendar.style.setProperty('--calendar-top', `${top}px`);
  }

  document.querySelectorAll('input[data-date-picker]').forEach(input => {
    const isDateTime = input.dataset.datePicker === 'datetime';
    const dialog = input.closest('dialog');
    const control = input.closest('.date-picker-control');
    const picker = window.flatpickr(input, {
      locale,
      dateFormat: isDateTime ? dateTimeFormat : 'Y-m-d',
      altInput: true,
      altFormat: isDateTime ? 'd/m/Y H:i' : 'd/m/Y',
      ariaDateFormat: 'l, j F Y',
      enableTime: isDateTime,
      time_24hr: true,
      minuteIncrement: 1,
      disableMobile: true,
      allowInput: false,
      appendTo: dialog || undefined,
      onReady: (_, __, instance) => {
        const visible = instance.altInput;
        if (!visible) return;
        visible.id = `${input.id}-display`;
        visible.required = input.required;
        visible.placeholder = isDateTime ? 'Chọn ngày và giờ' : 'Chọn ngày';
        visible.setAttribute('autocomplete', 'off');
        const label = input.closest('.field')?.querySelector(`label[for="${input.id}"]`);
        if (label) label.htmlFor = visible.id;
      },
      onOpen: (_, __, instance) => {
        if (input.hasAttribute('data-min-now')) instance.set('minDate', new Date());
        if (dialog) requestAnimationFrame(() => positionInDialog(instance));
      },
      onMonthChange: (_, __, instance) => {
        if (dialog) requestAnimationFrame(() => positionInDialog(instance));
      },
      onChange: () => input.dispatchEvent(new Event('change', { bubbles: true })),
    });

    control?.classList.add('date-picker-enabled');
    control?.querySelector('[data-date-picker-trigger]')?.addEventListener('click', event => {
      event.preventDefault();
      event.stopPropagation();
      picker.open();
    });
    if (dialog) {
      dialog.querySelector('.reservation-modal-content')?.addEventListener('scroll', () => positionInDialog(picker), { passive: true });
      dialog.addEventListener('close', () => picker.close());
      window.addEventListener('resize', () => positionInDialog(picker));
      window.visualViewport?.addEventListener('resize', () => positionInDialog(picker));
    }
  });
})();
