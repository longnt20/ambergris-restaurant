import fs from 'node:fs/promises';
import path from 'node:path';
import { spawn } from 'node:child_process';
import { pathToFileURL } from 'node:url';

const outputDir = path.resolve('target/visual-qa');
const profile = path.join(outputDir, `order-kitchen-profile-${process.pid}`);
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
  await send('Page.enable');
  await send('Runtime.enable');
  for (const name of ['kitchen', 'order-pos']) {
    const preview = path.join(outputDir, `${name}-preview.html`);
    await fs.access(preview);
    await send('Page.navigate', { url: pathToFileURL(preview).href });
    for (let attempt = 0; attempt < 100; attempt++) {
      if (await evaluate('document.readyState === "complete" && !!document.querySelector("#main")')) break;
      await new Promise(resolve => setTimeout(resolve, 100));
    }
    for (const [width, height] of [[1280, 1024], [768, 900], [390, 844]]) {
      await send('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 1, mobile: width < 700 });
      await evaluate('document.fonts.ready.then(() => true)');
      await new Promise(resolve => setTimeout(resolve, 250));
      const overflow = await evaluate('document.documentElement.scrollWidth - window.innerWidth');
      if (overflow > 2) throw new Error(`${name} overflows ${width}px by ${overflow}px`);
      const image = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false });
      await fs.writeFile(path.join(outputDir, `${name}-${width}.png`), Buffer.from(image.data, 'base64'));
    }
    if (name === 'kitchen') {
      if (!await evaluate('document.querySelector("[data-app-toast=error]")?.classList.contains("show")'))
        throw new Error('Error toast did not appear');
      await evaluate('document.querySelector("[data-app-toast=error] [data-bs-dismiss=toast]").click()');
      await new Promise(resolve => setTimeout(resolve, 300));
      if (await evaluate('document.querySelector("[data-app-toast=error]")?.classList.contains("show")'))
        throw new Error('Error toast did not close');
    } else {
      await new Promise(resolve => setTimeout(resolve, 6000));
      if (await evaluate('document.querySelector("[data-app-toast=success]")?.classList.contains("show")'))
        throw new Error('Success toast did not hide automatically');
    }
  }
  console.log('Saved POS and kitchen previews at 1280, 768 and 390 px; toast dismiss behavior and overflow checks passed.');
} finally {
  socket?.close();
  chrome.kill();
}
