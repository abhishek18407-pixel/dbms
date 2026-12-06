/**
 * Shared client-side validation and rendering helpers for search-trains.html and train-results.html.
 */
const TrainSearchUI = (() => {
  function todayIso() {
    return new Date().toISOString().split('T')[0];
  }

  function validateSearchInputs(source, dest, date) {
    if (!source || !dest) {
      return 'Please select both source and destination stations.';
    }
    if (source === dest) {
      return 'Source and destination stations cannot be the same.';
    }
    if (!date) {
      return 'Please select a journey date.';
    }
    if (date < todayIso()) {
      return 'Journey date cannot be in the past.';
    }
    return null;
  }

  function availabilityBadge(status) {
    const s = (status || '').toUpperCase();
    if (s === 'AVAILABLE') return '<span class="badge badge-success">AVAILABLE</span>';
    if (s === 'LIMITED') return '<span class="badge badge-warning">LIMITED SEATS</span>';
    if (s === 'WAITLIST') return '<span class="badge badge-danger">WAITLIST / FULL</span>';
    return `<span class="badge badge-info">${RailApp.escapeHtml(s)}</span>`;
  }

  function bindSwapButton(btnId, srcId, dstId) {
    const btn = document.getElementById(btnId);
    if (!btn) return;
    btn.addEventListener('click', () => {
      const src = document.getElementById(srcId);
      const dst = document.getElementById(dstId);
      if (!src || !dst) return;
      const tmp = src.value;
      src.value = dst.value;
      dst.value = tmp;
    });
  }

  return {
    todayIso,
    validateSearchInputs,
    availabilityBadge,
    bindSwapButton
  };
})();
