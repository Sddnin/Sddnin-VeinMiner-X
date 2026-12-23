<p align="center">
  <img src="logo.png" alt="VeinMiner X logo" width="180">
</p>

<h1 align="center">VeinMiner X</h1>

Plugin Paper cho Minecraft Java: ngồi (sneak) khi đào quặng, gỗ và một số block khác
thì cả cụm cùng loại bị phá luôn.

## Cài đặt
1. Tải file `.jar` ở tab **Actions** (mục Artifacts) hoặc **Releases**. **Chọn đúng file theo bản Minecraft của server.**
2. Bỏ vào thư mục `plugins/` của server Paper, khởi động lại server.

## Phiên bản hỗ trợ
Mỗi bản Minecraft có một file jar riêng, tên dạng `VeinMinerX-<phiên bản plugin>-mc<bản Minecraft>.jar`:

| Bản Minecraft | Java | File |
|---------------|------|------|
| 26.4.1 | 25 | `VeinMinerX-1.1-mc26.4.1.jar` |
| 26.4 | 25 | `VeinMinerX-1.1-mc26.4.jar` |
| 26.3 | 25 | `VeinMinerX-1.1-mc26.3.jar` |
| 26.2 | 25 | `VeinMinerX-1.1-mc26.2.jar` |
| 26.1.2 | 25 | `VeinMinerX-1.1-mc26.1.2.jar` |
| 1.21.11 | 21 | `VeinMinerX-1.1-mc1.21.11.jar` |

## Lệnh & quyền
| Lệnh | Tác dụng | Quyền |
|------|----------|-------|
| `/veinminer` (`/vm`) | Bật/tắt vein miner cho bản thân | `veinminer.use` (mặc định: mọi người) |
| `/veinminer reload` | Nạp lại `config.yml` | `veinminer.reload` (mặc định: OP) |

## Gieo cả ruộng
Ngồi (Shift) rồi gieo 1 hạt lên đất cày: các ô đất cày trống nối liền sẽ được gieo cùng loại hạt
(mỗi ô tốn 1 hạt trong túi đồ). Chỉnh ở mục `planting` trong `config.yml`.

## Gom đồ rơi
Đồ rơi từ cả cụm được gom về một chỗ (mặc định: chỗ khối đầu tiên bạn đào) thay vì rải khắp nơi.
Chỉnh bằng `gather-drops`: `origin`, `player`, `inventory` hoặc `off`.

## Độ bền
Mặc định (`free-durability: true`) đào cả cụm chỉ trừ **1 độ bền** (khối đầu tiên). Đặt `false` để mỗi khối trừ như đào tay.

## Cấu hình
Mọi nhóm block (quặng, gỗ, rơm, cây trồng, bí/dưa, glowstone, obsidian, amethyst, nấm, bamboo, lá cây...) nằm trong
`plugins/VeinMiner/config.yml`. Thêm nhóm mới rồi chạy `/veinminer reload`.

## Build
Cần Gradle và JDK tương ứng (25, riêng 1.21.11 dùng 21). Chọn bản Minecraft bằng `-PmcVersion`:

```
gradle build -PmcVersion=26.4.1 -PjavaVersion=25
```

File jar nằm trong `build/libs/`. Mỗi lần push, GitHub Actions tự build.
Push tag dạng `v1.1` để tự tạo Release kèm file jar.
