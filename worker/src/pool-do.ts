import { DurableObject } from "cloudflare:workers";

const STALE_HEARTBEAT_MS = 45_000;

export interface CarrierRange {
  minHz: number;
  maxHz: number;
}

export interface IrDeviceMeta {
  deviceId: string;
  deviceName: string;
  model: string;
  androidVersion: string;
  appVersion: string;
  hasIrEmitter: boolean;
  carrierRanges: CarrierRange[];
  connectedAt: number;
  lastSeenAt: number;
  remotesCount: number;
}

export interface AcStateSummary {
  power?: boolean;
  temp?: number;
  mode?: string;
  fan?: string;
  swing?: boolean;
}

export interface SavedRemoteSummary {
  id: string;
  name: string;
  room: string;
  category: string;
  brand: string;
  codesetId: string;
  availableButtons: string[];
  acState?: AcStateSummary;
}

export interface SweepStatusSnapshot {
  state: "idle" | "running" | "paused" | "verifying" | "locked" | "stopped";
  category?: string;
  remoteName?: string;
  room?: string;
  paceMs?: number;
  currentIndex?: number;
  totalCodesets?: number;
  currentBrand?: string;
  currentCodesetId?: string;
  currentProtocol?: string;
  lockedBrand?: string;
  lockedCodesetId?: string;
  lockedRemoteName?: string;
  lockedRoom?: string;
  availableButtons?: string[];
  updatedAt: number;
}

interface PendingCommand {
  deviceId: string;
  resolve: (result: CommandResult) => void;
  timer: ReturnType<typeof setTimeout>;
}

export interface CommandResult {
  ok: boolean;
  deviceId?: string;
  deviceName?: string;
  failoverFrom?: string;
  dataJson?: string;
  error?: string;
}

interface InboundFrame {
  type?: string;
  reqId?: string;
  ok?: boolean;
  data?: Record<string, unknown>;
  error?: string;
  ts?: number;
  deviceId?: string;
  deviceName?: string;
  model?: string;
  androidVersion?: string;
  appVersion?: string;
  hasIrEmitter?: boolean;
  carrierRanges?: CarrierRange[];
  remotes?: SavedRemoteSummary[];
  sweepState?: SweepStatusSnapshot;
}

export class IrDevicePoolDO extends DurableObject<Env> {
  private pendingCommands = new Map<string, PendingCommand>();

  constructor(ctx: DurableObjectState, env: Env) {
    super(ctx, env);
    this.ctx.setWebSocketAutoResponse(new WebSocketRequestResponsePair("ping", "pong"));
    this.ctx.blockConcurrencyWhile(async () => {
      this.ctx.storage.sql.exec(`
        CREATE TABLE IF NOT EXISTS pool_state (
          key TEXT PRIMARY KEY,
          value TEXT NOT NULL
        );
      `);
    });
  }

  private getStateValue(key: string): string | null {
    const rows = this.ctx.storage.sql
      .exec<{ value: string }>("SELECT value FROM pool_state WHERE key = ?", key)
      .toArray();
    return rows[0]?.value ?? null;
  }

  private setStateValue(key: string, value: string): void {
    this.ctx.storage.sql.exec(
      "INSERT INTO pool_state (key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value",
      key,
      value
    );
  }

  private getJsonState<T>(key: string): T | null {
    const raw = this.getStateValue(key);
    if (!raw) return null;
    try {
      return JSON.parse(raw) as T;
    } catch {
      return null;
    }
  }

  private setJsonState(key: string, value: unknown): void {
    this.setStateValue(key, JSON.stringify(value));
  }

  private readAttachment(ws: WebSocket): IrDeviceMeta | null {
    try {
      const meta = ws.deserializeAttachment() as IrDeviceMeta | null;
      if (meta && typeof meta.deviceId === "string" && meta.deviceId.length > 0) {
        return meta;
      }
      return null;
    } catch {
      return null;
    }
  }

  private writeAttachment(ws: WebSocket, meta: IrDeviceMeta): void {
    ws.serializeAttachment(meta);
  }

  private sendJson(ws: WebSocket, payload: Record<string, unknown>): void {
    ws.send(JSON.stringify(payload));
  }

  private rejectPendingForDevice(deviceId: string, reason: string): void {
    for (const [reqId, pending] of this.pendingCommands.entries()) {
      if (pending.deviceId === deviceId) {
        clearTimeout(pending.timer);
        this.pendingCommands.delete(reqId);
        pending.resolve({ ok: false, deviceId, error: reason });
      }
    }
  }

