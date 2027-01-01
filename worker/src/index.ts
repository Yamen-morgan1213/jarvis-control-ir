import {
  bytesToHex,
  derivePoolKey,
  extractToken,
  redactPathForLog,
  verifySharedToken,
} from "./auth";
import { renderInstallPage } from "./install-page";
import { handleMcpJsonRpc, type JsonRpcRequest } from "./mcp";
import { IrDevicePoolDO } from "./pool-do";

export { IrDevicePoolDO };

const CORS_HEADERS: Record<string, string> = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, PUT, DELETE, OPTIONS",
  "Access-Control-Allow-Headers":
    "Content-Type, Accept, Authorization, Mcp-Session-Id, MCP-Protocol-Version, X-Apk-Filename",
  "Access-Control-Expose-Headers": "Mcp-Session-Id",
  "Access-Control-Max-Age": "86400",
};

function jsonResponse(
  body: unknown,
  status = 200,
  extraHeaders?: Record<string, string>
): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      ...CORS_HEADERS,
      ...extraHeaders,
    },
  });
}

async function verifyRequestToken(
  request: Request,
  url: URL,
  env: Env,
  routePrefix: string
): Promise<{ ok: true; secret: string } | { ok: false; response: Response }> {
  const configured = env.JARVIS_SECRET_TOKEN;
  if (!configured || configured.trim().length < 8) {
    console.error(
      JSON.stringify({
        event: "missing_secret_config",
        path: redactPathForLog(url.pathname),
      })
    );
    return {
      ok: false,
      response: jsonResponse(
        {
          error:
            "Worker secret not configured. Set JARVIS_SECRET_TOKEN via wrangler secret put.",
        },
        503
      ),
    };
  }

  const provided = extractToken(request, url, routePrefix);
  const valid = await verifySharedToken(provided, configured.trim());
  if (!valid || !provided) {
    console.log(
      JSON.stringify({
        event: "auth_rejected",
        path: redactPathForLog(url.pathname),
      })
    );
    return {
      ok: false,
      response: jsonResponse(
        { error: "Unauthorized: invalid Shared Secret Token" },
        401
      ),
    };
  }

  return { ok: true, secret: configured.trim() };
}

async function authenticateAndResolvePool(
  request: Request,
  url: URL,
  env: Env,
  routePrefix: string
): Promise<
  | { ok: true; stub: DurableObjectStub<IrDevicePoolDO> }
  | { ok: false; response: Response }
> {
  const auth = await verifyRequestToken(request, url, env, routePrefix);
  if (!auth.ok) return auth;
  const poolKey = await derivePoolKey(auth.secret);
  return { ok: true, stub: env.IR_POOL.getByName(poolKey) };
}

