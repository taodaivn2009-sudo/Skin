/**
 * Pure pixel-level 64x64 -> 64x32 Minecraft skin converter and PNG IHDR validator.
 * Mirrors common/src/main/java/com/btwskins/common/SkinConverter.java and PngValidator.java.
 */

export interface SkinRgbaImage {
  width: number;
  height: number;
  /** Tightly packed RGBA bytes (length = width * height * 4). */
  data: Uint8ClampedArray;
}

export interface SkinConversionOptions {
  bakeOuterLayers: boolean;
  fixAlexSlimArm: boolean;
}

export interface SkinConversionResult {
  output: SkinRgbaImage;
  sourceWidth: number;
  sourceHeight: number;
  detectedAlexSlim: boolean;
  alexFixed: boolean;
  outerLayersBaked: boolean;
  filledArmColumns: number;
}

export interface PngHeaderValidation {
  valid: boolean;
  width?: number;
  height?: number;
  byteLength: number;
  error?: string;
}

const PNG_MAGIC = [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a];

export function validatePngHeader(bytes: Uint8Array, maxBytes = 24 * 1024): PngHeaderValidation {
  if (bytes.length < 33) {
    return { valid: false, byteLength: bytes.length, error: 'Tệp quá ngắn, không phải định dạng PNG hợp lệ.' };
  }
  if (bytes.length > maxBytes) {
    return {
      valid: false,
      byteLength: bytes.length,
      error: `Dung lượng vượt giới hạn (${bytes.length} > ${maxBytes} bytes).`,
    };
  }
  for (let i = 0; i < PNG_MAGIC.length; i++) {
    if (bytes[i] !== PNG_MAGIC[i]) {
      return { valid: false, byteLength: bytes.length, error: 'Sai PNG magic header.' };
    }
  }
  const ihdrLen = readUint32BE(bytes, 8);
  const isIhdr = bytes[12] === 0x49 && bytes[13] === 0x48 && bytes[14] === 0x44 && bytes[15] === 0x52;
  if (ihdrLen !== 13 || !isIhdr) {
    return { valid: false, byteLength: bytes.length, error: 'Chunk IHDR không hợp lệ.' };
  }
  const width = readUint32BE(bytes, 16);
  const height = readUint32BE(bytes, 20);
  if (width !== 64 || (height !== 32 && height !== 64)) {
    return {
      valid: false,
      width,
      height,
      byteLength: bytes.length,
      error: `Kích thước phải là 64x32 hoặc 64x64 (hiện tại: ${width}x${height}).`,
    };
  }
  return { valid: true, width, height, byteLength: bytes.length };
}

function readUint32BE(b: Uint8Array, offset: number): number {
  return ((b[offset] << 24) | (b[offset + 1] << 16) | (b[offset + 2] << 8) | b[offset + 3]) >>> 0;
}

function getPixel(img: SkinRgbaImage, x: number, y: number): [number, number, number, number] {
  const idx = (y * img.width + x) * 4;
  return [img.data[idx], img.data[idx + 1], img.data[idx + 2], img.data[idx + 3]];
}

function setPixel(img: SkinRgbaImage, x: number, y: number, r: number, g: number, b: number, a: number): void {
  const idx = (y * img.width + x) * 4;
  img.data[idx] = r;
  img.data[idx + 1] = g;
  img.data[idx + 2] = b;
  img.data[idx + 3] = a;
}

function copyRect(
  src: SkinRgbaImage,
  sx: number,
  sy: number,
  dst: SkinRgbaImage,
  dx: number,
  dy: number,
  w: number,
  h: number
): void {
  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      const [r, g, b, a] = getPixel(src, sx + x, sy + y);
      setPixel(dst, dx + x, dy + y, r, g, b, a);
    }
  }
}

function blendRect(
  src: SkinRgbaImage,
  sx: number,
  sy: number,
  dst: SkinRgbaImage,
  dx: number,
  dy: number,
  w: number,
  h: number
): void {
  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      const [or, og, ob, oa] = getPixel(src, sx + x, sy + y);
      if (oa === 0) continue;
      if (oa === 255) {
        setPixel(dst, dx + x, dy + y, or, og, ob, 255);
        continue;
      }
      const [br, bg, bb] = getPixel(dst, dx + x, dy + y);
      const invA = 255 - oa;
      const r = Math.floor((or * oa + br * invA) / 255);
      const g = Math.floor((og * oa + bg * invA) / 255);
      const b = Math.floor((ob * oa + bb * invA) / 255);
      setPixel(dst, dx + x, dy + y, r, g, b, 255);
    }
  }
}

