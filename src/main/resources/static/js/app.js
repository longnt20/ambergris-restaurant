(() => {
  const confirmedForms = new WeakSet();
  function confirmAction(form) {
    let dialog = document.getElementById('stitch-confirm-dialog');
    if (!dialog) {
      dialog = document.createElement('dialog');
      dialog.id = 'stitch-confirm-dialog';
      dialog.className = 'stitch-dialog';
      dialog.innerHTML = '<h2>Xác nhận thao tác</h2><p data-confirm-message></p><div class="stitch-dialog-actions"><button type="button" class="btn btn-outline" data-confirm-cancel>Hủy</button><button type="button" class="btn btn-primary" data-confirm-accept>Xác nhận</button></div>';
      document.body.append(dialog);
    }
    dialog.querySelector('[data-confirm-message]').textContent = form.dataset.confirm;
    const cancel = dialog.querySelector('[data-confirm-cancel]');
    const accept = dialog.querySelector('[data-confirm-accept]');
    const onCancel = () => dialog.close();
    const onAccept = () => { dialog.close(); confirmedForms.add(form); form.requestSubmit(); };
    cancel.addEventListener('click', onCancel, { once: true });
    accept.addEventListener('click', onAccept, { once: true });
    dialog.addEventListener('close', () => {
      cancel.removeEventListener('click', onCancel);
      accept.removeEventListener('click', onAccept);
    }, { once: true });
    dialog.showModal();
    cancel.focus();
  }
  const sidebar = document.querySelector('.sidebar');
  const toggle = document.querySelector('[data-sidebar-toggle]');
  const overlay = document.querySelector('.overlay');
  if (sidebar && toggle && overlay) {
    const close = sidebar.querySelector('.drawer-close');
    const media = matchMedia('(max-width:900px)');
    function setDrawer(open, restoreFocus = true) {
      sidebar.classList.toggle('open', open);
      overlay.classList.toggle('open', open);
      toggle.setAttribute('aria-expanded', String(open));
      document.querySelector('.app-main').inert = open;
      document.body.classList.toggle('drawer-open', open);
      if (open) close.focus();
      else if (restoreFocus) toggle.focus();
    }
    toggle.addEventListener('click', () => setDrawer(true));
    close.addEventListener('click', () => setDrawer(false));
    overlay.addEventListener('click', () => setDrawer(false));
    media.addEventListener('change', () => setDrawer(false, false));
    document.addEventListener('keydown', event => {
      if (event.key === 'Escape' && sidebar.classList.contains('open')) setDrawer(false);
    });
    sidebar.querySelector('.active')?.setAttribute('aria-current', 'page');
    sidebar.querySelector('.skip-link')?.addEventListener('click', () => {
      if (sidebar.classList.contains('open')) setDrawer(false, false);
      const main = document.querySelector('#main');
      main.tabIndex = -1;
      main.focus();
    });
  }
  document.addEventListener('submit', event => {
    const form = event.target;
    if (!(form instanceof HTMLFormElement)) return;
    if (form.dataset.confirm && !confirmedForms.has(form)) {
      event.preventDefault();
      confirmAction(form);
      return;
    }
    confirmedForms.delete(form);
    if (!event.defaultPrevented && form.hasAttribute('data-prevent-double-submit')) {
      const submit = form.querySelector('[type=submit]');
      if (submit) submit.disabled = true;
    }
  });
  const showFlashToasts = () => {
    document.querySelectorAll('[data-app-toast]').forEach(element => {
      const error = element.dataset.appToast === 'error';
      if (window.bootstrap?.Toast) {
        bootstrap.Toast.getOrCreateInstance(element, { autohide: !error, delay: 5500 }).show();
      } else {
        element.classList.add('show');
        element.querySelector('[data-bs-dismiss="toast"]')?.addEventListener('click', () => element.remove());
      }
    });
  };
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', showFlashToasts, { once: true });
  else showFlashToasts();
})();
