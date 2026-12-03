# STABLE_FEATURES

| ID | Tính năng | Trạng thái | Ghi chú |
|----|-----------|-----------|---------|
| F-READER | Đọc EPUB (cuộn dọc & lật trang ngang, immersive chrome, bottom info bar, tự cuộn, highlight, bookmark, loading/error overlay) | **STABLE** | ReaderActivity + ReaderParagraphAdapter + ReaderPageAdapter + TextPaginator |
| F-SERVER-BOOKS | Tải & đọc sách từ server (`103.195.239.204`) qua EPUB download hoặc API chapters | **BLOCKED** | Client đã sửa (JWT interceptor, ZIP check, multi-chapter API, retry UI); đang bị chặn do server trả HTTP 404 `/download` & 502 `/chapters` (Supabase) |
| F-PARAGRAPH-NORMALIZER | Chuẩn hóa đoạn văn HTML/EPUB/API (giữ inline span, blockquote, divider, image, không ngắt giữa ngoặc kép) | **VERIFIED** | HtmlParagraphNormalizer + EpubContentParser + ApiChapterParser |
| F-READER-SETTINGS | Bảng cài đặt trình đọc 3 tab live preview (7 theme, font + import TTF/OTF, căn lề/thụt dòng/giãn cách, chế độ đọc & độ sáng) | **VERIFIED** | ReaderSettingsBottomSheet + ReaderStyleConfig + FontsRepository |
| F-TTS | Đọc TTS nền (Media3) & TTS Mini Bar trong trình đọc | **STABLE** | TtsMediaSessionService + TtsMediaPlayer (non-empty MediaItemData) |
| F-TRANSLATE | Tra từ/dịch 3 lớp (Nano → AI API → Google) | **STABLE** | translate/ (Nano/Gemini/OpenAI/OpenRouter/Google) |
| F-AI-CHAT | Trợ lý AI trong Reader (tóm tắt & hỏi đáp theo chương, CommonMark) | IMPLEMENTED | layout_reader_ai_chat + MarkdownRenderer |
| F-LIBRARY | Tủ sách (chip lọc, sort, settings, upload, download, import local) | **STABLE** | LibraryActivity; hỗ trợ nhập EPUB local từ SAF & tải sách server |
| F-PROGRESS | Lưu tiến độ + streak | **STABLE** | Room reading_progress/reading_sessions (sync server chỉ khi `bookId > 0`) |
| F-SERIES | Gộp bộ truyện (series) | **STABLE** | BookGroup/BookAdapter.setGroups; BookEntity seriesName/seriesIndex |
| F-AGENTS | Cấu hình AI (provider/model/key, Nano) | **STABLE** | AgentsActivity |
| F-EPUB-PIPELINE | Engine parse EPUB (Nav/NCX, Cover priority, Classifier, Heading reconciler) | **STABLE** | EpubContentParser, EpubNavigation, EpubSectionClassifier, EpubMetadata |
| F-LOCAL-IMPORT | Nhập file EPUB từ thiết bị (SAF, Storage, Room v4/v5) | **STABLE** | LocalBookStorageManager, Room migration v3->v4->v5 |
| F-METADATA-DISCOVERY | Tra cứu metadata Internet (Google Books, AniList, Open Library, Scoring, Dialog) | **STABLE** | GoogleBooksProvider, AniListProvider, OpenLibraryProvider, MetadataSearchCoordinator, MetadataReviewDialog |
