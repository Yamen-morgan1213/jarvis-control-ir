# Jarvis Control IR

Full-capacity hardware IR blaster remote app (`com.jarvis.controlir`) designed for **Oppo Reno 16 5G** (`android.hardware.ConsumerIrManager`) paired with a **$0 Cloudflare Workers + SQLite Durable Objects MCP server** so Gemini ("Jarvis") has complete control over TVs, Air Conditioners, DSLR/Mirrorless Cameras, Fans, Projectors, Egypt/MENA Satellite Receivers, Soundbars, RGB LED Strips, DVD/Streaming Boxes, and any custom Raw IR / Pronto Hex signal.

## Highlights

- **Zero Hidden Categories (All 10 IR Categories Unlocked):** TV, Stateful HVAC Air Conditioner, DSLR & Mirrorless Camera Shutter (+ built-in Intervalometer), Fan & Air Cooler, Projector, Egypt/MENA Satellite Receivers (beIN, Humax, Starsat, Qmax, Tiger, Trumann, OSN, Nilesat Universal, Senator), Soundbar & Audio, 24-Key & 44-Key RGB LED Strips, DVD/Blu-ray/Apple TV/Mi Box, and Raw IR Lab (Carrier Hz + Microsecond Pattern / Pronto Hex).
- **Offline Real-Protocol Engine:** NEC, NECx, Samsung32, Sony SIRC 12/15/20-bit, Philips RC5, Philips RC6 Mode 0, Panasonic/Kaseikyo 48-bit, JVC, LG28, Sharp15, Dish 57.6kHz, Canon RC-1/RC-6 (32.768kHz), Nikon ML-L3 (38.4kHz), Pentax, Pronto Hex decoder, and 10 stateful HVAC AC encoders (Coolix24, Midea48, Gree64, LG28, Samsung, Sharp, Toshiba, Daikin, Haier, Mitsubishi).
- **"I Don't Know the Brand" Live Auto-Sweep:** Pulses Egypt/MENA's top brands first at ~1.2s pace with a giant **IT REACTED!** button, Back 1 Step, Pause/Resume, and 1-tap verification — triggerable either inside the app or remotely by Gemini via `ir_sweep_start`!
- **ColorOS 16 Minimalist UI + Bulletproof Keepalive:** `START_STICKY` ForegroundService, OkHttp 15s WebSocket ping/pong + 18s app-level JSON heartbeat, automatic multi-phone failover, and 1-tap ColorOS Battery Exemption & Floating Overlay helpers.
- **1-Tap In-App Self-Updater:** Automatically checks GitHub Releases and the Worker update channel on launch and installs signed updates in 1 tap without uninstalling or losing saved remotes or your token.

## MCP Tools Exposed to Gemini

1. `ir_list_devices` — Online IR phones (`hasIrEmitter`, carrier ranges) + all saved remotes & live sweep state.
2. `ir_list_catalog(category?, query?)` — All 10 categories and Egypt/MENA-prioritized brands.
3. `ir_send(remote_name, button?, repeat?, sequence?, ac_state?)` — Fire single key, batched sequence (`["POWER", "WAIT:400", "VOL_UP*3"]`), or full stateful HVAC AC frame.
4. `ir_send_brand(category, brand, button?, codeset_index?, sequence?, ac_state?, save_as?, room?)` — Fire directly by brand before or while saving a remote.
5. `ir_sweep_start(category, remote_name?, room?, pace_ms?)` — Launch live Auto-Sweep + floating **IT REACTED!** overlay on the phone.
6. `ir_sweep_status` — Poll until user taps **IT REACTED!** and receive the locked brand, codeset, saved remote name, and full button list.
7. `ir_sweep_stop` — Cancel an active sweep cleanly.
8. `ir_send_raw(carrier_hz?, pattern_us?, pronto_hex?, repeat?, save_as?, button_name?, room?)` — Transmit and optionally save any raw IR signal on Earth.

## Repository Structure

- `worker/` — Cloudflare Worker + SQLite Durable Object (`IrDevicePoolDO`) Streamable HTTP MCP server (`wrangler.jsonc`, Vitest tests).
- `android/` — Native Kotlin + Jetpack Compose Material 3 Android app (`com.jarvis.controlir`).
