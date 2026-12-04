# BÁO CÁO GIAI ĐOẠN 0: AUDIT VÀ LẬP KẾ HOẠCH - TRẠM ĐỌC (GROUP 12)

**Ngày tạo:** 03/12/2026  
**Phiên bản:** 1.0  
**Người thực hiện:** AI Code Audit Agent  
**Dựa trên:** `@huongdan.md` - Hướng dẫn phát triển Local-first

---

## A. CURRENT STATUS - TRẠNG THÁI HIỆN TẠI

### A.1 TÍNH NĂNG HOÀN CHỈNH (COMPLETE) - Đã có UI, Logic, Lưu trữ hoạt động

| # | Tính năng | Mô tả | File chính | Trạng thái |
|---|-----------|-------|------------|------------|
| 1 | **EPUB Parsing Pipeline** | Parse EPUB 2/3 đầy đủ: NCX/Nav, Metadata Fallback, Cover Priority, Section Classifier, Heading Reconciler | `EpubContentParser.java`, `EpubNavigation.java`, `EpubSectionClassifier.java`, `EpubMetadata.java` | ✅ COMPLETE |
| 2 | **Local EPUB Import (SAF)** | Chọn file qua Storage Access Framework, SHA-256 dedup, Zip-slip validation, lưu private storage (`filesDir/books/`), Room migration v4, phân tách Local vs Server | `LocalBookStorageManager.java`, `LibraryActivity.java`, `AppDatabase.java` (MIGRATION_3_4) | ✅ COMPLETE |
| 3 | **External Metadata Discovery** | Google Books, AniList, Open Library providers, MetadataSearchCoordinator scoring, MetadataReviewDialog field-level confirm | `MetadataSearchCoordinator.java`, `*Provider.java`, `MetadataReviewDialog.java` | ✅ COMPLETE |
| 4 | **Đọc sách EPUB (Reader)** | RecyclerView paragraph, theme/font tùy chỉnh, progress sync Room, TTS highlight, AI chat inline | `ReaderActivity.java`, `ReaderViewModel.java`, `ReaderParagraphAdapter.java` | ✅ COMPLETE |
| 5 | **Nghe sách TTS (AudioPlayer)** | Media3 MediaSessionService + Android TTS, multi-thread, pre-queue sentence, speed/voice/engine, sleep timer, chapter playlist | `AudioPlayerActivity.java`, `TtsMediaSessionService.java`, `TtsMediaPlayer.java` | ✅ COMPLETE |
| 6 | **TTS Background Service** | Foreground service Media3, TextToSpeech lifecycle, utterance tracking, seek/resume, engine switch | `TtsMediaSessionService.java` | ✅ COMPLETE |
| 7 | **Room Database v4** | 3 entities + migration 1-2-3-4 (progress, sessions, books với series/local fields) | `AppDatabase.java`, `BookDao.java`, `ReadingProgressDao.java`, `ReadingSessionDao.java` | ✅ COMPLETE |
| 8 | **BookRepository** | Singleton: download EPUB, parse, cache JSON (memory+disk), sync progress server, reading session stats, import local | `BookRepository.java` | ✅ COMPLETE |
| 9 | **AI Translate/Analyze 3 lớp** | Gemini Nano (on-device) → Google Gemini/OpenAI/OpenRouter (cloud) → Google Translate (fallback); structured JSON output | `TranslatorRepository.java`, `GeminiNanoEngine.java`, `ExternalGeminiEngine.java`, `GoogleTranslateEngine.java` | ✅ COMPLETE |
| 10 | **AI Dictionary/Chat** | Phân tích từ vựng, chat về chương, summary | `AiDictionaryActivity.java`, `ReaderActivity.java` (AI chat inline) | ✅ COMPLETE |
| 11 | **Agents Config** | UI chọn provider/model, API key, download Gemini Nano status | `AgentsActivity.java` | ✅ COMPLETE |
| 12 | **Reading Time/Streak** | Room sessions - stats (today, week, streak days, bar chart) | `ReadingTimeActivity.java`, `StreakActivity.java`, `ReadingSessionDao.java` | ✅ COMPLETE |
| 13 | **Thư viện sách (Library)** | Grid/List view, filter (All/Offline/Community/Favorite), search real-time, sort, series grouping, import local EPUB | `LibraryActivity.java`, `BookAdapter.java`, `BookGroup.java` | ✅ COMPLETE |
| 14 | **Book Detail** | Info, chapters list, favorite, read now, listen audio, metadata lookup dialog | `BookDetailActivity.java` | ✅ COMPLETE |
| 15 | **Profile** | User info, reading time, settings bottom sheet (theme/font), logout, agents config | `ProfileActivity.java` | ✅ COMPLETE |

