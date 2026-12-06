import test from 'node:test';
import assert from 'node:assert/strict';
import {
  convertSkinToLegacy64x32,
  createSampleSkin,
  isSlimAlexArm,
  validatePngHeader,
} from './skinConverter';
import {
  DEFAULT_SERVER_CONFIG,
  MAX_PACKET_BYTES,
  OPCODE_HELLO,
  OPCODE_SKIN_DATA,
  encodePacketFrame,
  executeSimulatedCommand,
  isHostAllowed,
} from './protocolSimulator';
import { buildZipArchive, crc32 } from './zipBuilder';

test('SkinConverter detects Alex 3px slim arm and fills transparent columns without black stripes', () => {
  const alex = createSampleSkin('alex64');
  assert.equal(isSlimAlexArm(alex), true);

  const res = convertSkinToLegacy64x32(alex, { bakeOuterLayers: true, fixAlexSlimArm: true });
  assert.equal(res.detectedAlexSlim, true);
  assert.equal(res.alexFixed, true);
  assert.equal(res.output.width, 64);
  assert.equal(res.output.height, 32);

  // Column x=55, y=26 in expanded Steve arm must be opaque (not alpha=0)
  const idx = (26 * 64 + 55) * 4;
  assert.equal(res.output.data[idx + 3], 255);
  // Jacket leather vest baked onto torso (20, 20) -> brown vest RGB(118,68,36)
  const jacketIdx = (20 * 64 + 20) * 4;
  assert.equal(res.output.data[jacketIdx], 118);
  assert.equal(res.output.data[jacketIdx + 1], 68);
});

test('SkinConverter preserves 64x32 classic skins untouched', () => {
  const classic = createSampleSkin('classic32');
  assert.equal(isSlimAlexArm(classic), false);

  const res = convertSkinToLegacy64x32(classic);
  assert.equal(res.detectedAlexSlim, false);
  assert.equal(res.output.width, 64);
  assert.equal(res.output.height, 32);
});

test('PNG header validator enforces magic bytes, 64x32/64x64 dimensions, and 24KB cap', () => {
  const validPng = new Uint8Array(40);
  validPng.set([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a], 0);
  validPng.set([0x00, 0x00, 0x00, 13], 8);
  validPng.set([0x49, 0x48, 0x44, 0x52], 12);
  validPng.set([0x00, 0x00, 0x00, 64], 16);
  validPng.set([0x00, 0x00, 0x00, 64], 20);
  const ok = validatePngHeader(validPng);
  assert.equal(ok.valid, true);
  assert.equal(ok.width, 64);
  assert.equal(ok.height, 64);

  // Oversized 128x128 rejected
  const badDim = new Uint8Array(validPng);
  badDim.set([0x00, 0x00, 0x00, 128], 16);
  assert.equal(validatePngHeader(badDim).valid, false);
});

test('Protocol simulator enforces 32767 byte limit, opt-in broadcast, cooldown, and SSRF protection', () => {
  const hello = encodePacketFrame(OPCODE_HELLO, { protocolVersion: 1 });
  assert.equal(hello.length, 5);
  assert.equal(hello[0], OPCODE_HELLO);

  assert.throws(() => {
    encodePacketFrame(OPCODE_SKIN_DATA, {
      username: 'Steve',
      sha256: 'a'.repeat(64),
      pngBytes: new Uint8Array(MAX_PACKET_BYTES),
    });
  });

  // SSRF / blacklist check
  assert.equal(isHostAllowed('http://127.0.0.1/skin.png', DEFAULT_SERVER_CONFIG).allowed, false);
  assert.equal(isHostAllowed('https://textures.minecraft.net/skin.png', DEFAULT_SERVER_CONFIG).allowed, true);

  const clients = [
    { username: 'ModdedUser', hasClientMod: true, isOp: false, activeSkinLabel: 'Steve', skinSource: 'none', lastChangeMs: 0 },
    { username: 'VanillaBTW', hasClientMod: false, isOp: false, activeSkinLabel: 'Steve', skinSource: 'none', lastChangeMs: 0 },
  ];

  // First /skin command succeeds and broadcasts ONLY to opt-in modded client
  const first = executeSimulatedCommand('/skin Notch', 'ModdedUser', false, clients, DEFAULT_SERVER_CONFIG, 100_000, 1);
  assert.equal(first.ok, true);
  assert.deepEqual(first.packets[0].recipients, ['ModdedUser']);
  assert.deepEqual(first.packets[0].skippedUnmodded, ['VanillaBTW']);

  // Second /skin within 30s triggers cooldown for non-OP
  const second = executeSimulatedCommand('/skin Jeb_', 'ModdedUser', false, first.updatedClients, DEFAULT_SERVER_CONFIG, 110_000, 2);
  assert.equal(second.ok, false);
  assert.match(second.feedback, /Vui long cho 20 giay/);

  // Non-OP blocked from /skin reload
  const reloadBlocked = executeSimulatedCommand('/skin reload', 'ModdedUser', false, first.updatedClients, DEFAULT_SERVER_CONFIG, 150_000, 3);
  assert.equal(reloadBlocked.ok, false);
});

test('ZIP archive builder produces valid PKZIP headers and CRC-32', () => {
  assert.equal(crc32(new TextEncoder().encode('123456789')), 0xcbf43926);
  const zip = buildZipArchive([
    { path: 'README.md', content: '# BTW SkinsRestorer' },
    { path: 'gradle.properties', content: 'btw_version=3.1.1' },
  ]);
  // Starts with PK\x03\x04 and contains EOCD PK\x05\x06 near end
  assert.equal(zip[0], 0x50);
  assert.equal(zip[1], 0x4b);
  assert.equal(zip[2], 0x03);
  assert.equal(zip[3], 0x04);
  assert.equal(zip[zip.length - 22], 0x50);
  assert.equal(zip[zip.length - 21], 0x4b);
  assert.equal(zip[zip.length - 20], 0x05);
  assert.equal(zip[zip.length - 19], 0x06);
});
