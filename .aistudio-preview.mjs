import http from 'node:http';

const PORT = 3000;

const html = `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>Lumina Studio — Native Android Kotlin Project</title>
  <style>
    :root { color-scheme: dark; }
    * { box-sizing: border-box; }
    body {
      margin: 0;
      min-height: 100vh;
      display: grid;
      place-items: center;
      background: #0b0d12;
      color: #f4f6fa;
      font-family: system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
      padding: 24px;
    }
    main {
      max-width: 620px;
      width: 100%;
      background: #141821;
      border: 1px solid rgba(255, 255, 255, 0.08);
      border-radius: 20px;
      padding: 28px;
    }
    h1 {
      margin: 0 0 8px;
      font-size: 22px;
      font-weight: 600;
      color: #f4f6fa;
    }
    p {
      margin: 0 0 16px;
      color: #94a0b8;
      line-height: 1.55;
      font-size: 14px;
    }
    .accent { color: #f5a623; font-weight: 600; }
    code {
      font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
      font-size: 12.5px;
      background: #1c222e;
      padding: 2px 6px;
      border-radius: 6px;
      color: #f4f6fa;
    }
    ul {
      margin: 0;
      padding-left: 18px;
      color: #94a0b8;
      font-size: 14px;
      line-height: 1.65;
    }
    li + li { margin-top: 6px; }
  </style>
</head>
<body>
  <main>
    <h1>Lumina Studio <span class="accent">· Android / Kotlin</span></h1>
    <p>
      This workspace contains a native Android application written in Kotlin and Jetpack Compose
      using a local, privacy-first Matter over Wi-Fi architecture (zero Google Play Services and zero vendor cloud APIs).
    </p>
    <ul>
      <li>Open this project folder in <strong>Android Studio</strong> and run <code>Sync Project with Gradle Files</code>.</li>
      <li>Build the default <code>debug</code> configuration for immediate UI testing with local demo bulbs.</li>
      <li>To pair physical Matter Wi-Fi bulbs, place your compiled <code>connectedhomeip</code> <code>CHIPController.jar</code>/<code>.aar</code> into <code>app/libs/</code> and <code>.so</code> files into <code>app/src/main/jniLibs/</code>.</li>
    </ul>
  </main>
</body>
</html>`;

const server = http.createServer((req, res) => {
  if (req.url === '/healthz') {
    res.writeHead(200, { 'Content-Type': 'application/json' });
    res.end(JSON.stringify({ status: 'ok' }));
    return;
  }
  res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
  res.end(html);
});

server.listen(PORT, '0.0.0.0', () => {
  console.log(`Lumina Studio Android workspace info server listening on port ${PORT}`);
});
