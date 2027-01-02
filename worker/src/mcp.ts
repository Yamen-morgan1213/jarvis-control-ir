import { FALLBACK_IR_CATALOG } from "./catalog-summary";
import type { CommandResult, IrDevicePoolDO } from "./pool-do";

const SERVER_INFO = {
  name: "jarvis-control-ir",
  version: "2.1.0",
};

const SUPPORTED_PROTOCOL_VERSIONS = ["2025-03-26", "2024-11-05"];

const DEVICE_PARAM = {
  type: "string",
  description:
    "Optional IR phone name (e.g. 'Oppo Reno 16 5G'). Omit to use the active online IR phone with automatic failover.",
};

const AC_STATE_SCHEMA = {
  type: "object",
  description:
    "Full stateful HVAC air conditioner packet parameters. Sending ac_state builds and transmits a complete real AC frame.",
  properties: {
    power: { type: "boolean", description: "true to turn AC on, false to turn AC off." },
    temp: { type: "integer", minimum: 16, maximum: 30, description: "Target temperature in Celsius (16–30)." },
    mode: {
      type: "string",
      enum: ["cool", "heat", "dry", "fan", "auto"],
      description: "Operating mode.",
    },
    fan: {
      type: "string",
      enum: ["auto", "low", "med", "high"],
      description: "Fan speed.",
    },
    swing: { type: "boolean", description: "Vertical vane swing on/off." },
  },
};

const CATEGORY_ENUM = [
  "all",
  "tv",
  "ac",
  "fan",
  "camera",
  "cctv",
  "receiver",
  "media",
  "dvd",
  "projector",
  "audio",
  "led",
  "purifier",
  "vacuum",
  "heater",
  "appliance",
  "raw",
];

