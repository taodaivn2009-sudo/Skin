/**
 * Pure simulation of the BtwSkin Packet250CustomPayload wire protocol,
 * server command engine (/skin ...), opt-in client broadcast, cooldowns, and config.json validation.
 */

export const SKIN_CHANNEL = 'BtwSkin';
export const PROTOCOL_VERSION = 1;
export const MAX_PACKET_BYTES = 32767;
export const DEFAULT_MAX_PNG_BYTES = 24 * 1024;

export const OPCODE_HELLO = 0x01;
export const OPCODE_SKIN_DATA = 0x02;
export const OPCODE_SKIN_CLEAR = 0x03;
export const OPCODE_REQUEST_RESYNC = 0x04;

export interface ServerConfigModel {
  providerOrder: string[];
  mojangProfileUrl: string;
  mojangSessionUrl: string;
  elyBySkinUrl: string;
  littleSkinRootUrl: string;
  allowUrlSkins: boolean;
  urlWhitelist: string[];
  urlBlacklist: string[];
  maxPngBytes: number;
  cooldownSeconds: number;
  cacheTtlHours: number;
  httpConnectTimeoutMs: number;
  httpReadTimeoutMs: number;
  maxRedirects: number;
  workerThreads: number;
  userAgent: string;
}

export const DEFAULT_SERVER_CONFIG: ServerConfigModel = {
  providerOrder: ['mojang', 'elyby', 'littleskin'],
  mojangProfileUrl: 'https://api.mojang.com/users/profiles/minecraft/{username}',
  mojangSessionUrl: 'https://sessionserver.mojang.com/session/minecraft/profile/{uuid}',
  elyBySkinUrl: 'https://skinsystem.ely.by/skins/{username}.png',
  littleSkinRootUrl: 'https://littleskin.cn/csl/',
  allowUrlSkins: true,
  urlWhitelist: [],
  urlBlacklist: ['localhost', '127.0.0.1', '0.0.0.0', '::1', '169.254.169.254'],
  maxPngBytes: DEFAULT_MAX_PNG_BYTES,
  cooldownSeconds: 30,
  cacheTtlHours: 24,
  httpConnectTimeoutMs: 5000,
  httpReadTimeoutMs: 8000,
  maxRedirects: 5,
  workerThreads: 4,
  userAgent: 'BtwSkinsRestorer/1.0 (Minecraft 1.6.4 BTW CE 3.1.1)',
};

export interface SimulatedClient {
  username: string;
  hasClientMod: boolean;
  isOp: boolean;
  activeSkinLabel: string;
  skinSource: string;
  lastChangeMs: number;
}

export interface PacketLogEntry {
  id: number;
  direction: 'C -> S' | 'S -> C';
  channel: string;
  opcodeName: 'HELLO' | 'SKIN_DATA' | 'SKIN_CLEAR' | 'REQUEST_RESYNC';
  recipients: string[];
  skippedUnmodded: string[];
  byteSize: number;
  summary: string;
}

export interface CommandExecutionResult {
  ok: boolean;
  feedback: string;
  packets: PacketLogEntry[];
  updatedClients: SimulatedClient[];
}

export function encodePacketFrame(
  opcode: number,
  options: { protocolVersion?: number; username?: string; sha256?: string; pngBytes?: Uint8Array }
): Uint8Array {
  const enc = new TextEncoder();
  const chunks: Uint8Array[] = [new Uint8Array([opcode])];

  const pushUint16 = (val: number) => chunks.push(new Uint8Array([(val >> 8) & 0xff, val & 0xff]));
  const pushUint32 = (val: number) =>
    chunks.push(new Uint8Array([(val >>> 24) & 0xff, (val >>> 16) & 0xff, (val >>> 8) & 0xff, val & 0xff]));
  const pushUtf = (str: string) => {
    const b = enc.encode(str);
    pushUint16(b.length);
    chunks.push(b);
  };

  if (opcode === OPCODE_HELLO) {
    pushUint32(options.protocolVersion ?? PROTOCOL_VERSION);
  } else if (opcode === OPCODE_SKIN_CLEAR) {
    if (!options.username) throw new Error('Missing username for SKIN_CLEAR');
    pushUtf(options.username);
  } else if (opcode === OPCODE_SKIN_DATA) {
    if (!options.username || !options.sha256 || !options.pngBytes) {
      throw new Error('Missing fields for SKIN_DATA');
    }
    pushUtf(options.username);
    pushUtf(options.sha256);
    pushUint32(options.pngBytes.length);
    chunks.push(options.pngBytes);
  }

  const totalLen = chunks.reduce((acc, c) => acc + c.length, 0);
  if (totalLen > MAX_PACKET_BYTES) {
    throw new Error(`Packet vượt giới hạn 32767 bytes của MC 1.6.4 (${totalLen} bytes)`);
  }

  const out = new Uint8Array(totalLen);
  let offset = 0;
  for (const c of chunks) {
    out.set(c, offset);
    offset += c.length;
  }
  return out;
}

