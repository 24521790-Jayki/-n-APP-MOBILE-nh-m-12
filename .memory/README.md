# Project Memory — GROUP 12 (Trạm đọc)

Kho tri thức bền vững của dự án, dùng để chống hồi quy (regression) và giữ ngữ cảnh giữa các phiên/agent.

## Bản đồ file
- `PROJECT_PROFILE.md` — mục tiêu, stack, lệnh build/run, đường dẫn quan trọng.
- `ARCHITECTURE.md` — module/lớp, entry point, luồng dữ liệu, dịch vụ ngoài.
- `STABLE_FEATURES.md` — registry tính năng cần bảo vệ.
- `REGRESSION_MATRIX.md` — ca kiểm thử lặp lại.
- `DECISIONS.md` — quyết định & lý do (giữ cả quyết định bị thay thế).
- `ACTIVE_TASK.md` — tác vụ hiện tại.
- `CHANGELOG.md` — nhật ký thay đổi.
- `features/` — hồ sơ chi tiết từng tính năng.

## Chính sách
- Chỉ ghi thông tin đã xác minh; chỗ thiếu ghi `UNKNOWN`/`TODO`.
- Không lưu secret/API key/dữ liệu cá nhân.
- Cập nhật memory sau mỗi thay đổi có ý nghĩa; không viết lại từ đầu.
- Trạng thái tính năng: CANDIDATE → IMPLEMENTED → VERIFIED → STABLE (cần user chấp nhận baseline).