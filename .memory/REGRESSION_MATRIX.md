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

> Không có test tự động; kết quả từ build + thao tác adb. Cần chạy lại khi sửa shared module.