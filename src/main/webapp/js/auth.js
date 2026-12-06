/**
 * Client-side validation, inline error feedback, and show/hide password toggles
 * for login.html and register.html.
 */
const AuthUI = (() => {
  const EMAIL_REGEX = /^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/;
  const PHONE_REGEX = /^[0-9]{10,15}$/;

  function bindPasswordToggles() {
    document.querySelectorAll('.toggle-password').forEach(btn => {
      btn.addEventListener('click', () => {
        const target = document.getElementById(btn.dataset.target);
        if (!target) return;
        const hidden = target.type === 'password';
        target.type = hidden ? 'text' : 'password';
        btn.textContent = hidden ? 'Hide' : 'Show';
        btn.setAttribute('aria-label', hidden ? 'Hide password' : 'Show password');
      });
    });
  }

  function setFieldError(inputId, message) {
    const input = document.getElementById(inputId);
    const errEl = document.getElementById(`${inputId}-error`);
    if (input) {
      if (message) input.classList.add('input-invalid');
      else input.classList.remove('input-invalid');
    }
    if (errEl) errEl.textContent = message || '';
  }

  function showFormAlert(alertId, message, type = 'error') {
    const el = document.getElementById(alertId);
    if (!el) return;
    if (!message) {
      el.className = 'form-alert';
      el.textContent = '';
      return;
    }
    el.className = `form-alert show ${type}`;
    el.textContent = message;
  }

  function validateEmail(email) {
    return EMAIL_REGEX.test((email || '').trim());
  }

  function validatePhone(phone) {
    return PHONE_REGEX.test((phone || '').trim());
  }

  return {
    bindPasswordToggles,
    setFieldError,
    showFormAlert,
    validateEmail,
    validatePhone
  };
})();
