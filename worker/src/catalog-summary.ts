export interface CatalogCategorySummary {
  id: string;
  label: string;
  brands: string[];
  sampleButtons: string[];
}

/**
 * Compact Egypt/MENA-prioritized IR catalog index embedded in the Worker as a fast
 * fallback when querying catalog offline. When a phone is connected, `ir_list_catalog`
 * queries the phone's complete offline protocol codeset engine directly.
 */
export const FALLBACK_IR_CATALOG: CatalogCategorySummary[] = [
  {
    id: "tv",
    label: "TV",
    brands: [
      "LG", "Samsung", "Tornado", "Fresh", "Sharp", "Unionaire",
      "TCL", "Toshiba", "Sony", "Hisense", "Xiaomi", "Philips",
      "Ata", "Jac", "Hoho", "Panasonic", "JVC", "Skyworth"
    ],
    sampleButtons: [
      "POWER", "MUTE", "VOL_UP", "VOL_DOWN", "CH_UP", "CH_DOWN",
      "INPUT", "HOME", "MENU", "BACK", "EXIT", "UP", "DOWN", "LEFT", "RIGHT", "OK",
      "NUM_0", "NUM_1", "NUM_2", "NUM_3", "NUM_4", "NUM_5", "NUM_6", "NUM_7", "NUM_8", "NUM_9", "INFO"
    ]
  },
  {
    id: "ac",
    label: "Air Conditioner (HVAC Stateful)",
    brands: [
      "Carrier", "Fresh", "Sharp", "Tornado", "Unionaire", "Midea",
      "Gree", "LG", "Samsung", "York", "Haier", "Toshiba", "Daikin", "Mitsubishi", "Hisense"
    ],
    sampleButtons: [
      "POWER_ON", "POWER_OFF", "COOL_24", "TEMP_UP", "TEMP_DOWN",
      "MODE", "FAN", "SWING", "STATEFUL_AC(power,temp:16-30,mode,fan,swing)"
    ]
  },
  {
    id: "camera",
    label: "Camera (DSLR & Mirrorless IR Shutter)",
    brands: ["Canon", "Nikon", "Sony", "Pentax", "Olympus", "Fujifilm", "Panasonic"],
    sampleButtons: ["SHUTTER", "SHUTTER_2S", "VIDEO_REC", "FOCUS", "ZOOM_IN", "ZOOM_OUT", "MENU", "PLAYBACK"]
  },
  {
    id: "fan",
    label: "Fan & Air Cooler",
    brands: ["Fresh", "Tornado", "Toshiba", "Unionaire", "Ata", "Midea", "Xiaomi", "Dyson", "KDK"],
    sampleButtons: ["POWER", "SPEED", "SWING", "MODE", "TIMER", "COOL"]
  },
  {
    id: "projector",
    label: "Projector",
    brands: ["Epson", "BenQ", "Sony", "Optoma", "LG", "Xiaomi", "ViewSonic", "Panasonic", "Acer", "NEC"],
    sampleButtons: ["POWER", "SOURCE", "HDMI", "MUTE", "FREEZE", "VOL_UP", "VOL_DOWN", "MENU", "KEYSTONE_UP", "KEYSTONE_DOWN"]
  },
  {
    id: "receiver",
    label: "Satellite Receiver / Set-Top Box",
    brands: ["beIN", "Humax", "Starsat", "Qmax", "Tiger", "Trumann", "OSN", "Nilesat Universal", "Senator", "Astra", "Nova"],
    sampleButtons: ["POWER", "MUTE", "VOL_UP", "VOL_DOWN", "CH_UP", "CH_DOWN", "OK", "UP", "DOWN", "LEFT", "RIGHT", "MENU", "EXIT", "INFO", "EPG", "FAV", "SAT", "NUM_0..9"]
  },
  {
    id: "audio",
    label: "Soundbar & Audio / Home Theater",
    brands: ["LG", "Samsung", "Sony", "JBL", "Yamaha", "Bose", "Denon", "Philips", "TCL", "Pioneer"],
    sampleButtons: ["POWER", "MUTE", "VOL_UP", "VOL_DOWN", "INPUT", "BLUETOOTH", "OPTICAL", "BASS_UP", "BASS_DOWN", "EQ", "PLAY_PAUSE"]
  },
  {
    id: "led",
    label: "RGB LED Strips & IR Lamps",
    brands: ["24-Key RGB Strip", "44-Key RGB Strip", "Magic LED Strip", "RGB IR Bulb", "Yeelight / Xiaomi Lamp"],
    sampleButtons: ["ON", "OFF", "BRIGHT_UP", "BRIGHT_DOWN", "RED", "GREEN", "BLUE", "WHITE", "ORANGE", "YELLOW", "CYAN", "PURPLE", "FLASH", "STROBE", "FADE", "SMOOTH"]
  },
  {
    id: "media",
    label: "DVD / Blu-ray / Streaming Box",
    brands: ["Apple TV", "Mi Box / Android TV", "Sony DVD/Blu-ray", "LG DVD/Blu-ray", "Samsung DVD", "Panasonic DVD"],
    sampleButtons: ["POWER", "PLAY", "PAUSE", "STOP", "MENU", "HOME", "BACK", "UP", "DOWN", "LEFT", "RIGHT", "OK", "REW", "FWD", "EJECT"]
  },
  {
    id: "raw",
    label: "Raw IR Lab (Custom Carrier Hz + Pattern / Pronto Hex)",
    brands: ["Custom Raw IR"],
    sampleButtons: ["Any user-saved custom carrier+pattern or Pronto Hex button"]
  }
];
