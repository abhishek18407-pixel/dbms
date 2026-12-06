/**
 * My Bookings, Cancellation History & Payment History controller.
 */
document.addEventListener('DOMContentLoaded', async () => {
  const user = await RailApp.requireAuth();
  if (!user) return;
  RailApp.renderNavbar(user, 'bookings');

  const today = new Date().toISOString().split('T')[0];
  let upcomingList = [];
  let completedList = [];
  let cancelledList = [];
  let paymentsList = [];
  let activeTab = 'upcoming';

  async function loadAllData() {
    try {
      const [histRes, payRes] = await Promise.all([
        RailApp.api('api/history'),
        RailApp.api('api/payments/my')
      ]);
      const all = histRes.data.all || [];
      paymentsList = payRes.data || [];

      upcomingList = all.filter(b => b.bookingStatus !== 'CANCELLED' && b.journeyDate >= today);
      cancelledList = all.filter(b => b.bookingStatus === 'CANCELLED');
      completedList = all.filter(b => b.bookingStatus === 'CONFIRMED' && b.journeyDate < today);

      document.getElementById('cnt-upcoming').textContent = upcomingList.length;
      document.getElementById('cnt-completed').textContent = completedList.length;
      document.getElementById('cnt-cancelled').textContent = cancelledList.length;
      document.getElementById('cnt-payments').textContent = paymentsList.length;
      renderActiveTab();
    } catch (err) {
      RailApp.toast(err.message, 'error');
    }
  }

  function renderActiveTab() {
    const bkWrap = document.getElementById('bookings-table-wrap');
    const canWrap = document.getElementById('cancellations-table-wrap');
    const payWrap = document.getElementById('payments-table-wrap');

    bkWrap.style.display = 'none';
    canWrap.style.display = 'none';
    payWrap.style.display = 'none';

    if (activeTab === 'payments') {
      payWrap.style.display = 'block';
      const pBody = document.getElementById('payments-tbody');
      if (paymentsList.length === 0) {
        pBody.innerHTML = '<tr><td colspan="8" class="muted" style="text-align:center;">No payment records found.</td></tr>';
        return;
      }
      pBody.innerHTML = paymentsList.map(p => `
        <tr>
          <td><code>${RailApp.escapeHtml(p.transactionId)}</code></td>
          <td><strong>${RailApp.escapeHtml(p.pnr)}</strong></td>
          <td>${RailApp.escapeHtml(p.trainNumber)} — ${RailApp.escapeHtml(p.trainName)}<br><small class="muted">${RailApp.escapeHtml(p.journeyDate)}</small></td>
          <td>${RailApp.escapeHtml(p.paymentMethod)}</td>
          <td><strong>${RailApp.formatCurrency(p.amount)}</strong></td>
          <td>${RailApp.statusBadge(p.paymentStatus)}</td>
          <td><small class="muted">${RailApp.escapeHtml(p.paymentDate || '-')}</small></td>
          <td>
            ${p.bookingStatus === 'CONFIRMED'
              ? `<a href="e-ticket.html?id=${p.bookingId}" class="btn btn-outline btn-sm">E-Ticket</a>`
              : `<a href="ticket-details.html?id=${p.bookingId}" class="btn btn-outline btn-sm">Details</a>`}
          </td>
        </tr>`).join('');
      return;
    }

    if (activeTab === 'cancelled') {
      canWrap.style.display = 'block';
      const cBody = document.getElementById('cancellations-tbody');
      if (cancelledList.length === 0) {
        cBody.innerHTML = '<tr><td colspan="6" class="muted" style="text-align:center;">No cancelled bookings found.</td></tr>';
        return;
      }
      cBody.innerHTML = cancelledList.map(b => {
        const canRetry = b.refundStatus === 'FAILED' || b.refundStatus === 'PENDING';
        return `
          <tr>
            <td><a href="ticket-details.html?id=${b.bookingId}"><strong>${RailApp.escapeHtml(b.pnr)}</strong></a></td>
            <td>${RailApp.escapeHtml(b.trainNumber)} — ${RailApp.escapeHtml(b.trainName)}<br><small class="muted">${RailApp.escapeHtml(b.sourceCode)} &rarr; ${RailApp.escapeHtml(b.destinationCode)} (${RailApp.escapeHtml(b.journeyDate)})</small></td>
            <td><small class="muted">${RailApp.escapeHtml(b.cancellationDate || '-')}</small><br><small>${RailApp.escapeHtml(b.cancellationReason || '-')}</small></td>
            <td>
              Charge: <strong>${RailApp.formatCurrency(b.cancellationCharge ?? 0)}</strong><br>
              Refund: <strong style="color:var(--success);">${RailApp.formatCurrency(b.refundAmount ?? 0)}</strong>
            </td>
            <td>
              <code>${RailApp.escapeHtml(b.refundTransactionId || '-')}</code><br>
              ${RailApp.statusBadge(b.refundStatus || 'SUCCESS')}
            </td>
            <td style="display:flex;gap:6px;flex-wrap:wrap;">
              <a href="ticket-details.html?id=${b.bookingId}" class="btn btn-outline btn-sm">View Details</a>
              ${canRetry ? `<button type="button" class="btn btn-primary btn-sm retry-rfd-btn" data-id="${b.bookingId}">Retry Refund</button>` : ''}
            </td>
          </tr>`;
      }).join('');

      cBody.querySelectorAll('.retry-rfd-btn').forEach(btn => {
        btn.addEventListener('click', async () => {
          try {
            await RailApp.api('api/cancellations/retry-refund', {
              method: 'POST',
              body: { bookingId: Number(btn.dataset.id), refundOutcome: 'SUCCESS' }
            });
            RailApp.toast('Refund processed successfully!', 'success');
            await loadAllData();
          } catch (err) {
            RailApp.toast(err.message, 'error');
          }
        });
      });
      return;
    }

    bkWrap.style.display = 'block';
    const tbody = document.getElementById('bookings-tbody');
    const current = activeTab === 'upcoming' ? upcomingList : completedList;

    if (current.length === 0) {
      tbody.innerHTML = `<tr><td colspan="7" class="muted" style="text-align:center;">No ${activeTab} bookings found.</td></tr>`;
      return;
    }

    tbody.innerHTML = current.map(b => {
      const canCancel = b.bookingStatus !== 'CANCELLED' && b.journeyDate >= today;
      const isPending = b.bookingStatus === 'PENDING';
      const isConfirmed = b.bookingStatus === 'CONFIRMED';
      const paxSummary = (b.passengers || [])
        .map(p => `${RailApp.escapeHtml(p.passengerName)} (${RailApp.escapeHtml(p.coachNumber || '-')}-${p.seatNumber ?? '-'})`)
        .join('<br>');
      return `
        <tr>
          <td><a href="ticket-details.html?id=${b.bookingId}"><strong>${RailApp.escapeHtml(b.pnr)}</strong></a></td>
          <td>${RailApp.escapeHtml(b.trainNumber)} — ${RailApp.escapeHtml(b.trainName)}<br><small class="muted">${RailApp.escapeHtml(b.sourceCode)} &rarr; ${RailApp.escapeHtml(b.destinationCode)} (${RailApp.escapeHtml(b.travelClass || '-')})</small></td>
          <td><small>${paxSummary || '-'}</small></td>
          <td><strong>${RailApp.escapeHtml(b.journeyDate)}</strong></td>
          <td>${RailApp.formatCurrency(b.totalFare)}</td>
          <td>
            ${RailApp.statusBadge(b.bookingStatus)}
            ${b.paymentStatus ? `<br><small class="muted">Pay: ${RailApp.escapeHtml(b.paymentStatus)}</small>` : ''}
          </td>
          <td style="display:flex;gap:6px;flex-wrap:wrap;">
            ${isPending ? `<a href="payment.html?bookingId=${b.bookingId}" class="btn btn-primary btn-sm">Pay Now</a>` : ''}
            ${isConfirmed ? `<a href="e-ticket.html?id=${b.bookingId}" class="btn btn-navy btn-sm">E-Ticket</a>` : ''}
            <a href="ticket-details.html?id=${b.bookingId}" class="btn btn-outline btn-sm">Details</a>
            ${canCancel ? `<a href="cancel-ticket.html?id=${b.bookingId}" class="btn btn-danger btn-sm">Cancel Ticket</a>` : ''}
          </td>
        </tr>`;
    }).join('');
  }

  document.querySelectorAll('.tab-btn').forEach(btn => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('.tab-btn').forEach(b => b.classList.remove('active'));
      btn.classList.add('active');
      activeTab = btn.dataset.tab;
      renderActiveTab();
    });
  });

  await loadAllData();
});
