(() => {
  if (typeof Chart === 'undefined') return;
  const rows = selector => [...document.querySelectorAll(selector)].map(row => ({
    label: row.dataset.label, value: Number(row.dataset.value)
  }));
  const daily = rows('.daily-row');
  const dailyCanvas = document.getElementById('daily-chart');
  if (dailyCanvas && daily.length) new Chart(dailyCanvas, {
    type: 'line', data: { labels: daily.map(row => row.label), datasets: [{
      label: 'Doanh thu (₫)', data: daily.map(row => row.value), borderColor: '#12454d',
      backgroundColor: 'rgba(18,69,77,.12)', fill: true, tension: .25
    }] }, options: { responsive: true, maintainAspectRatio: false,
      scales: { y: { beginAtZero: true, ticks: { callback: value => new Intl.NumberFormat('vi-VN').format(value) } } }
    }
  });
  const methods = rows('.method-row');
  const methodCanvas = document.getElementById('method-chart');
  if (methodCanvas && methods.length) new Chart(methodCanvas, {
    type: 'doughnut', data: { labels: methods.map(row => row.label), datasets: [{
      data: methods.map(row => row.value), backgroundColor: ['#12454d','#cba76a','#5c91a1','#9dabb1','#587168']
    }] }, options: { responsive: true, maintainAspectRatio: false }
  });
})();