export function isSlimAlexArm(img: SkinRgbaImage): boolean {
  if (img.width !== 64 || img.height !== 64) {
    return false;
  }
  let unusedTransparent = 0;
  let unusedTotal = 0;
  for (let y = 20; y < 32; y++) {
    for (let x = 54; x < 56; x++) {
      unusedTotal++;
      if (getPixel(img, x, y)[3] < 128) {
        unusedTransparent++;
      }
    }
  }
  let armOpaque = 0;
  for (let y = 20; y < 32; y++) {
    for (let x = 44; x < 47; x++) {
      if (getPixel(img, x, y)[3] >= 128) {
        armOpaque++;
      }
    }
  }
  return unusedTransparent === unusedTotal && armOpaque >= 18;
}

function expandAlexArmToSteve(src: SkinRgbaImage, srcX: number, srcY: number): SkinRgbaImage {
  const arm: SkinRgbaImage = { width: 16, height: 16, data: new Uint8ClampedArray(16 * 16 * 4) };

  // Top cap 3x4 -> 4x4
  for (let y = 0; y < 4; y++) {
    setPixel(arm, 4, y, ...getPixel(src, srcX + 4, srcY + y));
    setPixel(arm, 5, y, ...getPixel(src, srcX + 5, srcY + y));
    setPixel(arm, 6, y, ...getPixel(src, srcX + 6, srcY + y));
    setPixel(arm, 7, y, ...getPixel(src, srcX + 6, srcY + y));
  }
  // Bottom cap 3x4 -> 4x4
  for (let y = 0; y < 4; y++) {
    setPixel(arm, 8, y, ...getPixel(src, srcX + 7, srcY + y));
    setPixel(arm, 9, y, ...getPixel(src, srcX + 8, srcY + y));
    setPixel(arm, 10, y, ...getPixel(src, srcX + 9, srcY + y));
    setPixel(arm, 11, y, ...getPixel(src, srcX + 9, srcY + y));
  }
  // Sides & Front/Back
  for (let y = 4; y < 16; y++) {
    for (let x = 0; x < 4; x++) {
      setPixel(arm, x, y, ...getPixel(src, srcX + x, srcY + y));
    }
    setPixel(arm, 4, y, ...getPixel(src, srcX + 4, srcY + y));
    setPixel(arm, 5, y, ...getPixel(src, srcX + 5, srcY + y));
    setPixel(arm, 6, y, ...getPixel(src, srcX + 6, srcY + y));
    setPixel(arm, 7, y, ...getPixel(src, srcX + 6, srcY + y));

    for (let i = 0; i < 4; i++) {
      setPixel(arm, 8 + i, y, ...getPixel(src, srcX + 7 + i, srcY + y));
    }
    setPixel(arm, 12, y, ...getPixel(src, srcX + 11, srcY + y));
    setPixel(arm, 13, y, ...getPixel(src, srcX + 12, srcY + y));
    setPixel(arm, 14, y, ...getPixel(src, srcX + 13, srcY + y));
    setPixel(arm, 15, y, ...getPixel(src, srcX + 13, srcY + y));
  }
  return arm;
}

function makeRegionOpaque(img: SkinRgbaImage, rx: number, ry: number, w: number, h: number): void {
  for (let y = ry; y < ry + h; y++) {
    for (let x = rx; x < rx + w; x++) {
      const [r, g, b, a] = getPixel(img, x, y);
      if (a > 0 && a < 255) {
        setPixel(img, x, y, r, g, b, 255);
      }
    }
  }
}

export function convertSkinToLegacy64x32(
  source: SkinRgbaImage,
  options: SkinConversionOptions = { bakeOuterLayers: true, fixAlexSlimArm: true }
): SkinConversionResult {
  if (source.width !== 64 || (source.height !== 32 && source.height !== 64)) {
    throw new Error(`Kích thước skin không hỗ trợ: ${source.width}x${source.height}`);
  }

  const output: SkinRgbaImage = {
    width: 64,
    height: 32,
    data: new Uint8ClampedArray(64 * 32 * 4),
  };

  copyRect(source, 0, 0, output, 0, 0, 64, 32);

  const detectedAlexSlim = source.height === 64 ? isSlimAlexArm(source) : false;
  const alexFixed = detectedAlexSlim && options.fixAlexSlimArm;
  const outerLayersBaked = source.height === 64 && options.bakeOuterLayers;

  if (source.height === 64) {
    if (alexFixed) {
      const expandedBaseArm = expandAlexArmToSteve(source, 40, 16);
      copyRect(expandedBaseArm, 0, 0, output, 40, 16, 16, 16);
    }

    if (outerLayersBaked) {
      blendRect(source, 0, 32, output, 0, 16, 16, 16);
      blendRect(source, 16, 32, output, 16, 16, 24, 16);
      if (alexFixed) {
        const expandedSleeve = expandAlexArmToSteve(source, 40, 32);
        blendRect(expandedSleeve, 0, 0, output, 40, 16, 16, 16);
      } else {
        blendRect(source, 40, 32, output, 40, 16, 16, 16);
      }
    }
  }

  makeRegionOpaque(output, 0, 0, 32, 16);
  makeRegionOpaque(output, 0, 16, 64, 16);

  return {
    output,
    sourceWidth: source.width,
    sourceHeight: source.height,
    detectedAlexSlim,
    alexFixed,
    outerLayersBaked,
    filledArmColumns: alexFixed ? 2 : 0,
  };
}

