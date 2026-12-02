# ARCHITECTURE

## Modules (com.example.group12)
- `*Activity` — màn hình (Reader, Dashboard, Library, Profile, Agents, AiDictionary, BookDetail, Upload...).
- `adapter/` — RecyclerView adapters (BookAdapter, ReaderParagraphAdapter...).
- `api/` — Retrofit (ApiClient, ApiService, BooksApi, SessionManager).
- `db/` — Room (AppDatabase v3, DAO, entity: ReadingProgress, ReadingSession, BookEntity).
- `model/` — BookContent, Chapter, Paragraph, Sentence, BookChaptersResponse...
- `parser/EpubContentParser` — EPUB → BookContent (Single Source of Truth), có normalizeHref, shouldSkipNonContentPage, injectNormalizeCss.
- `repository/BookRepository` — Room + Retrofit + File (tiến độ, phiên đọc, tải/parse EPUB).
- `service/` — TtsMediaSessionService (Media3), TtsMediaPlayer.
- `translate/` — TranslatorEngine/Repository + GeminiNano/ExternalGemini/GoogleTranslate engines.
- `ui/reader, ui/tts` — ViewModel, Adapter, BottomSheet.

## Entry points
- MainActivity (launcher) → Dashboard/Login.
- ReaderActivity (đọc), LibraryActivity (Tủ sách), ProfileActivity (Cá nhân).

## Luồng dữ liệu
- EPUB: tải → EpubContentParser → BookContent → cache JSON (cache/book_content_cache, version hóa) → Reader.
- Dịch: AiDictionary → TranslatorRepository → Nano → Gemini/OpenAI/OpenRouter → Google.
- Tiến độ: Reader → BookRepository → Room (+ sync server).

## Dịch vụ ngoài
- REST API books/chapters/progress (Retrofit).
- ML Kit GenAI (Nano), Gemini/OpenAI/OpenRouter API, Google Translate.