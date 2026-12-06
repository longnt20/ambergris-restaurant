document.querySelectorAll('[data-toggle-password]').forEach(button=>button.addEventListener('click',()=>{const input=document.getElementById(button.getAttribute('aria-controls'));if(!input)return;const visible=input.type==='text';input.type=visible?'password':'text';button.setAttribute('aria-label',visible?'Hiện mật khẩu':'Ẩn mật khẩu');button.setAttribute('aria-pressed',String(!visible));}));
const loginNotice = new URLSearchParams(window.location.search);
if (loginNotice.has('activated') || loginNotice.has('revoked')) {
  const target = document.querySelector('.auth-form > p');
  if (target) {
    const notice = document.createElement('div');
    notice.className = loginNotice.has('activated') ? 'auth-alert success' : 'auth-alert';
    notice.role = 'status';
    notice.textContent = loginNotice.has('activated') ? 'Đã kích hoạt tài khoản. Vui lòng đăng nhập.' : 'Phiên đăng nhập đã hết hiệu lực. Vui lòng đăng nhập lại.';
    target.insertAdjacentElement('afterend', notice);
  }
}
const registrationPassword=document.getElementById('password-strength');if(registrationPassword){const input=document.getElementById('password');input?.addEventListener('input',()=>{const value=input.value;const kinds=[/[a-z]/.test(value),/[A-Z]/.test(value),/[0-9]/.test(value),/[^A-Za-z0-9]/.test(value)].filter(Boolean).length;registrationPassword.textContent=value.length<12?'Cần ít nhất 12 ký tự.':kinds<3?'Nên dùng chữ hoa, chữ thường, số và ký tự đặc biệt.':'Mật khẩu có độ đa dạng tốt.';});}
