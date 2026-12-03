# REGRESSION_MATRIX

| Test ID | Feature | Steps | Expected | Latest |
|---------|---------|-------|----------|--------|
| T1 | F-READER | Mở sách → vuốt → đổi chương trước/sau | Cuộn mượt, chuyển chương đúng, không crash | PASS (adb) |
| T2 | F-TRANSLATE | Bôi đen câu → Dịch | Mở AiDictionary đúng đoạn | PASS (adb) |
| T3 | F-LIBRARY | Tủ sách → bấm sort/filter/upload | Mở đúng màn, lọc OK | PASS (adb) |
| T4 | F-PROGRESS | Đọc → thoát → mở lại | Khôi phục tiến độ | PASS (adb) |
| T5 | F-AGENTS | Cá nhân → Agents → chọn provider/model/key | Lưu prefs | PASS (adb) |
| T6 | F-READER (Hyouka) | Mở Hyouka → đọc → chuyển chương | Không crash, chuyển chương, xử lý ảnh thiếu | PASS (build) |
| T7 | F-SERIES | Mở bộ Hyouka | 1 thẻ đại diện + BottomSheet tập | PASS (build) |
| T8 | F-LIBRARY (Filter) | Tủ sách → click chips Tất cả/Đã tải về/Sách cộng đồng/Yêu thích | Lọc đúng từng loại | PASS (build) |
| T9 | F-LIBRARY (Local Import) | Tủ sách → Thêm sách → Thêm truyện từ thiết bị | Mở SAF picker, import EPUB, lưu local Room v4 | PASS (build) |
| T10 | F-METADATA | Chi tiết sách → Long click tiêu đề → Tra cứu Internet | Gọi Google Books/AniList/Open Library, hiển thị dialog candidate & áp dụng | PASS (build) |
| T11 | F-EPUB (Shia) | Mở Âu sát dũng giả Shia → parse | Fallback metadata trang tiêu đề, nhận diện spine unlisted | PASS (build) |
