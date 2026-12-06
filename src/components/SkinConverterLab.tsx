import { ChangeEvent, useEffect, useMemo, useRef, useState } from 'react';
import { Download, Upload } from 'lucide-react';
import {
  SampleSkinPresetId,
  SkinRgbaImage,
  convertSkinToLegacy64x32,
  createSampleSkin,
  validatePngHeader,
} from '../lib/skinConverter';

const PRESETS: { id: SampleSkinPresetId; label: string; description: string }[] = [
  {
    id: 'alex64',
    label: 'Alex 64x64 (Tay mảnh 3px)',
    description: 'Kiểm thử phát hiện tay mảnh 3px, bù cột trong suốt & gộp áo khoác ngoài.',
  },
  {
    id: 'steve64',
    label: 'Steve 64x64 (Tay chuẩn 4px)',
    description: 'Kiểm thử gộp lớp áo khoác, tay áo và quần ngoài về định dạng 64x32.',
  },
  {
    id: 'classic32',
    label: 'Classic 64x32 (Chuẩn 1.6.4)',
    description: 'Giữ nguyên cấu trúc 64x32 gốc không làm biến dạng pixel.',
  },
];

function paintImageToCanvas(canvas: HTMLCanvasElement | null, img: SkinRgbaImage, scale: number) {
  if (!canvas) return;
  canvas.width = img.width * scale;
  canvas.height = img.height * scale;
  const ctx = canvas.getContext('2d');
  if (!ctx) return;

  // Draw checker backdrop to reveal alpha transparency clearly
  for (let y = 0; y < img.height; y += 2) {
    for (let x = 0; x < img.width; x += 2) {
      ctx.fillStyle = (x / 2 + y / 2) % 2 === 0 ? '#e2e8f0' : '#f8fafc';
      ctx.fillRect(x * scale, y * scale, 2 * scale, 2 * scale);
    }
  }

  const off = document.createElement('canvas');
  off.width = img.width;
  off.height = img.height;
  const offCtx = off.getContext('2d');
  if (!offCtx) return;
  const imageData = new ImageData(new Uint8ClampedArray(img.data), img.width, img.height);
  offCtx.putImageData(imageData, 0, 0);

  ctx.imageSmoothingEnabled = false; // Exact GL_NEAREST parity
  ctx.drawImage(off, 0, 0, canvas.width, canvas.height);
}

