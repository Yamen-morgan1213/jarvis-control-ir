export interface CatalogCategorySummary {
  id: string;
  label: string;
  brands: string[];
  sampleButtons: string[];
}

/**
 * Compact Egypt/MENA-prioritized Ultimate IR catalog index covering all 12 hardware categories
 * (embedded in the Worker as an offline fallback; when the phone is connected, `ir_list_catalog`
 * queries the phone's full 200+ codeset offline database directly).
 */
export const FALLBACK_IR_CATALOG: CatalogCategorySummary[] = [
  {
    id: "tv",
    label: "TV",
    brands: [
      "LG", "Samsung", "Tornado", "Fresh", "Sharp", "Unionaire", "TCL", "Toshiba",
      "Sony", "Hisense", "Xiaomi", "Philips", "Ata", "Jac", "Hoho", "Panasonic",
      "JVC", "Skyworth", "Haier", "Beko", "Grundig", "Vestel", "Hitachi", "Sanyo",
      "Daewoo", "Vizio", "Roku TV", "RCA", "Insignia", "Changhong", "Konka", "Nikai",
      "Contex", "Syinix", "Pioneer", "Universal China / Egypt Board"
    ],
    sampleButtons: [
      "POWER", "MUTE", "VOL_UP", "VOL_DOWN", "CH_UP", "CH_DOWN", "INPUT", "HDMI_1", "HDMI_2",
      "HOME", "MENU", "BACK", "EXIT", "UP", "DOWN", "LEFT", "RIGHT", "OK", "NUM_0..9", "INFO", "NETFLIX", "YOUTUBE"
    ]
  },
  {
    id: "ac",
    label: "Air Conditioner (HVAC Stateful)",
    brands: [
      "Carrier", "Fresh", "Sharp", "Tornado", "Unionaire", "Midea", "Gree", "LG",
      "Samsung", "York", "Haier", "Toshiba", "Daikin", "Mitsubishi", "Hisense",
      "Beko", "Zanussi", "White Whale", "Power", "Trane", "AUX", "Fujitsu / General", "Hitachi", "Panasonic", "Whirlpool"
    ],
    sampleButtons: [
      "POWER_ON", "POWER_OFF", "COOL_18..26", "HEAT_24", "DRY", "FAN_ONLY", "AUTO_MODE",
      "SWING_ON", "SWING_OFF", "STATEFUL_AC(power,temp:16-30,mode,fan,swing)"
    ]
  },
  {
    id: "camera",
    label: "DSLR & Mirrorless Cameras (IR Shutter & Camcorders)",
    brands: [
      "Canon", "Nikon", "Sony", "Sony Handycam", "Pentax", "Olympus",
      "Fujifilm", "Panasonic Lumix", "Minolta / Konica", "Samsung Camera", "Ricoh / Leica", "Kodak / Sigma"
    ],
    sampleButtons: ["SHUTTER", "SHUTTER_2S", "VIDEO_REC", "FOCUS", "ZOOM_IN", "ZOOM_OUT", "MENU", "PLAYBACK", "UP", "DOWN", "LEFT", "RIGHT", "OK"]
  },
  {
    id: "cctv",
    label: "Security Cameras / CCTV / PTZ / DVR / NVR",
    brands: [
      "Hikvision", "Dahua", "XiongMai / XMeye", "Uniview (UNV)", "TVT / Provision-ISR",
      "Sony PTZ Camera", "Logitech PTZ / Rally", "Yealink / Polycom PTZ", "Generic PTZ / IP Cam", "Pelco / Bosch CCTV"
    ],
    sampleButtons: ["POWER", "MENU", "QUAD", "REC", "PLAY", "PAUSE", "UP", "DOWN", "LEFT", "RIGHT", "OK", "ZOOM_IN", "ZOOM_OUT", "FOCUS_NEAR", "FOCUS_FAR", "PTZ", "NUM_0..9"]
  },
  {
    id: "receiver",
    label: "Satellite Receiver / Set-Top Box",
    brands: [
      "beIN", "Humax", "Starsat", "Qmax", "Tiger", "Trumann", "OSN", "Nilesat Universal",
      "Senator", "Astra", "Nova", "Redline / Drake", "Camex / Prifix", "MAG / Formuler IPTV", "Dreambox / Vu+", "Dish Network"
    ],
    sampleButtons: ["POWER", "MUTE", "VOL_UP", "VOL_DOWN", "CH_UP", "CH_DOWN", "OK", "UP", "DOWN", "LEFT", "RIGHT", "MENU", "EXIT", "INFO", "EPG", "FAV", "SAT", "NUM_0..9"]
  },
  {
    id: "fan",
    label: "Fan & Air Cooler",
    brands: ["Fresh", "Tornado", "Toshiba", "Unionaire", "Ata", "Midea", "Xiaomi", "Dyson", "Symphony Cooler", "Honeywell / Lasko", "Rowenta / Black+Decker", "KDK / Panasonic"],
    sampleButtons: ["POWER", "SPEED", "SWING", "MODE", "TIMER", "COOL", "IONIZER"]
  },
  {
    id: "projector",
    label: "Projector",
    brands: ["Epson", "BenQ", "Sony", "HY300 / Magcubic Mini", "Optoma", "LG", "Xiaomi / Wanbo", "ViewSonic", "Panasonic", "Acer", "NEC", "Dell / InFocus / Casio"],
    sampleButtons: ["POWER", "SOURCE", "HDMI", "MUTE", "FREEZE", "VOL_UP", "VOL_DOWN", "MENU", "KEYSTONE_UP", "KEYSTONE_DOWN"]
  },
  {
    id: "audio",
    label: "Soundbar, Audio & Speakers",
    brands: ["LG", "Samsung", "Sony", "JBL", "Yamaha", "Bose", "Denon / Marantz", "Philips", "TCL", "Pioneer / Onkyo", "Edifier / Logitech Z906", "Generic MP3 / Bluetooth Speaker"],
    sampleButtons: ["POWER", "MUTE", "VOL_UP", "VOL_DOWN", "INPUT", "BLUETOOTH", "OPTICAL", "HDMI", "BASS_UP", "BASS_DOWN", "EQ", "PLAY", "PAUSE"]
  },
  {
    id: "led",
    label: "RGB LED Strips, Bulbs & Smart Lamps",
    brands: ["24-Key RGB Strip", "44-Key RGB Strip", "Magic LED Strip", "RGB IR Bulb", "Sunset / Galaxy Projector", "Yeelight / Xiaomi Lamp", "LED Candles / Fairy Lights"],
    sampleButtons: ["ON", "OFF", "BRIGHT_UP", "BRIGHT_DOWN", "RED", "GREEN", "BLUE", "WHITE", "ORANGE", "YELLOW", "CYAN", "PURPLE", "FLASH", "STROBE", "FADE", "SMOOTH"]
  },
  {
    id: "media",
    label: "DVD / Blu-ray / Streaming / TV Box / Consoles",
    brands: ["Apple TV", "Mi Box / Android TV", "MXQ / X96 / H96 / T95 Box", "Xbox One / Series X|S", "Roku Streaming Player", "Sony DVD/Blu-ray", "LG DVD/Blu-ray", "Samsung DVD", "Panasonic DVD", "Windows MCE / Kodi PC"],
    sampleButtons: ["POWER", "PLAY", "PAUSE", "STOP", "MENU", "HOME", "BACK", "UP", "DOWN", "LEFT", "RIGHT", "OK", "REW", "FWD", "EJECT"]
  },
  {
    id: "appliance",
    label: "Smart Home / Robot Vacuums / Curtains / Purifiers / Heaters / Car Audio / HDMI Switch",
    brands: ["iRobot Roomba", "Eufy / ILIFE / Deebot Vacuum", "Motorized Curtains / Screen", "Air Purifier / Humidifier", "Electric Heater / Fireplace", "HDMI Switcher / Matrix", "Pioneer Car Audio", "Generic Car MP5 / Sony / Kenwood"],
    sampleButtons: ["POWER", "CLEAN", "DOCK", "UP", "STOP", "DOWN", "SPEED", "MODE", "HDMI_1..5", "VOL_UP", "VOL_DOWN"]
  },
  {
    id: "raw",
    label: "Raw IR Lab & Protocol Forge (ANY IR Hardware on Earth)",
    brands: ["Pronto Hex", "Raw Hz + Pattern", "Protocol Forge (NEC/NECx/Samsung32/Sony12/15/20/RC5/RC6/Panasonic/JVC/Sharp15/LG28/Dish/Canon/Nikon/Pentax/Apple/Roomba)"],
    sampleButtons: ["Synthesize or blast any raw IR code on demand"]
  }
];
