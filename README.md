<p align="center">
  <img src="logo.png" alt="VeinMiner X logo" width="180">
</p>

<h1 align="center">VeinMiner X</h1>

Plugin Paper cho Minecraft Java **26.3**: ngồi (sneak) khi đào quặng, gỗ và một số block khác
thì cả cụm cùng loại bị phá luôn.

## Cài đặt
1. Tải file `.jar` ở tab **Actions** (mục Artifacts) hoặc **Releases**.
2. Bỏ vào thư mục `plugins/` của server Paper 26.3, khởi động lại server.

## Lệnh & quyền
| Lệnh | Tác dụng | Quyền |
|------|----------|-------|
| `/veinminer` (`/vm`) | Bật/tắt vein miner cho bản thân | `veinminer.use` (mặc định: mọi người) |
| `/veinminer reload` | Nạp lại `config.yml` | `veinminer.reload` (mặc định: OP) |

## Gieo cả ruộng
Ngồi (Shift) rồi gieo 1 hạt lên đất cày: các ô đất cày trống nối liền sẽ được gieo cùng loại hạt
(mỗi ô tốn 1 hạt trong túi đồ). Chỉnh ở mục `planting` trong `config.yml`.

## Cấu hình
Mọi nhóm block (quặng, gỗ, rơm, cây trồng, bí/dưa, glowstone, obsidian, amethyst, nấm, bamboo, lá cây...) nằm trong
`plugins/VeinMiner/config.yml`. Thêm nhóm mới rồi chạy `/veinminer reload`.

## Build
Cần JDK 25 và Gradle:

```
gradle build
```

File jar nằm trong `build/libs/`. Mỗi lần push, GitHub Actions tự build.
Push tag dạng `v1.0` để tự tạo Release kèm file jar.
