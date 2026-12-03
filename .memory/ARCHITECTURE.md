# ARCHITECTURE

## Modules (com.example.group12)
- `*Activity` — màn hình (Reader, Dashboard, Library, Profile, Agents, AiDictionary, BookDetail, Upload...).
- `adapter/` — RecyclerView adapters (BookAdapter, ReaderParagraphAdapter...).
- `api/` — Retrofit (ApiClient, ApiService, BooksApi, SessionManager).
- `db/` — Room (AppDatabase v4, DAO, entity: ReadingProgress, ReadingSession, BookEntity với sourceType, sha256Hash).
- `model/` — BookContent, Chapter, Paragraph, Sentence, BookChaptersResponse...
- `parser/` — EpubContentParser, EpubMetadata, EpubNavigation, EpubSectionClassifier (Single Source of Truth cho EPUB 2/3).
- `repository/` — BookRepository (Room + Retrofit + File + Local), LocalBookStorageManager (SAF import, SHA-256).
- `metadata/` — BookMetadataProvider, GoogleBooksProvider, AniListProvider, OpenLibraryProvider, MetadataSearchCoordinator, MetadataReviewDialog.
- `service/` — TtsMediaSessionService (Media3), TtsMediaPlayer.
- `translate/` — TranslatorEngine/Repository + GeminiNano/ExternalGemini/GoogleTranslate engines.
- `ui/reader, ui/tts` — ViewModel, Adapter, BottomSheet.

## Entry points
- MainActivity (launcher) → Dashboard/Login.
- ReaderActivity (đọc), LibraryActivity (Tủ sách), ProfileActivity (Cá nhân), BookDetailActivity (Chi tiết sách & Metadata lookup).

## Luồng dữ liệu
- EPUB (Server / Local): tải/import → EpubContentParser (Nav, Metadata Fallback, Classifier, Heading Reconciler) → BookContent → Reader.
- Metadata Discovery: User click "Tìm thông tin sách trên Internet" → MetadataSearchCoordinator → Google Books / AniList / Open Library → Scoring & Deduplication → MetadataReviewDialog (field confirmation) → Room DB update.
- Dịch: AiDictionary → TranslatorRepository → Nano → Gemini/OpenAI/OpenRouter → Google.
- Tiến độ: Reader → BookRepository → Room (+ sync server cho server books).