### A.2 TÍNH NĂNG CHỈ CÓ UI / CHƯA HOẠT ĐỘNG THỰC TẾ (UI_ONLY / PARTIAL)

| # | Tính năng | Vấn đề | File | Phân loại |
|---|-----------|--------|------|-----------|
| 1 | **Quote Generator** | Chỉ show toast "Vui lòng nạp VIP", finish() ngay | `QuoteGeneratorActivity.java` | UI_ONLY |
| 2 | **AiChatActivity** | Chỉ UI, nút Send chỉ show toast, không gọi AI | `AiChatActivity.java` | UI_ONLY |
| 3 | **ReviewRepliesActivity** | Chỉ UI, nút Send chỉ clear input + toast | `ReviewRepliesActivity.java` | UI_ONLY |
| 4 | **ReportActivity** | Chỉ UI, nút Submit chỉ toast + finish | `ReportActivity.java` | UI_ONLY |
| 5 | **BookReviewsActivity** | Chỉ UI chuyển sang ReviewReplies | `BookReviewsActivity.java` | UI_ONLY |
| 6 | **CommunityLibraryActivity** | Dữ liệu hardcoded ArrayList, không gọi API | `CommunityLibraryActivity.java` | UI_ONLY |
| 7 | **AudioLibraryActivity** | Dữ liệu hardcoded ArrayList, không gọi API | `AudioLibraryActivity.java` | UI_ONLY |
| 8 | **OfflineLibraryActivity** | Chỉ tính storage dùng `getFilesDir()/epubs`, filter UI hardcoded 3 card, **KHÔNG đọc Room local books** | `OfflineLibraryActivity.java` | PARTIAL |
| 9 | **MyUploadedBooksActivity** | `allBooks` rỗng, không fetch API, filter trên list rỗng | `MyUploadedBooksActivity.java` | UI_ONLY |
| 10 | **AdvancedSearchResultsActivity** | Chỉ filter local `allItems`, không có pagination/server-side filter | `AdvancedSearchResultsActivity.java` | PARTIAL |
| 11 | **ReadingTimeActivity** | Chỉ hiển thị list `ReadingTimePerDay` từ Room, **không có chart/stat tổng hợp** | `ReadingTimeActivity.java` | PARTIAL |

### A.3 TÍNH NĂNG CHƯA CÓ / THIẾU (MISSING)

| Tính năng | Ghi chú |
|-----------|---------|
| **Paging/Infinite Scroll** | Tất cả RecyclerView load all tại chỗ (Library, Search, Community) |
| **Offline-first sync queue** | Download EPUB không có WorkManager/retry |
| **Push Notification** | Chưa có FCM |
| **Social/Share** | Chỉ UI toast Share reading streak |
| **Backup/Restore** | Chỉ có `backup_rules.xml` declarative |
| **Biometric Auth** | Chưa có |
| **Multi-device sync (reading position)** | Chỉ sync progress lên server, không pull về thiết bị khác |
| **EPUB Rendering fallback (WebView)** | ReaderActivity ẩn WebView, chỉ dùng RecyclerView paragraph |
| **Text Selection ActionMode (Copy/Share/WebSearch)** | Chỉ có Translate/TTS, **không có Copy/Share/Web Search** |
| **Highlight & Annotation** | Chưa có entity/DAO/UI |
| **In-book Search** | Chưa có |
| **Bookmark nâng cao** | Chưa có |
| **Pronunciation Dictionary** | Chưa có |
| **Dialogue Voice Assignment** | Chưa có |
| **Character Database / Story Timeline / Knowledge Base** | Chưa có |

### A.4 TÍNH NĂNG PHỤ THUỘC SERVER - TẠM DỪNG (SERVER_DEPENDENT)

Theo quy tắc Local-first trong `huongdan.md` §2.2, các tính năng sau **KHÔNG TRIỂN KHAI** trong giai đoạn này:

