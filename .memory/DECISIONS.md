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
- D-13: Chuẩn hóa đoạn văn HTML/EPUB/API dùng `HtmlParagraphNormalizer` (đệ quy DOM, giữ nguyên inline spans, quote-safe prose splitting, bảo toàn `blockquote`/`divider`/`image`/`pre`) và nâng `ReaderViewModel.CACHE_VERSION = 8` để tự hủy cache cũ.
- D-14: Giao diện Book Reader & `ReaderSettingsBottomSheet` 3 tab tham khảo UX từ `episteme` nhưng viết mới hoàn toàn bằng Java + XML thuần (ViewBinding, MaterialCardView, `ThemePalette` 7 bảng màu), khóa phạm vi chỉ trong màn hình đọc sách.
- D-15: `TtsMediaPlayer` (`SimpleBasePlayer`) phải cung cấp tối thiểu 1 `MediaItemData` trong playlist trước khi chuyển `STATE_READY` để tránh `IllegalArgumentException: Empty playlist only allowed in STATE_IDLE or STATE_ENDED` từ Media3.
- D-16: Single-tap ẩn/hiện thanh công cụ trên `TextView` có `android:textIsSelectable="true"` dùng `GestureDetector.onSingleTapConfirmed` trong `OnTouchListener` (bỏ qua khi đang có selection), vì `focusableInTouchMode=true` làm `OnClickListener` không chạy ở lần chạm đầu.
- D-17: Tập trung hóa việc chèn `Authorization: Bearer <token>` vào `ApiClient.getOkHttpClient()` (khởi tạo qua `ApiClient.init(Context)` tại `TramDocApplication` và `BookRepository`), tách bạch hoàn toàn sách local (`bookId <= 0`) khỏi mọi API server/sync progress, và xác thực file EPUB tải về bằng magic header ZIP (`PK`) + từ chối phản hồi `text/html`/`application/json` trước khi lưu đè `source.epub`.
- D-18: Không lưu cache JSON đĩa (`book_<id>_v8.json`) đối với `BookContent` chứa chapter stub rỗng từ API (`ReaderViewModel.hasEmptyApiStubChapters`), và cung cấp overlay trạng thái `layoutReaderState` (loading / error + nút `Quay lại` & `Thử lại` đồng bộ theme) trong `ReaderActivity` thay vì để màn hình trắng khi server lỗi.
