(() => {
  if (!window.Chart) return;
  const series = kind => [...document.querySelectorAll('[data-chart="' + kind + '"]')]
    .map(node => ({ label: node.dataset.label, value: Number(node.dataset.value), total: Number(node.dataset.total) }));
  const colors = ['#153e42', '#285b60', '#3d7374', '#718f8d', '#c5a56b', '#e3d2ae'];
  const paymentLabels = { CASH: 'Tiền mặt', BANK_TRANSFER: 'Chuyển khoản', CARD: 'Thẻ', E_WALLET: 'Ví điện tử' };
  const valueTick = percent => value => new Intl.NumberFormat('vi-VN').format(value) + (percent ? '%' : '');
  const fillPeriod = (rows, kind) => {
    if (kind !== 'daily' && kind !== 'monthly') return rows;
    const selected = document.getElementById('dashboard-date')?.value;
    if (!selected) return rows;
    const day = new Date(`${selected}T00:00:00Z`);
    if (Number.isNaN(day.getTime())) return rows;
    const byLabel = new Map(rows.map(row => [row.label, row]));
    return Array.from({ length: kind === 'daily' ? 7 : 6 }, (_, index) => {
      const date = new Date(day);
      if (kind === 'daily') date.setUTCDate(date.getUTCDate() - 6 + index);
      else { date.setUTCDate(1); date.setUTCMonth(date.getUTCMonth() - 5 + index); }
      const label = kind === 'daily'
        ? `${String(date.getUTCDate()).padStart(2, '0')}/${String(date.getUTCMonth() + 1).padStart(2, '0')}`
        : `${String(date.getUTCMonth() + 1).padStart(2, '0')}/${date.getUTCFullYear()}`;
      return byLabel.get(label) || { label, value: 0 };
    });
  };
  const make = (id, type, kind, options = {}) => {
    const canvas = document.getElementById(id);
    const dataRows = series(kind);
    if (!canvas || !dataRows.length) return;
    const rows = fillPeriod(dataRows, kind);
    const values = options.percent ? rows.map(row => row.total ? Math.round(row.value / row.total * 100) : 0) : rows.map(row => row.value);
    new Chart(canvas, {
      type,
      data: { labels: rows.map(row => kind === 'methods' ? paymentLabels[row.label] || row.label : row.label), datasets: [{
        label: options.label || 'Giá trị', data: values,
        backgroundColor: type === 'doughnut' ? colors : type === 'line' ? 'rgba(21,62,66,.1)' : colors.slice(0, rows.length),
        borderColor: '#153e42', borderWidth: type === 'line' ? 2 : 0, fill: type === 'line',
        tension: .3, borderRadius: type === 'bar' ? 4 : 0
      }] },
      options: {
        responsive: true, maintainAspectRatio: false, animation: { duration: 500 },
        indexAxis: options.horizontal ? 'y' : 'x',
        plugins: { legend: { display: type === 'doughnut', position: 'bottom', labels: { boxWidth: 10, usePointStyle: true } } },
        scales: type === 'doughnut' ? {} : options.horizontal
          ? { x: { beginAtZero: true, grid: { color: '#e8ece9' }, ticks: { callback: valueTick(false) } },
              y: { grid: { display: false }, ticks: { autoSkip: false } } }
          : { y: { beginAtZero: true, max: options.percent ? 100 : undefined, grid: { color: '#e8ece9' }, ticks: { callback: valueTick(options.percent) } },
              x: { grid: { display: false }, ticks: { maxRotation: 0, autoSkip: true } } }
      }
    });
  };
  make('dashboard-daily','line','daily',{label:'Doanh thu'});
  make('dashboard-monthly','bar','monthly',{label:'Doanh thu'});
  make('dashboard-best','bar','best',{horizontal:true,label:'Số lượng'});
  make('dashboard-methods','doughnut','methods',{label:'Giá trị'});
  make('dashboard-areas','bar','areas',{percent:true,label:'Công suất'});
})();
