# F-READER-SETTINGS — Cài đặt trình đọc 3 tab (Live Preview)

## Feature ID & Name
- ID: F-READER-SETTINGS
- Status: VERIFIED
- Date: 2026-12-03

## Purpose & Acceptance
- User-visible purpose: Bảng cài đặt nổi bên trong trình đọc (`BottomSheetDialogFragment`) cho phép tùy chỉnh màu nền, phông chữ, bố cục đoạn văn và chế độ đọc với cập nhật tức thời (live preview).
- Acceptance criteria:
  - 3 tab: **Giao diện** (khung preview + 7 màu `Sáng`, `Sepia`, `Kem`, `Xám đá`, `Tối`, `AMOLED`, `Hệ thống` + độ sáng), **Chữ & Bố cục** (4 font hệ thống + import/xóa `.ttf/.otf`, căn trái/căn đều, thụt đầu dòng, 5 thanh trượt Cỡ chữ/Giãn dòng/Giãn đoạn/Lề ngang/Lề dọc), **Đọc & Hiển thị** (Cuộn dọc/Lật trang ngang, chạm mép lật trang, giữ màn hình sáng, ẩn thanh hệ thống, thanh tiến độ đáy, lối tắt Tự cuộn & Cài đặt TTS).
  - Giao diện của chính `ReaderSettingsBottomSheet` đổi màu đồng bộ theo theme đang chọn.

## Contracts
- UI / persistence: `ReaderSettingsBottomSheet.Listener` callback live về `ReaderActivity`; cấu hình lưu tại `ReaderStyleConfig` (`SharedPreferences`) và `CustomFontEntity` (Room v5).

## Source
- Files/modules: `ReaderSettingsBottomSheet.java`, `ReaderStyleConfig.java`, `FontsRepository.java`, `bottom_sheet_reader_settings.xml`, `layout_reader_settings_appearance.xml`, `layout_reader_settings_typography.xml`, `layout_reader_settings_reading.xml`.
- Dependencies: `MaterialCardView`, `BottomSheetDialogFragment`, `FontsRepository`, Room v5.

## Edge cases
- Tách 3 tab thành `<include>` riêng để tránh lint `TooManyViews`/`TooDeepLayout`.
- Chế độ `Hệ thống` tự nhận diện `Configuration.UI_MODE_NIGHT_MASK` để áp bảng màu `light` hoặc `dark`.

## Tests
- Automated: Build + `:app:lintDebug` (0 warnings trên các layout & class cài đặt).
- Manual (adb): T14 trên Emulator `127.0.0.1:16384`.
- Evidence (command, date, result): Đổi theme `Sepia` -> `Tối`, chuyển đủ 3 tab, bật `Lật trang ngang` (2026-12-03) -> PASS.
