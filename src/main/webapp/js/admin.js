/**
 * Shared Admin Panel helper: renders consistent admin sidebar navigation.
 */
const AdminUI = (() => {
  function renderSidebar(activeKey) {
    const el = document.getElementById('admin-sidebar');
    if (!el) return;
    const items = [
      { key: 'dashboard', href: 'admin-dashboard.html', label: 'Dashboard Overview' },
      { key: 'trains', href: 'manage-trains.html', label: 'Manage Trains' },
      { key: 'add-train', href: 'add-train.html', label: 'Add New Train' },
      { key: 'stations', href: 'manage-stations.html', label: 'Manage Stations' },
      { key: 'schedules', href: 'manage-schedules.html', label: 'Manage Schedules' },
      { key: 'bookings', href: 'manage-bookings.html', label: 'View Bookings' },
      { key: 'cancellations', href: 'manage-cancellations.html', label: 'Cancellations & Refunds' }
    ];
    el.innerHTML = `<div class="sidebar-label">Admin Control</div>` +
      items.map(i => `<a href="${i.href}" class="${i.key === activeKey ? 'active' : ''}">${i.label}</a>`).join('');
  }

  return { renderSidebar };
})();