export function isValidUsername(name: string): boolean {
  return /^[A-Za-z0-9_]{1,16}$/.test(name);
}

export function isHostAllowed(urlString: string, config: ServerConfigModel): { allowed: boolean; reason?: string } {
  let parsed: URL;
  try {
    parsed = new URL(urlString);
  } catch {
    return { allowed: false, reason: 'URL không hợp lệ.' };
  }
  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
    return { allowed: false, reason: 'Chỉ hỗ trợ giao thức HTTP hoặc HTTPS.' };
  }
  const host = parsed.hostname.toLowerCase();
  if (
    host === 'localhost' ||
    host.startsWith('127.') ||
    host.startsWith('10.') ||
    host.startsWith('192.168.') ||
    host === '0.0.0.0' ||
    host === '::1' ||
    host === '[::1]'
  ) {
    return { allowed: false, reason: `Chặn truy cập mạng nội bộ (SSRF): ${host}` };
  }
  for (const blocked of config.urlBlacklist) {
    const b = blocked.trim().toLowerCase();
    if (b && (host === b || host.endsWith(`.${b}`))) {
      return { allowed: false, reason: `Tên miền '${host}' nằm trong urlBlacklist.` };
    }
  }
  if (config.urlWhitelist.length > 0) {
    const matched = config.urlWhitelist.some((w) => {
      const a = w.trim().toLowerCase();
      return a && (host === a || host.endsWith(`.${a}`));
    });
    if (!matched) {
      return { allowed: false, reason: `Tên miền '${host}' không thuộc urlWhitelist.` };
    }
  }
  return { allowed: true };
}