export const MCP_TOOLS = [
  {
    name: "ir_list_devices",
    description:
      "List all online Android IR phones in the Shared Secret Token pool (including hasIrEmitter & carrier frequency ranges) plus all saved remotes (name, room, category, brand, codesetId, available buttons) and current sweep state.",
    inputSchema: {
      type: "object",
      properties: {
        device: DEVICE_PARAM,
      },
    },
  },
  {
    name: "ir_list_catalog",
    description:
      "Search the full 10,500+ hardware IR database (1,780+ global & Egypt/MENA brands — old & new, including White Whale, Fresh, Tornado, Unionaire, Carrier, Canon, Nikon, Hikvision, etc.) across all 16 categories (every Oppo IR Remote category PLUS DSLR Cameras, Security CCTV/PTZ, Curtains, Car Audio, KVM & 29-Protocol Forge).",
    inputSchema: {
      type: "object",
      properties: {
        category: {
          type: "string",
          enum: CATEGORY_ENUM,
          description: "Optional category filter. Omit or use 'all' to list all 16 categories.",
        },
        query: {
          type: "string",
          description: "Optional brand search query across all 1,670+ brands (e.g. 'White Whale', 'Tornado', 'Carrier', 'Canon', 'Hikvision', 'Roomba', 'beIN').",
        },
        device: DEVICE_PARAM,
      },
    },
  },
  {
    name: "ir_send",
    description:
      "Transmit an IR button, batched button sequence (e.g. ['POWER', 'VOL_UP*3']), or full stateful HVAC AC packet on a saved remote. If the user says the device didn't respond, pass switch_variant='next' (or 'prev') to automatically switch and save the next verified codeset variant for that remote and fire immediately.",
    inputSchema: {
      type: "object",
      required: ["remote_name"],
      properties: {
        remote_name: {
          type: "string",
          description: "Saved remote name (case-insensitive exact or partial match, e.g. 'Living Room TV', 'White Whale Fan', 'Bedroom AC', 'Canon Camera').",
        },
        button: {
          type: "string",
          description: "Button key to fire (e.g. 'POWER', 'POWER_OFF', 'VOL_UP', 'MUTE', 'SHUTTER', 'SPEED', 'SWING', 'QUAD', 'RED', 'COOL_24'). Optional if sequence or ac_state is provided.",
        },
        repeat: {
          type: "integer",
          minimum: 1,
          maximum: 20,
          description: "Number of times to fire button (default 1, max 20).",
        },
        sequence: {
          type: "array",
          items: { type: "string" },
          maxItems: 25,
          description: "Batched sequence of buttons in one call. Supports 'BTN*N' repeat and 'WAIT:ms' syntax.",
        },
        ac_state: AC_STATE_SCHEMA,
        switch_variant: {
          type: "string",
          enum: ["next", "prev"],
          description: "Optional: switch this saved remote to the next or previous verified code variant and auto-save before firing.",
        },
        codeset_id: {
          type: "string",
          description: "Optional explicit codesetId to assign and auto-save on this remote before firing.",
        },
        device: DEVICE_PARAM,
      },
    },
  },
  {
    name: "ir_send_brand",
    description:
      "Transmit directly by category + brand across 1,670+ global & Egypt/MENA brands even before saving a remote (e.g. 'turn on White Whale fan', 'turn off Samsung TV', 'trigger Canon shutter'). Set auto_save=true or save_as to immediately save the working remote into the app automatically.",
    inputSchema: {
      type: "object",
      required: ["category", "brand"],
      properties: {
        category: {
          type: "string",
          enum: CATEGORY_ENUM,
          description: "Device category (all, tv, ac, fan, camera, cctv, receiver, media, dvd, projector, audio, led, purifier, vacuum, heater, appliance).",
        },
        brand: {
          type: "string",
          description: "Brand name (e.g. 'White Whale', 'Fresh', 'Tornado', 'Samsung', 'LG', 'Carrier', 'Canon', 'Nikon', 'Sony', 'Hikvision', 'beIN', 'Roomba').",
        },
        button: {
          type: "string",
          description: "Button key (e.g. 'POWER', 'VOL_UP', 'SPEED', 'SHUTTER', 'MENU'). Optional if sequence or ac_state is provided.",
        },
        codeset_index: {
          type: "integer",
          minimum: 0,
          maximum: 80,
          description: "0-based codeset index for brands with multiple IR protocols/variants (default 0). Increment if variant 0 didn't respond.",
        },
        repeat: {
          type: "integer",
          minimum: 1,
          maximum: 20,
          description: "Number of times to fire button (default 1).",
        },
        sequence: {
          type: "array",
          items: { type: "string" },
          maxItems: 25,
          description: "Optional batched sequence (e.g. ['POWER', 'WAIT:400', 'VOL_UP*3', 'RIGHT*2', 'OK']).",
        },
        ac_state: AC_STATE_SCHEMA,
        auto_save: {
          type: "boolean",
          description: "If true, automatically save this brand+codeset into the app without asking the user to tap Save.",
        },
        save_as: {
          type: "string",
          description: "Optional custom remote name to immediately save this verified brand+codeset permanently into the app.",
        },
        room: {
          type: "string",
          description: "Optional room name when saving (default 'Living Room').",
        },
        device: DEVICE_PARAM,
      },
    },
  },
  {
    name: "ir_sweep_start",
    description:
      "Start the exhaustive video-style 'I Don't Know the Brand' auto-sweep across 4,000+ unique real hardware IR signals (all old & new brands + Egypt OEM fan chips + Flipper Universal banks) with strictly isolated categories (Fan sweep NEVER triggers TVs!). Optionally pass 'brand' (e.g. brand='White Whale') to sweep all hardware variants for that brand. Use ir_sweep_status (includes recentHistory) and ir_sweep_control (pause, prev, next, jump, replay, verify, lock_and_save) to rewind, verify, and auto-save by voice!",
    inputSchema: {
      type: "object",
      properties: {
        category: {
          type: "string",
          enum: ["all", "tv", "ac", "fan", "camera", "cctv", "receiver", "media", "dvd", "projector", "audio", "led", "purifier", "vacuum", "heater", "appliance"],
          description: "Category to sweep (use specific category like 'tv' or 'fan' when known; use 'all' to sweep EVERYTHING across all 15 categories).",
        },
        brand: {
          type: "string",
          description: "Optional brand filter (e.g. 'White Whale', 'Samsung', 'Fresh') to sweep all real hardware & OEM codesets for that specific brand.",
        },
        deep_scan: {
          type: "boolean",
          description: "Include universal generic China/OEM TV boards during TV or 'all' sweeps (default true; strictly isolated from Fans to guarantee zero TV interference).",
        },
        remote_name: {
          type: "string",
          description: "Optional default name to auto-save once locked (e.g. 'White Whale Fan', 'Living Room TV').",
        },
        room: {
          type: "string",
          description: "Optional room label (e.g. 'Living Room', 'Bedroom').",
        },
        pace_ms: {
          type: "integer",
          minimum: 700,
          maximum: 4500,
          description: "Milliseconds between test pulses (default 1500ms for comfortable reaction time).",
        },
        device: DEVICE_PARAM,
      },
    },
  },
  {
    name: "ir_sweep_control",
    description:
      "Control an active 'I Don't Know the Brand' sweep like a video player by voice! If the user says 'Wait, it reacted a second ago!', call action='prev' (steps=1 or 2) or jump to an index from recentHistory, call action='replay' or action='verify' (button='VOL_UP'/'MUTE'/'SPEED') to confirm, then call action='lock_and_save' to auto-save permanently with zero manual tapping.",
    inputSchema: {
      type: "object",
      required: ["action"],
      properties: {
        action: {
          type: "string",
          enum: ["pause", "resume", "prev", "next", "jump", "replay", "verify", "lock_and_save"],
          description: "Video-style sweep transport & save command.",
        },
        steps: {
          type: "integer",
          minimum: 1,
          maximum: 15,
          description: "Number of signals to step backward/forward for action='prev' or 'next' (default 1).",
        },
        index: {
          type: "integer",
          minimum: 0,
          description: "Exact 0-based signal index for action='jump' (from ir_sweep_status recentHistory).",
        },
        button: {
          type: "string",
          description: "Optional verification button for action='verify' (e.g. 'VOL_UP', 'MUTE', 'POWER', 'SPEED', 'SWING', 'SHUTTER').",
        },
        remote_name: {
          type: "string",
          description: "Optional custom name when calling action='lock_and_save'.",
        },
        room: {
          type: "string",
          description: "Optional room label when calling action='lock_and_save'.",
        },
        device: DEVICE_PARAM,
      },
    },
  },
  {
    name: "ir_sweep_status",
    description:
      "Check the live status of an auto-sweep (idle, running, paused, verifying, locked, stopped) including current signal AND recentHistory (last 8 fired signals with exact index, brand, category, and timestamp so you can rewind cleanly with ir_sweep_control).",
    inputSchema: {
      type: "object",
      properties: {
        device: DEVICE_PARAM,
      },
    },
  },
  {
    name: "ir_sweep_stop",
    description: "Stop and dismiss an active 'I Don't Know the Brand' sweep cleanly.",
    inputSchema: {
      type: "object",
      properties: {
        device: DEVICE_PARAM,
      },
    },
  },
  {
    name: "ir_send_raw",
    description:
      "Transmit ANY unlisted IR signal on Earth using (1) protocol forge (29 protocols incl. nec, necx, nec42, samsung32, sony12/15/20, rc5, rc5x, rc6, rca, panasonic, panold, proton, pioneer, mitsubishi, jvc, sharp15, lg28, dish, canon, nikon, pentax, apple, roomba, fan12, fan12b, fan12s), (2) pronto_hex, OR (3) carrier_hz + pattern_us. Optionally save it permanently as a custom button inside the app.",
    inputSchema: {
      type: "object",
      properties: {
        protocol: {
          type: "string",
          enum: ["nec", "necx", "nec42", "samsung32", "sony12", "sony15", "sony20", "rc5", "rc5x", "rc6", "rca", "panasonic", "panold", "proton", "pioneer", "mitsubishi", "jvc", "sharp15", "lg28", "dish", "canon", "nikon", "pentax", "apple", "roomba", "fan12", "fan12b", "fan12s"],
          description: "Dynamic Protocol Forge: synthesize a real IR bit-frame directly on the phone.",
        },
        hex: {
          type: "string",
          description: "Optional hex code for protocol forge (e.g. '0x20DF10EF' for NEC, '0xB4B8F' for Sony20).",
        },
        address: { type: "integer", description: "Optional integer address byte for protocol forge." },
        sub_address: { type: "integer", description: "Optional integer sub-address/extended byte for protocol forge." },
        command: { type: "integer", description: "Optional integer command byte for protocol forge." },
        carrier_hz: {
          type: "integer",
          minimum: 15000,
          maximum: 60000,
          description: "Carrier frequency in Hz (e.g. 38000, 36000, 40000). Required when using pattern_us.",
        },
        pattern_us: {
          type: "array",
          items: { type: "integer", minimum: 20, maximum: 500000 },
          minItems: 2,
          maxItems: 1024,
          description: "Alternating mark/space durations in microseconds.",
        },
        pronto_hex: {
          type: "string",
          description: "Standard CCF Pronto Hex string (e.g. '0000 006D 0022 0002 ...').",
        },
        repeat: {
          type: "integer",
          minimum: 1,
          maximum: 10,
          description: "Number of transmissions (default 1).",
        },
        save_as: {
          type: "string",
          description: "Optional custom remote name to save this signal into.",
        },
        button_name: {
          type: "string",
          description: "Custom button label when using save_as (e.g. 'POWER' or 'SHUTTER').",
        },
        room: {
          type: "string",
          description: "Optional room name when saving with save_as.",
        },
        device: DEVICE_PARAM,
      },
    },
  },
];

