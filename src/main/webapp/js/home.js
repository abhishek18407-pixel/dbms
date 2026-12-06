/**
 * Home page controller: populates stations, swap button, popular corridors,
 * train search redirect, and quick PNR lookup.
 */
document.addEventListener('DOMContentLoaded', async () => {
  const user = await RailApp.getSession(true);
  RailApp.renderNavbar(user, 'home');

  const dateInput = document.getElementById('journeyDate');
  dateInput.min = TrainSearchUI.todayIso();
  dateInput.value = RailApp.tomorrowIso();

  TrainSearchUI.bindSwapButton('hero-swap-btn', 'srcStation', 'dstStation');

  try {
    const stations = await RailApp.populateStationsDropdown(['srcStation', 'dstStation']);
    const byCode = Object.fromEntries(stations.map(s => [s.stationCode, s.stationId]));
    if (byCode.MAS && byCode.SBC) {
      document.getElementById('srcStation').value = byCode.MAS;
      document.getElementById('dstStation').value = byCode.SBC;
    }

    const corridors = [
      { from: 'MAS', to: 'SBC', label: 'Chennai → Bengaluru', info: 'Shatabdi & Vande Bharat' },
      { from: 'SBC', to: 'NDLS', label: 'Bengaluru → New Delhi', info: 'Karnataka Express' },
      { from: 'SBC', to: 'CSMT', label: 'Bengaluru → Mumbai', info: 'Udyan Express' },
      { from: 'MYS', to: 'MAS', label: 'Mysuru → Chennai', info: 'Shatabdi Express' },
      { from: 'HYB', to: 'MYS', label: 'Hyderabad → Mysuru', info: 'Kacheguda Express' },
      { from: 'MMCT', to: 'NDLS', label: 'Mumbai → New Delhi', info: 'Mumbai Rajdhani' }
    ];

    const grid = document.getElementById('corridors-grid');
    grid.innerHTML = corridors.map(c => {
      const sId = byCode[c.from] || '';
      const dId = byCode[c.to] || '';
      return `
        <a href="train-results.html?sourceId=${sId}&destId=${dId}&date=${RailApp.tomorrowIso()}" class="quick-nav-card">
          <strong style="color:var(--navy-800);">${c.label}</strong>
          <span class="muted">${c.info}</span>
          <span style="color:var(--accent);font-size:0.82rem;font-weight:600;">View Tomorrow's Trains &rarr;</span>
        </a>`;
    }).join('');
  } catch (err) {
    RailApp.toast('Unable to load stations: ' + err.message, 'error');
  }

  document.getElementById('hero-search-form').addEventListener('submit', (e) => {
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

  document.getElementById('quick-pnr-form').addEventListener('submit', (e) => {
    e.preventDefault();
    const pnr = document.getElementById('quickPnrInput').value.trim();
    if (!pnr) {
      RailApp.toast('Please enter a PNR number.', 'error');
      return;
    }
    window.location.href = `pnr-status.html?pnr=${encodeURIComponent(pnr)}`;
  });
});