export function executeSimulatedCommand(
  rawCommand: string,
  senderName: string,
  senderIsOp: boolean,
  clients: SimulatedClient[],
  config: ServerConfigModel,
  nowMs: number,
  nextPacketId: number
): CommandExecutionResult {
  const trimmed = rawCommand.trim().replace(/^\//, '');
  const parts = trimmed.split(/\s+/).filter(Boolean);
  const cloned = clients.map((c) => ({ ...c }));

  if (parts.length === 0 || parts[0].toLowerCase() !== 'skin') {
    return {
      ok: false,
      feedback: 'Lệnh phải bắt đầu bằng /skin (ví dụ: /skin Notch, /skin clear, /skin reload).',
      packets: [],
      updatedClients: cloned,
    };
  }

  const args = parts.slice(1);
  if (args.length === 0) {
    return {
      ok: true,
      feedback: 'Cú pháp: /skin <tên> | /skin url <link.png> | /skin clear | /skin update | /skin set <player> <tên|url> | /skin reload',
      packets: [],
      updatedClients: cloned,
    };
  }

  const sub = args[0].toLowerCase();
  const senderClient = cloned.find((c) => c.username.toLowerCase() === senderName.toLowerCase());
  const moddedNames = cloned.filter((c) => c.hasClientMod).map((c) => c.username);
  const unmoddedNames = cloned.filter((c) => !c.hasClientMod).map((c) => c.username);

  const checkCooldown = (): string | null => {
    if (senderIsOp || config.cooldownSeconds <= 0 || !senderClient) return null;
    const elapsed = nowMs - senderClient.lastChangeMs;
    const req = config.cooldownSeconds * 1000;
    if (senderClient.lastChangeMs > 0 && elapsed < req) {
      const rem = Math.ceil((req - elapsed) / 1000);
      return `[Skin] Vui long cho ${rem} giay nua truoc khi doi skin.`;
    }
    senderClient.lastChangeMs = nowMs;
    return null;
  };

  if (sub === 'reload') {
    if (!senderIsOp) {
      return { ok: false, feedback: '[Skin] Ban khong co quyen OP de dung /skin reload.', packets: [], updatedClients: cloned };
    }
    return {
      ok: true,
      feedback: '[Skin] Da tai lai config/btw-skins/config.json thanh cong!',
      packets: [],
      updatedClients: cloned,
    };
  }

  if (sub === 'clear' || sub === 'reset') {
    const targetName = args.length >= 2 ? args[1] : senderName;
    if (args.length >= 2 && !senderIsOp) {
      return { ok: false, feedback: '[Skin] Ban khong co quyen OP de go skin nguoi khac.', packets: [], updatedClients: cloned };
    }
    if (args.length < 2) {
      const cdErr = checkCooldown();
      if (cdErr) return { ok: false, feedback: cdErr, packets: [], updatedClients: cloned };
    }
    const target = cloned.find((c) => c.username.toLowerCase() === targetName.toLowerCase());
    if (target) {
      target.activeSkinLabel = 'Steve (Mặc định)';
      target.skinSource = 'none';
    }
    const frame = encodePacketFrame(OPCODE_SKIN_CLEAR, { username: target ? target.username : targetName });
    return {
      ok: true,
      feedback: `[Skin] Da xoa skin tuy chinh cua ${target ? target.username : targetName} (ve Steve mac dinh).`,
      packets: [
        {
          id: nextPacketId,
          direction: 'S -> C',
          channel: SKIN_CHANNEL,
          opcodeName: 'SKIN_CLEAR',
          recipients: moddedNames,
          skippedUnmodded: unmoddedNames,
          byteSize: frame.length,
          summary: `Clear skin -> ${target ? target.username : targetName}`,
        },
      ],
      updatedClients: cloned,
    };
  }

  if (sub === 'set') {
    if (!senderIsOp) {
      return { ok: false, feedback: '[Skin] Ban khong co quyen OP de dung /skin set.', packets: [], updatedClients: cloned };
    }
    if (args.length < 3) {
      return { ok: false, feedback: '[Skin] Cu phap: /skin set <nguoi_choi> <ten|url>', packets: [], updatedClients: cloned };
    }
    const targetName = args[1];
    const skinValue = args[2];
    const isUrl = /^https?:\/\//i.test(skinValue);
    if (isUrl) {
      if (!config.allowUrlSkins) {
        return { ok: false, feedback: '[Skin] Tinh nang /skin url hien dang bi tat.', packets: [], updatedClients: cloned };
      }
      const policy = isHostAllowed(skinValue, config);
      if (!policy.allowed) {
        return { ok: false, feedback: `[Skin] Tu choi URL: ${policy.reason}`, packets: [], updatedClients: cloned };
      }
    } else if (!isValidUsername(skinValue)) {
      return { ok: false, feedback: `[Skin] Ten skin khong hop le: ${skinValue}`, packets: [], updatedClients: cloned };
    }

    const source = isUrl ? 'url' : config.providerOrder[0] || 'mojang';
    const target = cloned.find((c) => c.username.toLowerCase() === targetName.toLowerCase());
    if (target) {
      target.activeSkinLabel = skinValue;
      target.skinSource = source;
    }
    const mockPng = new Uint8Array(4128);
    const frame = encodePacketFrame(OPCODE_SKIN_DATA, {
      username: target ? target.username : targetName,
      sha256: 'a3f4c81e09b27d4a5f6c1e22b4d90c3188ab5f40e91a03217c42d09e11223344',
      pngBytes: mockPng,
    });
    return {
      ok: true,
      feedback: `[Skin] Da ap dung skin '${skinValue}' (${source}, 64x64) cho ${target ? target.username : targetName}!`,
      packets: [
        {
          id: nextPacketId,
          direction: 'S -> C',
          channel: SKIN_CHANNEL,
          opcodeName: 'SKIN_DATA',
          recipients: moddedNames,
          skippedUnmodded: unmoddedNames,
          byteSize: frame.length,
          summary: `${target ? target.username : targetName} <- ${skinValue} (${source}, 4,128 B PNG)`,
        },
      ],
      updatedClients: cloned,
    };
  }

  if (sub === 'url') {
    if (args.length < 2) {
      return { ok: false, feedback: '[Skin] Cu phap: /skin url <link_anh_png>', packets: [], updatedClients: cloned };
    }
    if (!config.allowUrlSkins) {
      return { ok: false, feedback: '[Skin] Tinh nang /skin url hien dang bi tat tren server.', packets: [], updatedClients: cloned };
    }
    const policy = isHostAllowed(args[1], config);
    if (!policy.allowed) {
      return { ok: false, feedback: `[Skin] Khong the ap dung URL: ${policy.reason}`, packets: [], updatedClients: cloned };
    }
    const cdErr = checkCooldown();
    if (cdErr) return { ok: false, feedback: cdErr, packets: [], updatedClients: cloned };

    if (senderClient) {
      senderClient.activeSkinLabel = args[1];
      senderClient.skinSource = 'url';
    }
    const mockPng = new Uint8Array(6420);
    const frame = encodePacketFrame(OPCODE_SKIN_DATA, {
      username: senderName,
      sha256: '9f8e7d6c5b4a32109f8e7d6c5b4a32109f8e7d6c5b4a32109f8e7d6c5b4a3210',
      pngBytes: mockPng,
    });
    return {
      ok: true,
      feedback: `[Skin] Server da proxy & kiem duyet PNG (64x64, 6,420 bytes) tu URL cho ${senderName}!`,
      packets: [
        {
          id: nextPacketId,
          direction: 'S -> C',
          channel: SKIN_CHANNEL,
          opcodeName: 'SKIN_DATA',
          recipients: moddedNames,
          skippedUnmodded: unmoddedNames,
          byteSize: frame.length,
          summary: `${senderName} <- proxy URL (6,420 B PNG)`,
        },
      ],
      updatedClients: cloned,
    };
  }

  if (sub === 'update') {
    const cdErr = checkCooldown();
    if (cdErr) return { ok: false, feedback: cdErr, packets: [], updatedClients: cloned };
    const source = config.providerOrder[0] || 'mojang';
    const mockPng = new Uint8Array(3890);
    const frame = encodePacketFrame(OPCODE_SKIN_DATA, {
      username: senderName,
      sha256: '1234567890abcdef1234567890abcdef1234567890abcdef1234567890abcdef',
      pngBytes: mockPng,
    });
    return {
      ok: true,
      feedback: `[Skin] Da bo qua cache TTL va tai lai skin moi nhat cho ${senderName} tu ${source}!`,
      packets: [
        {
          id: nextPacketId,
          direction: 'S -> C',
          channel: SKIN_CHANNEL,
          opcodeName: 'SKIN_DATA',
          recipients: moddedNames,
          skippedUnmodded: unmoddedNames,
          byteSize: frame.length,
          summary: `Force update ${senderName} (${source}, 3,890 B PNG)`,
        },
      ],
      updatedClients: cloned,
    };
  }

  // /skin <ten>
  const lookupName = args[0];
  if (!isValidUsername(lookupName)) {
    return {
      ok: false,
      feedback: '[Skin] Ten tai khoan khong hop le (1-16 ky tu chu/so/_).',
      packets: [],
      updatedClients: cloned,
    };
  }
  const cdErr = checkCooldown();
  if (cdErr) return { ok: false, feedback: cdErr, packets: [], updatedClients: cloned };

  // Deterministic provider demo: names starting with "Ely_" resolve on Ely.by, "LS_" on LittleSkin, else first provider
  const resolvedSource = lookupName.toLowerCase().startsWith('ely_')
    ? 'elyby'
    : lookupName.toLowerCase().startsWith('ls_')
      ? 'littleskin'
      : config.providerOrder[0] || 'mojang';

  if (senderClient) {
    senderClient.activeSkinLabel = lookupName;
    senderClient.skinSource = resolvedSource;
  }
  const mockPng = new Uint8Array(5120);
  const frame = encodePacketFrame(OPCODE_SKIN_DATA, {
    username: senderName,
    sha256: 'c4e91f2a77b3d80e6512aa98f0d1b7c3e4a56f7890b1c2d3e4f5a6b7c8d9e0f1',
    pngBytes: mockPng,
  });

  return {
    ok: true,
    feedback: `[Skin] Da ap dung skin '${lookupName}' (${resolvedSource}, 64x64) cho ${senderName}!`,
    packets: [
      {
        id: nextPacketId,
        direction: 'S -> C',
        channel: SKIN_CHANNEL,
        opcodeName: 'SKIN_DATA',
        recipients: moddedNames,
        skippedUnmodded: unmoddedNames,
        byteSize: frame.length,
        summary: `${senderName} <- ${lookupName} (${resolvedSource}, 5,120 B PNG)`,
      },
    ],
    updatedClients: cloned,
  };
}
