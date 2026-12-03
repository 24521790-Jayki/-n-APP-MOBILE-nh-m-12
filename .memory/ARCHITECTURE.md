# ARCHITECTURE

## Modules (com.example.group12)
- `*Activity` — màn hình (Reader, Dashboard, Library, Profile, Agents, AiDictionary, BookDetail, Upload, OpdsBrowser...).
- `adapter/` — RecyclerView adapters (`BookAdapter`, `ReadingTimeAdapter`...).
- `api/` — Retrofit (`ApiClient`, `ApiService`, `BooksApi`, `SessionManager`).
- `db/` — Room (`AppDatabase` v5, DAO, entity: `ReadingProgress`, `ReadingSession`, `BookEntity` với `sourceType`/`sha256Hash`, `BookmarkEntity`, `HighlightEntity`, `CustomFontEntity`).
- `model/` — `BookContent`, `Chapter`, `Paragraph`, `Sentence`, `InlineSpan`, `BookChaptersResponse`, `ChapterContentResponse`.
- `parser/` — `EpubContentParser`, `EpubArchiveReader`, `EpubMetadata`, `EpubNavigation`, `EpubSectionClassifier`, `HtmlParagraphNormalizer`, `ApiChapterParser`.
- `repository/` — `BookRepository` (Room + Retrofit + File + Local), `LocalBookStorageManager` (SAF import, SHA-256), `FontsRepository`.
- `metadata/` — `BookMetadataProvider`, `GoogleBooksProvider`, `AniListProvider`, `OpenLibraryProvider`, `MetadataSearchCoordinator`, `MetadataReviewDialog`.
- `service/` — `TtsMediaSessionService` (Media3), `TtsMediaPlayer`.
- `translate/` — `TranslatorEngine`/`GenerativeEngine`/`TranslatorRepository` + Nano/ExternalGemini/GoogleTranslate engines.
- `ui/reader, ui/tts` — `ReaderViewModel`, `ReaderParagraphAdapter`, `ReaderPageAdapter`, `TextPaginator`, `ReaderStyleConfig`, `ReaderSettingsBottomSheet`, `TocAndAnnotationsBottomSheet`, `BookSearchBottomSheet`, `TtsSettingsBottomSheet`.

## Entry points
- `MainActivity` (launcher) → Dashboard/Login.
- `ReaderActivity` (đọc cuộn dọc & lật trang ngang `ViewPager2`), `LibraryActivity` (Tủ sách), `ProfileActivity` (Cá nhân), `BookDetailActivity` (Chi tiết sách & Metadata lookup).

## Luồng dữ liệu
- Network & Auth: `TramDocApplication.onCreate()` (và `BookRepository`) gọi `ApiClient.init(context)` để `OkHttpClient` tự động chèn header `Authorization: Bearer <token>` từ `SessionManager` cho cả Retrofit (`ApiService`, `BooksApi`) và luồng tải EPUB.
- EPUB (Server / Local): tải (`BookRepository.downloadEpub` kiểm tra header ZIP `PK` + từ chối `text/html`/`application/json` qua file `.tmp`) / import SAF → `EpubContentParser` + `HtmlParagraphNormalizer` → `BookContent` (cache JSON `CACHE_VERSION = 8`; không cache `BookContent` chứa chapter stub rỗng) → `ReaderActivity` (`ReaderParagraphAdapter` hoặc `TextPaginator` + `ReaderPageAdapter`).
- API Fallback: `ApiService` (`getBookChapters` / `getChapterContent`) → dựng danh sách chapter stub + tải từng chương theo nhu cầu (`ApiChapterParser` + `HtmlParagraphNormalizer`) → `BookContent`. Nếu API/download lỗi (HTTP `404`/`502`), `ReaderActivity` hiển thị overlay `layoutReaderState` với thông báo lỗi rõ ràng và nút `Quay lại` / `Thử lại`.
- Reader Settings: `ReaderSettingsBottomSheet` (3 tab: Giao diện, Chữ & Bố cục, Đọc & Hiển thị) → `ReaderStyleConfig` (`SharedPreferences`) + live callback cập nhật `ReaderActivity`.
- Metadata Discovery: User click "Tìm thông tin sách trên Internet" → `MetadataSearchCoordinator` → Google Books / AniList / Open Library → Scoring & Deduplication → `MetadataReviewDialog` → Room DB update.
- Dịch: `AiDictionaryActivity` / `ReaderActivity` AI Chat → `TranslatorRepository` → Nano → Gemini/OpenAI/OpenRouter → Google.
- Tiến độ & Chú thích: `ReaderActivity` → Room (`reading_progress`, `reading_sessions`, `bookmarks`, `highlights`) + sync server chỉ khi `bookId > 0`.
