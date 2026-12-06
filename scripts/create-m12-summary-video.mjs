import fs from 'node:fs/promises';
import path from 'node:path';
import { spawn } from 'node:child_process';
import { pathToFileURL } from 'node:url';

const dir = path.resolve('target/acceptance');
const slides = Array.from({ length: 8 }, (_, index) => `slides-preview/Slide ${index + 1}.PNG`);
for (const slide of slides) await fs.access(path.join(dir, slide));
const chromePath = process.env.AMBERGRIS_CHROME_PATH || 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe';
const profile = path.join(dir, `video-chrome-${process.pid}`);
await fs.mkdir(profile, { recursive: true });
const html = path.join(dir, 'video-source.html');
await fs.writeFile(html, '<!doctype html><html><head><meta charset="utf-8"></head><body></body></html>');
const chrome = spawn(chromePath, ['--headless=new', '--no-first-run', '--allow-file-access-from-files',
  '--remote-debugging-port=0', `--user-data-dir=${profile}`, 'about:blank'], { stdio: 'ignore', windowsHide: true });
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
  await send('Page.enable');
  await send('Runtime.enable');
  await send('Page.navigate', { url: pathToFileURL(html).href });
  for (let attempt = 0; attempt < 100; attempt++) {
    const state = await send('Runtime.evaluate', { expression: "location.protocol === 'file:' && document.readyState === 'complete'", returnByValue: true });
    if (state.result.value) break;
    if (attempt === 99) throw new Error('Video source page did not load');
    await new Promise(resolve => setTimeout(resolve, 100));
  }
  const payload = await send('Runtime.evaluate', {
    expression: `(${async function (slides) {
      const canvas = document.createElement('canvas');
      canvas.width = 1280;
      canvas.height = 720;
      document.body.append(canvas);
      const context = canvas.getContext('2d');
      const mime = ['video/mp4;codecs="avc1.42E01E"', 'video/webm;codecs=vp9', 'video/webm']
        .find(type => MediaRecorder.isTypeSupported(type));
      if (!mime) throw new Error('Chrome cannot record a canvas video');
      const images = await Promise.all(slides.map(async name => {
        const image = new Image();
        image.src = new URL(name, location.href).href;
        await image.decode();
        return image;
      }));
      const frames = [];
      const recorder = new MediaRecorder(canvas.captureStream(24), { mimeType: mime, videoBitsPerSecond: 3500000 });
      recorder.ondataavailable = event => { if (event.data.size) frames.push(event.data); };
      const stopped = new Promise((resolve, reject) => {
        recorder.onstop = resolve;
        recorder.onerror = reject;
      });
      context.drawImage(images[0], 0, 0, canvas.width, canvas.height);
      recorder.start(1000);
      for (const image of images) {
        context.drawImage(image, 0, 0, canvas.width, canvas.height);
        await new Promise(resolve => setTimeout(resolve, 3000));
      }
      recorder.stop();
      await stopped;
      const blob = new Blob(frames, { type: mime });
      const dataUrl = await new Promise((resolve, reject) => {
        const reader = new FileReader();
        reader.onload = () => resolve(reader.result);
        reader.onerror = reject;
        reader.readAsDataURL(blob);
      });
      return { mime, dataUrl };
    }} )(${JSON.stringify(slides)})`,
    awaitPromise: true, returnByValue: true,
  });
  if (payload.exceptionDetails) throw new Error(payload.exceptionDetails.exception?.description || payload.exceptionDetails.text);
  const { mime, dataUrl } = payload.result.value;
  const extension = mime.startsWith('video/mp4') ? 'mp4' : 'webm';
  const output = path.join(dir, `Ambergris_M12_Tom_tat_Chrome.${extension}`);
  await fs.writeFile(output, Buffer.from(dataUrl.split(',')[1], 'base64'));
  process.stdout.write(JSON.stringify({ output, mime, bytes: (await fs.stat(output)).size }) + '\n');
} finally {
  socket?.close();
  chrome.kill();
}