  private evictSocket(ws: WebSocket, meta: IrDeviceMeta, reason: string, code = 4001): void {
    this.rejectPendingForDevice(meta.deviceId, reason);
    try {
      ws.close(code, reason.slice(0, 100));
    } catch {
      // ignore already-closed socket
    }
    console.log(
      JSON.stringify({
        event: "ir_socket_evicted",
        deviceId: meta.deviceId,
        deviceName: meta.deviceName,
        reason,
      })
    );
  }

  private getOnlineSockets(evictStale = true): Array<{ ws: WebSocket; meta: IrDeviceMeta }> {
    const now = Date.now();
    const online: Array<{ ws: WebSocket; meta: IrDeviceMeta }> = [];
    for (const ws of this.ctx.getWebSockets()) {
      const meta = this.readAttachment(ws);
      if (!meta) continue;
      if (evictStale && now - meta.lastSeenAt > STALE_HEARTBEAT_MS) {
        this.evictSocket(
          ws,
          meta,
          `Heartbeat stale (${Math.round((now - meta.lastSeenAt) / 1000)}s)`
        );
        continue;
      }
      online.push({ ws, meta });
    }
    return online;
  }

  async fetch(request: Request): Promise<Response> {
    if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
      return Response.json(
        { error: "Expected WebSocket upgrade request" },
        { status: 426 }
      );
    }

    const now = Date.now();
    const deviceId = request.headers.get("X-Device-Id")?.trim() || crypto.randomUUID();
    const deviceName = request.headers.get("X-Device-Name")?.trim() || "Oppo Reno 16 5G";
    const model = request.headers.get("X-Device-Model")?.trim() || "Unknown";
    const androidVersion = request.headers.get("X-Android-Version")?.trim() || "Unknown";
    const appVersion = request.headers.get("X-App-Version")?.trim() || "1.0.0";
    const hasIrHeader = request.headers.get("X-Has-Ir-Emitter")?.trim().toLowerCase();
    const hasIrEmitter = hasIrHeader === "true" || hasIrHeader === "1";

    for (const existing of this.getOnlineSockets(false)) {
      if (existing.meta.deviceId === deviceId) {
        this.evictSocket(existing.ws, existing.meta, "Replaced by newer connection", 4000);
      }
    }

    const pair = new WebSocketPair();
    const [client, server] = Object.values(pair);
    if (!client || !server) {
      return Response.json({ error: "Failed to initialize WebSocket pair" }, { status: 500 });
    }

    this.ctx.acceptWebSocket(server, [`dev:${deviceId}`]);
    const meta: IrDeviceMeta = {
      deviceId,
      deviceName,
      model,
      androidVersion,
      appVersion,
      hasIrEmitter,
      carrierRanges: [],
      connectedAt: now,
      lastSeenAt: now,
      remotesCount: 0,
    };
    this.writeAttachment(server, meta);

    const activeId = this.getStateValue("active_device_id");
    const onlineSockets = this.getOnlineSockets(true);
    const activeStillOnline = onlineSockets.some((s) => s.meta.deviceId === activeId);
    if (!activeId || !activeStillOnline) {
      this.setStateValue("active_device_id", deviceId);
    }

    this.sendJson(server, {
      type: "welcome",
      deviceId,
      deviceName,
      serverTime: now,
    });

    console.log(
      JSON.stringify({
        event: "ir_device_connected",
        deviceId,
        deviceName,
        model,
        appVersion,
        hasIrEmitter,
        onlineCount: onlineSockets.length,
      })
    );

