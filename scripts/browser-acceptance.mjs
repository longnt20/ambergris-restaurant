import fs from 'node:fs/promises';
import path from 'node:path';
import { spawn } from 'node:child_process';

const base = process.env.AMBERGRIS_BROWSER_BASE;
const username = process.env.AMBERGRIS_BROWSER_USER;
const password = process.env.AMBERGRIS_BROWSER_PASSWORD;
const customer = process.env.AMBERGRIS_BROWSER_CUSTOMER;
const customerPhone = process.env.AMBERGRIS_BROWSER_CUSTOMER_PHONE;
const tableId = process.env.AMBERGRIS_BROWSER_TABLE_ID;
const kgId = process.env.AMBERGRIS_BROWSER_KG_ID;
const plateId = process.env.AMBERGRIS_BROWSER_PLATE_ID;
const arrival = process.env.AMBERGRIS_BROWSER_ARRIVAL;
const end = process.env.AMBERGRIS_BROWSER_END;
const chromePath = process.env.AMBERGRIS_CHROME_PATH || 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe';
if ([base, username, password, customer, customerPhone, tableId, kgId, plateId, arrival, end].some(value => !value))
  throw new Error('Browser acceptance environment is incomplete');

const outputDir = path.resolve('target/visual-qa/m12-browser');
const profile = path.join(outputDir, `chrome-profile-${process.pid}`);
await fs.mkdir(outputDir, { recursive: true });
const chrome = spawn(chromePath, ['--headless=new', '--no-first-run', '--remote-debugging-port=0',
  `--user-data-dir=${profile}`, 'about:blank'], { stdio: 'ignore', windowsHide: true });
