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
| T12 | F-PARAGRAPH-NORMALIZER, F-SERVER-BOOKS | `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug --warning-mode all` (`EpubProvidedFilesAuditTest`, `EpubContentParserTest`, `ApiChapterParserTest`, `BookSearchTest`, `TtsPronunciationStoreTest`) | Toàn bộ unit test (gồm ZIP/HTML validation & error extraction) + build + lint pass không warning | PASS (2026-12-03) |
| T13 | F-READER (Immersive) | Mở Hyouka Chương 4 → tap giữa màn hình → tap lại | Tap đầu ẩn `topBar`/`bottomBar` + system bars, hiện `layoutPageInfoBar` + đồng hồ `HH:mm`; tap lại hiện chrome | PASS (adb, 2026-12-03) |
| T14 | F-READER-SETTINGS | Bấm `Giao diện` → đổi sang `Tối` → chuyển Tab `Chữ & Bố cục` → chuyển Tab `Đọc & Hiển thị` → chọn `Lật trang ngang` | Sheet & trang đọc đổi theme live; chuyển sang `ViewPager2` hiển thị `Trang 1/137` và lật trang bằng tap mép phải | PASS (adb, 2026-12-03) |
| T15 | F-READER (AutoScroll) | Bấm `Tự cuộn` trên bottom bar | Tự chuyển Cuộn dọc nếu đang ở Lật trang, mở pill `cardAutoScroll` (`1.0x`), cuộn mượt | PASS (adb, 2026-12-03) |
| T16 | F-TTS (Mini Bar) | Bấm `Nghe` → chọn `Tiếp tục` | Khởi chạy `TtsMediaSessionService` không crash Media3, hiện `cardTtsMiniBar` & highlight câu đang đọc | PASS (adb, 2026-12-03) |
| T17 | F-SERVER-BOOKS | Mở sách server (`B.A.D. - Tập 5` / `Arifureta`) → bấm `Đọc sách ngay` → kiểm tra hiển thị lỗi & bấm `Quay lại` | Client gửi JWT đúng, phát hiện HTTP 502 Supabase, hiện `layoutReaderState` rõ ràng với nút `Quay lại` & `Thử lại` tương phản chuẩn; đọc nội dung thật đang **BLOCKED** do backend `103.195.239.204` trả 404/502 | PASS (client error UX) / BLOCKED (server 502) (adb, 2026-12-03) |
| T18 | F-READER (Local Regression) | Sau khi sửa luồng server book, từ `LibraryActivity` mở sách local `Hyouka - Tập 2` → `Đọc sách ngay` → kiểm tra `ui_state` & `logcat` | Mở đọc bình thường (`Chương 3/13 • Trang 2/8 • 17%`), không hiện `layoutReaderState` lỗi, không crash/FATAL trong `logcat` | PASS (adb, 2026-12-03) |
