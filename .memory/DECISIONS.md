# DECISIONS

- D-1: EPUB là Single Source of Truth (EpubContentParser). Cache JSON version hóa (CACHE_VERSION) để tự huỷ khi đổi parse.
- D-2: Dịch 3 lớp Nano → AI API → Google; cấu hình provider/model/key trong Agents (SharedPreferences ai_settings).
- D-3: minSdk 26 (ML Kit GenAI).
- D-4: Gộp series: BookEntity.seriesName/seriesIndex + BookAdapter.setGroups; 1 thẻ đại diện/bộ.
- D-5: changeChapter dùng size thực; fallback API dùng totalChapters từ getBookChapters; restore clamp chỉ số chương.
- D-6: Theme Dialog full-screen translucent (bỏ windowIsFloating) để hết viền đen.
- D-7: Preload EPUB khi mở BookDetail (không chờ Reader).
- D-8: Tái cấu trúc EPUB Processing Pipeline (EpubMetadata, EpubNavigation, EpubSectionClassifier, Cover priority, Heading Reconciler) đáp ứng tiêu chuẩn huongdan.md.
- D-9: Thêm Local EPUB Import dùng Android SAF (`ACTION_OPEN_DOCUMENT`), lưu trữ riêng tư (`filesDir/books/`), chống Zip-slip, checksum SHA-256, phân tách hoàn toàn với Server.
- D-10: Hệ thống Tra cứu & Enrich Metadata trực tuyến (Google Books, AniList, Open Library) hoạt động theo cơ chế local-first, user-triggered opt-in với giao diện review candidate và xác nhận field-level.
- D-11: Tương thích Android SDK minSdk 26: Tuyệt đối không sử dụng các API Java/Android mới hơn minSdk (như `InputStream.readAllBytes()` yêu cầu API 33); luôn dùng helper `toByteArray(InputStream)` qua buffer 8KB tương thích ngược.
- D-12: Tái cấu trúc kiến trúc theo nguyên tắc SOLID: Tách `GenerativeEngine` khỏi `TranslatorEngine` (giải quyết LSP & ISP), bổ sung Constructor Injection cho `TranslatorRepository` và `MetadataSearchCoordinator` (giải quyết DIP & OCP), và tương thích AGP 9 với Java `annotationProcessor` và `compileSdk 37`.
