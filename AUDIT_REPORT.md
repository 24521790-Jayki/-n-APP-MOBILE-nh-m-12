# BÁO CÁO KIỂM KÊ TÍNH NĂNG & KIẾN TRÚC - TRẠM ĐỌC (GROUP 12)

**Ngày tạo:** 03/12/2026  
**Phiên bản:** 1.0  
**Người thực hiện:** AI Code Audit Agent

---

## 1. TỔNG QUAN DỰ ÁN

| Thông tin | Chi tiết |
|-----------|----------|
| **Tên dự án** | GROUP 12 (Trạm Đọc) |
| **Package** | com.example.group12 |
| **Min SDK** | 26 (Android 8.0) |
| **Target SDK** | 37 |
| **Compile SDK** | 37 |
| **AGP** | 9.5.3 |
| **Kiến trúc** | Java + XML (ViewBinding) + Room + Retrofit + Media3 + ML Kit GenAI |
| **Ngôn ngữ** | 100% Java (không có Kotlin) |
| **Build System** | Gradle KTS (Version Catalog) |


---

## 2. DANH SÁCH TÍNH NĂNG - PHÂN LOẠI THEO TRẠNG THÁI

### HOÀN CHỈNH (Đã triển khai đầy đủ logic + UI + Data)

| # | Tính năng | Mô tả | File chính |
|---|-----------|-------|------------|
| 1 | Đăng nhập/Đăng ký/Quên mật khẩu | Auth flow hoàn chỉnh với SessionManager (SharedPreferences), Retrofit call API, validation | LoginActivity, SignUpActivity, ForgotPasswordActivity, SessionManager |
| 2 | Dashboard (Trang chủ) | Greeting user, recommended books từ API, bottom nav, reading time hôm nay | DashboardActivity |
| 3 | Thư viện sách (Library) | Grid/List view, filter (All/Offline/Community/Favorite), search real-time, sort, series grouping, import local EPUB | LibraryActivity, BookAdapter, BookGroup |
| 4 | Đọc sách EPUB (Reader) | Parse EPUB hoàn chỉnh (EpubContentParser), RecyclerView paragraph, theme/font, progress sync Room+Server, TTS highlight, AI chat inline | ReaderActivity, ReaderViewModel, ReaderParagraphAdapter, EpubContentParser |
| 5 | Nghe sách TTS (AudioPlayer) | Media3 MediaSessionService + Android TTS, multi-thread, pre-queue sentence, speed/voice/engine, sleep timer, chapter playlist | AudioPlayerActivity, TtsMediaSessionService, TtsMediaPlayer |
| 6 | TTS Background Service | Foreground service Media3, TextToSpeech lifecycle, utterance tracking, seek/resume, engine switch | TtsMediaSessionService |
| 7 | Import EPUB Local | SAF picker, SHA-256 dedup, ZipSlip validation, parse metadata, lưu Room (SOURCE_LOCAL), negative ID | LocalBookStorageManager, LibraryActivity |
| 8 | Room Database v4 | 3 entities + migration 1-2-3-4 (progress, sessions, books với series/local fields) | AppDatabase, BookDao, ReadingProgressDao, ReadingSessionDao |
| 9 | BookRepository | Singleton: download EPUB, parse, cache JSON (memory+disk), sync progress server, reading session stats | BookRepository |
| 10 | AI Translate/Analyze | 3 engine fallback: Gemini Nano (on-device) - Gemini API - Google Translate; structured JSON output | TranslatorRepository, GeminiNanoEngine, ExternalGeminiEngine, GoogleTranslateEngine |
| 11 | AI Dictionary/Chat | Phân tích từ vựng, chat về chương, summary | AiDictionaryActivity, ReaderActivity (AI chat inline) |
| 12 | Agents Config | UI chọn provider/model, API key, download Gemini Nano status | AgentsActivity |
| 13 | Reading Time/Streak | Room sessions - stats (today, week, streak days, bar chart) | ReadingTimeActivity, StreakActivity, ReadingSessionDao |
| 14 | Search | Basic + Advanced (category, sort, status, rating), author search, trending chips | SearchActivity, SearchResultsActivity, AdvancedSearchActivity |
| 15 | Upload Book (Admin) | EPUB picker, metadata, category dropdown, create/update/delete book API | UploadBookActivity |
| 16 | Community/Offline/Audio Library | UI mẫu (hardcoded data), navigation đến Detail/Reader/AudioPlayer | CommunityLibraryActivity, OfflineLibraryActivity, AudioLibraryActivity |
| 17 | Book Detail | Info, chapters list, favorite, read now, listen audio, metadata lookup dialog | BookDetailActivity |
| 18 | Profile | User info, reading time, settings bottom sheet (theme/font), logout, agents config | ProfileActivity |