| Nhóm | Tính năng tạm dừng |
|------|-------------------|
| Authentication | Đăng nhập, đăng ký, quên mật khẩu |
| Community | Community Library, dữ liệu sách cộng đồng |
| Audio Online | Audio Library lấy dữ liệu từ server |
| Upload | Upload sách và quản lý sách đã tải lên |
| Reviews | Book Reviews, Review Replies |
| Reports | Gửi báo cáo lên backend |
| Search Online | Tìm kiếm và lọc dữ liệu qua API server |
| Recommendations | Sách đề xuất lấy từ API |
| Metadata Online | Tra cứu metadata qua các provider cần backend |
| Cloud Sync | Đồng bộ tiến độ đa thiết bị |
| Cloud Backup | Sao lưu lên server |
| Push Notification | FCM và các thông báo yêu cầu backend |
| Server API | Mọi chức năng yêu cầu tạo hoặc sửa endpoint |

**Nguyên tắc xử lý:** Không xóa code hiện có, không sửa API contract, không tạo endpoint giả định, giữ nguyên màn hình phụ thuộc server.


### PHASE 3 – EPUB SMART FORMATTING (Một trong những tính năng quan trọng nhất)

| # | Tính năng đề xuất | Giá trị sử dụng | Độ phức tạp | File liên quan | Dependency | Phạm vi dữ liệu |
|---|-------------------|----------------|-------------|----------------|------------|-----------------|
| 3.1 | **Phân tích cấu trúc EPUB** | XHTML/HTML, CSS, Heading, Paragraph, Inline/Block elements, Line break, Section, Chapter, Metadata | Cao | `EpubContentParser.java` (mở rộng), `EpubStructureAnalyzer.java` (mới) | Jsoup, epublib | Parsed EPUB structure |
| 3.2 | **Paragraph Normalization** | Ghép dòng ngắt sai, phát hiện đoạn chia không hợp lý, chuẩn hóa khoảng trắng, giữ phân đoạn có ý nghĩa | Cao | `ParagraphNormalizer.java` (mới), `EpubContentParser` integration | Jsoup | Normalized paragraphs |
| 3.3 | **Dialogue Detection** | Nhận diện hội thoại: dấu ngoặc kép, không dấu, nhiều người, xen kẽ lời dẫn, đối thoại nối tiếp | Cao | `DialogueDetector.java` (mới) | NLP rules-based (on-device) | Dialogue-marked paragraphs |
| 3.4 | **Formatting Preview** | Xem gốc vs kết quả chuẩn hóa, hiển thị thay đổi, chấp nhận/từ chối, khôi phục gốc | Trung bình | `FormattingPreviewDialog.java` (mới), `ReaderActivity` | Diff algorithm | Before/After comparison |
| 3.5 | **Formatting Profile** | Lưu cấu hình xử lý riêng cho từng sách | Thấp | Entity/DAO: `FormattingProfile`; Room migration | Room migration | Per-book formatting config |

---

## B. LOCAL-FIRST ROADMAP - LỘ TRÌNH TRIỂN KHAI

### PHASE 1 – HOÀN THIỆN CÁC CHỨC NĂNG LOCAL HIỆN CÓ (Ưu tiên cao nhất)

| # | Tính năng đề xuất | Giá trị sử dụng | Độ phức tạp | File liên quan | Dependency | Phạm vi dữ liệu |

### PHASE 4 – NÂNG CẤP AI VÀ QUẢN LÝ TRI THỨC LOCAL

| # | Tính năng đề xuất | Giá trị sử dụng | Độ phức tạp | File liên quan | Dependency | Phạm vi dữ liệu |
|---|-------------------|----------------|-------------|----------------|------------|-----------------|
| 4.1 | **AI Reading Assistant** | Hỏi về nội dung chương, nhân vật, tình tiết, thuật ngữ, sự kiện, ý nghĩa đoạn văn; ưu tiên Gemini Nano | Cao | `AiReadingAssistant.java` (mới), `ReaderActivity`, `TranslatorRepository` | ML Kit GenAI (đã có), AI Engine | Chapter content context |
| 4.2 | **AI Chapter Summary** | Tóm tắt chương (ngắn/chi tiết), liệt kê sự kiện/nhân vật, trích xuất info quan trọng, lưu local | Cao | `AiSummaryService.java` (mới), Entity: `ChapterSummary` | TranslatorRepository, Room v5+ | ChapterSummary per chapter |
| 4.3 | **Character Database** | Quản lý nhân vật: tên, tên khác, mô tả, lần xuất hiện đầu, chương xuất hiện, quan hệ, sự kiện; cho phép sửa AI sai | Trung bình | Entity/DAO: `Character`; `CharacterManager.java` | Room v5+, AI extraction | Character per book |
| 4.4 | **Story Timeline** | Dòng thời gian sự kiện: sự kiện, chương, nhân vật, thời điểm tương đối, mô tả; không suy diễn ngoài nội dung | Trung bình | Entity/DAO: `StoryEvent`; `TimelineManager.java` | Room v5+, AI extraction | StoryEvent per book |
| 4.5 | **AI Book Knowledge Base** | Kho tri thức local/cuốn sách: chương, nhân vật, địa danh, tổ chức, thuật ngữ, sự kiện, tóm tắt; FTS5 → embeddings sau; giới hạn theo chương đã đọc | Rất cao | FTS5 virtual table hoặc Entity: `KnowledgeEntry`; `KnowledgeBaseManager.java` | Room FTS5, AI extraction | KnowledgeEntry per book/chapter |

