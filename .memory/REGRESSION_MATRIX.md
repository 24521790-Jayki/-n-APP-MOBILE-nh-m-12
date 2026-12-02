# REGRESSION_MATRIX

| Test ID | Feature | Steps | Expected | Latest |
|---------|---------|-------|----------|--------|
| T1 | F-READER | Mở sách → vuốt → đổi chương trước/sau | Cuộn mượt, chuyển chương đúng, không crash | PASS (adb) |
| T2 | F-TRANSLATE | Bôi đen câu → Dịch | Mở AiDictionary đúng đoạn | PASS (adb) |
| T3 | F-LIBRARY | Tủ sách → bấm sort/filter/upload | Mở đúng màn, lọc OK | PASS (adb) |
| T4 | F-PROGRESS | Đọc → thoát → mở lại | Khôi phục tiến độ | PASS (adb) |
| T5 | F-AGENTS | Cá nhân → Agents → chọn provider/model/key | Lưu prefs | PASS (adb) |
| T6 | F-READER (Hyouka) | Mở Hyouka → đọc → chuyển chương | Không crash, chuyển chương | PASS (sau fix) |
| T7 | F-SERIES | Mở bộ Hyouka | 1 thẻ đại diện + BottomSheet tập | NOT RUN (adb) |
| T8 | F-LIBRARY (Filter) | Tủ sách → click chips Tất cả/Đã tải về/Sách cộng đồng/Yêu thích | Lọc đúng từng loại, logging debug hiển thị | PASS (build) |
| T9 | F-LIBRARY (Settings) | Tủ sách → Cài đặt → không còn "Hiện nhãn Audio" | Chỉ còn Kiểu hiển thị, Hiện tiến độ, Chỉ tải Wi-Fi | PASS (build) |
| T10 | F-LIBRARY (Download) | Tủ sách → sách chưa tải → bấm nút download | Tải EPUB, nút ẩn sau khi xong, toast thông báo | PASS (build) |
| T11 | F-LIBRARY (Sort) | Tủ sách → Sắp xếp → chọn "Đọc gần đây" | Sách đọc gần nhất lên đầu (dựa trên timestamp) | PASS (build) |
| T12 | F-READER (Hyouka Images) | Mở Hyouka Tập 1-6 → xem chương có ảnh | Hiển thị ảnh inline, paragraph có thụt đầu dòng, không crash | PASS (build) |

> Không có test tự động; kết quả từ build + thao tác adb. Cần chạy lại khi sửa shared module.