export interface InstallPageModel {
  versionName: string;
  versionCode: number;
  apkDownloadPath: string;
  githubReleaseUrl: string;
  sizeLabel: string;
}

export function renderInstallPage(model: InstallPageModel): string {
  return `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <meta name="robots" content="noindex,nofollow" />
  <title>Jarvis Control IR</title>
  <style>
    :root {
      color-scheme: light dark;
      --bg: #f5f6fa;
      --card: #ffffff;
      --ink: #12151e;
      --muted: #646c80;
      --border: #e5e8f0;
      --accent: #1677ff;
      --soft: #ebf3ff;
      --ok: #10b981;
    }
    @media (prefers-color-scheme: dark) {
      :root {
        --bg: #0d0f14;
        --card: #171a22;
        --ink: #f2f4f8;
        --muted: #939cb0;
        --border: #262c3a;
        --accent: #4c96ff;
        --soft: #1a273d;
        --ok: #34d399;
      }
    }
    * { box-sizing: border-box; }
    body {
      margin: 0;
      min-height: 100vh;
      display: flex;
      align-items: center;
      justify-content: center;
      padding: 20px;
      background: var(--bg);
      color: var(--ink);
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    }
    .card {
      width: 100%;
      max-width: 420px;
      background: var(--card);
      border: 1px solid var(--border);
      border-radius: 28px;
      padding: 28px 24px;
    }
    .badge {
      display: inline-block;
      background: var(--soft);
      color: var(--accent);
      font-weight: 600;
      font-size: 12.5px;
      padding: 6px 12px;
      border-radius: 999px;
      margin-bottom: 14px;
    }
    h1 {
      margin: 0 0 6px;
      font-size: 24px;
      letter-spacing: -0.4px;
    }
    p {
      margin: 0 0 20px;
      color: var(--muted);
      font-size: 14.5px;
      line-height: 1.5;
    }
    .btn {
      display: block;
      width: 100%;
      text-align: center;
      text-decoration: none;
      background: var(--accent);
      color: #fff;
      font-weight: 600;
      font-size: 15.5px;
      padding: 15px 18px;
      border-radius: 18px;
      margin-bottom: 10px;
    }
    .btn-ghost {
      background: transparent;
      color: var(--accent);
      border: 1px solid var(--border);
      font-size: 14px;
      padding: 12px 16px;
    }
    .meta {
      margin-top: 10px;
      font-size: 12.5px;
      color: var(--muted);
      text-align: center;
    }
    ol {
      margin: 20px 0 0;
      padding-left: 18px;
      color: var(--muted);
      font-size: 13.5px;
      line-height: 1.65;
    }
    ol li strong { color: var(--ink); }
  </style>
</head>
<body>
  <main class="card">
    <span class="badge">v${model.versionName} &middot; Build ${model.versionCode}</span>
    <h1>Jarvis Control IR</h1>
    <p>Full-capacity hardware IR blaster remote for Oppo Reno 16 5G &mdash; pre-linked to your permanent Gemini MCP relay with 1-tap in-app updates.</p>
    <a class="btn" href="${model.apkDownloadPath}">Download Signed APK (${model.sizeLabel})</a>
    <a class="btn btn-ghost" href="${model.githubReleaseUrl}" target="_blank" rel="noopener">View on GitHub Releases</a>
    <div class="meta">TV &middot; AC &middot; DSLR &amp; CCTV Cameras &middot; Fan &middot; Projector &middot; Receiver &middot; Audio &middot; LED &middot; Smart Home &middot; Mega-Sweep &middot; Raw Forge</div>
    <ol>
      <li>Tap <strong>Download Signed APK</strong> and install it.</li>
      <li>Open <strong>Jarvis Control IR</strong> &mdash; it connects automatically to your MCP relay.</li>
      <li>Tap <strong>Battery Exemption</strong> in Settings for bulletproof ColorOS 16 keepalive.</li>
      <li>Future updates appear as a 1-tap <strong>Update</strong> banner right inside the app.</li>
    </ol>
  </main>
</body>
</html>`;
}