export function SkinConverterLab() {
  const [preset, setPreset] = useState<SampleSkinPresetId>('alex64');
  const [uploadedSkin, setUploadedSkin] = useState<{ name: string; image: SkinRgbaImage; byteSize: number } | null>(
    null
  );
  const [uploadError, setUploadError] = useState<string | null>(null);
  const [bakeOuterLayers, setBakeOuterLayers] = useState(true);
  const [fixAlexSlimArm, setFixAlexSlimArm] = useState(true);

  const sourceCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const outputCanvasRef = useRef<HTMLCanvasElement | null>(null);

  const activeSource = useMemo(() => {
    if (uploadedSkin) return uploadedSkin.image;
    return createSampleSkin(preset);
  }, [uploadedSkin, preset]);

  const conversion = useMemo(() => {
    return convertSkinToLegacy64x32(activeSource, { bakeOuterLayers, fixAlexSlimArm });
  }, [activeSource, bakeOuterLayers, fixAlexSlimArm]);

  useEffect(() => {
    paintImageToCanvas(sourceCanvasRef.current, activeSource, 6);
    paintImageToCanvas(outputCanvasRef.current, conversion.output, 6);
  }, [activeSource, conversion]);

  const handleFileUpload = async (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setUploadError(null);

    try {
      const buf = new Uint8Array(await file.arrayBuffer());
      const header = validatePngHeader(buf, 24 * 1024);
      if (!header.valid) {
        setUploadError(header.error || 'Tệp PNG không hợp lệ.');
        return;
      }

      const bitmap = await createImageBitmap(file);
      const off = document.createElement('canvas');
      off.width = bitmap.width;
      off.height = bitmap.height;
      const ctx = off.getContext('2d');
      if (!ctx) throw new Error('Không khởi tạo được canvas 2D.');
      ctx.drawImage(bitmap, 0, 0);
      const imgData = ctx.getImageData(0, 0, bitmap.width, bitmap.height);
      bitmap.close();

      setUploadedSkin({
        name: file.name,
        byteSize: buf.length,
        image: { width: bitmap.width, height: bitmap.height, data: imgData.data },
      });
    } catch (err) {
      setUploadError(err instanceof Error ? err.message : 'Không đọc được tệp ảnh PNG.');
    }
  };

  const handleDownloadOutputPng = () => {
    const off = document.createElement('canvas');
    off.width = 64;
    off.height = 32;
    const ctx = off.getContext('2d');
    if (!ctx) return;
    ctx.putImageData(new ImageData(new Uint8ClampedArray(conversion.output.data), 64, 32), 0, 0);
    off.toBlob((blob) => {
      if (!blob) return;
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `legacy_64x32_${uploadedSkin ? uploadedSkin.name.replace(/\.png$/i, '') : preset}.png`;
      a.click();
      URL.revokeObjectURL(url);
    }, 'image/png');
  };

  return (
    <div className="space-y-6">
      <div className="bg-white border border-slate-200 rounded-xl p-6 space-y-5">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="max-w-2xl">
            <h2 className="text-lg font-semibold text-slate-900">
              Bộ kiểm thử chuyển đổi Skin 64x64 → 64x32 (chuẩn SkinConverter.java)
            </h2>
            <p className="text-sm text-slate-600 mt-1">
              Kiểm tra trực quan thuật toán gộp lớp áo khoác ngoài và tự động vá cột trong suốt của tay mảnh Alex 3px
              trên model Steve 4px của Minecraft 1.6.4 với chế độ lọc pixel <code className="font-mono text-xs">GL_NEAREST</code>.
            </p>
          </div>

          <div className="flex items-center gap-2.5 shrink-0">
            <label
              htmlFor="skin-png-upload"
              className="inline-flex items-center gap-2 px-3.5 py-2 text-xs font-medium text-slate-700 bg-white border border-slate-300 hover:bg-slate-50 rounded-lg cursor-pointer transition-colors whitespace-nowrap"
            >
              <Upload className="w-3.5 h-3.5" />
              Tải lên PNG (≤ 24 KB)
              <input
                id="skin-png-upload"
                type="file"
                accept="image/png"
                onChange={handleFileUpload}
                className="sr-only"
              />
            </label>
            <button
              type="button"
              onClick={handleDownloadOutputPng}
              className="inline-flex items-center gap-2 px-3.5 py-2 text-xs font-medium text-white bg-teal-700 hover:bg-teal-800 rounded-lg transition-colors whitespace-nowrap"
            >
              <Download className="w-3.5 h-3.5" />
              Xuất PNG 64x32
            </button>
          </div>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-4 pt-2 border-t border-slate-100">
          <div className="flex items-center gap-1 p-1 bg-slate-100 rounded-lg overflow-x-auto">
            {PRESETS.map((item) => {
              const active = !uploadedSkin && preset === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => {
                    setUploadedSkin(null);
                    setUploadError(null);
                    setPreset(item.id);
                  }}
                  className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
                    active ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-600 hover:text-slate-900'
                  }`}
                >
                  {item.label}
                </button>
              );
            })}
          </div>

          <div className="flex flex-wrap items-center gap-5 text-sm text-slate-700">
            <label className="inline-flex items-center gap-2 cursor-pointer">
              <input
                type="checkbox"
                checked={fixAlexSlimArm}
                onChange={(e) => setFixAlexSlimArm(e.target.checked)}
                className="w-4 h-4 accent-teal-700 rounded"
              />
              <span>Vá tay mảnh Alex 3px → 4px</span>
            </label>
            <label className="inline-flex items-center gap-2 cursor-pointer">
              <input
                type="checkbox"
                checked={bakeOuterLayers}
                onChange={(e) => setBakeOuterLayers(e.target.checked)}
                className="w-4 h-4 accent-teal-700 rounded"
              />
              <span>Gộp lớp áo khoác / tay áo ngoài</span>
            </label>
          </div>
        </div>

        {uploadError && (
          <div role="alert" className="px-4 py-3 text-sm text-red-800 bg-red-50 border border-red-200 rounded-lg">
            {uploadError}
          </div>
        )}
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <div className="bg-white border border-slate-200 rounded-xl p-6 space-y-4">
          <div className="flex items-baseline justify-between gap-2">
            <h3 className="text-base font-semibold text-slate-900">Ảnh đầu vào từ Server Proxy</h3>
            <span className="text-xs font-mono tabular-nums text-slate-500">
              {conversion.sourceWidth}×{conversion.sourceHeight} px ·{' '}
              {uploadedSkin ? `${uploadedSkin.name} (${uploadedSkin.byteSize} B)` : PRESETS.find((p) => p.id === preset)?.label}
            </span>
          </div>
          <div className="overflow-x-auto bg-slate-100 rounded-lg p-4 flex justify-center border border-slate-200">
            <canvas
              ref={sourceCanvasRef}
              data-testid="source-skin-canvas"
              aria-label="Canvas xem trước skin đầu vào"
              className="[image-rendering:pixelated] border border-slate-300 bg-white max-w-full h-auto"
            />
          </div>
          <p className="text-xs text-slate-500">
            Vùng nền caro xám thể hiện pixel trong suốt (alpha = 0). Với skin Alex 3px, 2 cột ngoài cùng vùng tay phải
            (<code className="font-mono">x=54..55, y=20..31</code>) bị trong suốt và sẽ gây sọc đen trên 1.6.4 nếu không xử lý.
          </p>
        </div>

        <div className="bg-white border border-slate-200 rounded-xl p-6 space-y-4">
          <div className="flex items-baseline justify-between gap-2">
            <h3 className="text-base font-semibold text-slate-900">Đầu ra 64x32 nạp vào OpenGL (GL_NEAREST)</h3>
            <span className="text-xs font-mono tabular-nums text-teal-700 font-medium">
              64×32 px · ARGB chuẩn 1.6.4
            </span>
          </div>
          <div className="overflow-x-auto bg-slate-100 rounded-lg p-4 flex justify-center border border-slate-200">
            <canvas
              ref={outputCanvasRef}
              data-testid="output-skin-canvas"
              aria-label="Canvas kết quả skin 64x32 sau chuyển đổi"
              className="[image-rendering:pixelated] border border-slate-300 bg-white max-w-full h-auto"
            />
          </div>

          <dl className="grid grid-cols-2 sm:grid-cols-3 gap-4 pt-2 border-t border-slate-100 text-xs">
            <div>
              <dt className="text-slate-500">Phát hiện model tay</dt>
              <dd data-testid="detected-arm-model" className="font-mono font-medium text-slate-900 mt-0.5">
                {conversion.detectedAlexSlim ? 'Alex (3px mảnh)' : 'Steve (4px chuẩn)'}
              </dd>
            </div>
            <div>
              <dt className="text-slate-500">Trạng thái vá sọc đen</dt>
              <dd data-testid="alex-fix-status" className="font-mono font-medium text-slate-900 mt-0.5">
                {conversion.alexFixed ? 'Đã bù +2 cột tay' : conversion.detectedAlexSlim ? 'Đang tắt' : 'Không cần'}
              </dd>
            </div>
            <div>
              <dt className="text-slate-500">Lớp áo khoác ngoài</dt>
              <dd data-testid="layer-bake-status" className="font-mono font-medium text-slate-900 mt-0.5">
                {conversion.outerLayersBaked ? 'Đã gộp sạch (SRC_OVER)' : 'Giữ nguyên lớp nền'}
              </dd>
            </div>
          </dl>
        </div>
      </div>
    </div>
  );
}
