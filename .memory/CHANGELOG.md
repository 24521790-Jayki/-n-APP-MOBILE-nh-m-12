# CHANGELOG

- 2026-12-02: **SOLID PRINCIPLES AUDIT & ARCHITECTURAL REFACTORING** — Comprehensive SOLID audit across codebase. Refactored TranslatorEngine (extracted GenerativeEngine interface to resolve LSP/ISP violations), added constructor injection support to MetadataSearchCoordinator and TranslatorRepository (DIP/OCP), resolved AGP 9 build compatibility issues (annotationProcessor, compileSdk 37, removed unused Hilt module), and cleaned up root repository directory. Build SUCCESSFUL. (F-SOLID-AUDIT)

- 2026-12-02: **FIX LOCAL IMPORT CRASH (SDK COMPATIBILITY)** — Fix crash app khi nhập truyện từ thiết bị (java.lang.NoSuchMethodError: InputStream.readAllBytes() trên Android SDK < 33) trong EpubContentParser.java — thay bằng toByteArray(InputStream) hỗ trợ từ Android API level 26+. Build & Deploy SUCCESSFUL. (F-EPUB-PIPELINE, F-LOCAL-IMPORT)
- 2026-12-02: **EPUB PIPELINE, LOCAL IMPORT & METADATA DISCOVERY COMPLETED** — Rebuild EPUB Processing Pipeline (EpubContentParser, EpubMetadata, EpubNavigation, EpubSectionClassifier), Local EPUB Import via SAF (LocalBookStorageManager, Room migration v4, BookEntity sourceType), and External Metadata Discovery System (Google Books, AniList, Open Library, MetadataSearchCoordinator, MetadataReviewDialog). Build SUCCESSFUL. (F-EPUB-PIPELINE, F-LOCAL-IMPORT, F-METADATA-DISCOVERY)
- 2026-12-02: **BASELINE CONFIRMED** — User xác nhận F-READER, F-TTS, F-LIBRARY, F-PROGRESS, F-SERIES, F-AGENTS đạt STABLE. Build SUCCESSFUL, adb test PASS. (ALL STABLE FEATURES)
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