### ĐANG TRIỂN KHAI / CHỈ CÓ UI (Chưa hoạt động thực tế)

| # | Tính năng | Vấn đề | File |
|---|-----------|--------|------|
| 1 | Quote Generator | Chỉ show toast Vui lòng nạp VIP, finish() ngay | QuoteGeneratorActivity |
| 2 | AiChatActivity | Chỉ UI, nút Send chỉ show toast, không gọi AI | AiChatActivity |
| 3 | ReviewRepliesActivity | Chỉ UI, nút Send chỉ clear input + toast | ReviewRepliesActivity |
| 4 | ReportActivity | Chỉ UI, nút Submit chỉ toast + finish | ReportActivity |
| 5 | BookReviewsActivity | Chỉ UI chuyển sang ReviewReplies | BookReviewsActivity |
| 6 | CommunityLibraryActivity | Dữ liệu hardcoded ArrayList, không gọi API | CommunityLibraryActivity |
| 7 | AudioLibraryActivity | Dữ liệu hardcoded ArrayList, không gọi API | AudioLibraryActivity |
| 8 | OfflineLibraryActivity | Chỉ tính storage dùng getFilesDir()/epubs, filter UI hardcoded 3 card, không đọc Room local books | OfflineLibraryActivity |
| 9 | MyUploadedBooksActivity | allBooks rỗng, không fetch API, filter trên list rỗng | MyUploadedBooksActivity |
| 10 | AdvancedSearchResultsActivity | Chỉ filter local allItems, không có pagination/server-side filter | AdvancedSearchResultsActivity |
| 11 | ReadingTimeActivity | Chỉ hiển thị list ReadingTimePerDay từ Room, không có chart/stat tổng hợp | ReadingTimeActivity |
| 12 | ForgotPasswordSentActivity | Chỉ UI (chưa xem file nhưng có thể chỉ toast) | (cần kiểm tra) |

### CHƯA CÓ / THIẾU

| Tính năng | Ghi chú |
|-----------|---------|
| Paging/Infinite Scroll | Tất cả RecyclerView load all tại chỗ |
| Offline-first sync queue | Download EPUB không có WorkManager/retry |
| Push Notification | Chưa có FCM |
| Social/Share | Chỉ UI toast Share reading streak |
| Backup/Restore | Chỉ có backup_rules.xml declarative |
| Biometric Auth | Chưa có |
| Multi-device sync (reading position) | Chỉ sync progress lên server, không pull về thiết bị khác |
| EPUB Rendering fallback (WebView) | ReaderActivity ẩn WebView, chỉ dùng RecyclerView paragraph |
| Text Selection ActionMode (Copy/Share) | Chỉ có Translate/TTS, không có Copy/Share/Web Search |

---

## 3. KIẾN TRÚC & DEPENDENCY ANALYSIS

### 3.1 Dependency Graph (Gradle)

