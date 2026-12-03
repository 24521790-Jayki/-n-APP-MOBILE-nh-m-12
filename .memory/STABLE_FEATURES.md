# STABLE_FEATURES

| ID | Tính năng | Trạng thái | Ghi chú |
|----|-----------|-----------|---------|
| F-READER | Đọc EPUB (chương/đoạn/câu, tô đậm TTS, theme, font) | **STABLE** | ReaderActivity + EpubContentParser |
| F-TTS | Đọc TTS nền (Media3) | **STABLE** | TtsMediaSessionService |
| F-TRANSLATE | Tra từ/dịch 3 lớp (Nano → AI API → Google) | **STABLE** | translate/ (Nano/Gemini/OpenAI/OpenRouter/Google) |
| F-AI-CHAT | Trợ lý AI trong Reader | IMPLEMENTED | cardAiChat |
| F-LIBRARY | Tủ sách (chip lọc, sort, settings, upload, download, import local) | **STABLE** | LibraryActivity; hỗ trợ nhập EPUB local từ SAF |
| F-PROGRESS | Lưu tiến độ + streak | **STABLE** | Room reading_progress/reading_sessions |
| F-SERIES | Gộp bộ truyện (series) | **STABLE** | BookGroup/BookAdapter.setGroups; BookEntity seriesName/seriesIndex |
| F-AGENTS | Cấu hình AI (provider/model/key, Nano) | **STABLE** | AgentsActivity |
| F-EPUB-PIPELINE | Engine parse EPUB (Nav/NCX, Cover priority, Classifier, Heading reconciler) | **STABLE** | EpubContentParser, EpubNavigation, EpubSectionClassifier, EpubMetadata |
| F-LOCAL-IMPORT | Nhập file EPUB từ thiết bị (SAF, Storage, Room v4) | **STABLE** | LocalBookStorageManager, Room migration v3->v4 |
| F-METADATA-DISCOVERY | Tra cứu metadata Internet (Google Books, AniList, Open Library, Scoring, Dialog) | **STABLE** | GoogleBooksProvider, AniListProvider, OpenLibraryProvider, MetadataSearchCoordinator, MetadataReviewDialog |
