import { FormEvent, useMemo, useState } from 'react';
import { Check, Copy, Play, RotateCcw } from 'lucide-react';
import {
  DEFAULT_SERVER_CONFIG,
  OPCODE_HELLO,
  PacketLogEntry,
  SKIN_CHANNEL,
  ServerConfigModel,
  SimulatedClient,
  encodePacketFrame,
  executeSimulatedCommand,
} from '../lib/protocolSimulator';

const INITIAL_CLIENTS: SimulatedClient[] = [
  {
    username: 'MinhBTW',
    hasClientMod: true,
    isOp: false,
    activeSkinLabel: 'MinhBTW (Auto)',
    skinSource: 'elyby',
    lastChangeMs: 0,
  },
  {
    username: 'AdminHost',
    hasClientMod: true,
    isOp: true,
    activeSkinLabel: 'AdminHost (Premium)',
    skinSource: 'mojang',
    lastChangeMs: 0,
  },
  {
    username: 'VanillaPlayer',
    hasClientMod: false,
    isOp: false,
    activeSkinLabel: 'Steve (Mặc định)',
    skinSource: 'none',
    lastChangeMs: 0,
  },
];

const INITIAL_PACKETS: PacketLogEntry[] = [
  {
    id: 1,
    direction: 'C -> S',
    channel: SKIN_CHANNEL,
    opcodeName: 'HELLO',
    recipients: ['Server'],
    skippedUnmodded: ['VanillaPlayer'],
    byteSize: encodePacketFrame(OPCODE_HELLO, { protocolVersion: 1 }).length,
    summary: 'MinhBTW & AdminHost gửi HELLO (protocolVersion=1); VanillaPlayer chơi bình thường không cần mod.',
  },
];

const QUICK_COMMANDS = [
  '/skin Notch',
  '/skin Ely_NonPre',
  '/skin url https://textures.minecraft.net/texture/sample.png',
  '/skin url http://127.0.0.1/evil.png',
  '/skin clear',
  '/skin update',
  '/skin set VanillaPlayer Jeb_',
  '/skin reload',
];