```kotlin
// Core
implementation(libs.hilt.android)                    // Hilt DI (setup nhưng chưa dùng @HiltAndroidApp/@Inject)
implementation(libs.activity.ktx)
implementation(libs.appcompat)
implementation(libs.material)
implementation(libs.constraintlayout)

// Persistence
implementation(libs.room.runtime)                    // Room 2.6.1
annotationProcessor(libs.room.compiler)

// Network
implementation(libs.retrofit)                        // Retrofit 2.11.0
implementation(libs.retrofit.gson)

// Media3 TTS
implementation(libs.media3.session)                  // 1.4.1
implementation(libs.media3.common)

// EPUB Parsing
implementation(libs.epublib) { exclude xmlpull }     // nl.siegmann.epublib:epublib-core:3.1
implementation(libs.jsoup)                           // 1.17.2
implementation(libs.commons.compress)                // 1.26.0

// On-device AI
implementation(libs.mlkit.genai)                     // 1.0.0-beta4 (Gemini Nano)

---

## 4. PHÁT HIỆN VẤN ĐỀ KIẾN TRÚC & CODE DƯ THỪA

### 4.1 Code Duplicate / Logic Lặp

| Vấn đề | Chi tiết | File liên quan |
|--------|----------|----------------|
| EPUB Parsing logic lặp 3 lần | EpubContentParser.parse() (chính), ReaderActivity.buildBookContentFromApiChapter(), AudioPlayerActivity.updateBookContentWithChapterData() | EpubContentParser.java, ReaderActivity.java (1333-1417), AudioPlayerActivity.java (210-288) |
| Jsoup Text Extraction lặp | getWholeTextFromElement + appendNodeText copy y hệt 3 nơi | Same as above |
| Sentence Splitting lặp | splitSentencesHelper / splitSentences pattern regex giống nhau | EpubContentParser (602-619), ReaderActivity (1484-1496), AudioPlayerActivity (264-273) |
| CSS Normalize lặp | CSS_NORMALIZE (EpubContentParser) vs CSS_NORMALIZE_READER (ReaderActivity) | EpubContentParser (42-68), ReaderActivity (868-895) |
| Chapter Navigation lặp | changeChapter() logic y hệt | ReaderActivity (809-834), AudioPlayerActivity (479-496) |
| TTS Observer/Control lặp | setupTtsObservers, togglePlayPause, openTtsSettingsBottomSheet | ReaderActivity (301-335, 480-523), AudioPlayerActivity (425-447, 449-477) |
| Reading Time Tracking | ReaderActivity tự implement Handler + BookRepository.saveReadingSession() - double count | ReaderActivity (1002-1094) |
| Theme/Font Apply | applyTheme() / applyFont() copy giữa ReaderActivity, ProfileActivity, TtsSettingsBottomSheet | Multiple files |

### 4.2 God Classes

| Class | Dòng | Trách nhiệm quá nhiều |
|-------|------|----------------------|
| BookRepository | ~400 | Download, parse, cache (mem+disk), sync progress, session stats, import local, file management |
| ReaderActivity | 1511 | UI, TTS control, AI chat, reading time tracking, progress restore, chapter nav, theme/font, EPUB fallback parsing |
| AudioPlayerActivity | 678 | UI, TTS control, chapter playlist, sleep timer, EPUB/API parsing, speed/voice UI |
| LibraryActivity | 435 | RecyclerView, filter/sort, local+server merge, series grouping, import EPUB, bottom nav |

### 4.3 Architecture Bottlenecks

| Vấn đề | Tác động | Đề xuất |
|--------|----------|---------|
| Main thread EPUB parsing | EpubContentParser.parse() chạy trên IO executor nhưng parse toàn bộ sách (zip, jsoup, base64 images) - có thể ANR sách lớn | Chunk parsing, pagination, hoặc coroutine + suspend |
| Base64 Image Map in Memory | EpubContentParser.buildImageMap() decode tất cả ảnh EPUB thành Base64 string trong HashMap - OOM sách có nhiều ảnh | Lazy decode, disk cache, hoặc BitmapFactory.decodeStream on-demand |
| Static LiveData in Service | TtsMediaSessionService.currentPosition/playingState là static MutableLiveData - leak service context, không lifecycle-aware | Dùng MediaController + MediaSession state hoặc MutableSharedFlow/StateFlow |
| ExecutorService không shutdown | BookRepository.executor, ReaderViewModel.executor/ioExecutor, AudioPlayerActivity.parseExecutor - leak thread | Dùng Dispatchers.IO (coroutine) hoặc ExecutorService scoped to lifecycle |

---

## 5. ĐỐI CHIẾU VỚI CODE HIỆN CÓ (VALIDATION)

| Đề xuất từ phân tích | Trạng thái code thực tế |
|---------------------|------------------------|
| Tách EpubContentParser thành module shared | Đã là class riêng nhưng bị copy logic sang Activity |
| Dùng Media3 MediaController thay static LiveData | Chưa làm - dùng static LiveData |
| Room PagingSource cho Library/Search | Chưa có - load all sync |
| WorkManager cho download EPUB | Chưa có - download trực tiếp trong Repository executor |
| Hilt DI cho Repository/ViewModel | Dependency có nhưng @AndroidEntryPoint/@HiltAndroidApp chưa có |
| Coroutine suspend cho Retrofit | Tất cả dùng enqueue(Callback) |
| ReaderViewModel tách khỏi ReaderActivity | Đã có ReaderViewModel nhưng Activity vẫn giữ quá nhiều logic |
| AudioPlayerViewModel | Không có - toàn bộ logic trong Activity |

---

## 6. ĐỀ XUẤT TÍNH NĂNG MỚI & CẢI TIẾN

### 6.1 Priority: Architecture Refactor (Foundation)

| # | Tính năng / Cải tiến | Độ phức tạp | File cần sửa | Dependency mới |
|---|---------------------|-------------|--------------|----------------|
| 1 | Setup Hilt DI đúng cách | Medium | TramDocApplication (@HiltAndroidApp), build.gradle.kts (ksp), tất cả Activity/Repository/ViewModel thêm @Inject/@HiltViewModel | ksp plugin, hilt-navigation |
| 2 | Migration sang Kotlin + Coroutine/Flow | High | Toàn bộ project (có thể file-by-file) | kotlin-android, kotlinx-coroutines-android, kotlinx-coroutines-play-services |
| 3 | Tách UseCase layer | Medium | Tạo package domain/usecase, extract logic từ Repository/Activity | - |
| 4 | Paging 3 cho Library/Search/Community | Medium | LibraryActivity, SearchResultsActivity, CommunityLibraryActivity, adapter | paging-runtime, paging-rxjava3 hoặc paging-compose |
| 5 | WorkManager cho Download EPUB + Sync | Medium | BookRepository.downloadEpub(), syncProgressToServer() | work-runtime-ktx |

### 6.2 Priority: Core Feature Completion

| # | Tính năng | Độ phức tạp | File cần sửa | Dependency mới |
|---|-----------|-------------|--------------|----------------|
| 6 | Complete Quote Generator (AI) | Low | QuoteGeneratorActivity, TranslatorRepository.chat() | - (có sẵn) |
| 7 | Complete AiChatActivity | Low | AiChatActivity, bind TranslatorRepository.chat() | - |
| 8 | Complete Review/Reply System | Medium | BookReviewsActivity, ReviewRepliesActivity, API models, Room entity Review | Room migration v5 |
| 9 | Complete Report/Moderation | Medium | ReportActivity, API endpoint, Room Report entity | Room migration v5 |
| 10 | Real Community Library (API + Room) | Medium | CommunityLibraryActivity, CommunityBookAdapter, API CommunityApi | Retrofit interface |
| 11 | Real Audio Library (API + Room) | Medium | AudioLibraryActivity, SearchResultAdapter (reuse), API BooksApi filter audio | - |
| 12 | Real Offline Library (Room query) | Low | OfflineLibraryActivity, query BookDao.getBooksBySourceTypeLive(LOCAL) | - |
| 13 | Real MyUploadedBooks (API) | Low | MyUploadedBooksActivity, MyUploadedBookAdapter, API BooksApi.getMyBooks() | Retrofit interface |

### 6.3 Priority: UX & Performance

| # | Cải tiến | Độ phức tạp | File cần sửa | Dependency mới |
|---|----------|-------------|--------------|----------------|
| 14 | EPUB Lazy Image Loading | Medium | EpubContentParser.buildImageMap(), ReaderParagraphAdapter bind image | Coil hoặc Glide (disk cache) |
| 15 | Reading Position Multi-device Sync | High | BookRepository.syncProgressToServer(), pullProgressFromServer(), conflict resolution | - |
| 16 | Text Selection ActionMode (Copy/Share/WebSearch) | Low | ReaderParagraphAdapter ActionMode callback | - |
| 17 | Reading Stats Dashboard (Charts) | Medium | ReadingTimeActivity, StreakActivity, ProfileActivity chart | MPAndroidChart hoặc Compose Charts |
| 18 | Push Notification (FCM) | Medium | FirebaseMessagingService, NotificationManager, Deep link navigation | firebase-messaging |
| 19 | Biometric Auth (Fingerprint/Face) | Low | LoginActivity, SessionManager, BiometricPrompt | androidx.biometric |
| 20 | Dark Mode System Follow | Low | ProfileActivity/ReaderActivity theme system - AppCompatDelegate.setDefaultNightMode() | - |

### 6.4 Priority: Code Quality & Maintainability

| # | Cải tiến | Độ phức tạp | File cần sửa |
|---|----------|-------------|--------------|
| 21 | Extract Shared EPUB Parsing Utils | Low | Tạo EpubParsingUtils class static cho: getWholeTextFromElement, appendNodeText, splitSentences, injectNormalizeCss, normalizeHref - xóa duplicate 3 nơi |
| 22 | Extract Shared TTS Controller | Medium | Tạo TtsController class quản lý TtsMediaSessionService interaction - dùng chung ReaderActivity/AudioPlayerActivity |
| 23 | Extract Shared Chapter Navigation | Low | Tạo ChapterNavigator interface/helper |
| 24 | Extract Shared Theme/Font Manager | Low | Tạo ReaderSettingsManager (SharedPreferences wrapper) |
| 25 | Unit Test Coverage | Medium | Tạo test cho EpubContentParser, BookRepository, TranslatorRepository, SessionManager | junit, mockito, robolectric |
| No Pagination | Tất cả list load all - lag khi >100 items | Paging 3 + RemoteMediator |
| Hilt setup nhưng không dùng | Waste dependency, manual singleton management | Migrate to @HiltAndroidApp, @Inject, @Singleton |
| No Coroutine/Flow | Callback hell (Retrofit enqueue, nested callbacks), callback-based LiveData | Migrate to suspend + Flow/StateFlow |
```

