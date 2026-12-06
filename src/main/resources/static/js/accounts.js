const copyInvite = document.querySelector('[data-copy-invite]');
copyInvite?.addEventListener('click', async () => {
  const input = document.getElementById('invitation-link');
  if (!input) return;
  const absolute = new URL(input.value, window.location.origin).href;
  try { await navigator.clipboard.writeText(absolute); copyInvite.textContent = 'Đã sao chép'; }
  catch { input.value = absolute; input.select(); copyInvite.textContent = 'Chọn liên kết để sao chép'; }
});
