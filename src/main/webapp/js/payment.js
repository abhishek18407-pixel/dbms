/**
 * Simulated Payment Gateway controller for payment.html.
 * Never collects or submits real card numbers, CVVs, UPI PINs, or banking passwords.
 */
document.addEventListener('DOMContentLoaded', async () => {
  const user = await RailApp.requireAuth();
  if (!user) return;
  RailApp.renderNavbar(user, 'bookings');

  const bookingId = Number(new URLSearchParams(window.location.search).get('bookingId'));
  if (!bookingId) {
    AuthUI.showFormAlert('pay-alert', 'Missing booking ID. Please start a booking first.', 'error');
    return;
  }

  let currentBooking = null;

  async function loadBookingForPayment() {
    try {
      const res = await RailApp.api(`api/bookings/by-id?id=${bookingId}`);
      currentBooking = res.data;

      document.getElementById('payment-layout').style.display = 'grid';
      document.getElementById('pay-booking-id').textContent = `#${currentBooking.bookingId}`;
      document.getElementById('pay-pnr').textContent = currentBooking.pnr;
      document.getElementById('pay-train').textContent = `${currentBooking.trainNumber} — ${currentBooking.trainName}`;
      document.getElementById('pay-route').textContent =
        `${currentBooking.sourceCode} → ${currentBooking.destinationCode} (${currentBooking.journeyDate})`;
      document.getElementById('pay-pax-count').textContent = `${(currentBooking.passengers || []).length} Passenger(s)`;
      document.getElementById('pay-booking-status').innerHTML = RailApp.statusBadge(currentBooking.bookingStatus);
      document.getElementById('pay-total-fare').textContent = RailApp.formatCurrency(currentBooking.totalFare);

      if (currentBooking.bookingStatus === 'CONFIRMED' && currentBooking.paymentStatus === 'SUCCESS') {
        AuthUI.showFormAlert('pay-alert', 'Payment is already completed for this booking.', 'success');
        document.getElementById('pay-submit-btn').disabled = true;
        const ticketBtn = document.getElementById('view-eticket-btn');
        ticketBtn.style.display = 'inline-flex';
        ticketBtn.href = `e-ticket.html?id=${currentBooking.bookingId}`;
      } else if (currentBooking.bookingStatus === 'CANCELLED') {
        AuthUI.showFormAlert('pay-alert', 'This booking is cancelled and cannot be paid for.', 'error');
        document.getElementById('pay-submit-btn').disabled = true;
      }
    } catch (err) {
      AuthUI.showFormAlert('pay-alert', err.message, 'error');
      RailApp.toast(err.message, 'error');
    }
  }

  document.getElementById('paymentMethod').addEventListener('change', (e) => {
    const m = e.target.value;
    const hint = document.getElementById('method-sim-note');
    if (m === 'UPI') {
      hint.textContent = 'Simulation mode: Generates a mock UPI transaction reference without requesting any UPI PIN.';
    } else if (m === 'CARD') {
      hint.textContent = 'Simulation mode: Do NOT enter real card numbers or CVV. Only a mock card authorization is simulated.';
    } else {
      hint.textContent = 'Simulation mode: Simulates Net Banking bank approval without requesting banking credentials.';
    }
  });

  document.getElementById('payment-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    if (!currentBooking) return;
    AuthUI.showFormAlert('pay-alert', '');

    const paymentMethod = document.getElementById('paymentMethod').value;
    const outcome = document.getElementById('simOutcome').value;

    try {
      const res = await RailApp.api('api/payments', {
        method: 'POST',
        body: {
          bookingId: currentBooking.bookingId,
          paymentMethod,
          outcome
        }
      });

      const p = res.data.payment;
      if (p.paymentStatus === 'SUCCESS') {
        RailApp.toast(`Payment successful! Txn: ${p.transactionId}`, 'success');
        window.location.href = `e-ticket.html?id=${currentBooking.bookingId}`;
      } else {
        AuthUI.showFormAlert(
          'pay-alert',
          `Simulated payment FAILED (Ref: ${p.transactionId}). Booking remains PENDING — you may retry payment.`,
          'error'
        );
        RailApp.toast('Payment failed. Please retry.', 'error');
      }
    } catch (err) {
      AuthUI.showFormAlert('pay-alert', err.message, 'error');
      RailApp.toast(err.message, 'error');
    }
  });

  await loadBookingForPayment();
});
