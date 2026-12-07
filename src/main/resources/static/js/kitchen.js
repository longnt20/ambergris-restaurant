(() => {
  const board = document.getElementById('kitchen-board');
  if (!board) return;
  const connection = document.getElementById('kitchen-connection');
  const updateWaits = () => {
    document.querySelectorAll('[data-ordered-at]').forEach(element => {
      const orderedAt = new Date(element.dataset.orderedAt).getTime();
      if (Number.isNaN(orderedAt)) return;
      const minutes = Math.max(0, Math.floor((Date.now() - orderedAt) / 60000));
      element.textContent = `${minutes} phút chờ`;
    });
  };
  let loading = false;
  const refresh = async () => {
    if (loading || document.hidden || board.contains(document.activeElement)) return;
    loading = true;
    try {
      const response = await fetch(new URL('kitchen/board', document.baseURI), { cache: 'no-store' });
      if (!response.ok) throw new Error('Không thể tải bảng bếp.');
      const documentFragment = new DOMParser().parseFromString(await response.text(), 'text/html');
      const next = documentFragment.getElementById('kitchen-board');
      if (!next) throw new Error('Phiên đăng nhập đã hết hiệu lực. Vui lòng tải lại trang.');
      if (!board.contains(document.activeElement)) board.replaceChildren(...next.children);
      connection.textContent = '';
      updateWaits();
    } catch (error) {
      connection.textContent = error.message || 'Không thể cập nhật bảng bếp. Vui lòng tải lại trang.';
    } finally {
      loading = false;
    }
  };
  updateWaits();
  setInterval(updateWaits, 30000);
  setInterval(refresh, 15000);
  document.addEventListener('visibilitychange', () => { if (!document.hidden) refresh(); });
})();