interface ApkMetadata {
  sizeBytes?: number;
  sha256?: string;
  filename?: string;
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    try {
      if (url.pathname === "/robots.txt") {
        return new Response("User-agent: *\nDisallow: /\n", {
          status: 200,
          headers: { "Content-Type": "text/plain; charset=utf-8" },
        });
      }

      if (url.pathname === "/" || url.pathname === "/health") {
        return jsonResponse({
          ok: true,
          service: "jarvis-control-ir-relay",
          version: "1.0.0",
          protocol: "mcp-streamable-http",
          githubRepo: env.GITHUB_REPO || "Yamen-morgan1213/jarvis-control-ir",
        });
      }

      // Admin upload endpoints for private pre-linked APK & instant update manifest
      if (url.pathname === "/admin/release/apk" && request.method === "PUT") {
        const auth = await verifyRequestToken(request, url, env, "/admin");
        if (!auth.ok) return auth.response;

        const maxBytes = 25 * 1024 * 1024;
        const contentLen = Number(request.headers.get("Content-Length") ?? "0");
        if (contentLen > maxBytes) {
          return jsonResponse({ error: "APK exceeds 25 MB limit" }, 413);
        }

        const buf = await request.arrayBuffer();
        if (buf.byteLength < 1024 || buf.byteLength > maxBytes) {
          return jsonResponse({ error: "Invalid APK size" }, 400);
        }

        const hash = bytesToHex(await crypto.subtle.digest("SHA-256", buf));
        const filename =
          request.headers
            .get("X-Apk-Filename")
            ?.replace(/[^a-zA-Z0-9._-]/g, "") || "jarvis-control-ir.apk";

        await env.APP_RELEASES.put("latest.apk", buf, {
          metadata: { sizeBytes: buf.byteLength, sha256: hash, filename },
        });

        console.log(
          JSON.stringify({
            event: "apk_uploaded",
            sizeBytes: buf.byteLength,
            filename,
          })
        );
        return jsonResponse({
          ok: true,
          sizeBytes: buf.byteLength,
          sha256: hash,
          filename,
        });
      }

      if (url.pathname === "/admin/release/manifest" && request.method === "PUT") {
        const auth = await verifyRequestToken(request, url, env, "/admin");
        if (!auth.ok) return auth.response;

        const manifest = (await request.json()) as Record<string, unknown>;
        if (
          typeof manifest.versionCode !== "number" ||
          typeof manifest.versionName !== "string" ||
          typeof manifest.apkUrl !== "string"
        ) {
          return jsonResponse({ error: "Invalid version manifest fields" }, 400);
        }

        await env.APP_RELEASES.put("version.json", JSON.stringify(manifest));
        console.log(
          JSON.stringify({
            event: "manifest_uploaded",
            versionCode: manifest.versionCode,
            versionName: manifest.versionName,
          })
        );
        return jsonResponse({
          ok: true,
          versionCode: manifest.versionCode,
          versionName: manifest.versionName,
        });
      }

      // In-app 1-tap self-updater manifest endpoint
      if (url.pathname === "/updates" || url.pathname.startsWith("/updates/")) {
        const auth = await verifyRequestToken(request, url, env, "/updates");
        if (!auth.ok) return auth.response;
        const manifestJson = await env.APP_RELEASES.get("version.json");
        if (!manifestJson) {
          return jsonResponse({ error: "No release manifest uploaded yet" }, 404);
        }
        return new Response(manifestJson, {
          status: 200,
          headers: {
            "Content-Type": "application/json; charset=utf-8",
            "Cache-Control": "no-store",
            ...CORS_HEADERS,
          },
        });
      }

      // Streamed pre-linked APK download
      if (url.pathname.startsWith("/dl/")) {
        const auth = await verifyRequestToken(request, url, env, "/dl");
        if (!auth.ok) return auth.response;
        const { value, metadata } = await env.APP_RELEASES.getWithMetadata<ApkMetadata>(
          "latest.apk",
          { type: "stream" }
        );
        if (!value) {
          return jsonResponse({ error: "APK binary not uploaded yet" }, 404);
        }
        const headers: Record<string, string> = {
          "Content-Type": "application/vnd.android.package-archive",
          "Content-Disposition": `attachment; filename="${
            metadata?.filename || "jarvis-control-ir.apk"
          }"`,
          "Cache-Control": "no-store",
          "X-Robots-Tag": "noindex, nofollow",
        };
        if (typeof metadata?.sizeBytes === "number" && metadata.sizeBytes > 0) {
          headers["Content-Length"] = String(metadata.sizeBytes);
        }
        return new Response(value, { status: 200, headers });
      }

      // Clean ColorOS 16 1-tap install page
      if (url.pathname.startsWith("/install/")) {
        const auth = await verifyRequestToken(request, url, env, "/install");
        if (!auth.ok) return auth.response;

        const manifestRaw = await env.APP_RELEASES.get("version.json");
        let versionName = "1.0.0";
        let versionCode = 1;
        let sizeLabel = "~4 MB";
        if (manifestRaw) {
          try {
            const parsed = JSON.parse(manifestRaw) as {
              versionName?: string;
              versionCode?: number;
              sizeBytes?: number;
            };
            if (parsed.versionName) versionName = parsed.versionName;
            if (typeof parsed.versionCode === "number") versionCode = parsed.versionCode;
            if (typeof parsed.sizeBytes === "number" && parsed.sizeBytes > 0) {
              sizeLabel = `${(parsed.sizeBytes / (1024 * 1024)).toFixed(1)} MB`;
            }
          } catch {
            // fallback to defaults
          }
        }
        const encoded = encodeURIComponent(auth.secret);
        const repo = env.GITHUB_REPO || "Yamen-morgan1213/jarvis-control-ir";
        const html = renderInstallPage({
          versionName,
          versionCode,
          apkDownloadPath: `/dl/${encoded}/jarvis-control-ir.apk`,
          githubReleaseUrl: `https://github.com/${repo}/releases/latest`,
          sizeLabel,
        });
        return new Response(html, {
          status: 200,
          headers: {
            "Content-Type": "text/html; charset=utf-8",
            "Cache-Control": "no-store",
            "X-Robots-Tag": "noindex, nofollow",
          },
        });
      }

      // WebSocket endpoint for Android IR phone(s)
      if (url.pathname === "/ws" || url.pathname.startsWith("/ws/")) {
        const auth = await authenticateAndResolvePool(request, url, env, "/ws");
        if (!auth.ok) return auth.response;
        return auth.stub.fetch(request);
      }

      // Permanent Gemini MCP Streamable HTTP endpoint
      if (url.pathname === "/mcp" || url.pathname.startsWith("/mcp/")) {
        const auth = await authenticateAndResolvePool(request, url, env, "/mcp");
        if (!auth.ok) return auth.response;

        if (request.method === "DELETE") {
          return new Response(null, { status: 204, headers: CORS_HEADERS });
        }
        if (request.method === "GET") {
          return new Response(null, {
            status: 405,
            headers: { ...CORS_HEADERS, Allow: "POST, DELETE, OPTIONS" },
          });
        }
        if (request.method !== "POST") {
          return jsonResponse({ error: "Method not allowed" }, 405);
        }

        let payload: unknown;
        try {
          payload = await request.json();
        } catch {
          return jsonResponse(
            {
              jsonrpc: "2.0",
              id: null,
              error: { code: -32700, message: "Parse error: invalid JSON body" },
            },
            400
          );
        }

        const sessionId = request.headers.get("Mcp-Session-Id") || crypto.randomUUID();

        if (Array.isArray(payload)) {
          const replies: Record<string, unknown>[] = [];
          for (const item of payload) {
            if (item && typeof item === "object" && "method" in item) {
              const res = await handleMcpJsonRpc(item as JsonRpcRequest, auth.stub);
              if (res !== null) replies.push(res);
            }
          }
          if (replies.length === 0) {
            return new Response(null, {
              status: 202,
              headers: { ...CORS_HEADERS, "Mcp-Session-Id": sessionId },
            });
          }
          return jsonResponse(replies, 200, { "Mcp-Session-Id": sessionId });
        }

        if (!payload || typeof payload !== "object" || !("method" in payload)) {
          return jsonResponse(
            {
              jsonrpc: "2.0",
              id: null,
              error: { code: -32600, message: "Invalid JSON-RPC 2.0 request" },
            },
            400
          );
        }

        const reply = await handleMcpJsonRpc(payload as JsonRpcRequest, auth.stub);
        if (reply === null) {
          return new Response(null, {
            status: 202,
            headers: { ...CORS_HEADERS, "Mcp-Session-Id": sessionId },
          });
        }
        return jsonResponse(reply, 200, { "Mcp-Session-Id": sessionId });
      }

      return jsonResponse({ error: "Not found" }, 404);
    } catch (error) {
      const msg = error instanceof Error ? error.message : String(error);
      console.error(
        JSON.stringify({
          event: "unhandled_worker_error",
          path: redactPathForLog(url.pathname),
          error: msg,
        })
      );
      return jsonResponse({ error: "Internal server error" }, 500);
    }
  },
} satisfies ExportedHandler<Env>;