### PHASE 5 – TTS ENHANCEMENT (Chỉ mở rộng tính năng chưa có)

| # | Tính năng đề xuất | Giá trị sử dụng | Độ phức tạp | File liên quan | Dependency | Phạm vi dữ liệu |
|---|-------------------|----------------|-------------|----------------|------------|-----------------|
| 5.1 | **Pronunciation Dictionary** | Nhập từ sửa phát âm, cách phát âm thay thế, tên riêng, thuật ngữ, theo sách/toàn app, áp dụng trước TTS | Trung bình | Entity/DAO: `PronunciationRule`; `TtsMediaSessionService` integration | Room v5+, TTS utterance hook | PronunciationRule per book/global |
| 5.2 | **Custom Pause** | Điều chỉnh nghỉ giữa câu, đoạn, lượt hội thoại, chương | Thấp | `TtsMediaSessionService`, settings UI | TTS Engine params | Per-book/global settings |
| 5.3 | **Smart Resume** | Khôi phục vị trí nghe: sách, chương, đoạn, câu, trạng thái phát; chuyển đổi Reader↔AudioPlayer không mất tiến độ | Trung bình | `TtsMediaSessionService`, `ReaderActivity`, `AudioPlayerActivity`, `ReadingProgress` | Media3 session state | ReadingProgress (mở rộng) |
| 5.4 | **Dialogue Voice Assignment** | Giọng đọc khác nhau cho nhân vật (sau khi Dialogue Detection tốt); tùy TTS Engine hỗ trợ | Thấp (nghiên cứu) | `TtsMediaSessionService`, `DialogueDetector` | TTS Engine capabilities | Voice mapping per character |

### PHASE 6 – PERSONAL KNOWLEDGE MANAGEMENT

| # | Tính năng đề xuất | Giá trị sử dụng | Độ phức tạp | File liên quan | Dependency | Phạm vi dữ liệu |
|---|-------------------|----------------|-------------|----------------|------------|-----------------|
| 6.1 | **Knowledge Vault** | Ghi chú, trích dẫn, từ vựng, highlight, bookmark, nhân vật, sự kiện - tất cả truy xuất local | Cao | Entity/DAO: `KnowledgeEntry` (polymorphic); `KnowledgeVaultActivity.java` | Room v5+ | Unified knowledge entries |
| 6.2 | **Reading Collection** | Tạo bộ sưu tập: chủ đề, tác giả, thể loại, trạng thái, mục đích; một sách vào nhiều bộ | Trung bình | Entity/DAO: `Collection`, `CollectionBook`; `CollectionManager.java` | Room v5+ | Collection + many-to-many |
| 6.3 | **Cross-book Search** | Tìm kiếm toàn thư viện local: nội dung sách, ghi chú, highlight, bookmark, trích dẫn, từ vựng; điều hướng đúng vị trí | Cao | FTS5 virtual table spanning multiple entities; `CrossBookSearchActivity.java` | Room FTS5, all local entities | All local knowledge data |
| 6.4 | **Reading Goals** | Mục tiêu: thời gian/ngày, trang/ngày, chương/ngày, sách/tháng; theo dõi qua Room | Trung bình | Entity/DAO: `ReadingGoal`; `GoalTracker.java` | Room v5+, ReadingSession | ReadingGoal + progress tracking |
| 6.5 | **Local Backup / Restore** | Sao lưu qua SAF: Reading Progress, Sessions, Highlights, Annotations, Bookmarks, Collections, Goals, Pronunciation, AI Knowledge; chọn dữ liệu, kiểm tra file, khôi phục không trùng | Cao | `BackupManager.java` (mới), `BackupRestoreActivity.java`, SAF | Room export/import, SAF, FileProvider | All Room entities |

---

## C. SERVER-DEPENDENT BACKLOG - DANH SÁCH TẠM DỪNG

