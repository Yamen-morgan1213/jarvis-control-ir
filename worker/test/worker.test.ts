import { SELF } from "cloudflare:test";
import { describe, expect, it } from "vitest";

const TOKEN = "test-secret-token-12345678";

async function mcpPost(body: unknown, token: string | null = TOKEN) {
  const path = token ? `/mcp/${token}` : "/mcp";
  return SELF.fetch(`https://example.com${path}`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
}

describe("Jarvis Control IR Worker MCP", () => {
  it("responds healthy on /health and disallows robots", async () => {
    const health = await SELF.fetch("https://example.com/health");
    expect(health.status).toBe(200);
    const data = (await health.json()) as { ok: boolean; service: string };
    expect(data.ok).toBe(true);
    expect(data.service).toBe("jarvis-control-ir-relay");

    const robots = await SELF.fetch("https://example.com/robots.txt");
    expect(robots.status).toBe(200);
    expect(await robots.text()).toContain("Disallow: /");
  });

  it("rejects unauthorized MCP requests with 401", async () => {
    const res = await mcpPost({ jsonrpc: "2.0", id: 1, method: "ping" }, "wrong-token");
    expect(res.status).toBe(401);
  });

  it("handles initialize and lists all 8 required IR MCP tools", async () => {
    const initRes = await mcpPost({
      jsonrpc: "2.0",
      id: 1,
      method: "initialize",
      params: { protocolVersion: "2025-03-26" },
    });
    expect(initRes.status).toBe(200);
    expect(initRes.headers.get("Mcp-Session-Id")).toBeTruthy();
    const initBody = (await initRes.json()) as {
      result: { serverInfo: { name: string }; protocolVersion: string };
    };
    expect(initBody.result.serverInfo.name).toBe("jarvis-control-ir");
    expect(initBody.result.protocolVersion).toBe("2025-03-26");

    const listRes = await mcpPost({ jsonrpc: "2.0", id: 2, method: "tools/list" });
    expect(listRes.status).toBe(200);
    const listBody = (await listRes.json()) as {
      result: { tools: Array<{ name: string }> };
    };
    const names = listBody.result.tools.map((t) => t.name);
    expect(names).toEqual([
      "ir_list_devices",
      "ir_list_catalog",
      "ir_send",
      "ir_send_brand",
      "ir_sweep_start",
      "ir_sweep_control",
      "ir_sweep_status",
      "ir_sweep_stop",
      "ir_send_raw",
    ]);
  });

  it("returns Egypt/MENA-prioritized catalog fallback when no phone is connected", async () => {
    const res = await mcpPost({
      jsonrpc: "2.0",
      id: 3,
      method: "tools/call",
      params: { name: "ir_list_catalog", arguments: { category: "tv" } },
    });
    expect(res.status).toBe(200);
    const body = (await res.json()) as {
      result: { content: Array<{ text: string }> };
    };
    const payload = JSON.parse(body.result.content[0].text) as {
      categories: Array<{ category: string; brands: string[] }>;
    };
    expect(payload.categories[0].category).toBe("tv");
    expect(payload.categories[0].brands.slice(0, 6)).toEqual([
      "LG",
      "Samsung",
      "Tornado",
      "Fresh",
      "Sharp",
      "Unionaire",
    ]);
  });

  it("returns immediate structured error when sending IR with no phone connected", async () => {
    const res = await mcpPost({
      jsonrpc: "2.0",
      id: 4,
      method: "tools/call",
      params: {
        name: "ir_send_brand",
        arguments: { category: "tv", brand: "Samsung", button: "POWER" },
      },
    });
    expect(res.status).toBe(200);
    const body = (await res.json()) as {
      result: { isError: boolean; content: Array<{ text: string }> };
    };
    expect(body.result.isError).toBe(true);
    const err = JSON.parse(body.result.content[0].text) as { error: string };
    expect(err.error).toContain("No Android IR phone");
  });

  it("validates ir_send_raw arguments cleanly", async () => {
    const res = await mcpPost({
      jsonrpc: "2.0",
      id: 5,
      method: "tools/call",
      params: { name: "ir_send_raw", arguments: {} },
    });
    const body = (await res.json()) as {
      result: { isError: boolean; content: Array<{ text: string }> };
    };
    expect(body.result.isError).toBe(true);
    expect(body.result.content[0].text).toContain("pronto_hex");
  });

  it("exposes all 12 IR categories including DSLR cameras, CCTV/PTZ cameras, and Smart Home", async () => {
    const res = await mcpPost({
      jsonrpc: "2.0",
      id: 6,
      method: "tools/call",
      params: { name: "ir_list_catalog", arguments: {} },
    });
    expect(res.status).toBe(200);
    const body = (await res.json()) as {
      result: { content: Array<{ text: string }> };
    };
    const payload = JSON.parse(body.result.content[0].text) as {
      categories: Array<{ category: string; brands: string[] }>;
    };
    const cats = payload.categories.map((c) => c.category);
    expect(cats).toHaveLength(12);
    expect(cats).toContain("camera");
    expect(cats).toContain("cctv");
    expect(cats).toContain("appliance");
    const cctv = payload.categories.find((c) => c.category === "cctv");
    expect(cctv?.brands).toContain("Hikvision");
    expect(cctv?.brands).toContain("Dahua");
  });
});
