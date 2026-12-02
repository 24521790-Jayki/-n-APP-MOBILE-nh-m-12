# CHANGELOG

- 2026-12-02: Fix crash đọc Hyouka (restoreReadingProgress IndexOutOfBounds) — clamp chapterIndex + guard list. Build OK, adb no crash. (F-READER)
- 2026-12-02: Đồng bộ 4 nút lọc Tủ sách; khôi phục listener sort/filter/upload. (F-LIBRARY)
- 2026-12-02: Preload EPUB khi mở BookDetail; theme Dialog hết viền đen; bỏ text "Arifureta" mặc định. (F-READER/F-LIBRARY)
- 2026-12-02: Gộp series (BookGroup/BookAdapter.setGroups, BookEntity seriesName/seriesIndex, migration v3). (F-SERIES)
- 2026-12-02: Pipeline dịch 3 lớp + Agents (provider/model/key). (F-TRANSLATE/F-AGENTS)
- 2026-12-02: Biểu đồ streak động (Profile + Streak) theo reading_sessions. (F-PROGRESS)
- 2026-12-01: Sửa đọc EPUB (scroll, cache, TTS, format, font, text selection). (F-READER)
- 2026-12-02: Fix Library filter chips logic (All/Offline/Community/Favorite) — thêm logging, hỗ trợ category "Cộng đồng", filter cho series groups. (F-LIBRARY)
- 2026-12-02: Loại bỏ tùy chọn "Hiện nhãn Audio" trong Cài đặt thư viện. (F-LIBRARY)
- 2026-12-02: Bổ sung nút tải sách cho từng sách trong thư viện (Grid & List), click tải EPUB từ server. (F-LIBRARY)
- 2026-12-02: Sửa logic Sắp xếp sách "Đọc gần đây" (SORT_RECENT_READ) — lưu timestamp đọc, sort descending. (F-LIBRARY)
- 2026-12-02: Fix định dạng paragraph Hyouka & hiển thị ảnh — EpubContentParser extract ảnh base64, Paragraph model thêm imageUrl/imageAltText, ReaderParagraphAdapter render ImageView cho type="image". Không ảnh hưởng Arifureta. (F-READER)