function asString(value: unknown): string | undefined {
  return typeof value === "string" && value.trim().length > 0 ? value.trim() : undefined;
}

function asInt(value: unknown, fallback: number, min: number, max: number): number {
  if (typeof value !== "number" || !Number.isFinite(value)) return fallback;
  return Math.max(min, Math.min(max, Math.round(value)));
}

function textResult(obj: object, isError = false) {
  return {
    ...(isError ? { isError: true } : {}),
    content: [{ type: "text", text: JSON.stringify(obj) }],
  };
}

function formatCommandResult(res: CommandResult) {
  const out: Record<string, unknown> = {};
  if (res.deviceName) out.device = res.deviceName;
  if (res.failoverFrom) out.failover = true;
  if (!res.ok) {
    out.error = res.error ?? "IR command failed";
    return textResult(out, true);
  }
  if (res.dataJson) {
    try {
      const parsed = JSON.parse(res.dataJson) as unknown;
      if (parsed && typeof parsed === "object" && !Array.isArray(parsed)) {
        Object.assign(out, parsed);
      } else {
        out.result = parsed;
      }
    } catch {
      out.raw = res.dataJson;
    }
  }
  return textResult(out, false);
}

function filterFallbackCatalog(category?: string, query?: string) {
  const catLower = category?.toLowerCase();
  const qLower = query?.toLowerCase();
  return FALLBACK_IR_CATALOG.filter((c) => !catLower || c.id === catLower)
    .map((c) => ({
      category: c.id,
      label: c.label,
      brands: qLower
        ? c.brands.filter((b) => b.toLowerCase().includes(qLower))
        : c.brands,
      sampleButtons: c.sampleButtons,
    }))
    .filter((c) => !qLower || c.brands.length > 0 || c.category.includes(qLower));
}