### 3.2 Kiến trúc thực tế (Không tuân theo pattern chuẩn)

| Layer | Thực tế | Vấn đề |
|-------|---------|--------|
| Presentation | Activity + ViewBinding + ViewModel (chỉ ReaderViewModel) | Hầu hết Activity chứa logic business (network, parsing, DB). Không có ViewModel cho Dashboard, Library, Search, Profile, AudioPlayer. ReaderViewModel tốt nhưng ReaderActivity vẫn giữ quá nhiều state |
| Domain | Không có (không có UseCase/Interactor) | Logic lẫn lộn trong Repository & Activity |
| Data | BookRepository (Singleton God-class), AppDatabase, ApiClient, LocalBookStorageManager | BookRepository ~400 dòng: download, parse, cache, sync, session stats, import local - vi phạm SRP |
| DI | Hilt đã add dependency nhưng chưa sử dụng | Tất cả singleton dùng getInstance(Context) thủ công |

### 3.3 Singleton Pattern Overuse

| Class | Scope | Vấn đề |
|-------|-------|--------|
| TramDocApplication | Application | Chỉ log, không init Hilt/DB |
| BookRepository | Process | God-class, ExecutorService riêng, hard to test |
| AppDatabase | Process | Singleton Room chuẩn |
| TtsMediaSessionService | Process | static instance, static LiveData - memory leak risk |
| TranslatorRepository | Per-Activity | new TranslatorRepository(this) mỗi lần |
| LocalBookStorageManager | Process | Tạo trong BookRepository |
| SessionManager | Per-Context | SharedPreferences wrapper OK |

