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
  const shell = sidebar?.closest('.app-shell');
  const appMain = shell?.querySelector('.app-main');
  if (sidebar && toggle && overlay && shell && appMain) {
    const close = sidebar.querySelector('.drawer-close');
    const media = matchMedia('(max-width:900px)');
    const storageKey = 'ambergris.sidebar.collapsed';
    let desktopCollapsed = false;
    try { desktopCollapsed = localStorage.getItem(storageKey) === 'true'; } catch { /* Storage may be unavailable. */ }

    function updateToggle() {
      const expanded = media.matches ? sidebar.classList.contains('open') : !desktopCollapsed;
      const label = media.matches ? (expanded ? 'Đóng menu' : 'Mở menu')
        : (expanded ? 'Ẩn menu' : 'Hiện menu');
      toggle.setAttribute('aria-expanded', String(expanded));
      toggle.setAttribute('aria-label', label);
      toggle.title = label;
    }

    function setDrawer(open, restoreFocus = true) {
      sidebar.classList.toggle('open', open);
      overlay.classList.toggle('open', open);
      sidebar.inert = !open;
      appMain.inert = open;
      document.body.classList.toggle('drawer-open', open);
      updateToggle();
      if (open) close.focus();
      else if (restoreFocus) toggle.focus();
    }

    function setDesktopCollapsed(collapsed) {
      desktopCollapsed = collapsed;
      shell.classList.toggle('sidebar-collapsed', collapsed);
      sidebar.inert = collapsed;
      updateToggle();
      try { localStorage.setItem(storageKey, String(collapsed)); } catch { /* Storage may be unavailable. */ }
    }

    function syncMode() {
      const focusWasInSidebar = sidebar.contains(document.activeElement);
      if (media.matches) {
        shell.classList.remove('sidebar-collapsed');
        setDrawer(false, false);
      } else {
        sidebar.classList.remove('open');
        overlay.classList.remove('open');
        document.body.classList.remove('drawer-open');
        appMain.inert = false;
        shell.classList.toggle('sidebar-collapsed', desktopCollapsed);
        sidebar.inert = desktopCollapsed;
        updateToggle();
      }
      if (focusWasInSidebar && (media.matches || desktopCollapsed)) toggle.focus();
    }

    toggle.addEventListener('click', () => {
      if (media.matches) setDrawer(!sidebar.classList.contains('open'));
      else setDesktopCollapsed(!desktopCollapsed);
    });
    close.addEventListener('click', () => setDrawer(false));
    overlay.addEventListener('click', () => setDrawer(false));
    media.addEventListener('change', syncMode);
    document.addEventListener('keydown', event => {
      if (event.key === 'Escape' && media.matches && sidebar.classList.contains('open')) setDrawer(false);
    });
    sidebar.querySelector('.active')?.setAttribute('aria-current', 'page');
    sidebar.querySelector('.skip-link')?.addEventListener('click', () => {
      if (media.matches && sidebar.classList.contains('open')) setDrawer(false, false);
      const main = document.querySelector('#main');
      main.tabIndex = -1;
      main.focus();
    });
    syncMode();
  }
  const menuImageInput = document.querySelector('#image-file');
  const menuImagePreview = document.querySelector('[data-menu-image-preview]');
  if (menuImageInput && menuImagePreview) {
    const image = menuImagePreview.querySelector('img');
    const existingUrl = image?.getAttribute('src');
    let objectUrl;
    menuImageInput.addEventListener('change', () => {
      if (objectUrl) URL.revokeObjectURL(objectUrl);
      const file = menuImageInput.files?.[0];
      if (file && image) {
        objectUrl = URL.createObjectURL(file);
        image.src = objectUrl;
        menuImagePreview.hidden = false;
        const removeImage = document.querySelector('#removeImage');
        if (removeImage) removeImage.checked = false;
      } else if (image && existingUrl) {
        image.src = existingUrl;
        menuImagePreview.hidden = false;
      } else {
        image?.removeAttribute('src');
        menuImagePreview.hidden = true;
      }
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
