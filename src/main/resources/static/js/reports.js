(() => {
  if (typeof Chart === 'undefined') return;
  const rows = selector => [...document.querySelectorAll(selector)].map(row => ({
    label: row.dataset.label, value: Number(row.dataset.value)
  }));
  const daily = rows('.daily-row');
  const dailyCanvas = document.getElementById('daily-chart');
  if (dailyCanvas && daily.length) new Chart(dailyCanvas, {
    type: 'line', data: { labels: daily.map(row => row.label), datasets: [{
      label: 'Doanh thu (₫)', data: daily.map(row => row.value), borderColor: '#1c242b',
      backgroundColor: 'rgba(28,36,43,.10)', fill: true, tension: .25
    }] }, options: { responsive: true, maintainAspectRatio: false,
      scales: { y: { beginAtZero: true, ticks: { callback: value => new Intl.NumberFormat('vi-VN').format(value) } } }
    }
  });
  const methods = rows('.method-row');
  const methodCanvas = document.getElementById('method-chart');
  if (methodCanvas && methods.length) new Chart(methodCanvas, {
    type: 'doughnut', data: { labels: methods.map(row => row.label), datasets: [{
      data: methods.map(row => row.value), backgroundColor: ['#1c242b','#ff8a72','#51606f','#9dabb1','#587168']
    }] }, options: { responsive: true, maintainAspectRatio: false }
  });
  const areas = rows('.area-row');
  const areaCanvas = document.getElementById('area-chart');
  if (areaCanvas && areas.length) new Chart(areaCanvas, {
    type: 'bar', data: { labels: areas.map(row => row.label), datasets: [{
      label: 'Lượt phiên', data: areas.map(row => row.value), backgroundColor: '#51606f', borderRadius: 5
    }] }, options: { responsive: true, maintainAspectRatio: false, indexAxis: 'y',
      scales: { x: { beginAtZero: true, ticks: { precision: 0 } } }
    }
  });
})();
