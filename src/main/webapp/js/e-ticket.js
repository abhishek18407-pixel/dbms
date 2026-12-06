/**
 * E-Ticket rendering and PDF download controller for e-ticket.html.
 */
document.addEventListener('DOMContentLoaded', async () => {
  const user = await RailApp.requireAuth();
  if (!user) return;
  RailApp.renderNavbar(user, 'bookings');

  const params = new URLSearchParams(window.location.search);
  const bookingId = params.get('id');
  const pnr = params.get('pnr');

  if (!bookingId && !pnr) {
    AuthUI.showFormAlert('eticket-alert', 'Missing booking ID or PNR.', 'error');
    return;
  }

  try {
    const endpoint = bookingId
      ? `api/bookings/by-id?id=${encodeURIComponent(bookingId)}`
      : `api/pnr?pnr=${encodeURIComponent(pnr)}`;
    const res = await RailApp.api(endpoint);
    const b = res.data;

    document.getElementById('eticket-card').style.display = 'block';
    document.getElementById('et-pnr').textContent = b.pnr;
    document.getElementById('et-booking-id').textContent = `#${b.bookingId}`;
    document.getElementById('et-booking-status').innerHTML = RailApp.statusBadge(b.bookingStatus);
    document.getElementById('et-pay-status').innerHTML = RailApp.statusBadge(b.paymentStatus || 'PENDING');
    document.getElementById('et-txn-id').textContent = b.transactionId || 'Not Paid Yet';
    document.getElementById('et-train').textContent = `${b.trainNumber} — ${b.trainName} (${b.trainType})`;
    document.getElementById('et-class').textContent = b.travelClass || '-';
    document.getElementById('et-source').textContent = `${b.sourceCode} — ${b.sourceStation}`;
    document.getElementById('et-dest').textContent = `${b.destinationCode} — ${b.destinationStation}`;
    document.getElementById('et-date').textContent = b.journeyDate;
    document.getElementById('et-times').textContent = `${b.departureTime} → ${b.arrivalTime}`;
    document.getElementById('et-fare').textContent = `${RailApp.formatCurrency(b.totalFare)} (${b.paymentMethod || 'N/A'})`;

    document.getElementById('et-pax-tbody').innerHTML = (b.passengers || []).map((p, idx) => `
      <tr>
        <td>${idx + 1}</td>
        <td><strong>${RailApp.escapeHtml(p.passengerName)}</strong></td>
        <td>${p.age}</td>
        <td>${RailApp.escapeHtml(p.gender)}</td>
        <td>${RailApp.escapeHtml(p.coachNumber || '-')} (${RailApp.escapeHtml(p.coachType || '-')})</td>
        <td><strong>${p.seatNumber ?? '-'}</strong></td>
        <td>${RailApp.escapeHtml(p.seatType || '-')}</td>
      </tr>`).join('');

    const pdfBtn = document.getElementById('download-pdf-btn');
    if (b.bookingStatus === 'CONFIRMED') {
      pdfBtn.href = `api/tickets/pdf?bookingId=${b.bookingId}`;
      pdfBtn.style.display = 'inline-flex';
    } else {
      pdfBtn.style.display = 'none';
      if (b.bookingStatus === 'PENDING') {
        const payBtn = document.getElementById('complete-pay-btn');
        payBtn.href = `payment.html?bookingId=${b.bookingId}`;
        payBtn.style.display = 'inline-flex';
      }
    }
  } catch (err) {
    AuthUI.showFormAlert('eticket-alert', err.message, 'error');
    RailApp.toast(err.message, 'error');
  }
});
