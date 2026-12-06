(() => {
  const form = document.getElementById('bill-payment-form');
  if (!form) return;
  const reference = document.getElementById('pay-reference');
  const update = () => {
    const transfer = form.querySelector('input[name="paymentMethod"]:checked')?.value === 'BANK_TRANSFER';
    reference.required = transfer;
    reference.closest('.field').hidden = !transfer;
  };
  form.querySelectorAll('input[name="paymentMethod"]').forEach(radio => radio.addEventListener('change', update));
  update();
})();