async function dispatchToolCall(
  stub: DurableObjectStub<IrDevicePoolDO>,
  toolName: string,
  args: Record<string, unknown>
) {
  const device = asString(args.device);

  switch (toolName) {
    case "ir_list_devices": {
      const result = await stub.listDevices(device);
      return textResult(result, false);
    }

    case "ir_list_catalog": {
      const rawCat = asString(args.category)?.toLowerCase();
      const category = rawCat === "all" ? undefined : rawCat;
      const query = asString(args.query);
      const live = await stub.invokeCommand({
        device,
        action: "list_catalog",
        payloadJson: JSON.stringify({ category: category ?? null, query: query ?? null }),
        timeoutMs: 8_000,
        requireIrEmitter: false,
      });
      if (live.ok) {
        return formatCommandResult(live);
      }
      return textResult({
        source: "worker_catalog_index",
        note: "Phone currently offline; returning Egypt/MENA-prioritized 12-category catalog index.",
        categories: filterFallbackCatalog(category, query),
      });
    }

    case "ir_send": {
      const remoteName = asString(args.remote_name);
      if (!remoteName) {
        return textResult({ error: "remote_name is required." }, true);
      }
      const button = asString(args.button);
      const sequence = Array.isArray(args.sequence)
        ? args.sequence.filter((s): s is string => typeof s === "string" && s.trim().length > 0).slice(0, 25)
        : undefined;
      const acState =
        args.ac_state && typeof args.ac_state === "object" && !Array.isArray(args.ac_state)
          ? (args.ac_state as Record<string, unknown>)
          : undefined;

      if (!button && (!sequence || sequence.length === 0) && !acState) {
        return textResult(
          { error: "Provide at least one of 'button', 'sequence', or 'ac_state'." },
          true
        );
      }
      const repeat = asInt(args.repeat, 1, 1, 20);
      const switchVariant = asString(args.switch_variant)?.toLowerCase();
      const codesetId = asString(args.codeset_id);
      const res = await stub.invokeCommand({
        device,
        action: "send_remote",
        payloadJson: JSON.stringify({
          remote_name: remoteName,
          button: button ?? null,
          repeat,
          sequence: sequence ?? null,
          ac_state: acState ?? null,
          switch_variant: switchVariant ?? null,
          codeset_id: codesetId ?? null,
        }),
        timeoutMs: Math.min(30_000, 10_000 + (sequence?.length ?? repeat) * 600),
        requireIrEmitter: true,
      });
      return formatCommandResult(res);
    }

    case "ir_send_brand": {
      const category = asString(args.category)?.toLowerCase();
      const brand = asString(args.brand);
      if (!category || !brand) {
        return textResult({ error: "Both 'category' and 'brand' are required." }, true);
      }
      const button = asString(args.button);
      const sequence = Array.isArray(args.sequence)
        ? args.sequence.filter((s): s is string => typeof s === "string" && s.trim().length > 0).slice(0, 25)
        : undefined;
      const acState =
        args.ac_state && typeof args.ac_state === "object" && !Array.isArray(args.ac_state)
          ? (args.ac_state as Record<string, unknown>)
          : undefined;

      if (!button && (!sequence || sequence.length === 0) && !acState) {
        return textResult(
          { error: "Provide at least one of 'button', 'sequence', or 'ac_state'." },
          true
        );
      }
      const codesetIndex = asInt(args.codeset_index, 0, 0, 20);
      const repeat = asInt(args.repeat, 1, 1, 20);
      const autoSave = args.auto_save === true;
      const saveAs = asString(args.save_as);
      const room = asString(args.room);
      const res = await stub.invokeCommand({
        device,
        action: "send_brand",
        payloadJson: JSON.stringify({
          category,
          brand,
          button: button ?? null,
          codeset_index: codesetIndex,
          repeat,
          sequence: sequence ?? null,
          ac_state: acState ?? null,
          auto_save: autoSave,
          save_as: saveAs ?? null,
          room: room ?? null,
        }),
        timeoutMs: Math.min(30_000, 10_000 + (sequence?.length ?? repeat) * 600),
        requireIrEmitter: true,
      });
      return formatCommandResult(res);
    }

    case "ir_sweep_start": {
      const category = asString(args.category)?.toLowerCase() ?? "all";
      const brand = asString(args.brand);
      const deepScan = typeof args.deep_scan === "boolean" ? args.deep_scan : true;
      const remoteName = asString(args.remote_name);
      const room = asString(args.room);
      const paceMs = asInt(args.pace_ms, 1500, 700, 4500);
      const res = await stub.invokeCommand({
        device,
        action: "sweep_start",
        payloadJson: JSON.stringify({
          category,
          brand: brand ?? null,
          deep_scan: deepScan,
          remote_name: remoteName ?? null,
          room: room ?? null,
          pace_ms: paceMs,
        }),
        timeoutMs: 10_000,
        requireIrEmitter: true,
      });
      return formatCommandResult(res);
    }

    case "ir_sweep_control": {
      const action = asString(args.action)?.toLowerCase();
      if (!action) {
        return textResult(
          { error: "action is required (pause, resume, prev, next, jump, replay, verify, lock_and_save)." },
          true
        );
      }
      const steps = asInt(args.steps, 1, 1, 15);
      const index = asInt(args.index, 0, 0, 8000);
      const button = asString(args.button);
      const remoteName = asString(args.remote_name);
      const room = asString(args.room);
      const res = await stub.invokeCommand({
        device,
        action: "sweep_control",
        payloadJson: JSON.stringify({
          action,
          steps,
          index,
          button: button ?? null,
          remote_name: remoteName ?? null,
          room: room ?? null,
        }),
        timeoutMs: 10_000,
        requireIrEmitter: false,
      });
      return formatCommandResult(res);
    }

    case "ir_sweep_status": {
      const live = await stub.invokeCommand({
        device,
        action: "sweep_status",
        payloadJson: "{}",
        timeoutMs: 6_000,
        requireIrEmitter: false,
      });
      if (live.ok) {
        return formatCommandResult(live);
      }
      const cached = await stub.getCachedSweepState();
      return textResult({
        source: "cached",
        ...cached,
        phone_error: live.error,
      });
    }

    case "ir_sweep_stop": {
      const res = await stub.invokeCommand({
        device,
        action: "sweep_stop",
        payloadJson: "{}",
        timeoutMs: 8_000,
        requireIrEmitter: false,
      });
      return formatCommandResult(res);
    }

    case "ir_send_raw": {
      const prontoHex = asString(args.pronto_hex);
      const protocol = asString(args.protocol)?.toLowerCase();
      const hex = asString(args.hex);
      const address = typeof args.address === "number" && Number.isFinite(args.address) ? Math.round(args.address) : 0;
      const subAddress = typeof args.sub_address === "number" && Number.isFinite(args.sub_address) ? Math.round(args.sub_address) : 0;
      const command = typeof args.command === "number" && Number.isFinite(args.command) ? Math.round(args.command) : 0;
      const patternUs = Array.isArray(args.pattern_us)
        ? args.pattern_us
            .filter((n): n is number => typeof n === "number" && Number.isFinite(n) && n > 0)
            .map((n) => Math.round(n))
        : undefined;
      const carrierHz =
        typeof args.carrier_hz === "number" && Number.isFinite(args.carrier_hz)
          ? Math.round(args.carrier_hz)
          : undefined;
      const repeat = asInt(args.repeat, 1, 1, 10);
      const saveAs = asString(args.save_as);
      const buttonName = asString(args.button_name);
      const room = asString(args.room);

      if (!prontoHex && !protocol && (!carrierHz || !patternUs || patternUs.length < 2)) {
        return textResult(
          { error: "Provide 'protocol' (forge), 'pronto_hex', OR both 'carrier_hz' and 'pattern_us' (>= 2 ints)." },
          true
        );
      }

      const res = await stub.invokeCommand({
        device,
        action: "send_raw",
        payloadJson: JSON.stringify({
          protocol: protocol ?? null,
          hex: hex ?? null,
          address,
          sub_address: subAddress,
          command,
          carrier_hz: carrierHz ?? null,
          pattern_us: patternUs ?? null,
          pronto_hex: prontoHex ?? null,
          repeat,
          save_as: saveAs ?? null,
          button_name: buttonName ?? null,
          room: room ?? null,
        }),
        timeoutMs: 12_000,
        requireIrEmitter: true,
      });
      return formatCommandResult(res);
    }

    default:
      return textResult({ error: `Unknown MCP tool: ${toolName}` }, true);
  }
}

