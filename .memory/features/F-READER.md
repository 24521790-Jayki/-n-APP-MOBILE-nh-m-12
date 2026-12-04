# F-READER — Trình đọc sách (Book Reader)

## Feature ID & Name
- ID: F-READER
- Status: STABLE
- Date: 2026-12-03

## Purpose & Acceptance
- User-visible purpose: Màn hình đọc EPUB/API chapter gọn gàng, hỗ trợ cuộn dọc & lật trang ngang, immersive mode ẩn/hiện thanh công cụ khi chạm, tìm kiếm trong sách, mục lục/bookmark/highlight, tự động cuộn và đọc TTS với Mini Bar.
- Acceptance criteria:
  - Đoạn văn tách bạch rõ ràng, giữ inline formatting (`<em>`, `<strong>`, `<blockquote>`, `<hr>`, `<img>`, `<pre>`), không ngắt dòng giữa ngoặc kép.
  - Chạm 1 lần vào văn bản (kể cả `TextView` cho phép chọn chữ) hoặc khoảng trống đều ẩn/hiện `topBar` & `bottomBar`, khi ẩn hiện `layoutPageInfoBar` + đồng hồ `HH:mm`.
  - Hỗ trợ cả Cuộn dọc (`RecyclerView`) và Lật trang ngang (`ViewPager2` + tap mép 25%/50%/25%).

## Contracts
- UI / navigation: `ReaderActivity` nhận `bookId`/`book_id`, `book_title`, `chapter_number`.
- Data / persistence: `ReaderViewModel` (`CACHE_VERSION = 8`), `ReaderStyleConfig` (`SharedPreferences`), Room v5 (`reading_progress`, `reading_sessions`, `bookmarks`, `highlights`).

## Source
- Files/modules: `ReaderActivity.java`, `ReaderViewModel.java`, `ReaderParagraphAdapter.java`, `ReaderPageAdapter.java`, `TextPaginator.java`, `HtmlParagraphNormalizer.java`, `ApiChapterParser.java`, `BookSearchBottomSheet.java`, `TocAndAnnotationsBottomSheet.java`, `activity_reader.xml`, `layout_reader_ai_chat.xml`, `item_paragraph.xml`.
- Dependencies: Room v5, Jsoup, Glide, ViewPager2, CommonMark.

## Edge cases
- `TextView` với `textIsSelectable="true"` bật `focusableInTouchMode=true`: dùng `GestureDetector.onSingleTapConfirmed` để không nuốt lần chạm đầu tiên, và bỏ qua nếu đang có selection.
- Khi chuyển `Lật trang ngang` sang `Tự cuộn`, tự chuyển về `Cuộn dọc` trước khi chạy auto-scroll.
- Sách local dùng `bookId <= 0` (hash âm), tuyệt đối không gọi API server hoặc đồng bộ tiến độ lên server; sách server (`bookId > 0`) không được ghi đè cache đĩa bằng chapter stub rỗng và hiện `layoutReaderState` khi API/tải EPUB thất bại.

## Tests
- Automated: `EpubProvidedFilesAuditTest`, `EpubContentParserTest`, `ApiChapterParserTest`, `BookSearchTest`, `TtsPronunciationStoreTest`.
- Manual (adb): T13, T14, T15, T16, T17, T18 trên Emulator `127.0.0.1:16384`.
- Evidence (command, date, result): `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug --warning-mode all` (2026-12-03) -> BUILD SUCCESSFUL; ADB UI & logcat verify PASS.
