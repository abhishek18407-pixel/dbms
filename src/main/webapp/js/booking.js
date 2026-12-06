/**
 * Shared client-side helpers for booking.html, passenger-details.html, and booking-confirmation.html.
 */
const BookingUI = (() => {
  const MAX_PASSENGERS = 6;

  function berthOptionsForClass(coachType) {
    const t = (coachType || '').toUpperCase();
    if (t === 'CC' || t === 'EC') {
      return [
        { value: 'NO_PREF', label: 'No Preference' },
        { value: 'WINDOW', label: 'Window' },
        { value: 'AISLE', label: 'Aisle' },
        { value: 'MIDDLE_CHAIR', label: 'Middle' }
      ];
    }
    return [
      { value: 'NO_PREF', label: 'No Preference' },
      { value: 'LOWER', label: 'Lower Berth' },
      { value: 'MIDDLE', label: 'Middle Berth' },
      { value: 'UPPER', label: 'Upper Berth' },
      { value: 'SIDE_LOWER', label: 'Side Lower' },
      { value: 'SIDE_UPPER', label: 'Side Upper' }
    ];
  }

  function createPassengerRow(index, coachType, defaultName = '', onUpdate = () => {}) {
    const row = document.createElement('div');
    row.className = 'passenger-row class-box mb-2';
    row.style.width = '100%';

    const berths = berthOptionsForClass(coachType)
      .map(o => `<option value="${o.value}">${RailApp.escapeHtml(o.label)}</option>`)
      .join('');

    row.innerHTML = `
      <div class="flex-between mb-1">
        <strong class="pax-title">Passenger ${index}</strong>
        ${index > 1 ? '<button type="button" class="btn btn-sm btn-outline remove-pax">Remove</button>' : ''}
      </div>
      <div class="grid-4">
        <div class="form-group">
          <label>Full Name</label>
          <input type="text" class="pax-name" value="${RailApp.escapeHtml(defaultName)}" placeholder="Full name" required>
        </div>
        <div class="form-group">
          <label>Age</label>
          <input type="number" class="pax-age" min="1" max="120" value="25" required>
        </div>
        <div class="form-group">
          <label>Gender</label>
          <select class="pax-gender">
            <option value="MALE">Male</option>
            <option value="FEMALE">Female</option>
            <option value="OTHER">Other</option>
          </select>
        </div>
        <div class="form-group">
          <label>Berth Preference (Optional)</label>
          <select class="pax-berth">${berths}</select>
        </div>
      </div>`;

    const removeBtn = row.querySelector('.remove-pax');
    if (removeBtn) {
      removeBtn.addEventListener('click', () => {
        const parent = row.parentElement;
        row.remove();
        if (parent) renumberRows(parent);
        onUpdate();
      });
    }
    return row;
  }

  function renumberRows(container) {
    container.querySelectorAll('.passenger-row').forEach((el, idx) => {
      const title = el.querySelector('.pax-title');
      if (title) title.textContent = `Passenger ${idx + 1}`;
    });
  }

  function collectAndValidatePassengers(container) {
    const rows = Array.from(container.querySelectorAll('.passenger-row'));
    if (rows.length === 0 || rows.length > MAX_PASSENGERS) {
      throw new Error(`Please add between 1 and ${MAX_PASSENGERS} passengers.`);
    }

    return rows.map((row, idx) => {
      const passengerName = row.querySelector('.pax-name').value.trim();
      const age = Number(row.querySelector('.pax-age').value);
      const gender = row.querySelector('.pax-gender').value;
      const berthPreference = row.querySelector('.pax-berth').value;

      if (!passengerName || passengerName.length < 2) {
        throw new Error(`Passenger ${idx + 1}: Full name must be at least 2 characters.`);
      }
      if (!Number.isInteger(age) || age < 1 || age > 120) {
        throw new Error(`Passenger ${idx + 1}: Age must be between 1 and 120.`);
      }
      if (!['MALE', 'FEMALE', 'OTHER'].includes(gender)) {
        throw new Error(`Passenger ${idx + 1}: Please select a valid gender.`);
      }
      return { passengerName, age, gender, berthPreference };
    });
  }

  return {
    MAX_PASSENGERS,
    createPassengerRow,
    collectAndValidatePassengers
  };
})();
