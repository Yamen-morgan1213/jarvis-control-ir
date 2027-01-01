const encoder = new TextEncoder();

export async function sha256Bytes(input: string): Promise<ArrayBuffer> {
  return crypto.subtle.digest("SHA-256", encoder.encode(input));
}

export function bytesToHex(buf: ArrayBuffer): string {
  return Array.from(new Uint8Array(buf))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

/**
 * Constant-time token verification: hashes both inputs to fixed 32-byte SHA-256 digests
 * so timing never leaks secret length or prefix bytes.
 */
export async function verifySharedToken(
  provided: string | null | undefined,
  expected: string | null | undefined
): Promise<boolean> {
  if (!provided || !expected) return false;
  const [a, b] = await Promise.all([sha256Bytes(provided), sha256Bytes(expected)]);
  return crypto.subtle.timingSafeEqual(a, b);
}

/**
 * Deterministic Durable Object pool key derived from the Shared Secret Token.
 * Never bound to hardware Keystore or device ID so multiple IR phones share one pool.
 */
export async function derivePoolKey(secret: string): Promise<string> {
  const digest = await sha256Bytes(`jarvis-control-ir-pool:v1:${secret}`);
  return `ir-pool:${bytesToHex(digest).slice(0, 32)}`;
}

/**
 * Extracts the Shared Secret Token from:
 * 1) Path segment: `/<prefix>/<TOKEN>` (used by Gemini MCP URL and phone WebSocket URL)
 * 2) `Authorization: Bearer <TOKEN>` header
 * 3) `?token=<TOKEN>` query parameter
 */
export function extractToken(
  request: Request,
  url: URL,
  routePrefix: string
): string | null {
  const path = url.pathname;
  if (routePrefix !== "/admin" && path.startsWith(`${routePrefix}/`)) {
    const seg = path.slice(routePrefix.length + 1).split("/")[0]?.trim() ?? "";
    if (seg.length > 0) {
      try {
        return decodeURIComponent(seg);
      } catch {
        return seg;
      }
    }
  }

  const authHeader = request.headers.get("Authorization");
  if (authHeader) {
    const match = authHeader.match(/^Bearer\s+(.+)$/i);
    if (match?.[1]?.trim()) {
      return match[1].trim();
    }
  }

  const qp = url.searchParams.get("token")?.trim();
  return qp && qp.length > 0 ? qp : null;
}

export function redactPathForLog(pathname: string): string {
  for (const prefix of ["/mcp/", "/ws/", "/dl/", "/updates/", "/install/"]) {
    if (pathname.startsWith(prefix)) {
      return `${prefix}[REDACTED]`;
    }
  }
  return pathname;
}
