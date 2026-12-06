import fs from 'node:fs/promises';
import path from 'node:path';
import { spawn } from 'node:child_process';

const base = process.env.AMBERGRIS_BROWSER_BASE;
const username = process.env.AMBERGRIS_BROWSER_USER;
const password = process.env.AMBERGRIS_BROWSER_PASSWORD;
const area = process.env.AMBERGRIS_BROWSER_AREA;
const number = process.env.AMBERGRIS_BROWSER_TABLE_NUMBER;
if ([base, username, password, area, number].some(value => !value))
  throw new Error('Table map browser environment is incomplete');

const outputDir = path.resolve('target/visual-qa/table-map');
const profile = path.join(outputDir, `chrome-profile-${process.pid}`);
await fs.mkdir(outputDir, { recursive: true });
const chromePath = process.env.AMBERGRIS_CHROME_PATH || 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe';
const chrome = spawn(chromePath, ['--headless=new', '--no-first-run', '--remote-debugging-port=0',
  `--user-data-dir=${profile}`, 'about:blank'], { stdio: 'ignore', windowsHide: true });
let socket;
try {
  let port;
  for (let attempt = 0; attempt < 100; attempt++) {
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
    const result = await send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true });
    if (result.exceptionDetails) throw new Error(result.exceptionDetails.exception?.description || result.exceptionDetails.text);
    return result.result.value;
  }
  async function until(expression) {
    for (let attempt = 0; attempt < 200; attempt++) {
      try { if (await evaluate(expression)) return; } catch { /* page navigation */ }
      await new Promise(resolve => setTimeout(resolve, 150));
    }
    throw new Error(`Timed out waiting for ${expression}`);
  }
  async function navigate(route) {
    const target = new URL(route, base);
    await send('Page.navigate', { url: target.href });
    await until(`location.pathname + location.search === ${JSON.stringify(target.pathname + target.search)} && document.readyState === 'complete' && !!document.body`);
  }
  async function shot(name, width, height = 900) {
    await send('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 1, mobile: width < 700 });
    await evaluate('document.fonts.ready.then(() => true)');
    await new Promise(resolve => setTimeout(resolve, 300));
    const overflow = await evaluate('document.documentElement.scrollWidth - window.innerWidth');
    if (overflow > 2) throw new Error(`${name} overflows ${width}px by ${overflow}px`);
    const image = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false });
    await fs.writeFile(path.join(outputDir, `${name}-${width}.png`), Buffer.from(image.data, 'base64'));
  }
  await send('Page.enable');
  await send('Runtime.enable');
  await navigate('/login');
  await evaluate(`(() => { const f=document.querySelector('form[action="/login"]'); f.querySelector('[name=username]').value=${JSON.stringify(username)}; f.querySelector('[name=password]').value=${JSON.stringify(password)}; f.requestSubmit(); return true; })()`);
  await until('location.pathname === "/dashboard" && document.readyState === "complete"');
  await navigate('/tables/new');
  if (!await evaluate('!!document.querySelector("#tableShape option[value=ROUND]") && !!document.querySelector("#tableShape option[value=RECTANGULAR]") && document.querySelector("#tableShape").value === "ROUND"'))
    throw new Error('The table form does not offer both shapes with ROUND as default');
  await shot('table-form', 1280);
  await shot('table-form', 390, 844);
  await navigate('/tables');
  for (const width of [1280, 768, 390]) await shot('all-areas', width, width === 390 ? 844 : 900);
  const mismatches = await evaluate('([...document.querySelectorAll(".table-map-card")].filter(card => Number(card.querySelector(".table-map-capacity span")?.textContent.match(/\\d+/)?.[0]) !== card.querySelectorAll(".table-map-seat,.table-map-rect-seat").length)).length');
  if (mismatches) throw new Error(`${mismatches} tables have an incorrect visual seat count`);

  await send('Emulation.setDeviceMetricsOverride', { width: 1280, height: 900, deviceScaleFactor: 1, mobile: false });
  await navigate('/tables');
  await evaluate(`(() => { const f=document.querySelector('.table-map-filters'); f.querySelector('[name=area]').value=${JSON.stringify(area)}; f.requestSubmit(); return true; })()`);
  await until(`new URLSearchParams(location.search).get('area') === ${JSON.stringify(area)} && document.readyState === 'complete' && document.querySelectorAll('.table-map-card').length === 1`);
  if (await evaluate('document.querySelectorAll(".table-map-rect-seat").length') !== 6)
    throw new Error('Desktop area filter did not retain the six seats');
  if (await evaluate('document.querySelector(".table-map-visual")?.dataset.shape') !== 'RECTANGULAR')
    throw new Error('Desktop table shape was not rendered as a rectangle');
  await shot('filtered-area', 1280);

  await send('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: true });
  await navigate('/tables');
  await evaluate(`(() => { const link=[...document.querySelectorAll('.table-area-chips a')].find(a=>a.textContent.trim()===${JSON.stringify(area)}); if(!link) throw new Error('Area chip missing'); link.click(); return true; })()`);
  await until(`new URLSearchParams(location.search).get('area') === ${JSON.stringify(area)} && document.readyState === 'complete' && document.querySelectorAll('.table-map-card').length === 1`);
  if (await evaluate('document.querySelectorAll(".table-map-rect-seat").length') !== 6)
    throw new Error('Mobile area chip did not retain the six seats');
  await shot('filtered-area', 390, 844);
  await navigate('/tables?area=NO_SUCH_AREA');
  if (!await evaluate('!!document.querySelector(".empty")')) throw new Error('Empty area state missing');
  await shot('empty-area', 390, 844);
  process.stdout.write(JSON.stringify({ ok: true, area, number, screenshots: outputDir }) + '\n');
} finally {
  socket?.close();
  chrome.kill();
}