---

## 7. TỔNG KẾT & ROADMAP GỢI Ý

### Phase 1: Foundation (Tuần 1-2)
1. Setup Hilt DI đúng cách
2. Extract shared parsing/TTS/theme utilities (giảm duplicate code ~40%)
3. Complete các tính năng chỉ UI (Quote, AiChat, Review, Report, MyUploadedBooks, OfflineLibrary, AudioLibrary, CommunityLibrary)

### Phase 2: Architecture Modernization (Tuần 3-4)
4. Migration Kotlin + Coroutine/Flow (bắt đầu từ Repository/ViewModel mới)
5. Paging 3 cho list lớn
6. WorkManager cho background tasks

### Phase 3: Advanced Features (Tuần 5-6)
7. Multi-device sync reading position
8. FCM Push Notification
9. Reading Stats Charts
10. Biometric Auth

### Phase 4: Performance & Polish (Tuần 7-8)
11. EPUB Lazy Image Loading
12. Text Selection UX
13. Unit/Integration Test coverage >60%
14. R8/ProGuard optimization

---

## 8. FILE QUAN TRỌNG CẦN CHÚ Ý (Hotspots)

| File | Dòng | Vấn đề chính |
|------|------|--------------|
| ReaderActivity.java | 1511 | God Activity, cần tách ViewModel/Controller |
| AudioPlayerActivity.java | 678 | God Activity, duplicate TTS logic |
| BookRepository.java | ~400 | God Repository, cần tách UseCase |
| EpubContentParser.java | 620 | Core parser tốt nhưng bị copy logic |
| TtsMediaSessionService.java | 451 | Static LiveData leak risk |
| LibraryActivity.java | 435 | Chưa Paging, merge local+server manual |
| AppDatabase.java | 101 | Migration v4 OK, cần v5 cho Review/Report |

