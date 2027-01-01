# PlayForge — Nâng cấp giao diện "Midnight Stadium 2.0"

Tài liệu này ghi lại các thay đổi UI/UX đã thực hiện trên bản `PlayForge-Upgraded`
(xuất phát từ `hahaha-main` trong `enter.zip`, bản mới nhất 31/12/2026).
Không thay đổi logic bot, AutoPlayController, Firebase, Firestore rules hay cấu hình build.

## Hướng thiết kế

- **Bảng màu**: giữ hệ "Cyber-Arcade" (Midnight Navy + Electric Cyan + Cyber Amber + Emerald Mint + Signal Coral),
  bổ sung `MidnightDeep`, `AmberEmber`, `OnMint`; tăng tương phản `TextSecondary`/`TextMuted`
  để đạt WCAG AA (≥ 4.5:1) trên mọi nền tối.
- **Chiều sâu**: nền gradient tối + 3 vệt sáng radial (cyan / amber / mint), thẻ kính có viền gradient theo accent,
  họa tiết đường pitch mờ trên hero card.
- **Phân cấp thị giác**: eyebrow mono in hoa + tiêu đề Space Grotesk + phụ đề Be Vietnam Pro;
  icon nằm trong badge bo góc; số liệu/trạng thái dùng pill badge.
- **Điều hướng**: thanh tab chính (Bottom Navigation / Navigation Rail) có dải gradient phía trên,
  indicator cyan nổi bật; thanh tab con dạng segmented pill hiển thị đủ 4 mục trên mọi màn hình.
- **Chuyển động**: Crossfade khi đổi tab chính & tab con, màu tab chuyển mượt 200ms,
  thanh HSV animate 350ms, chấm trạng thái "thở" khi bot đang chạy.
- **Khả năng chạm**: nút chính ≥ 54dp, nút phụ/nút lựa chọn ≥ 48dp, tab con ~52dp, switch giữ nguyên vùng chạm chuẩn Material.
- **Tương phản nút**: chữ trên nền SignalCoral dùng `OnCoral` (đạt AA) thay vì trắng; nút Amber dùng `OnAmber`.

## Tệp thay đổi

| Tệp | Nội dung |
| --- | --- |
| `ui/theme/Color.kt` | Thêm token mới, nâng tương phản chữ phụ |
| `ui/theme/Theme.kt` | `surfaceTint`, bo góc đồng nhất (12/18/24/30dp), `onTertiary = OnMint` |
| `ui/theme/Type.kt` | Bổ sung `headlineLarge`, tăng nhẹ cỡ chữ body/title cho dễ đọc trên mobile |
| `ui/components/PlayForgeKit.kt` (**mới**) | `PlayForgeBackdrop`, `PitchLines`, `GlassCard`, `SectionTitle`, `PillBadge`, `PulseDot`, `GradientButton`, `TonalButton` |
| `MainActivity.kt` | Nền `MidnightBg`, system bar tối, Bottom Navigation / Navigation Rail restyle, Crossfade chuyển tab |
| `ui/screens/AutoPlayScreen.kt` | Header thương hiệu + trạng thái LIVE, segmented tab 4 mục, hero card gradient, thẻ tiến độ quyền, restyle toàn bộ card điều khiển, cloud sync, cảnh báo, log, slider, telemetry HSV |
| `ui/screens/FootballCoachScreen.kt` | Hero header "Trophy Conquest" + 3 pill tính năng, nền backdrop |
| `ui/components/TrophyConquestPanel.kt` | Thanh tab con Checklist / Lộ trình / CLB & Sao chuyển sang segmented pill đồng bộ với tab chính |

Toàn bộ `testTag` cũ được giữ nguyên:
`autoplay_subtab_*`, `toggle_autoplay_button`, `toggle_overlay_button`, `google_sign_in_button`,
`sync_cloud_now_button`, `sign_out_button`, `clear_logs_button`, `grant_*_button`,
`confirm_accessibility_settings`, `enable_unified_all_button`, `trophy_subtab_*`, `nav_tab_*`, `rail_tab_*`.

## Kiểm tra đã thực hiện

- Rà soát chuỗi/import/logic: giữ nguyên hành vi cấp quyền, overlay, auto-play, cloud sync, trophy pack.
- Kiểm tra cân bằng ngoặc, import delegate (`getValue`/`setValue`), token theme tồn tại.
- **Chưa build APK cục bộ** vì máy không có JDK/Android SDK. Cách build:
  1. Mở thư mục `PlayForge-Upgraded` bằng Android Studio (Gradle sync sẽ tải JDK/SDK cần thiết), hoặc
  2. Push lên GitHub — workflow `.github/workflows/build.yml` sẽ tự tạo `google-services.json`,
     ký debug cố định và upload artifact `PlayForge-debug` (APK).
- Nếu Gradle báo lỗi ở bước biên dịch, gửi log `e: ...` để sửa nhanh (khả năng cao chỉ là tên tham số
  Material3 của phiên bản Compose BOM đang dùng).

## Ghi chú

- Bản `public/assets/aistudio/` (ảnh chụp mã nguồn cũ, PDF 32MB trùng lặp) và 2 file zip lồng
  (`hahaha-main-cai-tien.zip`, `playforge-da-sua-2.zip`) đã được lược bỏ để repo gọn nhẹ (~1 MB thay vì ~95 MB).
- Không cài/copy plugin, hook hay file lạ nào; dự án vẫn chỉ gồm mã nguồn Android gốc đã chỉnh UI.