let socket;
try {
  let port;
  for (let attempt = 0; attempt < 80; attempt++) {
    try { port = Number((await fs.readFile(path.join(profile, 'DevToolsActivePort'), 'utf8')).split('\n')[0]); break; }
    catch { await new Promise(resolve => setTimeout(resolve, 100)); }
  }
  if (!port) throw new Error('Chrome DevTools port unavailable');
  const tabs = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
  socket = new WebSocket(tabs.find(tab => tab.type === 'page').webSocketDebuggerUrl);
  await new Promise((resolve, reject) => { socket.onopen = resolve; socket.onerror = reject; });
  let sequence = 0;
  const pending = new Map();
  socket.onmessage = event => {
    const message = JSON.parse(event.data);
    if (!message.id || !pending.has(message.id)) return;
    const { resolve, reject } = pending.get(message.id);
    pending.delete(message.id);
    message.error ? reject(new Error(message.error.message)) : resolve(message.result);
  };
  function send(method, params = {}) {
    const id = ++sequence;
    return new Promise((resolve, reject) => {
      pending.set(id, { resolve, reject });
      socket.send(JSON.stringify({ id, method, params }));
    });
  }
  async function evaluate(expression) {
    const result = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true });
    if (result.exceptionDetails) throw new Error(result.exceptionDetails.exception?.description || result.exceptionDetails.text);
    return result.result.value;
  }
  async function until(expression, timeout = 30000) {
    const deadline = Date.now() + timeout;
    while (Date.now() < deadline) {
      try { const value = await evaluate(expression); if (value) return value; } catch { /* navigation */ }
      await new Promise(resolve => setTimeout(resolve, 120));
    }
    throw new Error(`Timed out waiting for ${expression}`);
  }
  async function navigate(route) {
    const target = new URL(route, base);
    await send('Page.navigate', { url: target.href });
    await until(`location.pathname + location.search === ${JSON.stringify(target.pathname + target.search)} && document.readyState === "complete" && !!document.body`);
  }
  async function shot(name, width = 1280, height = 900) {
    await send('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 1, mobile: width < 700 });
    await evaluate('document.fonts.ready.then(() => true)');
    await new Promise(resolve => setTimeout(resolve, 350));
    const result = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false });
    await fs.writeFile(path.join(outputDir, `${name}-${width}.png`), Buffer.from(result.data, 'base64'));
  }
  await send('Page.enable');
  await send('Runtime.enable');
  await navigate('/login');
  await shot('login');
  await shot('login', 768);
  await shot('login', 390, 844);
  await send('Input.dispatchKeyEvent', { type: 'rawKeyDown', key: 'Tab', code: 'Tab', windowsVirtualKeyCode: 9 });
  if (!await evaluate('document.activeElement !== document.body && document.activeElement !== document.documentElement'))
    throw new Error('Keyboard Tab did not reach an interactive control');
  await evaluate(`(() => { const f=document.querySelector('form[action="/login"]'); f.querySelector('[name="username"]').value=${JSON.stringify(username)}; f.querySelector('[name="password"]').value=${JSON.stringify(password)}; f.requestSubmit(); return true; })()`);
  await until('location.pathname === "/dashboard"');
  await shot('dashboard');
  await navigate('/reservations');
  if (!await evaluate('!!document.querySelector("input[name=date]")?._flatpickr'))
    throw new Error('Reservation date filter picker did not initialize');
  await evaluate('document.querySelector("[data-open-reservation]").click()');
  await until('document.querySelector("#reservation-create-dialog")?.open');
  await evaluate('document.querySelector("[data-close-reservation]").click()');
  await navigate('/reservations/new');
  await until('document.querySelector("#reservation-create-dialog")?.open');
  await shot('reservation-form');
  await evaluate(`(() => {
    if (document.querySelector('#existing-customer-panel select')) throw new Error('Old customer select is still rendered');
    const tops=['arrivalTime','expectedEndTime','numberOfPeople'].map(name =>
      Math.round((document.querySelector('[name="' + name + '"]')._flatpickr?.altInput ||
        document.querySelector('[name="' + name + '"]')).getBoundingClientRect().top));
    if (new Set(tops).size !== 1) throw new Error('Reservation time fields are not on one row');
    const arrival=document.querySelector('[name="arrivalTime"]');
    if (!arrival._flatpickr?.altInput || !/^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}$/.test(arrival.value))
      throw new Error('Date picker did not preserve the ISO value for Spring');
    return true;
  })()`);
  await evaluate(`document.querySelector('[name="arrivalTime"]')._flatpickr.open()`);
  await until('!!document.querySelector("#reservation-create-dialog .flatpickr-calendar.open")');
  await shot('reservation-date-picker');
  await evaluate(`(() => {
    const arrival=document.querySelector('[name="arrivalTime"]');
    const calendar=arrival._flatpickr.calendarContainer;
    let day=[...calendar.querySelectorAll('.flatpickr-day')].find(node =>
      !node.classList.contains('selected') && !node.classList.contains('flatpickr-disabled') &&
      !node.classList.contains('prevMonthDay') && !node.classList.contains('nextMonthDay'));
    if (!day) {
      calendar.querySelector('.flatpickr-next-month').click();
      day=[...calendar.querySelectorAll('.flatpickr-day')].find(node =>
        !node.classList.contains('flatpickr-disabled') && !node.classList.contains('prevMonthDay') &&
        !node.classList.contains('nextMonthDay'));
    }
    if (!day) throw new Error('No selectable future day in date picker');
    day.click();
    if (!/^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}$/.test(arrival.value) ||
        document.querySelector('[name="expectedEndTime"]').value <= arrival.value)
      throw new Error('Picking a day did not synchronize reservation times');
    return true;
  })()`);
  await evaluate(`document.querySelector('[name="arrivalTime"]')._flatpickr.close()`);
  await send('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: true });
  await evaluate(`document.querySelector('[name="arrivalTime"]')._flatpickr.open()`);
  await until('!!document.querySelector("#reservation-create-dialog .flatpickr-calendar.open")');
  await shot('reservation-date-picker', 390, 844);
  await evaluate(`(() => { const rect=document.querySelector('#reservation-create-dialog .flatpickr-calendar.open').getBoundingClientRect();
    if (rect.bottom > innerHeight - 4 || rect.left < 0 || rect.right > innerWidth) throw new Error('Mobile date picker is clipped');
    return true; })()`);
  await evaluate(`document.querySelector('[name="arrivalTime"]')._flatpickr.close()`);
  await shot('reservation-form', 768);
  await shot('reservation-form', 390, 844);
  if (!await evaluate('(() => { const form=document.querySelector("#reservation-create-form"); return !form.dispatchEvent(new Event("submit", { bubbles:true, cancelable:true })); })()'))
    throw new Error('Reservation without a selected customer passed client validation');
  await evaluate(`(() => {
    document.querySelector('[data-customer-mode="NEW"]').click();
    if (!document.querySelector('[name="newCustomerName"]').required) throw new Error('New customer tab is inactive');
    return true;
  })()`);
  await shot('reservation-new-customer');
  await shot('reservation-new-customer', 390, 844);
  await evaluate(`(() => {
    document.querySelector('[data-customer-mode="EXISTING"]').click();
    const search=document.querySelector('[data-customer-search]');
    search.value=${JSON.stringify('IT M12 ' + username.slice(4))};
    search.dispatchEvent(new Event('input', { bubbles: true }));
    const result=document.querySelector('[data-customer-result][data-customer-id="${customer}"]');
    if (!result || result.hidden)
      throw new Error('Customer search did not match the existing customer');
    search.value=${JSON.stringify(customerPhone)};
    search.dispatchEvent(new Event('input', { bubbles: true }));
    if (result.hidden)
      throw new Error('Customer search did not match the phone number');
    return true;
  })()`);
  await shot('reservation-search-results');
  await shot('reservation-search-results', 390, 844);
  await evaluate(`(() => {
    const result=document.querySelector('[data-customer-result][data-customer-id="${customer}"]');
    result.click();
    if (document.querySelector('[name="customerId"]').value !== ${JSON.stringify(customer)}
        || document.querySelector('[data-customer-selected]').hidden)
      throw new Error('Selected customer card did not update');
    return true;
  })()`);
  await shot('reservation-selected-customer');
  await shot('reservation-selected-customer', 390, 844);
  await evaluate(`(() => {
    const f=document.querySelector('#reservation-create-form');
    f.querySelector('[name="arrivalTime"]').value=${JSON.stringify(arrival)};
    f.querySelector('[name="expectedEndTime"]').value=${JSON.stringify(end)};
    f.querySelector('[name="numberOfPeople"]').value='2';
    const table=f.querySelector('input[name="tableIds"][value=${JSON.stringify(tableId)}]');
    if (!table) throw new Error('Demo table is absent from reservation form'); table.checked=true;
    f.requestSubmit(); return true; })()`);
  await until('location.pathname === "/reservations"');
  const reservationId = await until(`(() => { const row=[...document.querySelectorAll('tbody tr')].find(row => row.textContent.includes(${JSON.stringify('IT M12 ' + username.slice(4))})); return row?.querySelector('form[action$="/confirm"]')?.action.match(/\\/reservations\\/(\\d+)\\/confirm$/)?.[1]; })()`);
  await evaluate(`(() => { const f=document.querySelector('form[action="/reservations/${reservationId}/confirm"]'); f.requestSubmit(); return true; })()`);
  await until(`(() => { const row=[...document.querySelectorAll('tbody tr')].find(row =>
    row.textContent.includes(${JSON.stringify('IT M12 ' + username.slice(4))}));
    return row?.querySelector('.badge')?.textContent.includes('Đã xác nhận'); })()`);
  await navigate(`/reservations/${reservationId}/edit`);
  if (!await evaluate('!!document.querySelector("[name=arrivalTime]")?._flatpickr'))
    throw new Error('Reservation edit picker did not initialize');
  await shot('reservation-edit-form', 390, 844);
  await navigate(`/sessions/new?reservationId=${reservationId}`);
  await shot('session-form');
  await shot('session-form', 768);
  await shot('session-form', 390, 844);
  if (!await evaluate('!!document.querySelector("[name=expectedEndTime]")?._flatpickr'))
    throw new Error('Session end-time picker did not initialize');
  await evaluate(`(() => { const f=document.querySelector('main form[method="post"]'); if(!f) throw new Error('Session form unavailable'); f.requestSubmit(); return true; })()`);
  const sessionId = await until('location.pathname.match(/^\\/sessions\\/(\\d+)$/)?.[1]');
  await shot('session-detail');
  await shot('session-detail', 768);
  await shot('session-detail', 390, 844);
  await navigate(`/sessions/${sessionId}/orders`);
  await shot('pos-empty');
  await shot('pos-empty', 768);
  await shot('pos-empty', 390, 844);
  await send('Emulation.setDeviceMetricsOverride', { width: 1280, height: 900, deviceScaleFactor: 1, mobile: false });
  await evaluate(`(() => { const kg=document.querySelector('.pos-add[data-item-id=${JSON.stringify(kgId)}]'); const plate=document.querySelector('.pos-add[data-item-id=${JSON.stringify(plateId)}]'); if(!kg||!plate) throw new Error('Demo menu items unavailable'); kg.click(); plate.click(); const kgQty=document.querySelector('[name="items[0].quantity"]'); kgQty.value='1.800'; kgQty.dispatchEvent(new Event('input',{bubbles:true})); const plateQty=document.querySelector('[name="items[1].quantity"]'); plateQty.value='2'; plateQty.dispatchEvent(new Event('input',{bubbles:true})); return document.querySelectorAll('.pos-cart-line').length; })()`);
  await shot('pos-cart');
  await shot('pos-cart', 768);
  await shot('pos-cart', 390, 844);
  await send('Emulation.setDeviceMetricsOverride', { width: 1280, height: 900, deviceScaleFactor: 1, mobile: false });
  await evaluate('(() => { document.querySelector("#pos-order-form").requestSubmit(); return true; })()');
  await until('location.pathname.endsWith("/orders") && !!document.querySelector(".pos-round")');
  if (!await evaluate('document.querySelectorAll(".pos-line-wait").length === 2 && document.querySelectorAll(".pos-line-context").length >= 4'))
    throw new Error('POS does not show table, order time and wait minutes for each item');
  await shot('pos-submitted', 390, 844);
  await navigate('/kitchen');
  await until(`document.querySelectorAll('.kitchen-waiting .kitchen-ticket[data-session-id="${sessionId}"]').length === 2`);
  await shot('kitchen-waiting');
  await shot('kitchen-waiting', 390, 844);
  for (const target of ['PREPARING', 'READY']) {
    for (let index = 0; index < 2; index++) {
      const source = target === 'PREPARING' ? 'waiting' : 'preparing';
      await evaluate(`(() => { const f=document.querySelector('.kitchen-${source} .kitchen-ticket[data-session-id="${sessionId}"] form'); if(!f) throw new Error('Missing kitchen transition ${target}'); f.requestSubmit(); return true; })()`);
      await until(`location.pathname === '/kitchen' && document.readyState === 'complete' && document.querySelectorAll('.kitchen-${source} .kitchen-ticket[data-session-id="${sessionId}"]').length === ${1 - index}`);
    }
  }
  await shot('kitchen-ready');
  await navigate(`/sessions/${sessionId}/orders`);
  if (!await evaluate('document.querySelectorAll(".pos-item-status form input[name=target][value=SERVED]").length === 2'))
    throw new Error('POS did not receive the ready items');
  for (let index = 0; index < 2; index++) {
    await evaluate('(() => { const f=document.querySelector(".pos-item-status form input[name=target][value=SERVED]")?.form; if(!f) throw new Error("Ready item unavailable in POS"); f.requestSubmit(); return true; })()');
    await until(`location.pathname.endsWith('/orders') && document.readyState === 'complete' && document.querySelectorAll('.pos-item-status form input[name="target"][value="SERVED"]').length === ${1 - index}`);
  }
  await shot('pos-served');
  await navigate(`/sessions/${sessionId}/bill/new`);
  await shot('bill-new');
  await shot('bill-new', 768);
  await shot('bill-new', 390, 844);
  await evaluate(`(() => { const f=document.querySelector('main form[method="post"]'); for(const name of ['discountAmount','taxAmount','serviceChargeAmount']) f.querySelector('[name="'+name+'"]').value='0'; f.requestSubmit(); return true; })()`);
  const billId = await until('location.pathname.match(/^\\/bills\\/(\\d+)$/)?.[1]');
  await shot('bill-detail');
  await shot('bill-detail', 768);
  await shot('bill-detail', 390, 844);
  await evaluate(`(() => { const f=document.querySelector('#bill-payment-form'); if(!f) throw new Error('Payment form unavailable'); const cash=f.querySelector('[name="paymentMethod"][value="CASH"]'); cash.checked=true; cash.dispatchEvent(new Event('change',{bubbles:true})); if(!f.checkValidity()) throw new Error('Payment form invalid: '+f.querySelector(':invalid')?.name); f.requestSubmit(); return true; })()`);
  await until('location.pathname.startsWith("/bills/") && document.body.textContent.includes("Hóa đơn đã thanh toán đủ")');
  await shot('bill-paid');
  await navigate(`/sessions/${sessionId}`);
  if (!await evaluate(`!!document.querySelector('form[action$="/close"]')`))
    throw new Error('Paid session must still require departure confirmation');
  await evaluate(`(() => { document.querySelector('form[action$="/close"]').requestSubmit(); return true; })()`);
  await until('document.querySelector("#stitch-confirm-dialog")?.open');
  await evaluate('document.querySelector("#stitch-confirm-dialog [data-confirm-accept]").click()');
  await until('location.pathname.match(/^\\/sessions\\/\\d+$/) && document.body.textContent.includes("Bàn đang dọn")');
  await navigate('/tables?area=IT');
  if (!await evaluate(`!!document.querySelector('.table-map-card form[action$="/ready"]')`))
    throw new Error('Departed table must require cleaning confirmation');
  await shot('tables-cleaning');
  await evaluate(`(() => { document.querySelector('.table-map-card form[action$="/ready"]').requestSubmit(); return true; })()`);
  await until('document.querySelector("#stitch-confirm-dialog")?.open');
  await evaluate('document.querySelector("#stitch-confirm-dialog [data-confirm-accept]").click()');
  await until('location.pathname === "/tables" && document.body.textContent.includes("Bàn đã được dọn")');
  await navigate(`/bills/${billId}/print`);
  await shot('bill-print');
  await navigate('/tables');
  await shot('tables');
  await send('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: true });
  await navigate(`/bills/${billId}`);
  await shot('bill-paid', 390, 844);
  await navigate('/reservations');
  await shot('reservations', 390, 844);
  const pages = [
    ['dashboard', '/dashboard'], ['tables', '/tables'], ['reservations', '/reservations'],
    ['sessions', '/sessions'], ['orders', '/orders'], ['bills', '/bills'],
    ['categories', '/categories'], ['menu', '/menu-items'], ['customers', '/customers'],
    ['employees', '/employees'], ['users', '/users'], ['reports', '/reports'],
  ];
  for (const [name, route] of pages) {
    await navigate(route);
    if (await evaluate('!!document.querySelector("input[name=password]")'))
      throw new Error(`Authentication was lost on ${route}`);
    for (const width of [1280, 768, 390]) {
      await shot(name, width, width === 390 ? 844 : 900);
      const overflow = await evaluate('document.documentElement.scrollWidth - window.innerWidth');
      if (overflow > 2) throw new Error(`${route} overflows the ${width}px viewport by ${overflow}px`);
    }
  }
  await navigate('/tables?area=IT');
  const filteredTables = await evaluate('document.querySelectorAll(".table-map-card").length');
  const seats = await evaluate('document.querySelectorAll(".table-map-card .table-map-seat").length');
  if (filteredTables !== 1 || seats !== 4)
    throw new Error(`Area filter returned ${filteredTables} tables and ${seats} seats; expected one four-seat table`);
  await shot('tables-filtered', 1280);
  await shot('tables-filtered', 390, 844);
  await navigate('/tables?area=NO_SUCH_AREA');
  if (!await evaluate('!!document.querySelector(".empty")'))
    throw new Error('Unknown area did not show the empty state');
  await navigate(`/bills/${billId}`);
  await shot('bill-paid', 768);
  process.stdout.write(JSON.stringify({ ok: true, reservationId, sessionId, billId, screenshots: outputDir }) + '\n');
} finally {
  socket?.close();
  chrome.kill();
}
