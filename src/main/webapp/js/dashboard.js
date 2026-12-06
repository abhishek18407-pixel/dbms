/**
 * User dashboard controller: loads profile card, live booking stats,
 * upcoming journeys, recent history, and quick train search.
 */
document.addEventListener('DOMContentLoaded', async () => {
  const user = await RailApp.requireAuth();
  if (!user) return;
  if (user.role === 'ADMIN') {
    window.location.href = 'admin-dashboard.html';
    return;
  }
  RailApp.renderNavbar(user, 'dashboard');

  document.getElementById('welcome-title').textContent = `Welcome back, ${user.name}!`;
  document.getElementById('prof-name').textContent = user.name || '-';
  document.getElementById('prof-email').textContent = user.email || '-';
  document.getElementById('prof-phone').textContent = user.phone || '-';
  document.getElementById('prof-role').textContent = user.role || 'USER';

  const dateEl = document.getElementById('journeyDate');
  dateEl.min = TrainSearchUI.todayIso();
  dateEl.value = RailApp.tomorrowIso();
  TrainSearchUI.bindSwapButton('dash-swap-btn', 'srcStation', 'dstStation');

  await RailApp.populateStationsDropdown(['srcStation', 'dstStation']);

  document.getElementById('dash-search-form').addEventListener('submit', (e) => {
    e.preventDefault();
    const src = document.getElementById('srcStation').value;
    const dst = document.getElementById('dstStation').value;
    const dt = document.getElementById('journeyDate').value;
    const err = TrainSearchUI.validateSearchInputs(src, dst, dt);
    if (err) {
      RailApp.toast(err, 'error');
      return;
    }
    window.location.href = `train-results.html?sourceId=${encodeURIComponent(src)}&destId=${encodeURIComponent(dst)}&date=${encodeURIComponent(dt)}`;
  });

  try {
    const res = await RailApp.api('api/history');
    const upcoming = res.data.upcoming || [];
    const all = res.data.all || [];

    const cancelledCount = all.filter(b => b.bookingStatus === 'CANCELLED').length;
    const spent = all.filter(b => b.bookingStatus === 'CONFIRMED')
      .reduce((acc, b) => acc + Number(b.totalFare || 0), 0);

    document.getElementById('stat-total').textContent = all.length;
    document.getElementById('stat-upcoming').textContent = upcoming.length;
    document.getElementById('stat-cancelled').textContent = cancelledCount;
    document.getElementById('stat-spent').textContent = RailApp.formatCurrency(spent);

    document.getElementById('upcoming-list').innerHTML = upcoming.length === 0
      ? '<p class="muted">No upcoming confirmed journeys found. <a href="search-trains.html">Book a ticket</a></p>'
      : upcoming.slice(0, 4).map(b => `
        <div class="class-box mb-2" style="width:100%;">
          <div class="flex-between">
            <strong>${RailApp.escapeHtml(b.trainNumber)} ${RailApp.escapeHtml(b.trainName)}</strong>
            ${RailApp.statusBadge(b.bookingStatus)}
          </div>
          <span class="muted">${RailApp.escapeHtml(b.sourceCode)} &rarr; ${RailApp.escapeHtml(b.destinationCode)} | Date: ${RailApp.escapeHtml(b.journeyDate)} | Class: ${RailApp.escapeHtml(b.travelClass || '-')}</span>
          <div class="flex-between mt-1">
            <span>PNR: <strong>${RailApp.escapeHtml(b.pnr)}</strong></span>
            <div style="display:flex;gap:6px;">
              <a href="ticket-details.html?id=${b.bookingId}" class="btn btn-outline btn-sm">View Ticket</a>
              <a href="cancel-ticket.html?id=${b.bookingId}" class="btn btn-danger btn-sm">Cancel</a>
            </div>
          </div>
        </div>`).join('');

    document.getElementById('recent-list').innerHTML = all.length === 0
      ? '<p class="muted">You have not made any bookings yet.</p>'
      : `<div class="table-wrap"><table>
          <thead><tr><th>PNR</th><th>Train</th><th>Date</th><th>Fare</th><th>Status</th></tr></thead>
          <tbody>
            ${all.slice(0, 5).map(b => `
              <tr>
                <td><a href="ticket-details.html?id=${b.bookingId}"><strong>${RailApp.escapeHtml(b.pnr)}</strong></a></td>
                <td>${RailApp.escapeHtml(b.trainNumber)} (${RailApp.escapeHtml(b.sourceCode)}-${RailApp.escapeHtml(b.destinationCode)})</td>
                <td>${RailApp.escapeHtml(b.journeyDate)}</td>
                <td>${RailApp.formatCurrency(b.totalFare)}</td>
                <td>${RailApp.statusBadge(b.bookingStatus)}</td>
              </tr>`).join('')}
          </tbody>
        </table></div>`;
  } catch (err) {
    RailApp.toast('Failed to load dashboard data: ' + err.message, 'error');
  }
});
