# BTW SkinsRestorer (Minecraft 1.6.4 — Better Than Wolves CE 3.1.1)

Mod đồng bộ và đổi skin giống **SkinsRestorer** dành riêng cho **Minecraft 1.6.4** chạy **Better Than Wolves Community Edition (BTW CE) 3.1.1** trên nền **Legacy Fabric**, tách riêng thành 2 file `.jar` độc lập cho **Server** và **Client**.

---

## 1. Hướng dẫn cài đặt

- **Trên Server** (thư mục `mods/` của máy chủ BTW CE 3.1.1):
  - Cài file: `btw-skinsrestorer-server-<version>.jar`
  - **Không** cài bản client lên server.
- **Trên Client** (thư mục `mods/` của người chơi BTW CE 3.1.1):
  - Cài file: `btw-skinsrestorer-client-<version>.jar`
  - **Tương thích ngược (Opt-in):** Người chơi **không cài mod client** vẫn vào server bình thường (không bị kick, không lỗi gói tin), chỉ hiển thị skin Steve mặc định. Chỉ client cài mod mới gửi gói `HELLO` trên kênh `BtwSkin` và nhận dữ liệu skin đồng bộ nóng.

---

## 2. Danh sách lệnh

### Lệnh cho mọi người chơi
| Lệnh | Chức năng |
| --- | --- |
| `/skin <tên>` | Tìm và áp dụng skin theo tên tài khoản theo thứ tự ưu tiên cấu hình (mặc định: **Mojang → Ely.by → LittleSkin**). |
| `/skin url <link.png>` | Server tải hộ, kiểm duyệt định dạng PNG (`64x32` hoặc `64x64`, ≤ 24 KB) và áp dụng trực tiếp. |
| `/skin clear` (hoặc `/skin reset`) | Xóa skin tùy chỉnh, quay về Steve mặc định. |
| `/skin update` | Bỏ qua bộ nhớ đệm (cache TTL), tải lại phiên bản skin mới nhất từ nguồn gốc. |

### Lệnh dành cho OP / Console
| Lệnh | Chức năng |
| --- | --- |
| `/skin set <người_chơi> <tên\|url>` | Đổi skin hộ người chơi chỉ định (hỗ trợ cả tên tài khoản lẫn link ảnh PNG). |
| `/skin clear <người_chơi>` | Gỡ skin của người chơi chỉ định về Steve mặc định. |
| `/skin reload` | Tải lại file `config/btw-skins/config.json` ngay lập tức mà không cần khởi động lại server. |

> **Lưu ý:** Khi người chơi vào server lần đầu (chưa từng dùng `/skin`), server tự động giữ skin gốc cho tài khoản Premium (Mojang) hoặc tự nhận skin non-pre từ Ely.by / LittleSkin. OP được miễn cooldown đổi skin.

---

## 3. Cấu hình Server (`config/btw-skins/config.json`)

File cấu hình được tự động tạo khi server khởi động lần đầu:

```json
{
  "providerOrder": ["mojang", "elyby", "littleskin"],
  "mojangProfileUrl": "https://api.mojang.com/users/profiles/minecraft/{username}",
  "mojangSessionUrl": "https://sessionserver.mojang.com/session/minecraft/profile/{uuid}",
  "elyBySkinUrl": "https://skinsystem.ely.by/skins/{username}.png",
  "littleSkinRootUrl": "https://littleskin.cn/csl/",
  "allowUrlSkins": true,
  "urlWhitelist": [],
  "urlBlacklist": ["localhost", "127.0.0.1", "0.0.0.0", "::1", "169.254.169.254"],
  "maxPngBytes": 24576,
  "cooldownSeconds": 30,
  "cacheTtlHours": 24,
  "httpConnectTimeoutMs": 5000,
  "httpReadTimeoutMs": 8000,
  "maxRedirects": 5,
  "workerThreads": 4,
  "userAgent": "BtwSkinsRestorer/1.0 (Minecraft 1.6.4 BTW CE 3.1.1)"
}
```

### Giải thích các tùy chọn
- **`providerOrder`**: Thứ tự nguồn tra cứu skin khi tự động nhận diện hoặc chạy `/skin <tên>`. Hỗ trợ `mojang`, `elyby`, `littleskin`.
- **`mojangProfileUrl` / `mojangSessionUrl` / `elyBySkinUrl` / `littleSkinRootUrl`**: Đường dẫn API có thể tùy biến khi cần đổi mirror/endpoint.
- **`allowUrlSkins`**: Bật (`true`) hoặc tắt (`false`) lệnh `/skin url <link.png>`.
- **`urlWhitelist`**: Danh sách tên miền được phép cho `/skin url`. Để rỗng `[]` nghĩa là cho phép mọi tên miền công khai không nằm trong `urlBlacklist`.
- **`urlBlacklist`**: Danh sách tên miền bị chặn (kèm lớp bảo vệ chống SSRF tự động chặn toàn bộ IP nội bộ/loopback).
- **`maxPngBytes`**: Giới hạn dung lượng tối đa của ảnh PNG (mặc định `24576` byte = 24 KB, đảm bảo an toàn dưới mức trần `32767` byte của `Packet250CustomPayload`).
- **`cooldownSeconds`**: Thời gian chờ giữa 2 lần đổi skin của người chơi thường (mặc định `30` giây; OP được miễn).
- **`cacheTtlHours`**: Thời gian giữ file PNG trong `config/btw-skins/cache/` trước khi tự làm mới từ nguồn gốc (mặc định `24` giờ).
- **`httpConnectTimeoutMs` / `httpReadTimeoutMs` / `maxRedirects`**: Thời gian chờ kết nối/đọc mạng (5–8 giây) và số lần tự động theo dõi chuyển hướng HTTP/HTTPS (`301`/`302`/`307`/`308`).
- **`workerThreads`**: Số luồng xử lý tải skin bất đồng bộ để không làm tụt TPS của server.

### Dữ liệu lưu trữ trên Server
- `config/btw-skins/config.json`: File cấu hình chính.
- `config/btw-skins/players.json`: Lưu lựa chọn skin của từng người chơi qua các lần khởi động lại server.
- `config/btw-skins/cache/<sha256>.png`: Bộ nhớ đệm file PNG đã kiểm duyệt.

---

## 4. Tự động Build & Release

### Build thủ công (JDK 17)
```bash
chmod +x ./gradlew ./install.sh
./install.sh
./gradlew buildAllMods
```
2 file `.jar` đã remap chuẩn sẽ xuất hiện tại:
- `client/build/libs/btw-skinsrestorer-client-<version>.jar`
- `server/build/libs/btw-skinsrestorer-server-<version>.jar`

### GitHub Actions
Mỗi khi `push` lên nhánh `main` (hoặc `master`), workflow `.github/workflows/build.yml` sẽ tự động:
1. Cài JDK 17 và chuẩn bị môi trường BTW CE 3.1.1 bằng `./install.sh`.
2. Chạy kiểm thử module `common` và build 2 file `.jar` remapped (`client` & `server`).
3. Kiểm tra tự động bên trong từng file `.jar` phải có `fabric.mod.json` (đúng `environment`) và `*.refmap.json`.
4. Upload lên **Workflow Artifacts** và tự động tạo/cập nhật **GitHub Release** đính kèm trực tiếp cả 2 file `.jar`.
