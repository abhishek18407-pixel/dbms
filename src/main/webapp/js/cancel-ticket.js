/**
 * Ticket cancellation, refund calculation preview, confirmation, and refund retry
 * controller for cancel-ticket.html.
 */
document.addEventListener('DOMContentLoaded', async () => {
  const user = await RailApp.requireAuth();
  if (!user) return;
  RailApp.renderNavbar(user, 'bookings');

  const bookingId = Number(new URLSearchParams(window.location.search).get('id'));
  if (!bookingId) {
    AuthUI.showFormAlert('cancel-alert', 'Missing booking ID.', 'error');
    return;
  }

  let eligibilityData = null;

  function renderConfirmation(b) {
    document.getElementById('cancel-review-card').style.display = 'none';
    document.getElementById('cancel-confirmation-card').style.display = 'block';
    document.getElementById('done-pnr').textContent = `PNR ${b.pnr} Cancelled`;
    document.getElementById('done-timestamp').textContent = `Cancelled on: ${b.cancellationDate || 'Just now'}`;

    const canRetry = b.refundStatus === 'FAILED' || b.refundStatus === 'PENDING';
    document.getElementById('done-summary').innerHTML = `
      <p><strong>Train:</strong> ${RailApp.escapeHtml(b.trainNumber)} — ${RailApp.escapeHtml(b.trainName)} (${RailApp.escapeHtml(b.journeyDate)})</p>
      <p class="mt-1"><strong>Cancellation Charges:</strong> ${RailApp.formatCurrency(b.cancellationCharge ?? 0)}</p>
      <p class="mt-1"><strong>Refund Amount:</strong> ${RailApp.formatCurrency(b.refundAmount ?? 0)}</p>
      <p class="mt-1"><strong>Refund Transaction ID:</strong> <code>${RailApp.escapeHtml(b.refundTransactionId || '-')}</code> | Status: ${RailApp.statusBadge(b.refundStatus || 'SUCCESS')}</p>
      <p class="mt-1"><strong>Seats Released:</strong> ${(b.passengers || []).map(p => `${RailApp.escapeHtml(p.passengerName)} (${RailApp.escapeHtml(p.coachNumber || '-')}-${p.seatNumber ?? '-'} : ${RailApp.escapeHtml(p.reservationStatus)})`).join(', ')}</p>`;

    const retryBox = document.getElementById('retry-refund-box');
    retryBox.style.display = canRetry ? 'block' : 'none';
  }

  try {
    const res = await RailApp.api(`api/cancellations?bookingId=${bookingId}`);
    const d = res.data;
    eligibilityData = d;
    const b = d.booking;

    document.getElementById('cancel-review-card').style.display = 'block';
    document.getElementById('can-pnr-subtitle').textContent = `PNR: ${b.pnr} | Status: ${b.bookingStatus}`;
    document.getElementById('can-train').textContent = `${b.trainNumber} — ${b.trainName}`;
    document.getElementById('can-class').textContent = `Class: ${b.travelClass || '-'} | ${(b.passengers || []).length} Passenger(s)`;
    document.getElementById('can-route').textContent = `${b.sourceCode} → ${b.destinationCode}`;
    document.getElementById('can-date').textContent = `Journey Date: ${b.journeyDate} (${b.departureTime})`;
    document.getElementById('can-fare').textContent = `Paid: ${RailApp.formatCurrency(d.paidAmount)} | Charge: ${RailApp.formatCurrency(d.cancellationCharge)}`;
    document.getElementById('can-refund').textContent = `Refundable Amount: ${RailApp.formatCurrency(d.estimatedRefund)}`;
    document.getElementById('can-policy').textContent = d.policySummary;

    document.getElementById('can-pax-list').innerHTML = (b.passengers || []).map(p =>
      `<li>${RailApp.escapeHtml(p.passengerName)} (${p.age}/${RailApp.escapeHtml(p.gender)}) — Seat ${RailApp.escapeHtml(p.coachNumber || '-')}-${p.seatNumber ?? '-'}</li>`
    ).join('');

    if (!d.eligible) {
      AuthUI.showFormAlert('can-elig-banner', d.message, 'error');
      document.getElementById('submit-cancel-btn').disabled = true;
      document.getElementById('cancelReason').disabled = true;
      document.getElementById('refundOutcome').disabled = true;
    } else {
      AuthUI.showFormAlert('can-elig-banner', d.message, 'success');
    }
  } catch (err) {
    AuthUI.showFormAlert('cancel-alert', err.message, 'error');
    RailApp.toast(err.message, 'error');
  }

  document.getElementById('cancel-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    if (!eligibilityData || !eligibilityData.eligible) return;

    const reason = document.getElementById('cancelReason').value.trim();
    const refundOutcome = document.getElementById('refundOutcome').value;
    const ok = await RailApp.confirmDialog(
      'Confirm Ticket Cancellation',
      `Cancel booking ${eligibilityData.booking.pnr}? Cancellation charge: ${RailApp.formatCurrency(eligibilityData.cancellationCharge)}. Refundable amount: ${RailApp.formatCurrency(eligibilityData.estimatedRefund)}. All seats will be released immediately.`
    );
    if (!ok) return;

    try {
      const res = await RailApp.api('api/cancellations', {
        method: 'POST',
        body: { bookingId, reason, refundOutcome }
      });
      RailApp.toast('Ticket cancelled and seats restored.', 'success');
      renderConfirmation(res.data);
    } catch (err) {
      AuthUI.showFormAlert('cancel-alert', err.message, 'error');
      RailApp.toast(err.message, 'error');
    }
  });

  document.getElementById('retry-refund-btn').addEventListener('click', async () => {
    try {
      const res = await RailApp.api('api/cancellations/retry-refund', {
        method: 'POST',
        body: { bookingId, refundOutcome: 'SUCCESS' }
      });
      RailApp.toast('Simulated refund succeeded!', 'success');
      renderConfirmation(res.data);
    } catch (err) {
      RailApp.toast(err.message, 'error');
    }
  });
});