export interface JsonRpcRequest {
  jsonrpc?: string;
  id?: string | number | null;
  method: string;
  params?: Record<string, unknown>;
}

export async function handleMcpJsonRpc(
  req: JsonRpcRequest,
  stub: DurableObjectStub<IrDevicePoolDO>
): Promise<Record<string, unknown> | null> {
  const id = req.id ?? null;

  if (
    req.method === "notifications/initialized" ||
    req.method === "notifications/cancelled"
  ) {
    return null;
  }

  switch (req.method) {
    case "initialize": {
      const requested =
        typeof req.params?.protocolVersion === "string"
          ? req.params.protocolVersion
          : SUPPORTED_PROTOCOL_VERSIONS[0];
      const protocolVersion = SUPPORTED_PROTOCOL_VERSIONS.includes(requested)
        ? requested
        : SUPPORTED_PROTOCOL_VERSIONS[0];
      return {
        jsonrpc: "2.0",
        id,
        result: {
          protocolVersion,
          capabilities: {
            tools: { listChanged: false },
          },
          serverInfo: SERVER_INFO,
        },
      };
    }

    case "ping":
      return { jsonrpc: "2.0", id, result: {} };

    case "tools/list":
      return {
        jsonrpc: "2.0",
        id,
        result: { tools: MCP_TOOLS },
      };

    case "tools/call": {
      const name = asString(req.params?.name);
      if (!name) {
        return {
          jsonrpc: "2.0",
          id,
          error: { code: -32602, message: "Missing required params.name" },
        };
      }
      const rawArgs = req.params?.arguments;
      const args =
        rawArgs && typeof rawArgs === "object" && !Array.isArray(rawArgs)
          ? (rawArgs as Record<string, unknown>)
          : {};
      const toolResult = await dispatchToolCall(stub, name, args);
      return {
        jsonrpc: "2.0",
        id,
        result: toolResult,
      };
    }

    default:
      if (req.id === undefined) return null;
      return {
        jsonrpc: "2.0",
        id,
        error: { code: -32601, message: `Method not found: ${req.method}` },
      };
  }
}