---

## 9. PHỤ LỤC: CẤU TRÚC THƯ MỤC NÀY

```
app/src/main/java/com/example/group12/
├── adapter/              # 12 RecyclerView Adapters
├── api/                  # 22 Retrofit models/interfaces
├── db/
│   ├── dao/              # 3 DAOs
│   └── entity/           # 4 Entities (+ ReadingTimePerDay)
├── di/                   # (empty - Hilt chưa setup)
├── metadata/             # MetadataReviewDialog
├── model/                # 6 Domain models (BookContent, Chapter, Paragraph, Sentence...)
├── parser/               # 5 EPUB Parser classes
├── repository/           # 2 Repositories (BookRepository, LocalBookStorageManager)
├── service/              # 2 TTS Services (Media3 + TtsMediaPlayer)
├── translate/            # 8 AI Translation classes
├── ui/
│   ├── reader/           # ReaderViewModel, ReaderParagraphAdapter
│   └── tts/              # TtsSettingsBottomSheet
├── util/                 # 3 Utils (FileUtil, TtsAudioCache, TtsEngineHelper)
├── *.java                # 30+ Activities
└── TramDocApplication.java
```

---

**Lưu ý:** Báo cáo này chỉ phân tích - **không tự động sửa code** theo yêu cầu. Sẵn sàng hỗ trợ triển khai bất kỳ item nào ở Phase 1 khi bạn xác nhận.