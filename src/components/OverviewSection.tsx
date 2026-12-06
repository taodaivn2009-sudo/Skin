import { ALL_PROJECT_FILES } from '../lib/projectFiles';

interface OverviewSectionProps {
  onNavigate: (tab: 'source' | 'converter' | 'protocol') => void;
  onSelectFile: (filePath: string) => void;
}

export function OverviewSection({ onNavigate, onSelectFile }: OverviewSectionProps) {
  const commonCount = ALL_PROJECT_FILES.filter((f) => f.module === 'common').length;
  const serverCount = ALL_PROJECT_FILES.filter((f) => f.module === 'server').length;
  const clientCount = ALL_PROJECT_FILES.filter((f) => f.module === 'client').length;
  const totalLines = ALL_PROJECT_FILES.reduce((sum, f) => sum + f.lineCount, 0);

  const openFile = (path: string) => {
    onSelectFile(path);
    onNavigate('source');
  };

  return (
    <div className="space-y-10">
      <section className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start border-b border-slate-200 pb-10">
        <div className="lg:col-span-7 space-y-4">
          <p className="text-sm font-medium text-teal-700">
            Minecraft 1.6.4 · Better Than Wolves CE 3.1.1 · Legacy Fabric · JDK 17
          </p>
          <h1 className="text-3xl sm:text-4xl font-semibold tracking-tight text-slate-900 [text-wrap:balance]">
            Hệ thống SkinsRestorer tách riêng Server & Client cho BTW CE 3.1.1
          </h1>
          <p className="text-base text-slate-600 leading-relaxed max-w-2xl">
            Dự án đa module hoàn chỉnh dùng toolchain chuẩn của BTW Community (Fabric Loom 1.4, BTW mappings 1.0.3,
            tiny-remapper), giao tiếp opt-in qua gói tin <code className="font-mono text-sm text-slate-800">Packet250CustomPayload</code>{' '}
            kênh <code className="font-mono text-sm text-slate-800">BtwSkin</code> và tự động phát hành 2 file{' '}
            <code className="font-mono text-sm text-slate-800">.jar</code> lên GitHub Releases.
          </p>
          <div className="flex flex-wrap items-center gap-3 pt-2">
            <button
              type="button"
              onClick={() => onNavigate('source')}
              className="px-4 py-2.5 text-sm font-medium text-white bg-teal-700 hover:bg-teal-800 rounded-lg transition-colors whitespace-nowrap"
            >
              Duyệt mã nguồn ({ALL_PROJECT_FILES.length} tệp)
            </button>
            <button
              type="button"
              onClick={() => onNavigate('converter')}
              className="px-4 py-2.5 text-sm font-medium text-slate-800 bg-white border border-slate-300 hover:bg-slate-100 rounded-lg transition-colors whitespace-nowrap"
            >
              Thử bộ chuyển đổi 64x64 → 64x32
            </button>
            <button
              type="button"
              onClick={() => onNavigate('protocol')}
              className="px-4 py-2.5 text-sm font-medium text-slate-800 bg-white border border-slate-300 hover:bg-slate-100 rounded-lg transition-colors whitespace-nowrap"
            >
              Mô phỏng lệnh /skin & Config
            </button>
          </div>
        </div>

        <div className="lg:col-span-5 bg-white border border-slate-200 rounded-xl p-6 space-y-4">
          <h2 className="text-base font-semibold text-slate-900">Thông số bản dựng</h2>
          <dl className="divide-y divide-slate-100 text-sm">
            <div className="py-2.5 flex items-center justify-between gap-4">
              <dt className="text-slate-500 whitespace-nowrap">JAR Server</dt>
              <dd className="font-mono text-xs text-slate-900 whitespace-nowrap">btw-skinsrestorer-server-1.0.0.jar</dd>
            </div>
            <div className="py-2.5 flex items-center justify-between gap-4">
              <dt className="text-slate-500 whitespace-nowrap">JAR Client</dt>
              <dd className="font-mono text-xs text-slate-900 whitespace-nowrap">btw-skinsrestorer-client-1.0.0.jar</dd>
            </div>
            <div className="py-2.5 flex items-center justify-between gap-4">
              <dt className="text-slate-500 whitespace-nowrap">Kênh Packet250</dt>
              <dd className="font-mono text-xs text-slate-900 whitespace-nowrap">BtwSkin (7 / 20 ký tự)</dd>
            </div>
            <div className="py-2.5 flex items-center justify-between gap-4">
              <dt className="text-slate-500 whitespace-nowrap">Giới hạn ảnh PNG</dt>
              <dd className="font-mono tabular-nums text-xs text-slate-900 whitespace-nowrap">24,576 B / 32,767 B</dd>
            </div>
            <div className="py-2.5 flex items-center justify-between gap-4">
              <dt className="text-slate-500 whitespace-nowrap">Tổng mã nguồn</dt>
              <dd className="font-mono tabular-nums text-xs text-slate-900 whitespace-nowrap">
                {totalLines.toLocaleString('en-US')} dòng ({ALL_PROJECT_FILES.length} tệp)
              </dd>
            </div>
          </dl>
        </div>
      </section>

      <section className="space-y-4">
        <div className="flex items-baseline justify-between gap-4">
          <h2 className="text-xl font-semibold text-slate-900">Kiến trúc 3 module & trách nhiệm</h2>
          <span className="text-xs text-slate-500 font-mono tabular-nums">
            common ({commonCount}) · server ({serverCount}) · client ({clientCount})
          </span>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
          <article className="bg-white border border-slate-200 rounded-xl p-6 flex flex-col justify-between space-y-5">
            <div className="space-y-2.5">
              <p className="text-xs font-medium text-slate-500 font-mono">Module common · Thư viện dùng chung</p>
              <h3 className="text-lg font-semibold text-slate-900">Giao thức, PNG Validator & SkinConverter</h3>
              <p className="text-sm text-slate-600 leading-relaxed">
                Định nghĩa kênh <code className="font-mono text-xs">BtwSkin</code>, bộ mã hóa nhị phân có kiểm tra biên
                32,767 byte, trình xác thực header IHDR (64x32 / 64x64, SHA-256) và thuật toán chuyển 64x64 về 64x32 có
                tự động vá tay mảnh Alex 3px.
              </p>
            </div>
            <div className="pt-3 border-t border-slate-100 flex flex-wrap gap-x-4 gap-y-2 text-xs">
              <button
                type="button"
                onClick={() => openFile('common/src/main/java/com/btwskins/common/SkinPacketCodec.java')}
                className="text-teal-700 hover:underline font-mono"
              >
                SkinPacketCodec.java
              </button>
              <button
                type="button"
                onClick={() => openFile('common/src/main/java/com/btwskins/common/SkinConverter.java')}
                className="text-teal-700 hover:underline font-mono"
              >
                SkinConverter.java
              </button>
            </div>
          </article>

          <article className="bg-white border border-slate-200 rounded-xl p-6 flex flex-col justify-between space-y-5">
            <div className="space-y-2.5">
              <p className="text-xs font-medium text-slate-500 font-mono">Module server · environment: server</p>
              <h3 className="text-lg font-semibold text-slate-900">Proxy tải ảnh, Cache TTL & Lệnh /skin</h3>
              <p className="text-sm text-slate-600 leading-relaxed">
                Tải bất đồng bộ qua thread pool từ Mojang → Ely.by → LittleSkin hoặc URL trực tiếp (có chống SSRF, theo
                dõi redirect 301/302, whitelist/blacklist), lưu <code className="font-mono text-xs">players.json</code>{' '}
                + cache đĩa 24h và chỉ gửi gói tin tới client đã gửi <code className="font-mono text-xs">HELLO</code>.
              </p>
            </div>
            <div className="pt-3 border-t border-slate-100 flex flex-wrap gap-x-4 gap-y-2 text-xs">
              <button
                type="button"
                onClick={() => openFile('server/src/main/java/com/btwskins/server/ServerSkinManager.java')}
                className="text-teal-700 hover:underline font-mono"
              >
                ServerSkinManager.java
              </button>
              <button
                type="button"
                onClick={() => openFile('server/src/main/java/com/btwskins/server/CommandSkin.java')}
                className="text-teal-700 hover:underline font-mono"
              >
                CommandSkin.java
              </button>
            </div>
          </article>

          <article className="bg-white border border-slate-200 rounded-xl p-6 flex flex-col justify-between space-y-5">
            <div className="space-y-2.5">
              <p className="text-xs font-medium text-slate-500 font-mono">Module client · environment: client</p>
              <h3 className="text-lg font-semibold text-slate-900">GL4ES Texture & AbstractClientPlayer</h3>
              <p className="text-sm text-slate-600 leading-relaxed">
                Giải mã PNG trên luồng phụ, nạp texture <code className="font-mono text-xs">GL_NEAREST</code> đúng luồng
                render chính (tối ưu ARM Mali-G68 / GL4ES), giải phóng VRAM khi đổi skin hoặc thoát server, hook trực
                tiếp vào <code className="font-mono text-xs">AbstractClientPlayer</code> không đụng{' '}
                <code className="font-mono text-xs">RenderPlayer</code>.
              </p>
            </div>
            <div className="pt-3 border-t border-slate-100 flex flex-wrap gap-x-4 gap-y-2 text-xs">
              <button
                type="button"
                onClick={() => openFile('client/src/main/java/com/btwskins/client/ClientSkinManager.java')}
                className="text-teal-700 hover:underline font-mono"
              >
                ClientSkinManager.java
              </button>
              <button
                type="button"
                onClick={() => openFile('client/src/main/java/com/btwskins/client/CustomSkinTexture.java')}
                className="text-teal-700 hover:underline font-mono"
              >
                CustomSkinTexture.java
              </button>
            </div>
          </article>
        </div>
      </section>

      <section className="bg-white border border-slate-200 rounded-xl overflow-hidden">
        <div className="px-6 py-4 border-b border-slate-200 flex flex-wrap items-center justify-between gap-4">
          <div>
            <h2 className="text-base font-semibold text-slate-900">
              Đối chiếu Mixin & ánh xạ thực tế từ BTW CE 3.1.1 (Intermediary / Javadoc)
            </h2>
            <p className="text-xs text-slate-500 mt-0.5">
              Mọi chữ ký class, method và field đã được xác minh trực tiếp từ btwce-3.1.1-intermediary.jar và mappings 1.0.3.
            </p>
          </div>
          <button
            type="button"
            onClick={() => openFile('.github/workflows/build.yml')}
            className="text-xs font-medium text-teal-700 hover:underline whitespace-nowrap"
          >
            Xem GitHub Actions CI (.github/workflows/build.yml)
          </button>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm border-collapse">
            <thead>
              <tr className="bg-slate-50 border-b border-slate-200 text-xs text-slate-500">
                <th className="py-2.5 px-6 font-medium">Module</th>
                <th className="py-2.5 px-4 font-medium">Target Class (1.6.4)</th>
                <th className="py-2.5 px-4 font-medium">Method / Field Hook</th>
                <th className="py-2.5 px-6 font-medium">Mục đích</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 text-slate-700">
              <tr className="hover:bg-slate-50/70">
                <td className="py-2.5 px-6 font-mono text-xs text-slate-600">server</td>
                <td className="py-2.5 px-4 font-mono text-xs">NetServerHandler</td>
                <td className="py-2.5 px-4 font-mono text-xs">handleCustomPayload · playerEntity · sendPacket</td>
                <td className="py-2.5 px-6 text-xs">Nhận gói HELLO / REQUEST_RESYNC opt-in từ client</td>
              </tr>
              <tr className="hover:bg-slate-50/70">
                <td className="py-2.5 px-6 font-mono text-xs text-slate-600">server</td>
                <td className="py-2.5 px-4 font-mono text-xs">ServerCommandManager</td>
                <td className="py-2.5 px-4 font-mono text-xs">&lt;init&gt; → registerCommand(CommandSkin)</td>
                <td className="py-2.5 px-6 text-xs">Đăng ký toàn bộ hệ thống lệnh /skin + OP/Console</td>
              </tr>
              <tr className="hover:bg-slate-50/70">
                <td className="py-2.5 px-6 font-mono text-xs text-slate-600">server</td>
                <td className="py-2.5 px-4 font-mono text-xs">ServerConfigurationManager</td>
                <td className="py-2.5 px-4 font-mono text-xs">playerLoggedIn · playerLoggedOut</td>
                <td className="py-2.5 px-6 text-xs">Tự động tra Mojang/Ely.by/LittleSkin & dọn phiên khi thoát</td>
              </tr>
              <tr className="hover:bg-slate-50/70">
                <td className="py-2.5 px-6 font-mono text-xs text-slate-600">client</td>
                <td className="py-2.5 px-4 font-mono text-xs">AbstractClientPlayer</td>
                <td className="py-2.5 px-4 font-mono text-xs">getLocationSkin · getTextureSkin · getDownloadImageSkin</td>
                <td className="py-2.5 px-6 text-xs">Đồng bộ skin với game & mod minimap/chat-heads, không đụng RenderPlayer</td>
              </tr>
              <tr className="hover:bg-slate-50/70">
                <td className="py-2.5 px-6 font-mono text-xs text-slate-600">client</td>
                <td className="py-2.5 px-4 font-mono text-xs">NetClientHandler</td>
                <td className="py-2.5 px-4 font-mono text-xs">handleLogin · handleCustomPayload · disconnect</td>
                <td className="py-2.5 px-6 text-xs">Gửi HELLO khi vào server, nhận PNG & lên lịch giải phóng VRAM</td>
              </tr>
              <tr className="hover:bg-slate-50/70">
                <td className="py-2.5 px-6 font-mono text-xs text-slate-600">client</td>
                <td className="py-2.5 px-4 font-mono text-xs">Minecraft</td>
                <td className="py-2.5 px-4 font-mono text-xs">runTick · loadWorld(WorldClient, String)</td>
                <td className="py-2.5 px-6 text-xs">Upload GL_NEAREST trên luồng OpenGL chính & xóa cache khi rời thế giới</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}