function fillRect(
  img: SkinRgbaImage,
  x0: number,
  y0: number,
  w: number,
  h: number,
  rgba: [number, number, number, number]
): void {
  for (let y = y0; y < y0 + h; y++) {
    for (let x = x0; x < x0 + w; x++) {
      setPixel(img, x, y, rgba[0], rgba[1], rgba[2], rgba[3]);
    }
  }
}

export type SampleSkinPresetId = 'alex64' | 'steve64' | 'classic32';

/**
 * Generates deterministic procedural Minecraft skins (no external URLs needed)
 * to visually inspect 64x64 Alex 3px arm expansion, outer jacket baking, and 64x32 passthrough.
 */
export function createSampleSkin(preset: SampleSkinPresetId): SkinRgbaImage {
  const height = preset === 'classic32' ? 32 : 64;
  const img: SkinRgbaImage = { width: 64, height, data: new Uint8ClampedArray(64 * height * 4) };

  const skinTone: [number, number, number, number] =
    preset === 'alex64' ? [234, 192, 158, 255] : [206, 158, 122, 255];
  const hair: [number, number, number, number] =
    preset === 'alex64' ? [196, 108, 44, 255] : preset === 'steve64' ? [66, 44, 28, 255] : [45, 52, 68, 255];
  const shirt: [number, number, number, number] =
    preset === 'alex64' ? [74, 134, 72, 255] : preset === 'steve64' ? [34, 138, 148, 255] : [132, 74, 52, 255];
  const pants: [number, number, number, number] = [62, 72, 112, 255];

  // Head base (0..31, 0..15)
  fillRect(img, 0, 8, 32, 8, skinTone);
  fillRect(img, 8, 0, 16, 8, hair);
  fillRect(img, 0, 8, 32, 2, hair);
  // Eyes on front face (8..15, 8..15)
  setPixel(img, 9, 11, 255, 255, 255, 255);
  setPixel(img, 10, 11, 38, 106, 78, 255);
  setPixel(img, 13, 11, 38, 106, 78, 255);
  setPixel(img, 14, 11, 255, 255, 255, 255);
  // Mouth
  fillRect(img, 10, 14, 4, 1, [148, 98, 76, 255]);

  // Hat layer (32..63, 0..15) - semi-transparent goggles / headband
  fillRect(img, 40, 9, 8, 2, [40, 48, 56, 220]);
  setPixel(img, 42, 9, 240, 180, 50, 255);
  setPixel(img, 45, 9, 240, 180, 50, 255);

  // Right leg (0..15, 16..31)
  fillRect(img, 4, 16, 8, 4, pants);
  fillRect(img, 0, 20, 16, 10, pants);
  fillRect(img, 0, 30, 16, 2, [58, 48, 42, 255]); // Boots

  // Torso (16..39, 16..31)
  fillRect(img, 20, 16, 16, 4, shirt);
  fillRect(img, 16, 20, 24, 12, shirt);
  fillRect(img, 20, 29, 8, 2, [96, 66, 42, 255]); // Belt

  // Right Arm (40..55, 16..31)
  if (preset === 'alex64') {
    // Authentic 3px slim Alex arm UV: x=54..55 left transparent!
    fillRect(img, 44, 16, 6, 4, shirt); // Top + bottom 3x4 caps
    fillRect(img, 40, 20, 14, 5, shirt); // Upper sleeve (4+3+4+3 = 14px)
    fillRect(img, 40, 25, 14, 7, skinTone); // Lower forearm (14px wide -> x=54..55 stay alpha=0)
  } else {
    fillRect(img, 44, 16, 8, 4, shirt);
    fillRect(img, 40, 20, 16, 5, shirt);
    fillRect(img, 40, 25, 16, 7, skinTone);
  }

  if (height === 64) {
    // Modern 64x64 Jacket Overlay (16..39, 32..47) -> leather vest + gold clasp
    fillRect(img, 20, 36, 3, 10, [118, 68, 36, 255]);
    fillRect(img, 25, 36, 3, 10, [118, 68, 36, 255]);
    fillRect(img, 20, 44, 8, 2, [82, 46, 24, 255]);
    setPixel(img, 23, 39, 232, 186, 64, 255);
    setPixel(img, 24, 39, 232, 186, 64, 255);

    // Modern 64x64 Right Sleeve Overlay (40..55, 32..47) -> wrist cuff
    if (preset === 'alex64') {
      fillRect(img, 40, 44, 14, 2, [196, 152, 62, 235]);
    } else {
      fillRect(img, 40, 44, 16, 2, [196, 152, 62, 235]);
    }

    // Modern 64x64 Right Pants Overlay (0..15, 32..47) -> knee pad
    fillRect(img, 4, 40, 4, 3, [94, 72, 54, 240]);
  }

  return img;
}