Tất cả các tính năng dưới đây **KHÔNG TRIỂN KHAI** trong giai đoạn Local-first:

1. **Authentication**: Login, SignUp, ForgotPassword, Biometric Auth
2. **Community Features**: CommunityLibrary, AudioLibrary, BookReviews, ReviewReplies, Recommendations
3. **Server Sync**: Cloud Sync (progress, highlights, annotations), Cloud Backup
4. **Upload/Management**: UploadBook, MyUploadedBooks, Admin endpoints
5. **Online Search**: AdvancedSearch (server-side), SearchOnline
6. **Push Notification**: FCM, Deep link navigation
7. **Server API Changes**: Mọi endpoint mới hoặc sửa đổi contract
8. **Metadata Online Providers**: Chỉ dùng local metadata + Google Books/AniList/OpenLibrary nếu có network (opt-in)

|---|-------------------|----------------|-------------|----------------|------------|-----------------|
| 1.1 | **Offline Library thực sự** | Hiển thị sách local từ Room, phân biệt local/server, mở trực tiếp Reader | Cao | `OfflineLibraryActivity.java`, `BookDao.getBooksBySourceTypeLive()`, `BookAdapter` | Room DAO (đã có) | Local books (SOURCE_LOCAL) |
| 1.2 | **Reading Time Dashboard hoàn chỉnh** | Tổng hợp: hôm nay, tuần, tháng, tổng phiên, TB/ngày, streak, biểu đồ ngày, lịch sử phiên, mục tiêu | Cao | `ReadingTimeActivity.java`, `StreakActivity.java`, `ReadingSessionDao` (đã có), thêm ViewModel | Room DAO (đã có), có thể dùng MPAndroidChart | ReadingSession local |
| 1.3 | **Reading History** | Lịch sử sách đã đọc, thời điểm mở gần nhất, vị trí đọc, thời gian theo sách, tiếp tục đọc | Trung bình | `ReadingHistoryActivity.java` (mới), `ReadingProgressDao`, `BookDao` | Room DAO (đã có) | ReadingProgress + ReadingSession |
| 1.4 | **Hoàn thiện Quote Generator** | Kết nối TranslatorRepository.chat() để tạo quote AI | Thấp | `QuoteGeneratorActivity.java`, `TranslatorRepository.java` | AI Engine (đã có) | Local AI / Cloud AI tùy config |
| 1.5 | **Hoàn thiện AiChatActivity** | Bind TranslatorRepository.chat() cho chat AI | Thấp | `AiChatActivity.java`, `TranslatorRepository.java` | AI Engine (đã có) | Local AI / Cloud AI tùy config |

### PHASE 2 – NÂNG CẤP EPUB READER (Ưu tiên rất cao)

| # | Tính năng đề xuất | Giá trị sử dụng | Độ phức tạp | File liên quan | Dependency | Phạm vi dữ liệu |
|---|-------------------|----------------|-------------|----------------|------------|-----------------|
| 2.1 | **Highlight & Annotation** | Chọn văn bản → Highlight nhiều màu, ghi chú, sửa/xóa, danh sách theo sách, nhảy vị trí, xuất ghi chú | Cao | Entity/DAO mới: `Highlight`, `Annotation`; `ReaderParagraphAdapter`, `ReaderActivity`, Room migration v5 | Room v5 migration | Highlight/Annotation per book/chapter/paragraph |
| 2.2 | **In-book Search** | Tìm từ/cụm từ trong sách hiện tại, không phân biệt hoa/thường, kết quả theo chương, highlight từ khóa, nhảy vị trí, lưu lịch sử tìm kiếm | Trung bình | `InBookSearchDialog.java` (mới), `ReaderActivity`, `EpubContentParser` (cached content) | Jsoup (đã có), cached BookContent | BookContent cached in memory/disk |
| 2.3 | **Text Selection Enhancement** | Copy, Share, Web Search, Tra từ điển, Dịch, Gửi AI, Tạo ghi chú, Highlight | Trung bình | `ReaderParagraphAdapter` (ActionMode), `ReaderActivity` | Android Share Intent, TranslatorRepository | Selected text |
| 2.4 | **Bookmark nâng cao** | Thêm bookmark tại vị trí, gắn tên, danh sách theo sách, sửa/xóa, nhảy vị trí, hiển thị chương/đoạn | Trung bình | Entity/DAO mới: `Bookmark`; `ReaderActivity`, Room migration v5 | Room v5 migration | Bookmark per book/chapter/paragraph |

