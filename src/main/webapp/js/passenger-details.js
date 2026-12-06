/**
 * Passenger Details & Server-Side Fare Breakdown controller for passenger-details.html.
 */
document.addEventListener('DOMContentLoaded', async () => {
  const user = await RailApp.requireAuth();
  if (!user) return;
  RailApp.renderNavbar(user, 'trains');

  const params = new URLSearchParams(window.location.search);
  const scheduleId = Number(params.get('scheduleId'));
  const sourceId = Number(params.get('sourceId'));
  const destId = Number(params.get('destId'));
  const coachType = (params.get('coachType') || '').toUpperCase();

  if (!scheduleId || !sourceId || !destId || !coachType) {
    document.getElementById('missing-selection').style.display = 'block';
    return;
  }

  document.getElementById('passenger-flow').style.display = 'grid';
  document.getElementById('back-to-class-link').href =
    `booking.html?scheduleId=${scheduleId}&sourceId=${sourceId}&destId=${destId}&coachType=${encodeURIComponent(coachType)}`;
  document.getElementById('pax-class-badge').textContent = 'Class: ' + coachType;
  document.getElementById('sum-class').textContent = coachType;

  let trainMeta = null;
  let latestBreakdown = null;
  let availableSeats = 0;
  let pendingPassengers = [];
  const container = document.getElementById('passengers-container');

  async function refreshServerFarePreview() {
    const count = Math.max(1, container.querySelectorAll('.passenger-row').length);
    document.getElementById('pax-count').textContent = count;

    try {
      const res = await RailApp.api(
        `api/bookings/fare-preview?scheduleId=${scheduleId}&sourceId=${sourceId}&destId=${destId}&coachType=${encodeURIComponent(coachType)}&passengerCount=${count}`,
        { silent: true }
      );
      const av = res.data.availability;
      const bd = res.data.breakdown;
      latestBreakdown = bd;
      availableSeats = Number(av.availableSeats || 0);

      document.getElementById('pax-avail-badge').textContent =
        `Available Seats: ${availableSeats} / ${av.totalSeats}`;
      document.getElementById('fare-per-pax').textContent = RailApp.formatCurrency(bd.baseFarePerPassenger);
      document.getElementById('base-fare-total').textContent = RailApp.formatCurrency(bd.baseFareTotal);
      document.getElementById('res-charges-total').textContent = RailApp.formatCurrency(bd.reservationChargesTotal);
      document.getElementById('conv-fee').textContent = RailApp.formatCurrency(bd.convenienceFee);
      document.getElementById('gst-amount').textContent = RailApp.formatCurrency(bd.gstAmount);
      document.getElementById('total-fare').textContent = RailApp.formatCurrency(bd.totalFare);

      const reviewBtn = document.getElementById('review-booking-btn');
      if (availableSeats <= 0) {
        AuthUI.showFormAlert('pax-alert', `No seats left in ${coachType}. Please select another class.`, 'error');
        reviewBtn.disabled = true;
      } else if (count > availableSeats) {
        AuthUI.showFormAlert('pax-alert', `Only ${availableSeats} seat(s) available in ${coachType}. Reduce passenger count.`, 'error');
        reviewBtn.disabled = true;
      } else {
        AuthUI.showFormAlert('pax-alert', '');
        reviewBtn.disabled = false;
      }
    } catch (err) {
      AuthUI.showFormAlert('pax-alert', err.message, 'error');
      document.getElementById('review-booking-btn').disabled = true;
    }
  }

  try {
    const schedRes = await RailApp.api(
      `api/bookings/schedule-info?scheduleId=${scheduleId}&sourceId=${sourceId}&destId=${destId}`
    );
    trainMeta = schedRes.data.train;
    document.getElementById('pax-train-title').textContent = `${trainMeta.trainNumber} — ${trainMeta.trainName}`;
    document.getElementById('pax-route-meta').textContent =
      `${trainMeta.sourceCode} → ${trainMeta.destinationCode} | Date: ${trainMeta.journeyDate} | ${trainMeta.departureTime} - ${trainMeta.arrivalTime}`;
  } catch (err) {
    AuthUI.showFormAlert('pax-alert', err.message, 'error');
    document.getElementById('review-booking-btn').disabled = true;
  }

  function addRow(defaultName = '') {
    const current = container.querySelectorAll('.passenger-row').length;
    if (current >= BookingUI.MAX_PASSENGERS) {
      RailApp.toast(`Maximum ${BookingUI.MAX_PASSENGERS} passengers allowed per booking.`, 'error');
      return;
    }
    const row = BookingUI.createPassengerRow(current + 1, coachType, defaultName, refreshServerFarePreview);
    container.appendChild(row);
    refreshServerFarePreview();
  }

  addRow(user.name);
  document.getElementById('add-passenger-btn').addEventListener('click', () => addRow(''));

  document.getElementById('review-booking-btn').addEventListener('click', async () => {
    AuthUI.showFormAlert('pax-alert', '');
    try {
      pendingPassengers = BookingUI.collectAndValidatePassengers(container);
    } catch (valErr) {
      AuthUI.showFormAlert('pax-alert', valErr.message, 'error');
      RailApp.toast(valErr.message, 'error');
      return;
    }

    await refreshServerFarePreview();
    if (!latestBreakdown || pendingPassengers.length > availableSeats) {
      return;
    }

    document.getElementById('summary-train-info').innerHTML = `
      <p><strong>Train:</strong> ${RailApp.escapeHtml(trainMeta.trainNumber)} — ${RailApp.escapeHtml(trainMeta.trainName)}</p>
      <p><strong>Route &amp; Date:</strong> ${RailApp.escapeHtml(trainMeta.sourceCode)} &rarr; ${RailApp.escapeHtml(trainMeta.destinationCode)} on <strong>${RailApp.escapeHtml(trainMeta.journeyDate)}</strong></p>
      <p><strong>Class:</strong> ${RailApp.escapeHtml(coachType)} | <strong>Seats Available:</strong> ${availableSeats}</p>`;

    document.getElementById('summary-pax-tbody').innerHTML = pendingPassengers.map((p, idx) => `
      <tr>
        <td>${idx + 1}</td>
        <td>${RailApp.escapeHtml(p.passengerName)}</td>
        <td>${p.age}</td>
        <td>${RailApp.escapeHtml(p.gender)}</td>
        <td>${RailApp.escapeHtml(p.berthPreference || 'NO_PREF')}</td>
      </tr>`).join('');

    document.getElementById('summary-fare-box').innerHTML = `
      <div class="flex-between"><span>Base Fare (${pendingPassengers.length} &times; ${RailApp.formatCurrency(latestBreakdown.baseFarePerPassenger)})</span><strong>${RailApp.formatCurrency(latestBreakdown.baseFareTotal)}</strong></div>
      <div class="flex-between mt-1"><span>Reservation Charges</span><strong>${RailApp.formatCurrency(latestBreakdown.reservationChargesTotal)}</strong></div>
      <div class="flex-between mt-1"><span>Convenience Fee</span><strong>${RailApp.formatCurrency(latestBreakdown.convenienceFee)}</strong></div>
      <div class="flex-between mt-1"><span>GST (5% AC)</span><strong>${RailApp.formatCurrency(latestBreakdown.gstAmount)}</strong></div>
      <hr style="border:none;border-top:1px solid var(--border);margin:10px 0;">
      <div class="flex-between" style="font-size:1.1rem;"><strong>Total Payable</strong><strong style="color:var(--navy-800);">${RailApp.formatCurrency(latestBreakdown.totalFare)}</strong></div>`;

    document.getElementById('summary-modal').classList.add('active');
  });

  document.getElementById('summary-close-btn').addEventListener('click', () => {
    document.getElementById('summary-modal').classList.remove('active');
  });

  document.getElementById('final-confirm-btn').addEventListener('click', async () => {
    try {
      const res = await RailApp.api('api/bookings', {
        method: 'POST',
        body: {
          scheduleId,
          sourceStationId: sourceId,
          destinationStationId: destId,
          coachType,
          passengers: pendingPassengers
        }
      });
      document.getElementById('summary-modal').classList.remove('active');
      RailApp.toast('Seats reserved! Proceeding to payment... PNR: ' + res.data.pnr, 'success');
      window.location.href = `payment.html?bookingId=${encodeURIComponent(res.data.bookingId)}`;
    } catch (err) {
      document.getElementById('summary-modal').classList.remove('active');
      AuthUI.showFormAlert('pax-alert', err.message, 'error');
      RailApp.toast(err.message, 'error');
      await refreshServerFarePreview();
    }
  });
});