    return new Response(null, { status: 101, webSocket: client });
  }

  async webSocketMessage(ws: WebSocket, message: string | ArrayBuffer): Promise<void> {
    if (typeof message !== "string") return;

    let frame: InboundFrame;
    try {
      frame = JSON.parse(message) as InboundFrame;
    } catch {
      this.sendJson(ws, { type: "error", message: "Invalid JSON frame" });
      return;
    }

    const now = Date.now();
    const currentMeta = this.readAttachment(ws);
    const type = frame.type;

    if (type === "hello") {
      const deviceId = frame.deviceId?.trim() || currentMeta?.deviceId || crypto.randomUUID();
      for (const existing of this.getOnlineSockets(false)) {
        if (existing.ws !== ws && existing.meta.deviceId === deviceId) {
          this.evictSocket(existing.ws, existing.meta, "Replaced by newer connection", 4000);
        }
      }

      const remotes = Array.isArray(frame.remotes) ? frame.remotes : undefined;
      const updatedMeta: IrDeviceMeta = {
        deviceId,
        deviceName: frame.deviceName?.trim() || currentMeta?.deviceName || "Oppo Reno 16 5G",
        model: frame.model?.trim() || currentMeta?.model || "Unknown",
        androidVersion: frame.androidVersion?.trim() || currentMeta?.androidVersion || "Unknown",
        appVersion: frame.appVersion?.trim() || currentMeta?.appVersion || "1.0.0",
        hasIrEmitter:
          typeof frame.hasIrEmitter === "boolean"
            ? frame.hasIrEmitter
            : (currentMeta?.hasIrEmitter ?? false),
        carrierRanges: Array.isArray(frame.carrierRanges)
          ? frame.carrierRanges
          : (currentMeta?.carrierRanges ?? []),
        connectedAt: currentMeta?.connectedAt ?? now,
        lastSeenAt: now,
        remotesCount: remotes ? remotes.length : (currentMeta?.remotesCount ?? 0),
      };
      this.writeAttachment(ws, updatedMeta);

      if (remotes) {
        this.setJsonState(`remotes:${deviceId}`, remotes);
      }
      if (frame.sweepState && typeof frame.sweepState === "object") {
        this.setJsonState("sweep_state", { ...frame.sweepState, updatedAt: now });
      }

      const activeId = this.getStateValue("active_device_id");
      const online = this.getOnlineSockets(true);
      const activeOnline = online.find((s) => s.meta.deviceId === activeId);
      if (
        !activeOnline ||
        (!activeOnline.meta.hasIrEmitter && updatedMeta.hasIrEmitter)
      ) {
        this.setStateValue("active_device_id", deviceId);
      }

      this.sendJson(ws, {
        type: "welcome",
        deviceId: updatedMeta.deviceId,
        deviceName: updatedMeta.deviceName,
        serverTime: now,
      });
      return;
    }

    if (!currentMeta) return;
    const updatedMeta: IrDeviceMeta = { ...currentMeta, lastSeenAt: now };

    if (type === "ping") {
      this.writeAttachment(ws, updatedMeta);
      this.sendJson(ws, { type: "pong", ts: frame.ts ?? now, serverTime: now });
      return;
    }

    if (type === "remotes_sync") {
      const remotes = Array.isArray(frame.remotes) ? frame.remotes : [];
      updatedMeta.remotesCount = remotes.length;
      this.writeAttachment(ws, updatedMeta);
      this.setJsonState(`remotes:${updatedMeta.deviceId}`, remotes);
      this.sendJson(ws, { type: "remotes_sync_ack", count: remotes.length, serverTime: now });
      return;
    }

    if (type === "sweep_update") {
      this.writeAttachment(ws, updatedMeta);
      if (frame.sweepState && typeof frame.sweepState === "object") {
        this.setJsonState("sweep_state", { ...frame.sweepState, updatedAt: now });
      }
      if (Array.isArray(frame.remotes)) {
        updatedMeta.remotesCount = frame.remotes.length;
        this.writeAttachment(ws, updatedMeta);
        this.setJsonState(`remotes:${updatedMeta.deviceId}`, frame.remotes);
      }
      return;
    }

    if (type === "response" && typeof frame.reqId === "string") {
      this.writeAttachment(ws, updatedMeta);
      if (Array.isArray(frame.remotes)) {
        updatedMeta.remotesCount = frame.remotes.length;
        this.writeAttachment(ws, updatedMeta);
        this.setJsonState(`remotes:${updatedMeta.deviceId}`, frame.remotes);
      }
      if (frame.sweepState && typeof frame.sweepState === "object") {
        this.setJsonState("sweep_state", { ...frame.sweepState, updatedAt: now });
      }

      const pending = this.pendingCommands.get(frame.reqId);
      if (pending) {
        clearTimeout(pending.timer);
        this.pendingCommands.delete(frame.reqId);
        pending.resolve({
          ok: Boolean(frame.ok),
          deviceId: updatedMeta.deviceId,
          deviceName: updatedMeta.deviceName,
          dataJson: frame.data ? JSON.stringify(frame.data) : undefined,
          error: frame.error,
        });
      }
    }
  }

  async webSocketClose(ws: WebSocket, code: number, reason: string): Promise<void> {
    const meta = this.readAttachment(ws);
    if (meta) {
      this.rejectPendingForDevice(
        meta.deviceId,
        `IR phone "${meta.deviceName}" disconnected (${code})`
      );
      console.log(
        JSON.stringify({
          event: "ir_device_disconnected",
          deviceId: meta.deviceId,
          deviceName: meta.deviceName,
          code,
        })
      );
    }
    try {
      if (code >= 1000 && code < 5000 && ![1004, 1005, 1006, 1015].includes(code)) {
        ws.close(code, reason);
      } else {
        ws.close();
      }
    } catch {
      // ignore close errors
    }
  }

  async webSocketError(ws: WebSocket, error: unknown): Promise<void> {
    const meta = this.readAttachment(ws);
    if (meta) {
      this.rejectPendingForDevice(meta.deviceId, `IR phone "${meta.deviceName}" socket error`);
    }
    console.error(
      JSON.stringify({
        event: "ir_device_ws_error",
        deviceId: meta?.deviceId ?? "unknown",
        error: error instanceof Error ? error.message : String(error),
      })
    );
  }

  private resolveTargetSocket(
    deviceQuery?: string,
    preferIrEmitter = true
  ): { target?: { ws: WebSocket; meta: IrDeviceMeta }; failoverFrom?: string; error?: string } {
    const online = this.getOnlineSockets(true);
    if (online.length === 0) {
      return {
        error:
          "No Android IR phone is currently connected to this Secret Token pool. Open Jarvis Control IR on your Oppo Reno 16 5G and confirm Keepalive is connected.",
      };
    }

    const q = deviceQuery?.trim();
    if (q) {
      const lower = q.toLowerCase();
      const exact = online.find(
        (s) =>
          s.meta.deviceName.toLowerCase() === lower ||
          s.meta.deviceId.toLowerCase() === lower
      );
      if (exact) {
        this.setStateValue("active_device_id", exact.meta.deviceId);
        return { target: exact };
      }
      const partial = online.filter(
        (s) =>
          s.meta.deviceName.toLowerCase().includes(lower) ||
          s.meta.model.toLowerCase().includes(lower)
      );
      if (partial.length === 1 && partial[0]) {
        this.setStateValue("active_device_id", partial[0].meta.deviceId);
        return { target: partial[0] };
      }
      const names = online.map((s) => `"${s.meta.deviceName}"`).join(", ");
      return { error: `Device "${q}" is not connected. Online IR phones: ${names}.` };
    }

    const activeId = this.getStateValue("active_device_id");
    if (activeId) {
      const active = online.find((s) => s.meta.deviceId === activeId);
      if (active && (!preferIrEmitter || active.meta.hasIrEmitter)) {
        return { target: active };
      }
    }

    // Automatic failover: prefer IR-capable phones, sorted by freshest heartbeat
    const candidates = preferIrEmitter
      ? online.filter((s) => s.meta.hasIrEmitter)
      : online;
    const pool = candidates.length > 0 ? candidates : online;
    pool.sort((a, b) => b.meta.lastSeenAt - a.meta.lastSeenAt);

    const best = pool[0];
    if (!best) {
      return { error: "No online IR devices available." };
    }
    this.setStateValue("active_device_id", best.meta.deviceId);
    return {
      target: best,
      failoverFrom: activeId && activeId !== best.meta.deviceId ? activeId : undefined,
    };
  }

  async listDevices(deviceQuery?: string): Promise<{
    online_phones: Array<{
      deviceId: string;
      deviceName: string;
      model: string;
      androidVersion: string;
      appVersion: string;
      hasIrEmitter: boolean;
      carrierRanges: CarrierRange[];
      isDefault: boolean;
      lastSeenAgoMs: number;
      remotesCount: number;
    }>;
    active_device_id: string | null;
    saved_remotes: SavedRemoteSummary[];
    sweep_state: SweepStatusSnapshot;
  }> {
    const now = Date.now();
    const online = this.getOnlineSockets(true);
    let activeId = this.getStateValue("active_device_id");

    if (online.length > 0 && (!activeId || !online.some((s) => s.meta.deviceId === activeId))) {
      const sorted = [...online].sort((a, b) => {
        if (a.meta.hasIrEmitter !== b.meta.hasIrEmitter) {
          return a.meta.hasIrEmitter ? -1 : 1;
        }
        return b.meta.lastSeenAt - a.meta.lastSeenAt;
      });
      if (sorted[0]) {
        activeId = sorted[0].meta.deviceId;
        this.setStateValue("active_device_id", activeId);
      }
    }

    let remotes: SavedRemoteSummary[] = [];
    let sweepState: SweepStatusSnapshot = this.getJsonState<SweepStatusSnapshot>("sweep_state") ?? {
      state: "idle",
      updatedAt: now,
    };

    const resolved = this.resolveTargetSocket(deviceQuery, false);
    if (resolved.target) {
      const live = await this.invokeCommand({
        device: resolved.target.meta.deviceId,
        action: "list_devices",
        payloadJson: "{}",
        timeoutMs: 6_000,
        requireIrEmitter: false,
      });
      if (live.ok) {
        remotes =
          this.getJsonState<SavedRemoteSummary[]>(`remotes:${resolved.target.meta.deviceId}`) ?? [];
        sweepState = this.getJsonState<SweepStatusSnapshot>("sweep_state") ?? sweepState;
      } else {
        remotes =
          this.getJsonState<SavedRemoteSummary[]>(`remotes:${resolved.target.meta.deviceId}`) ?? [];
      }
    }

    return {
      online_phones: online.map(({ meta }) => ({
        deviceId: meta.deviceId,
        deviceName: meta.deviceName,
        model: meta.model,
        androidVersion: meta.androidVersion,
        appVersion: meta.appVersion,
        hasIrEmitter: meta.hasIrEmitter,
        carrierRanges: meta.carrierRanges.map((r) => ({ minHz: r.minHz, maxHz: r.maxHz })),
        isDefault: meta.deviceId === activeId,
        lastSeenAgoMs: Math.max(0, now - meta.lastSeenAt),
        remotesCount: meta.remotesCount,
      })),
      active_device_id: activeId,
      saved_remotes: remotes,
      sweep_state: sweepState,
    };
  }

  async getCachedSweepState(): Promise<SweepStatusSnapshot> {
    return (
      this.getJsonState<SweepStatusSnapshot>("sweep_state") ?? {
        state: "idle",
        updatedAt: Date.now(),
      }
    );
  }

  async invokeCommand(params: {
    device?: string;
    action: string;
    payloadJson?: string;
    timeoutMs?: number;
    requireIrEmitter?: boolean;
  }): Promise<CommandResult> {
    const requireIr = params.requireIrEmitter ?? true;
    const resolved = this.resolveTargetSocket(params.device, requireIr);
    if (!resolved.target) {
      return { ok: false, error: resolved.error ?? "No IR phone connected." };
    }

    const { ws, meta } = resolved.target;
    if (requireIr && !meta.hasIrEmitter) {
      return {
        ok: false,
        deviceId: meta.deviceId,
        deviceName: meta.deviceName,
        error: `Connected phone "${meta.deviceName}" (${meta.model}) reports hasIrEmitter=false — no built-in IR blaster hardware detected on this device.`,
      };
    }

    let parsedPayload: Record<string, unknown> = {};
    if (params.payloadJson) {
      try {
        const parsed = JSON.parse(params.payloadJson) as unknown;
        if (parsed && typeof parsed === "object" && !Array.isArray(parsed)) {
          parsedPayload = parsed as Record<string, unknown>;
        }
      } catch {
        parsedPayload = {};
      }
    }

    const reqId = crypto.randomUUID();
    const timeoutMs = Math.max(2_000, Math.min(params.timeoutMs ?? 15_000, 35_000));

    const result = await new Promise<CommandResult>((resolve) => {
      const timer = setTimeout(() => {
        this.pendingCommands.delete(reqId);
        resolve({
          ok: false,
          deviceId: meta.deviceId,
          deviceName: meta.deviceName,
          error: `Timed out waiting for "${meta.deviceName}" to respond to "${params.action}" after ${Math.round(timeoutMs / 1000)}s.`,
        });
      }, timeoutMs);

      this.pendingCommands.set(reqId, { deviceId: meta.deviceId, resolve, timer });

      try {
        this.sendJson(ws, {
          type: "cmd",
          reqId,
          action: params.action,
          payload: parsedPayload,
        });
      } catch (err) {
        clearTimeout(timer);
        this.pendingCommands.delete(reqId);
        this.evictSocket(ws, meta, "Send failed during IR command", 4002);
        resolve({
          ok: false,
          deviceId: meta.deviceId,
          deviceName: meta.deviceName,
          error: `Failed to send command to "${meta.deviceName}": ${
            err instanceof Error ? err.message : String(err)
          }`,
        });
      }
    });

    return {
      ...result,
      failoverFrom: resolved.failoverFrom,
    };
  }
}