export function ProtocolConfigStudio() {
  const [config, setConfig] = useState<ServerConfigModel>(DEFAULT_SERVER_CONFIG);
  const [clients, setClients] = useState<SimulatedClient[]>(INITIAL_CLIENTS);
  const [packets, setPackets] = useState<PacketLogEntry[]>(INITIAL_PACKETS);
  const [commandInput, setCommandInput] = useState('/skin Notch');
  const [senderName, setSenderName] = useState('AdminHost');
  const [chatLog, setChatLog] = useState<{ id: number; ok: boolean; sender: string; cmd: string; text: string }[]>([]);
  const [simClockMs, setSimClockMs] = useState(100_000);
  const [copiedJson, setCopiedJson] = useState(false);

  const selectedSender = clients.find((c) => c.username === senderName) ?? clients[0];

  const formattedConfigJson = useMemo(() => JSON.stringify(config, null, 2), [config]);

  const runCommand = (rawCmd: string) => {
    const nextClock = simClockMs + 5_000;
    const nextPktId = packets.length + 1;
    const result = executeSimulatedCommand(
      rawCmd,
      selectedSender.username,
      selectedSender.isOp,
      clients,
      config,
      nextClock,
      nextPktId
    );
    setSimClockMs(nextClock);
    setClients(result.updatedClients);
    if (result.packets.length > 0) {
      setPackets((prev) => [...result.packets, ...prev]);
    }
    setChatLog((prev) => [
      { id: prev.length + 1, ok: result.ok, sender: selectedSender.username, cmd: rawCmd, text: result.feedback },
      ...prev.slice(0, 14),
    ]);
  };

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (!commandInput.trim()) return;
    runCommand(commandInput);
  };

  const handleResetSim = () => {
    setClients(INITIAL_CLIENTS);
    setPackets(INITIAL_PACKETS);
    setChatLog([]);
    setSimClockMs(100_000);
  };

  const handleCopyConfig = async () => {
    try {
      await navigator.clipboard.writeText(formattedConfigJson);
      setCopiedJson(true);
      setTimeout(() => setCopiedJson(false), 1500);
    } catch {
      // Ignore clipboard failures in restricted environments
    }
  };

  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
      <section className="lg:col-span-7 space-y-6">
        <div className="bg-white border border-slate-200 rounded-xl p-6 space-y-5">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <h2 className="text-lg font-semibold text-slate-900">
                Mô phỏng Server /skin & Gói tin Packet250CustomPayload
              </h2>
              <p className="text-xs text-slate-500 mt-0.5">
                Kiểm tra quyền OP, cooldown, chống SSRF và quy tắc chỉ gửi gói tin BtwSkin tới client đã opt-in.
              </p>
            </div>
            <button
              type="button"
              onClick={handleResetSim}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-slate-700 bg-white border border-slate-200 hover:bg-slate-50 rounded-md whitespace-nowrap"
            >
              <RotateCcw className="w-3.5 h-3.5" />
              Đặt lại phiên
            </button>
          </div>

          <form onSubmit={handleSubmit} className="grid grid-cols-1 sm:grid-cols-12 gap-3">
            <div className="sm:col-span-4">
              <label htmlFor="sim-sender-select" className="block text-xs font-medium text-slate-600 mb-1">
                Người gửi lệnh
              </label>
              <select
                id="sim-sender-select"
                value={senderName}
                onChange={(e) => setSenderName(e.target.value)}
                className="w-full px-3 py-2 text-sm bg-white border border-slate-200 rounded-lg text-slate-900 focus:outline-none focus:ring-2 focus:ring-teal-600/25 focus:border-teal-700"
              >
                {clients.map((c) => (
                  <option key={c.username} value={c.username}>
                    {c.username} {c.isOp ? '(OP)' : c.hasClientMod ? '(Client Mod)' : '(Không cài mod)'}
                  </option>
                ))}
              </select>
            </div>

            <div className="sm:col-span-8">
              <label htmlFor="sim-command-input" className="block text-xs font-medium text-slate-600 mb-1">
                Câu lệnh máy chủ
              </label>
              <div className="flex gap-2">
                <input
                  id="sim-command-input"
                  type="text"
                  value={commandInput}
                  onChange={(e) => setCommandInput(e.target.value)}
                  className="flex-1 px-3 py-2 text-sm font-mono bg-white border border-slate-200 rounded-lg text-slate-900 focus:outline-none focus:ring-2 focus:ring-teal-600/25 focus:border-teal-700"
                />
                <button
                  type="submit"
                  className="inline-flex items-center gap-1.5 px-4 py-2 text-sm font-medium text-white bg-teal-700 hover:bg-teal-800 rounded-lg transition-colors whitespace-nowrap shrink-0"
                >
                  <Play className="w-3.5 h-3.5" />
                  Chạy lệnh
                </button>
              </div>
            </div>
          </form>

          <div className="flex flex-wrap gap-2">
            {QUICK_COMMANDS.map((cmd) => (
              <button
                key={cmd}
                type="button"
                onClick={() => {
                  setCommandInput(cmd);
                  runCommand(cmd);
                }}
                className="px-2.5 py-1 text-xs font-mono text-slate-700 bg-slate-100 hover:bg-slate-200 rounded-md transition-colors whitespace-nowrap"
              >
                {cmd}
              </button>
            ))}
          </div>

          <div className="border-t border-slate-100 pt-4 space-y-2">
            <h3 className="text-xs font-semibold text-slate-700">Phản hồi Chat Server</h3>
            {chatLog.length === 0 ? (
              <p className="text-xs text-slate-500">
                Chọn lệnh mẫu phía trên hoặc nhập lệnh <code className="font-mono">/skin ...</code> để xem phản hồi thực tế.
              </p>
            ) : (
              <ul data-testid="command-feedback-log" className="space-y-1.5 max-h-40 overflow-y-auto font-mono text-xs">
                {chatLog.map((entry) => (
                  <li
                    key={entry.id}
                    className={`px-3 py-2 rounded-md border ${
                      entry.ok
                        ? 'bg-emerald-50/70 border-emerald-200 text-emerald-950'
                        : 'bg-red-50/70 border-red-200 text-red-900'
                    }`}
                  >
                    <span className="text-slate-500">
                      [{entry.sender}] {entry.cmd} →{' '}
                    </span>
                    <span>{entry.text}</span>
                  </li>
                ))}
              </ul>
            )}
          </div>
        </div>

        <div className="bg-white border border-slate-200 rounded-xl overflow-hidden">
          <div className="px-5 py-3.5 border-b border-slate-200 flex items-center justify-between">
            <h3 className="text-sm font-semibold text-slate-900">Trạng thái người chơi đang online</h3>
            <span className="text-xs text-slate-500 font-mono tabular-nums">
              {clients.filter((c) => c.hasClientMod).length}/{clients.length} client opt-in
            </span>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs border-collapse">
              <thead>
                <tr className="bg-slate-50 border-b border-slate-200 text-slate-500">
                  <th className="py-2 px-5 font-medium">Người chơi</th>
                  <th className="py-2 px-3 font-medium">Chế độ Client</th>
                  <th className="py-2 px-3 font-medium">Skin hiện tại</th>
                  <th className="py-2 px-5 font-medium">Nguồn</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {clients.map((c) => (
                  <tr key={c.username}>
                    <td className="py-2.5 px-5 font-mono font-medium text-slate-900">
                      {c.username} {c.isOp ? '· OP' : ''}
                    </td>
                    <td className="py-2.5 px-3 text-slate-600">
                      {c.hasClientMod ? 'Có mod (HELLO OK)' : 'Không cài mod (Steve)'}
                    </td>
                    <td className="py-2.5 px-3 font-mono text-slate-800">{c.activeSkinLabel}</td>
                    <td className="py-2.5 px-5 font-mono text-slate-500">{c.skinSource}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>

        <div className="bg-white border border-slate-200 rounded-xl overflow-hidden">
          <div className="px-5 py-3.5 border-b border-slate-200 flex items-center justify-between">
            <h3 className="text-sm font-semibold text-slate-900">Nhật ký gói tin Packet250CustomPayload (BtwSkin)</h3>
            <span className="text-xs text-slate-500 font-mono tabular-nums">{packets.length} gói</span>
          </div>
          <ul data-testid="packet-log-list" className="divide-y divide-slate-100 max-h-64 overflow-y-auto text-xs">
            {packets.map((pkt) => (
              <li key={pkt.id} className="px-5 py-3 space-y-1">
                <div className="flex flex-wrap items-center justify-between gap-2 font-mono">
                  <span className="font-semibold text-slate-900">
                    {pkt.direction} · {pkt.channel} · {pkt.opcodeName}
                  </span>
                  <span className="tabular-nums text-teal-700">{pkt.byteSize.toLocaleString('en-US')} / 32,767 B</span>
                </div>
                <p className="text-slate-600">{pkt.summary}</p>
                <p className="text-[11px] text-slate-500">
                  Nhận: <span className="font-mono text-slate-700">{pkt.recipients.join(', ') || 'không có'}</span> · Bỏ
                  qua (không cài mod):{' '}
                  <span className="font-mono text-slate-700">{pkt.skippedUnmodded.join(', ') || 'không có'}</span>
                </p>
              </li>
            ))}
          </ul>
        </div>
      </section>

      <section className="lg:col-span-5 bg-white border border-slate-200 rounded-xl p-6 space-y-5">
        <div className="flex items-center justify-between gap-2">
          <div>
            <h2 className="text-base font-semibold text-slate-900">Trình tạo config/btw-skins/config.json</h2>
            <p className="text-xs text-slate-500 mt-0.5">Chỉnh thông số trực tiếp và sao chép lên server.</p>
          </div>
          <button
            type="button"
            onClick={handleCopyConfig}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-slate-700 bg-white border border-slate-200 hover:bg-slate-50 rounded-md whitespace-nowrap"
          >
            {copiedJson ? (
              <>
                <Check className="w-3.5 h-3.5 text-emerald-600" />
                Đã sao chép
              </>
            ) : (
              <>
                <Copy className="w-3.5 h-3.5" />
                Sao chép JSON
              </>
            )}
          </button>
        </div>

        <div className="space-y-4 text-sm">
          <div>
            <label htmlFor="cfg-providers" className="block text-xs font-medium text-slate-700 mb-1">
              Thứ tự nguồn tra cứu (phân tách bằng dấu phẩy)
            </label>
            <input
              id="cfg-providers"
              type="text"
              value={config.providerOrder.join(', ')}
              onChange={(e) =>
                setConfig((prev) => ({
                  ...prev,
                  providerOrder: e.target.value
                    .split(',')
                    .map((s) => s.trim().toLowerCase())
                    .filter(Boolean),
                }))
              }
              className="w-full px-3 py-2 text-xs font-mono bg-white border border-slate-200 rounded-lg text-slate-900"
            />
          </div>

          <div className="grid grid-cols-3 gap-3">
            <div>
              <label htmlFor="cfg-cooldown" className="block text-xs font-medium text-slate-700 mb-1">
                Cooldown (giây)
              </label>
              <input
                id="cfg-cooldown"
                type="number"
                min={0}
                max={3600}
                value={config.cooldownSeconds}
                onChange={(e) => setConfig((prev) => ({ ...prev, cooldownSeconds: Number(e.target.value) || 0 }))}
                className="w-full px-3 py-2 text-xs font-mono tabular-nums bg-white border border-slate-200 rounded-lg text-slate-900"
              />
            </div>
            <div>
              <label htmlFor="cfg-ttl" className="block text-xs font-medium text-slate-700 mb-1">
                Cache TTL (giờ)
              </label>
              <input
                id="cfg-ttl"
                type="number"
                min={1}
                max={720}
                value={config.cacheTtlHours}
                onChange={(e) => setConfig((prev) => ({ ...prev, cacheTtlHours: Math.max(1, Number(e.target.value) || 1) }))}
                className="w-full px-3 py-2 text-xs font-mono tabular-nums bg-white border border-slate-200 rounded-lg text-slate-900"
              />
            </div>
            <div>
              <label htmlFor="cfg-maxpng" className="block text-xs font-medium text-slate-700 mb-1">
                Max PNG (byte)
              </label>
              <input
                id="cfg-maxpng"
                type="number"
                min={1024}
                max={24576}
                value={config.maxPngBytes}
                onChange={(e) =>
                  setConfig((prev) => ({
                    ...prev,
                    maxPngBytes: Math.min(24576, Math.max(1024, Number(e.target.value) || 24576)),
                  }))
                }
                className="w-full px-3 py-2 text-xs font-mono tabular-nums bg-white border border-slate-200 rounded-lg text-slate-900"
              />
            </div>
          </div>

          <label className="inline-flex items-center gap-2 text-xs font-medium text-slate-700 cursor-pointer">
            <input
              type="checkbox"
              checked={config.allowUrlSkins}
              onChange={(e) => setConfig((prev) => ({ ...prev, allowUrlSkins: e.target.checked }))}
              className="w-4 h-4 accent-teal-700 rounded"
            />
            <span>Cho phép lệnh /skin url &lt;link.png&gt;</span>
          </label>

          <div>
            <label htmlFor="cfg-whitelist" className="block text-xs font-medium text-slate-700 mb-1">
              Whitelist tên miền /skin url (để trống = cho phép mọi tên miền công khai)
            </label>
            <input
              id="cfg-whitelist"
              type="text"
              placeholder="ví dụ: textures.minecraft.net, i.imgur.com"
              value={config.urlWhitelist.join(', ')}
              onChange={(e) =>
                setConfig((prev) => ({
                  ...prev,
                  urlWhitelist: e.target.value
                    .split(',')
                    .map((s) => s.trim())
                    .filter(Boolean),
                }))
              }
              className="w-full px-3 py-2 text-xs font-mono bg-white border border-slate-200 rounded-lg text-slate-900"
            />
          </div>
        </div>

        <div className="bg-slate-950 text-slate-100 rounded-lg p-4 overflow-y-auto max-h-96">
          <pre data-testid="generated-config-json" className="text-xs font-mono leading-relaxed whitespace-pre-wrap break-all">
            {formattedConfigJson}
          </pre>
        </div>
      </section>
    </div>
  );
}
