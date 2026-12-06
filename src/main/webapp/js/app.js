/**
 * Shared frontend utilities: API wrapper, session management, toasts,
 * loading indicator, confirmation dialogs, and common navigation rendering.
 */
const RailApp = (() => {
  function ensureOverlays() {
    if (!document.getElementById('toast-container')) {
      const tc = document.createElement('div');
      tc.id = 'toast-container';
      document.body.appendChild(tc);
    }
    if (!document.getElementById('loading-overlay')) {
      const lo = document.createElement('div');
      lo.id = 'loading-overlay';
      lo.innerHTML = '<div class="spinner" aria-label="Loading"></div>';
      document.body.appendChild(lo);
    }
  }

  function showLoading(active) {
    ensureOverlays();
    const el = document.getElementById('loading-overlay');
    if (active) el.classList.add('active');
    else el.classList.remove('active');
  }

  function toast(message, type = 'info') {
    ensureOverlays();
    const container = document.getElementById('toast-container');
    const div = document.createElement('div');
    div.className = `toast ${type}`;
    div.textContent = message;
    container.appendChild(div);
    setTimeout(() => div.remove(), 3800);
  }

  async function api(url, options = {}) {
    const showSpin = options.silent !== true;
    if (showSpin) showLoading(true);
    try {
      const fetchOpts = {
        method: options.method || 'GET',
        credentials: 'same-origin',
        headers: {
          'Content-Type': 'application/json',
          ...(options.headers || {})
        }
      };
      if (options.body !== undefined) {
        fetchOpts.body = typeof options.body === 'string' ? options.body : JSON.stringify(options.body);
      }
      const res = await fetch(url, fetchOpts);
      const data = await res.json().catch(() => ({ success: false, message: 'Invalid server response' }));
      if (!res.ok || data.success === false) {
        const err = new Error(data.message || `Request failed (${res.status})`);
        err.status = res.status;
        throw err;
      }
      return data;
    } finally {
      if (showSpin) showLoading(false);
    }
  }

  async function getSession(silent = true) {
    try {
      const res = await api('api/auth/session', { silent });
      return res.data;
    } catch {
      return null;
    }
  }

  async function requireAuth(requiredRole = null) {
    const user = await getSession(true);
    if (!user) {
      const currentFile = window.location.pathname.split('/').pop() || (requiredRole === 'ADMIN' ? 'admin-dashboard.html' : 'dashboard.html');
      const target = currentFile + window.location.search;
      const loginPage = requiredRole === 'ADMIN' ? 'admin-login.html' : 'login.html';
      window.location.href = `${loginPage}?redirect=${encodeURIComponent(target)}`;
      return null;
    }
    if (requiredRole && user.role !== requiredRole) {
      toast('Access denied for your role.', 'error');
      window.location.href = user.role === 'ADMIN' ? 'admin-dashboard.html' : 'dashboard.html';
      return null;
    }
    return user;
  }

  async function logout() {
    try {
      await api('api/auth/logout', { method: 'POST' });
    } catch (_) {}
    window.location.href = 'login.html';
  }

  function renderNavbar(user, activePage = '') {
    const nav = document.getElementById('main-navbar');
    if (!nav) return;

    const links = [
      { href: 'index.html', label: 'Home', key: 'home' },
      { href: 'search-trains.html', label: 'Search Trains', key: 'trains' },
      { href: 'pnr-status.html', label: 'PNR Status', key: 'pnr' }
    ];

    if (user) {
      if (user.role === 'ADMIN') {
        links.push({ href: 'admin-dashboard.html', label: 'Admin Panel', key: 'admin' });
      } else {
        links.push({ href: 'dashboard.html', label: 'Dashboard', key: 'dashboard' });
        links.push({ href: 'my-bookings.html', label: 'My Bookings', key: 'bookings' });
      }
      links.push({ href: 'profile.html', label: user.name.split(' ')[0], key: 'profile' });
    } else {
      links.push({ href: 'login.html', label: 'Login', key: 'login' });
      links.push({ href: 'register.html', label: 'Register', key: 'register' });
    }

    nav.innerHTML = `
      <a class="brand" href="index.html">
        <img src="images/rail-logo.svg" alt="RailReserve Logo">
        <span>RailReserve India</span>
      </a>
      <button class="nav-toggle" type="button" id="nav-toggle-btn">&#9776;</button>
      <div class="nav-links" id="nav-links">
        ${links.map(l => `<a href="${l.href}" class="${l.key === activePage ? 'active' : ''}">${escapeHtml(l.label)}</a>`).join('')}
        ${user ? `<button type="button" class="btn btn-sm btn-primary" id="nav-logout-btn">Logout</button>` : ''}
      </div>
    `;

    const toggle = document.getElementById('nav-toggle-btn');
    if (toggle) {
      toggle.addEventListener('click', () => {
        document.getElementById('nav-links').classList.toggle('open');
      });
    }
    const logoutBtn = document.getElementById('nav-logout-btn');
    if (logoutBtn) logoutBtn.addEventListener('click', logout);
    renderFooter();
  }

  function renderFooter() {
    if (document.getElementById('rail-site-footer')) return;
    if (document.querySelector('.app-shell')) return;
    const footer = document.createElement('footer');
    footer.id = 'rail-site-footer';
    footer.className = 'site-footer';
    footer.innerHTML = `
      <div class="footer-grid">
        <div>
          <h4>RailReserve India</h4>
          <p style="font-size:0.88rem;line-height:1.6;">
            A college DBMS &amp; full-stack Java project powered by MySQL InnoDB, JDBC transactions,
            Java Servlets, BCrypt authentication, and responsive HTML/CSS/JS.
          </p>
        </div>
        <div>
          <h4>Passenger Links</h4>
          <a href="search-trains.html">Search Trains</a>
          <a href="pnr-status.html">PNR Enquiry</a>
          <a href="my-bookings.html">My Bookings</a>
          <a href="dashboard.html">Passenger Dashboard</a>
        </div>
        <div>
          <h4>Account &amp; Support</h4>
          <a href="login.html">Login</a>
          <a href="register.html">Register</a>
          <a href="profile.html">My Profile</a>
          <a href="index.html#about">About System</a>
        </div>
      </div>
      <div class="footer-bottom">
        <span>&copy; 2026 RailReserve India — Railway Reservation Management System</span>
        <span>Built with Java Servlets, JDBC &amp; MySQL 3NF</span>
      </div>`;
    document.body.appendChild(footer);
  }

  async function populateStationsDropdown(selectIds, selectedValues = {}) {
    const res = await api('api/stations', { silent: true });
    const stations = res.data || [];
    selectIds.forEach(id => {
      const el = document.getElementById(id);
      if (!el) return;
      const current = selectedValues[id] || el.value;
      el.innerHTML = '<option value="">-- Select Station --</option>' +
        stations.map(s => `<option value="${s.stationId}">${escapeHtml(s.stationCode)} - ${escapeHtml(s.stationName)} (${escapeHtml(s.city)})</option>`).join('');
      if (current) el.value = current;
    });
    return stations;
  }

  function confirmDialog(title, message) {
    return new Promise(resolve => {
      let backdrop = document.getElementById('confirm-modal-backdrop');
      if (!backdrop) {
        backdrop = document.createElement('div');
        backdrop.id = 'confirm-modal-backdrop';
        backdrop.className = 'modal-backdrop';
        backdrop.innerHTML = `
          <div class="modal-box" style="max-width:440px;">
            <h3 id="confirm-title" class="card-title"></h3>
            <p id="confirm-msg" class="mt-1 muted"></p>
            <div class="modal-footer">
              <button type="button" class="btn btn-outline" id="confirm-cancel">Cancel</button>
              <button type="button" class="btn btn-danger" id="confirm-ok">Confirm</button>
            </div>
          </div>`;
        document.body.appendChild(backdrop);
      }
      document.getElementById('confirm-title').textContent = title;
      document.getElementById('confirm-msg').textContent = message;
      backdrop.classList.add('active');

      const cleanup = (result) => {
        backdrop.classList.remove('active');
        resolve(result);
      };
      document.getElementById('confirm-cancel').onclick = () => cleanup(false);
      document.getElementById('confirm-ok').onclick = () => cleanup(true);
    });
  }

  function formatCurrency(val) {
    const num = Number(val || 0);
    return '₹' + num.toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
  }

  function statusBadge(status) {
    const s = (status || '').toUpperCase();
    if (s === 'CONFIRMED' || s === 'SUCCESS' || s === 'BOOKED' || s === 'ON_TIME' || s === 'ACTIVE') {
      return `<span class="badge badge-success">${escapeHtml(s)}</span>`;
    }
    if (s === 'CANCELLED' || s === 'FAILED' || s === 'INACTIVE') {
      return `<span class="badge badge-danger">${escapeHtml(s)}</span>`;
    }
    if (s === 'REFUNDED' || s === 'DELAYED' || s === 'PENDING') {
      return `<span class="badge badge-warning">${escapeHtml(s)}</span>`;
    }
    return `<span class="badge badge-info">${escapeHtml(s)}</span>`;
  }

  function escapeHtml(str) {
    if (str === null || str === undefined) return '';
    return String(str)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function tomorrowIso() {
    const d = new Date();
    d.setDate(d.getDate() + 1);
    return d.toISOString().split('T')[0];
  }

  return {
    api,
    toast,
    getSession,
    requireAuth,
    logout,
    renderNavbar,
    populateStationsDropdown,
    confirmDialog,
    formatCurrency,
    statusBadge,
    escapeHtml,
    tomorrowIso
  };
})();
