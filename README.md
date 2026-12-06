# 📚 Đọc Sách (GROUP 12) — Ứng Dụng Đọc Sách EPUB & Sách Nói Thông Minh

Ứng dụng đọc sách Android viết hoàn toàn bằng **Java**, **XML** và **Material Design 3** (`minSdk 26`, `compileSdk 37`, `targetSdk 37`), hỗ trợ đọc sách **EPUB** ngoại tuyến & trực tuyến, nghe sách nói (**TTS Media3** & **ExoPlayer Audiobook**), dịch thuật đa tầng (**OpenRouter AI** + **Google Translate**), duyệt kho sách **OPDS**, quản lý tủ sách cá nhân và đồng bộ lịch sử/tiến độ đọc với máy chủ.

---

## ✨ Tính Năng Nổi Bật

- **📖 Trình đọc EPUB chuyên sâu**:
  - Giải mã file EPUB (`EpubContentParser`, `EpubArchiveReader`, `HtmlParagraphNormalizer`), tự động nhận diện bảng mã (`juniversalchardet`), tách chương, đoạn văn, câu, ảnh nội tuyến và liên kết nội bộ (`EpubLinkResolver`).
  - Hỗ trợ 2 chế độ đọc: **cuộn dọc** (`RecyclerView` với `ReaderParagraphAdapter`) và **lật trang ngang** (`ViewPager2` với `ReaderPageAdapter` & `TextPaginator`).
  - Tùy chỉnh đầy đủ giao diện đọc (`ReaderStyleConfig`: Light, Dark, Sepia, Cream, Midnight, System), font chữ hệ thống hoặc nhập font `.ttf/.otf` riêng (`CustomFontEntity`), cỡ chữ, giãn dòng, lề trang, căn lề, chế độ khóa xoay/toàn màn hình.
  - Ghi chú & điều hướng thông minh: Đánh dấu trang (**Bookmark**), tô sáng kèm ghi chú (**Highlight**), tìm kiếm nội dung toàn sách (`BookSearchBottomSheet`), mục lục phân cấp (`TocAndAnnotationsBottomSheet`).
- **🎧 Sách nói (TTS & Audiobook Media3)**:
  - **Đọc thành tiếng (TTS)** trực tiếp từ nội dung EPUB thông qua `TtsMediaSessionService` & `TtsMediaPlayer` chạy nền (`foregroundServiceType="mediaPlayback"`), đồng bộ tô sáng từng câu đang đọc, tùy chỉnh tốc độ/cao độ giọng đọc, từ điển sửa phát âm (`TtsPronunciationStore`) và hẹn giờ tắt.
  - **Phát file Audio thật** (`.mp3`, `.m4a`, `.m4b`, `.ogg`) thông qua `AudiobookPlaybackService` (Media3 ExoPlayer), hỗ trợ tua nhanh/lùi, lưu vị trí nghe và thời lượng phiên nghe vào Room.
  - Thanh **Mini Audio Bar toàn cục** (`GlobalAudioMiniBarHelper`) hiển thị đồng bộ trên màn hình Trang chủ và Tủ sách.
- **🤖 Dịch Thuật & Trợ Lý AI**:
  - Chuỗi dịch 2 lớp (`TranslatorRepository`): ưu tiên **OpenRouter** (`ExternalGeminiEngine` dùng model `nvidia/nemotron-3-ultra-550b-a55b:free` khi có API Key) và tự động fallback sang **Google Translate** (`GoogleTranslateEngine`).
  - **Dịch đè theo chương** (`ChapterOverlayTranslator`): dịch song song theo lô, hỗ trợ dừng/tiếp tục và lưu cache vào Room (`TranslatedParagraphEntity`) để đọc lại ngoại tuyến.
  - **Từ điển AI & Hỏi đáp trong trình đọc**: tra nghĩa, từ loại, ví dụ, phát âm (`AiDictionaryActivity`) và chat hỏi đáp nội dung sách ngay trong `ReaderActivity`.
- **📂 Thư Viện, OPDS, Tìm Kiếm & Thống Kê**:
  - Quản lý tủ sách từ server, sách tự tải lên và sách nhập từ thiết bị (`LocalBookStorageManager` kiểm tra trùng lặp bằng mã băm **SHA-256**).
  - Duyệt danh mục **OPDS 1.x / 2.0** (`OpdsBrowserActivity`, `OpdsParser`) từ các kho công cộng (Standard Ebooks, Project Gutenberg, Feedbooks) hoặc URL tùy chỉnh.
  - Làm giàu metadata & ảnh bìa sách trực tuyến (`MetadataSearchCoordinator` kết hợp Open Library, Google Books, AniList).
  - Tìm kiếm sách nhanh theo tiêu đề/tác giả, lưu lịch sử tìm kiếm (`SearchHistoryStore`), lọc nâng cao theo thể loại/trạng thái/sắp xếp.
  - Theo dõi **Lịch sử đọc** (`ReadingHistoryActivity` hợp nhất dữ liệu Room và API `/reading-history`), **Thời gian đọc theo ngày** (`ReadingTimeActivity`) và đồng bộ tiến độ đọc không chặn UI (`BookRepository`).
- **🔐 Tài Khoản & Đa Ngôn Ngữ**:
  - Đăng nhập bằng email/mật khẩu qua `AuthApi`, lưu phiên đăng nhập qua `SessionManager`.
  - Chuyển đổi giao diện Sáng/Tối và ngôn ngữ **Tiếng Việt / Tiếng Anh** (`LanguageManager`).

---

## 🛠️ Công Nghệ & Thư Viện (`gradle/libs.versions.toml`)

| Thành phần | Phiên bản / Thư viện | Mục đích |
|---|---|---|
| Build System | AGP `9.5.3`, Java `11`, `minSdk 26`, `compileSdk 37` | ViewBinding, cấu hình cảnh báo `-Xlint` |
| UI & Material | `appcompat:1.8.0`, `material:1.14.0`, `constraintlayout:2.2.2`, `viewpager2:1.1.0`, `activity-ktx:1.13.0` | Material Design 3, DynamicColors, Edge-to-Edge |
| Persistence | `androidx.room` (`2.6.1`) | Lưu tiến độ, phiên đọc, sách offline, bookmark, highlight, font, audiobook, bản dịch cache |
| Network & JSON | `retrofit:2.11.0`, `converter-gson:2.11.0`, `OkHttp` | Gọi REST API, tải/stream file EPUB, gọi OpenRouter & Google Translate |
| Media & Audio | `androidx.media3` (`1.4.1`: `session`, `common`, `exoplayer`) | Dịch vụ phát TTS và Audiobook chạy nền, điều khiển MediaSession |
| EPUB & Text | `epublib-core:3.1`, `jsoup:1.17.2`, `commons-compress:1.26.0`, `juniversalchardet:2.5.0`, `commonmark:0.22.0` | Giải nén/parse EPUB, chuẩn hóa HTML, dò charset, render Markdown AI |
| Hình ảnh & DI | `glide:4.16.0`, `hilt-android:2.56.2` | Tải & downsample ảnh bìa/ảnh minh họa, cấu hình DI |
| Kiểm thử | `junit:4.13.2`, `androidx.test.ext:junit:1.3.0`, `espresso-core:3.7.0` | Unit test & Instrumentation test |

---

## 🗄️ Cơ Sở Dữ Liệu Cục Bộ (Room `AppDatabase` v7)

Database tên `group12_reader_db` với chuỗi migration đầy đủ từ v1 → v7 (`MIGRATION_1_2` đến `MIGRATION_6_7`):

| Bảng (SQLite) | Entity | DAO | Chức năng |
|---|---|---|---|
| `reading_progress` | `ReadingProgress` | `ReadingProgressDao` | Lưu vị trí chương, đoạn, câu, tốc độ/cao độ TTS, scroll offset theo `bookId` |
| `reading_sessions` | `ReadingSession` | `ReadingSessionDao` | Ghi nhận thời lượng đọc/nghe theo ngày (tối thiểu 30 giây) |
| `books` | `BookEntity` | `BookDao` | Lưu metadata sách offline/local import, đường dẫn file, `sha256Hash`, series |
| `bookmarks` | `BookmarkEntity` | `AnnotationDao` | Lưu dấu trang theo sách, chương, đoạn, trích đoạn |
| `highlights` | `HighlightEntity` | `AnnotationDao` | Lưu đoạn tô sáng (`charStart`–`charEnd`), màu sắc, ghi chú |
| `custom_fonts` | `CustomFontEntity` | `CustomFontDao` | Lưu danh sách font `.ttf`/`.otf` người dùng nhập thêm |
| `audiobooks` | `LocalAudiobookEntity` | `AudiobookDao` | Lưu metadata, URI, vị trí phát, tốc độ của file audio nội bộ |
| `translated_paragraphs` | `TranslatedParagraphEntity` | `TranslatedParagraphDao` | Cache đoạn văn đã dịch theo sách, chương, ngôn ngữ đích và mã băm nội dung |

---

## 📁 Chi Tiết Toàn Bộ Mã Nguồn Java (`app/src/main/java/com/example/group12/`)

### 1. Application & Các Màn Hình Chính (Gói gốc)

| File | Chức năng chi tiết |
|---|---|
| `TramDocApplication.java` | Lớp `Application` khởi tạo `DynamicColors`, áp dụng ngôn ngữ đã lưu (`LanguageManager`) và khởi tạo `ApiClient`. |
| `MainActivity.java` | Màn hình khởi động điều hướng sang `DashboardActivity` nếu đã đăng nhập hoặc `LoginActivity` nếu chưa đăng nhập. |
| `LoginActivity.java` | Màn hình đăng nhập bằng Email & Mật khẩu qua `AuthApi`, xác thực đầu vào, ẩn/hiện mật khẩu và lưu token vào `SessionManager`. |
| `SignUpActivity.java` | Màn hình đăng ký tài khoản mới, kiểm tra họ tên, email và điều khoản sử dụng. |
| `ForgotPasswordActivity.java` | Màn hình yêu cầu đặt lại mật khẩu qua email. |
| `ForgotPasswordSentActivity.java` | Màn hình xác nhận đã gửi email khôi phục mật khẩu và cho phép gửi lại. |
| `DashboardActivity.java` | Màn hình Trang chủ: lời chào người dùng, sách đang đọc gần nhất, thống kê đọc hôm nay, sách đề xuất, thanh điều hướng dưới cùng và mini audio bar. |
| `LibraryActivity.java` | Màn hình Tủ sách: hiển thị sách dạng lưới/danh sách, nhóm theo Series, lọc theo nguồn/thể loại, nhập EPUB từ máy, mở tùy chọn sách (`BottomSheet`). |
| `LibrarySettingsActivity.java` | Hộp thoại cài đặt hiển thị Tủ sách (Grid/List, hiện tiến độ, chỉ tải qua Wi-Fi). |
| `LibrarySortActivity.java` | Hộp thoại chọn tiêu chí sắp xếp Tủ sách (mới nhất, cũ nhất, tên A-Z, tác giả A-Z, đọc gần đây). |
| `BookDetailActivity.java` | Chi tiết sách: ảnh bìa, mô tả, tác giả, danh sách chương, yêu thích, tải/đọc sách, nghe Audio và cập nhật metadata trực tuyến (`MetadataReviewDialog`). |
| `BookLoadingActivity.java` | Màn hình trung gian tải và giải mã trước nội dung EPUB/chương API vào `ReaderContentCache` kèm hiệu ứng nền bìa làm mờ trước khi mở `ReaderActivity`. |
| `ReaderActivity.java` | Trình đọc sách chính: hỗ trợ cuộn dọc/lật trang ngang, bảng cài đặt đọc, mục lục/bookmark/highlight, tìm kiếm trong sách, dịch chương overlay, tra từ AI, chat AI và đồng bộ TTS. |
| `AudioLibraryActivity.java` | Thư viện Sách nói: hợp nhất sách EPUB hỗ trợ TTS và file audio nội bộ (`.mp3`, `.m4a`, `.m4b`, `.ogg`), tìm kiếm, lọc và nhập file audio mới. |
| `AudioPlayerActivity.java` | Trình phát Sách nói toàn màn hình: điều khiển phát/tạm dừng, tua, chọn chương, xem transcript đồng bộ, hẹn giờ tắt và cài đặt giọng TTS. |
| `OfflineLibraryActivity.java` | Quản lý kho sách & audiobook đã tải ngoại tuyến, hiển thị dung lượng bộ nhớ khả dụng, lọc theo nhóm và xóa file cục bộ. |
| `UploadBookActivity.java` | Màn hình tải sách mới hoặc chỉnh sửa thông tin sách (tiêu đề, tác giả, thể loại, mô tả, chọn file EPUB). |
| `MyUploadedBooksActivity.java` | Danh sách sách người dùng đã tải lên hệ thống kèm bộ lọc trạng thái. |
| `OpdsBrowserActivity.java` | Trình duyệt danh mục sách OPDS 1.x / 2.0 (hỗ trợ Standard Ebooks, Gutenberg, Feedbooks, URL tùy chỉnh) và tải EPUB trực tiếp vào tủ sách. |
| `SearchActivity.java` | Màn hình tìm kiếm nhanh theo tất cả / tiêu đề / tác giả kèm lịch sử tìm kiếm động lưu trong `SearchHistoryStore`. |
| `SearchResultsActivity.java` | Hiển thị kết quả tìm kiếm sách và tác giả từ API kết hợp kho cục bộ. |
| `AdvancedSearchActivity.java` | Bộ lọc tìm kiếm nâng cao theo từ khóa, thể loại (API + EPUB đã khám phá), trạng thái và thứ tự sắp xếp. |
| `AdvancedSearchResultsActivity.java` | Hiển thị danh sách kết quả tìm kiếm nâng cao. |
| `ReadingHistoryActivity.java` | Màn hình Lịch sử đọc: hợp nhất tiến độ/phiên đọc cục bộ (Room) và dữ liệu `/reading-history` từ server, tự động làm giàu metadata thiếu. |
| `ReadingTimeActivity.java` | Thống kê tổng thời gian đọc theo từng ngày từ bảng `reading_sessions`. |
| `ProfileActivity.java` | Màn hình Cá nhân: thông tin tài khoản, chuyển đổi chế độ Sáng/Tối, đổi ngôn ngữ, truy cập AI Agents, Lịch sử đọc, Thống kê, OPDS, Báo cáo và Đăng xuất. |
| `AgentsActivity.java` | Cấu hình dịch vụ AI (`OpenRouter`, model cố định `nvidia/nemotron-3-ultra-550b-a55b:free`) và nhập/lưu API Key. |
| `AiDictionaryActivity.java` | Từ điển & dịch đoạn văn AI: chọn cặp ngôn ngữ, dịch nghĩa, phân tích từ vựng/ngữ pháp và phát âm bằng Android TTS. |
| `AiChatActivity.java` | Giao diện trò chuyện với trợ lý AI về nội dung sách. |
| `ReportActivity.java` | Màn hình gửi báo cáo lỗi / góp ý nội dung sách. |

### 2. Gói `adapter/` (RecyclerView Adapters & Item Models)

| File | Chức năng |
|---|---|
| `BookAdapter.java` | Adapter chính cho Tủ sách hỗ trợ chế độ Grid, List và gom nhóm Series (`BookGroup`). |
| `BookGroup.java` | Model nhóm sách/series cho chế độ hiển thị phân nhóm trong Tủ sách. |
| `OfflineBookAdapter.java` | Adapter hiển thị sách & audiobook lưu ngoại tuyến kèm kích thước file và tiến độ. |
| `AudioLibraryAdapter.java` | Adapter cho thư viện Sách nói (hỗ trợ cả card nổi bật Hero và danh sách sách TTS / Audio). |
| `AudioChapterAdapter.java` | Adapter danh sách chương trong hộp thoại playlist của `AudioPlayerActivity`. |
| `AudioTranscriptAdapter.java` | Adapter hiển thị và tô sáng câu/đoạn transcript đang phát trong trình phát Audio. |
| `SearchResultAdapter.java` | Adapter hiển thị kết quả tìm kiếm sách. |
| `SearchResultItem.java` | Model dữ liệu cho một mục kết quả tìm kiếm sách. |
| `AuthorSearchAdapter.java` | Adapter hiển thị kết quả tìm kiếm theo tên tác giả. |
| `AuthorSearchItem.java` | Model dữ liệu đại diện cho một tác giả tìm thấy. |
| `AdvancedSearchAdapter.java` | Adapter hiển thị kết quả tìm kiếm nâng cao. |
| `AdvancedSearchItem.java` | Model dữ liệu kết quả tìm kiếm nâng cao (kèm thể loại, mô tả, lượt đọc). |
| `MyUploadedBookAdapter.java` | Adapter danh sách sách người dùng đã tải lên. |
| `MyUploadedBookItem.java` | Model dữ liệu cho sách đã tải lên. |
| `ReadingHistoryAdapter.java` | Adapter hiển thị lịch sử đọc (vị trí chương/đoạn, lần đọc cuối, tổng thời gian). |
| `ReadingHistoryItem.java` | Model dữ liệu một mục lịch sử đọc đã hợp nhất. |
| `ReadingTimeAdapter.java` | Adapter thống kê thời gian đọc theo từng ngày (`ReadingTimePerDay`). |

### 3. Gói `api/` (REST Client, Endpoints & DTOs)

| File | Chức năng |
|---|---|
| `ApiClient.java` | Cấu hình Singleton `OkHttpClient` (timeout, interceptor tự động chèn header `Authorization: Bearer`) và `Retrofit` trỏ về `http://103.195.239.204/api/`. |
| `SessionManager.java` | Quản lý `SharedPreferences` lưu JWT token, thông tin người dùng (`userId`, `fullName`, `email`, `role`) và trạng thái đăng nhập. |
| `AuthApi.java` | Interface Retrofit cho endpoint đăng nhập `POST auth/login`. |
| `UsersApi.java` | Interface Retrofit cho endpoint lấy hồ sơ người dùng `GET users/{id}`. |
| `CategoriesApi.java` | Interface Retrofit cho endpoint lấy danh mục thể loại `GET categories`. |
| `BooksApi.java` | Interface Retrofit CRUD sách (`GET/POST/PUT/DELETE books`), stream tải EPUB (`GET books/{id}/download`) và API tiến độ `/users/me/progress/{bookId}`. |
| `ApiService.java` | Interface Retrofit cho chương sách (`books/{id}/chapters`), lịch sử đọc (`GET reading-history`, `POST reading-history`, `PUT reading-history/{id}`) và tìm kiếm `GET books`. |
| `Book.java` | DTO sách từ server, hỗ trợ metadata sách, series và cơ chế làm giàu từ cache EPUB cục bộ. |
| `User.java` | DTO thông tin tài khoản người dùng. |
| `Category.java` | DTO thể loại sách. |
| `LoginRequest.java` | Request body đăng nhập (`Email`, `Password`). |
| `LoginResponse.java` | Response body đăng nhập trả về token và `User`. |
| `UserResponse.java` | Response wrapper cho thông tin người dùng. |
| `BooksResponse.java` | Response wrapper danh sách `Book`. |
| `CategoriesResponse.java` | Response wrapper danh sách `Category`. |
| `CreateBookRequest.java` | Request body tạo/cập nhật thông tin sách. |
| `CreateBookResponse.java` | Response wrapper sau khi tạo/cập nhật sách. |
| `ProgressResponse.java` | Response wrapper tiến độ đọc. |
| `ReadingHistoryRequest.java` | Request body đồng bộ lịch sử đọc (`BookID`, `LastReadPosition`, `ProgressPercent`). |

### 4. Gói `db/` (Room Database, DAOs & Entities)

| File | Chức năng |
|---|---|
| `AppDatabase.java` | Lớp `RoomDatabase` version 7 cùng `MIGRATION_1_2` → `MIGRATION_6_7` và Singleton `getInstance`. |
| `db/dao/BookDao.java` | Truy vấn/cập nhật/xóa `BookEntity`, tìm trùng theo `sha256Hash`, lấy sách theo series. |
| `db/dao/ReadingProgressDao.java` | Upsert và truy vấn `ReadingProgress` dạng `LiveData` hoặc đồng bộ. |
| `db/dao/ReadingSessionDao.java` | Chèn phiên đọc mới và thống kê tổng thời gian đọc theo ngày/khoảng thời gian. |
| `db/dao/AnnotationDao.java` | Quản lý CRUD cho cả `BookmarkEntity` và `HighlightEntity`. |
| `db/dao/CustomFontDao.java` | Thêm, liệt kê và xóa `CustomFontEntity`. |
| `db/dao/AudiobookDao.java` | Quản lý danh sách `LocalAudiobookEntity`, cập nhật vị trí/tốc độ phát. |
| `db/dao/TranslatedParagraphDao.java` | Lưu và truy vấn cache đoạn văn đã dịch theo chương và ngôn ngữ đích. |
| `db/entity/BookEntity.java` | Entity bảng `books` (metadata, đường dẫn file, nguồn `SERVER`/`LOCAL`, `sha256Hash`, `seriesName`). |
| `db/entity/ReadingProgress.java` | Entity bảng `reading_progress` (vị trí chương/đoạn/câu, tốc độ/cao độ TTS, scroll offset). |
| `db/entity/ReadingSession.java` | Entity bảng `reading_sessions` (ngày, sách, số chương/đoạn, thời lượng ms). |
| `db/entity/ReadingTimePerDay.java` | POJO tổng hợp thời lượng đọc theo ngày cho truy vấn thống kê `ReadingSessionDao`. |
| `db/entity/BookmarkEntity.java` | Entity bảng `bookmarks` lưu dấu trang. |
| `db/entity/HighlightEntity.java` | Entity bảng `highlights` lưu đoạn đánh dấu và ghi chú. |
| `db/entity/CustomFontEntity.java` | Entity bảng `custom_fonts` lưu đường dẫn file font người dùng cài thêm. |
| `db/entity/LocalAudiobookEntity.java` | Entity bảng `audiobooks` lưu file sách nói nội bộ. |
| `db/entity/TranslatedParagraphEntity.java` | Entity bảng `translated_paragraphs` lưu bản dịch cache theo hash đoạn gốc. |

### 5. Gói `model/`, `parser/`, `opds/` & `metadata/`

| Gói / File | Chức năng |
|---|---|
| `model/BookContent.java` | Single Source of Truth chứa metadata, ảnh bìa, thể loại và danh sách `Chapter` cho Reader và TTS. |
| `model/Chapter.java` | Đại diện cho một chương sách gồm `chapterIndex`, `title`, cấp độ mục lục `depth` và danh sách `Paragraph`. |
| `model/Paragraph.java` | Đại diện cho đoạn văn (`body`, `heading`, `center`, `blockquote`, `image`, `divider`), danh sách câu `Sentence`, `InlineSpan` và `anchorIds`. |
| `model/Sentence.java` | Câu văn nhỏ nhất dùng cho highlight & đọc từng câu trong TTS. |
| `model/InlineSpan.java` | Định dạng nội tuyến trong đoạn văn (in đậm, nghiêng, gạch chân, liên kết, chú thích). |
| `model/ReadingHistory.java` | Model dữ liệu lịch sử đọc trả về từ server. |
| `model/ReadingHistoryResponse.java` | Response wrapper cho danh sách `ReadingHistory`. |
| `model/BookChaptersResponse.java` | Response wrapper danh sách chương từ API văn bản. |
| `model/ChapterContentResponse.java` | Response wrapper nội dung một chương từ API văn bản. |
| `parser/EpubContentParser.java` | Bộ phân tích EPUB chính: giải mã OPF/spine/TOC, trích xuất metadata, ảnh bìa và dựng `BookContent`. |
| `parser/EpubArchiveReader.java` | Đọc luồng ZIP/EPUB an toàn (`commons-compress`), dò bảng mã bằng `juniversalchardet`, giải nén tài nguyên/ảnh ra thư mục cache. |
| `parser/HtmlParagraphNormalizer.java` | Dùng Jsoup chuẩn hóa cây HTML chương thành danh sách `Paragraph`, tách câu và giữ định dạng `InlineSpan`. |
| `parser/EpubSectionClassifier.java` | Phân loại loại mục trong EPUB (bìa, mục lục, lời mở đầu, chính văn, phụ lục). |
| `parser/EpubLinkResolver.java` | Phân giải liên kết nội bộ/anchor giữa các chương trong EPUB. |
| `parser/EpubMetadata.java` | Cấu trúc lưu metadata trích xuất trực tiếp từ file EPUB (tiêu đề, tác giả, mô tả, thể loại, đường dẫn ảnh bìa). |
| `parser/EpubNavigation.java` | Cấu trúc mục lục chuẩn hóa từ NCX / NAV của EPUB. |
| `parser/ApiChapterParser.java` | Chuyển đổi nội dung chương tải từ API JSON thành đối tượng `Chapter` và `Paragraph`. |
| `opds/OpdsFeed.java` | Mô hình nguồn cấp OPDS (tiêu đề feed, liên kết phân trang, danh sách mục sách/danh mục). |
| `opds/OpdsParser.java` | Bộ phân tích cú pháp XML Atom (OPDS 1.x) và JSON (OPDS 2.0) hỗ trợ tìm liên kết tải EPUB & ảnh bìa. |
| `metadata/BookMetadataProvider.java` | Interface trừu tượng cho các nhà cung cấp tìm kiếm metadata sách. |
| `metadata/BookMetadataCandidate.java` | Kết quả ứng viên metadata sách (tiêu đề, tác giả, mô tả, thể loại, ảnh bìa, nguồn). |
| `metadata/MetadataSearchCoordinator.java` | Điều phối truy vấn song song nhiều nguồn metadata và gộp kết quả. |
| `metadata/OpenLibraryProvider.java` | Tìm kiếm metadata sách qua Open Library API. |
| `metadata/GoogleBooksProvider.java` | Tìm kiếm metadata sách qua Google Books API. |
| `metadata/AniListProvider.java` | Tìm kiếm metadata light novel / sách qua AniList GraphQL API. |
| `metadata/MetadataReviewDialog.java` | Hộp thoại cho phép người dùng xem trước và chọn áp dụng metadata tìm được. |

### 6. Gói `repository/`, `service/`, `translate/`, `ui/` & `util/`

| Gói / File | Chức năng |
|---|---|
| `repository/BookRepository.java` | Repository trung tâm (Room + Retrofit + File): lưu tiến độ non-blocking vào Room, **coalesce & serialize đồng bộ lịch sử đọc** theo `bookId` qua `historySyncExecutor` kèm `historyIdCache` (tránh lặp `GET reading-history`), tải/kiểm tra EPUB, prewarm nền và quản lý cache metadata. |
| `repository/LocalBookStorageManager.java` | Nhập file EPUB từ `Uri`/`File` an toàn qua file tạm, kiểm tra trùng lặp bằng SHA-256, sinh ID âm cho sách cục bộ và trích xuất metadata ban đầu. |
| `repository/FontsRepository.java` | Quản lý font đọc tích hợp sẵn và nhập/xóa font `.ttf`/`.otf` của người dùng qua Room. |
| `service/TtsMediaSessionService.java` | Foreground Service `MediaSessionService` đọc nội dung EPUB bằng TTS, điều phối audio focus, notification, đồng bộ câu đang đọc và tự lưu tiến độ/phiên nghe. |
| `service/TtsMediaPlayer.java` | Wrapper `Player` của Media3 cho phép MediaSession điều khiển TTS như một trình phát media chuẩn. |
| `service/AudiobookPlaybackService.java` | Foreground Service Media3 `ExoPlayer` phát file audiobook thật, hỗ trợ smart rewind, tua, thay đổi tốc độ, sleep timer và lưu vị trí phát. |
| `translate/TranslatorEngine.java` | Interface cơ bản cho bộ máy dịch thuật văn bản. |
| `translate/GenerativeEngine.java` | Interface mở rộng từ `TranslatorEngine` cho AI sinh văn bản / hỏi đáp / phân tích ngữ cảnh. |
| `translate/ExternalGeminiEngine.java` | Engine AI cố định gọi OpenRouter API (`nvidia/nemotron-3-ultra-550b-a55b:free`), hỗ trợ dịch đơn, dịch hàng loạt JSON (`translateBatch`) và hỏi đáp. |
| `translate/GoogleTranslateEngine.java` | Engine dịch fallback qua endpoint Google Translate không cần API Key. |
| `translate/TranslatorRepository.java` | Điều phối chuỗi fallback dịch & phân tích AI (OpenRouter → Google Translate) cùng câu từ chối ngoài phạm vi sách. |
| `translate/ChapterOverlayTranslator.java` | Quản lý dịch đè toàn chương theo lô, theo dõi tiến trình, lưu/đọc cache từ `TranslatedParagraphDao`. |
| `translate/AiAnalysis.java` | Model kết quả phân tích AI gồm bản dịch, giải thích ngữ cảnh và danh sách từ vựng. |
| `translate/DictionaryEntry.java` | Model một mục từ vựng (từ gốc, phiên âm, từ loại, nghĩa). |
| `ui/reader/ReaderViewModel.java` | `AndroidViewModel` quản lý tải/cache `BookContent` và quan sát/lưu `ReadingProgress`. |
| `ui/reader/ReaderContentCache.java` | Bộ đệm 2 tầng (Memory `LruCache` + Disk JSON v9) giúp mở lại sách tức thì. |
| `ui/reader/ReaderStyleConfig.java` | Lưu và áp dụng cấu hình giao diện đọc (theme màu, font, cỡ chữ, giãn dòng, căn lề, độ sáng). |
| `ui/reader/TextPaginator.java` | Thuật toán chia nội dung chương thành các trang vừa khít kích thước màn hình cho chế độ lật trang ngang. |
| `ui/reader/ReaderParagraphAdapter.java` | Adapter hiển thị các đoạn văn, hình ảnh, dấu phân cách, bản dịch overlay, highlight và câu đang đọc TTS. |
| `ui/reader/ReaderPageAdapter.java` | Adapter `ViewPager2` hiển thị từng trang đã phân trang bởi `TextPaginator`. |
| `ui/reader/ReaderSettingsBottomSheet.java` | BottomSheet 3 tab (Đọc, Giao diện, Kiểu chữ) cho phép chỉnh toàn bộ thông số trình đọc trực tiếp. |
| `ui/reader/TocAndAnnotationsBottomSheet.java` | BottomSheet hiển thị Mục lục phân cấp, danh sách Bookmark và Highlight. |
| `ui/reader/BookSearchBottomSheet.java` | BottomSheet tìm kiếm từ khóa trong toàn bộ nội dung sách và nhảy thẳng tới vị trí kết quả. |
| `ui/tts/TtsSettingsBottomSheet.java` | BottomSheet tùy chỉnh giọng đọc TTS, tốc độ, cao độ và quản lý danh sách quy tắc sửa phát âm. |
| `ui/audio/GlobalAudioMiniBarHelper.java` | Helper gắn và cập nhật thanh Mini Audio Player ở cuối màn hình Dashboard và Tủ sách. |
| `util/AppExecutors.java` | Thread pool tập trung cho I/O (`3` luồng), CPU parsing/pagination (`2–4` luồng) và Main thread. |
| `util/BaseActivity.java` | Lớp Activity cơ sở xử lý đa ngôn ngữ (`attachBaseContext`), Edge-to-Edge WindowInsets và trạng thái status bar. |
| `util/WindowInsetsHelper.java` | Bộ tiện ích áp dụng `WindowInsets` chuẩn cho header, nội dung cuộn, bottom bar và hộp thoại. |
| `util/BottomNavHelper.java` | Xử lý chuyển tab mượt mà giữa Trang chủ, Tủ sách và Cá nhân trên `BottomNavigationView`. |
| `util/LanguageManager.java` | Lưu và áp dụng ngôn ngữ ứng dụng (`vi` / `en`). |
| `util/BookCoverHelper.java` | Chuẩn hóa đường dẫn/URL ảnh bìa và tạo chữ cái đại diện/gradient mặc định khi sách chưa có bìa. |
| `util/MarkdownRenderer.java` | Chuyển đổi Markdown từ phản hồi AI sang `Spannable` hiển thị đẹp mắt trên Android `TextView`. |
| `util/SearchHistoryStore.java` | Lưu trữ và quản lý danh sách lịch sử từ khóa tìm kiếm (tối đa gần nhất) trong `SharedPreferences`. |
| `util/TtsEngineHelper.java` | Hỗ trợ khởi tạo `TextToSpeech`, lọc danh sách giọng đọc khả dụng và chọn giọng theo ngôn ngữ sách. |
| `util/TtsPronunciationStore.java` | Lưu và áp dụng các quy tắc thay thế cách phát âm tùy chỉnh cho TTS. |
| `util/AudioImportValidator.java` | Kiểm tra phần mở rộng và định dạng hợp lệ khi người dùng nhập file audiobook. |
| `util/UploadedBooksTracker.java` | Theo dõi danh sách ID các sách do người dùng tải lên cục bộ/trực tuyến. |

### 7. Unit Tests (`app/src/test/java/com/example/group12/`)

| File Test | Phạm vi kiểm thử |
|---|---|
| `ReadingHistorySyncTest.java` | Kiểm thử `BookRepository.calculateReadingHistoryRequest(...)` và tuần tự hóa JSON của `ReadingHistoryRequest`. |
| `BookSearchTest.java` | Kiểm thử lưu, sắp xếp và xóa từ khóa trong `SearchHistoryStore`. |
| `EpubContentParserTest.java` | Kiểm thử phân tích EPUB, chuẩn hóa HTML và tách chương/đoạn/câu. |
| `EpubProvidedFilesAuditTest.java` | Kiểm thử audit các file EPUB mẫu thực tế (cấu hình qua `-Depub.test.dir`). |
| `parser/EpubLinkResolverTest.java` | Kiểm thử phân giải liên kết nội bộ EPUB. |
| `parser/EpubMetadataGenreTest.java` | Kiểm thử trích xuất metadata và chuẩn hóa token thể loại. |
| `ApiChapterParserTest.java` | Kiểm thử phân tích nội dung chương JSON từ API. |
| `ChapterOverlayTranslatorTest.java` | Kiểm thử logic chia lô, hợp nhất kết quả và hàng đợi dịch đè theo chương. |
| `OpdsParserTest.java` | Kiểm thử phân tích feed OPDS 1.x Atom và OPDS 2.0 JSON. |
| `TtsPronunciationStoreTest.java` | Kiểm thử áp dụng quy tắc thay thế phát âm TTS. |
| `util/AudioImportValidatorTest.java` | Kiểm thử xác thực định dạng file audio nhập vào. |
| `util/BookCoverHelperTest.java` | Kiểm thử xử lý mô hình Glide và fallback ảnh bìa. |
| `util/LanguageManagerTest.java` | Kiểm thử chuẩn hóa mã ngôn ngữ. |
| `ExampleUnitTest.java` | Unit test mẫu cơ bản của JUnit. |

---

## 🎨 Chi Tiết Toàn Bộ Tài Nguyên XML (`app/src/main/`)

### 1. Manifest & Cấu Hình Hệ Thống
- `AndroidManifest.xml`: Khai báo quyền (`INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`), truy vấn `TTS_SERVICE`, `TramDocApplication`, toàn bộ 28 Activity (cùng cấu hình `Theme.GROUP12.Dialog` cho dialog cài đặt/sắp xếp tủ sách) và 2 Service Media3 (`TtsMediaSessionService`, `AudiobookPlaybackService`).
- `res/xml/backup_rules.xml` & `res/xml/data_extraction_rules.xml`: Quy tắc sao lưu và trích xuất dữ liệu ứng dụng trên Android 12+.

### 2. Giao Diện Màn Hình, Item, Dialog & Bottom Sheet (`res/layout/` — 64 file)

#### Giao diện Activity (28 file)
| File XML | Màn hình / Vai trò |
|---|---|
| `activity_main.xml` | Giao diện chờ điều hướng khởi động (`MainActivity`). |
| `activity_login.xml` | Form đăng nhập Email & Mật khẩu (Material TextInputLayout, quên mật khẩu, đăng ký). |
| `activity_sign_up.xml` | Form đăng ký tài khoản mới với điều khoản sử dụng. |
| `activity_forgot_password.xml` | Màn hình nhập email để khôi phục mật khẩu. |
| `activity_forgot_password_sent.xml` | Màn hình thông báo đã gửi email khôi phục mật khẩu. |
| `activity_dashboard.xml` | Trang chủ: header tối chào mừng, thẻ đang đọc gần nhất, thống kê hôm nay, lưới sách đề xuất, thanh mini audio và `BottomNavigationView`. |
| `activity_library.xml` | Màn hình Tủ sách: thanh tìm kiếm/lọc, chip nguồn sách & thể loại, `RecyclerView`, nút nhập EPUB, mini audio bar và `BottomNavigationView`. |
| `activity_library_settings.xml` | Hộp thoại cài đặt Tủ sách (chọn Grid/List, switch tiến độ, switch chỉ tải Wi-Fi). |
| `activity_library_sort.xml` | Hộp thoại RadioGroup chọn thứ tự sắp xếp Tủ sách. |
| `activity_book_detail.xml` | Chi tiết sách: ảnh bìa, nút đọc ngay/nghe audio/yêu thích, mô tả, metadata, nút tìm metadata và danh sách chương. |
| `activity_book_loading.xml` | Màn hình chờ tải & parse sách với nền ảnh bìa mờ và thanh tiến trình. |
| `activity_reader.xml` | Màn hình đọc sách: top bar (mục lục, tìm kiếm, dịch, TTS, cài đặt), vùng nội dung `RecyclerView`/`ViewPager2`, bottom bar tiến độ chương, thanh điều khiển TTS thu gọn và panel chat AI nhúng. |
| `activity_audio_library.xml` | Thư viện Sách nói với thanh tìm kiếm, thẻ lọc (Tất cả / Audio / TTS), nút nhập file audio và danh sách sách. |
| `activity_audio_player.xml` | Trình phát Sách nói: ảnh bìa lớn, tiêu đề/chương, thanh SeekBar, cụm nút tua -15s / Play-Pause / +30s, danh sách transcript, tốc độ, hẹn giờ tắt và cài đặt TTS. |
| `activity_offline_library.xml` | Kho sách ngoại tuyến với thẻ dung lượng bộ nhớ, bộ lọc và danh sách sách đã tải. |
| `activity_upload_book.xml` | Biểu mẫu nhập thông tin sách và vùng chọn file EPUB viền nét đứt để tải lên. |
| `activity_my_uploaded_books.xml` | Danh sách sách đã tải lên với thanh lọc trạng thái và trạng thái rỗng. |
| `activity_opds_browser.xml` | Trình duyệt OPDS với ô nhập URL, nút preset kho sách công cộng và danh sách mục OPDS. |
| `activity_search.xml` | Màn hình tìm kiếm nhanh với thanh nhập từ khóa, chip loại tìm kiếm và danh sách lịch sử tìm kiếm. |
| `activity_search_results.xml` | Hiển thị danh sách kết quả tìm kiếm sách và tác giả. |
| `activity_advanced_search.xml` | Màn hình tìm kiếm nâng cao với từ khóa, danh sách chip thể loại, trạng thái và sắp xếp. |
| `activity_advanced_search_results.xml` | Hiển thị danh sách kết quả tìm kiếm nâng cao. |
| `activity_reading_history.xml` | Danh sách lịch sử các sách đã đọc cùng trạng thái trống khi chưa có dữ liệu. |
| `activity_reading_time.xml` | Danh sách thống kê thời lượng đọc theo ngày. |
| `activity_profile.xml` | Màn hình Cá nhân với thẻ hồ sơ, cài đặt giao diện/ngôn ngữ, lối tắt Lịch sử, Thống kê, Agents, OPDS, Kho ngoại tuyến, Báo cáo và Đăng xuất. |
| `activity_agents.xml` | Giao diện cấu hình nhà cung cấp AI (OpenRouter), model và trạng thái API Key. |
| `activity_ai_dictionary.xml` | Giao diện tra từ điển AI: chọn ngôn ngữ nguồn/đích, ô nhập văn bản, nút dịch/phân tích, thẻ kết quả từ vựng và nút phát âm. |
| `activity_ai_chat.xml` | Giao diện trò chuyện hỏi đáp AI toàn màn hình kèm danh sách tin nhắn và thanh nhập liệu. |
| `activity_report.xml` | Màn hình chọn loại vấn đề, nhập mô tả và gửi báo cáo lỗi sách. |

#### Item Adapters (17 file)
| File XML | Dùng cho Adapter / Thành phần |
|---|---|
| `item_book.xml` | Thẻ sách dạng lưới (Grid) trong `BookAdapter`. |
| `item_book_list.xml` | Thẻ sách dạng danh sách ngang (List) trong `BookAdapter`. |
| `item_offline_book.xml` | Mục sách/audiobook ngoại tuyến trong `OfflineBookAdapter`. |
| `item_audio_hero.xml` | Thẻ sách nói nổi bật (Hero card) đầu màn hình `AudioLibraryActivity`. |
| `item_audio_book.xml` | Mục sách nói trong `AudioLibraryAdapter`. |
| `item_audio_chapter.xml` | Mục chương trong danh sách phát `AudioChapterAdapter`. |
| `item_audio_transcript.xml` | Mục câu/đoạn transcript trong `AudioTranscriptAdapter`. |
| `item_paragraph.xml` | Mục đoạn văn/ảnh/dịch overlay trong `ReaderParagraphAdapter`. |
| `item_reader_page.xml` | Khung một trang văn bản cho `ReaderPageAdapter` (`ViewPager2`). |
| `item_search_history.xml` | Một dòng lịch sử tìm kiếm (từ khóa + nút xóa) trong `SearchActivity`. |
| `item_search_result.xml` | Mục kết quả tìm kiếm sách trong `SearchResultAdapter`. |
| `item_search_author.xml` | Mục kết quả tác giả trong `AuthorSearchAdapter`. |
| `item_advanced_search_result.xml` | Mục kết quả tìm kiếm nâng cao trong `AdvancedSearchAdapter`. |
| `item_my_uploaded_book.xml` | Mục sách đã tải lên trong `MyUploadedBookAdapter`. |
| `item_reading_history.xml` | Mục lịch sử đọc trong `ReadingHistoryAdapter`. |
| `item_reading_time.xml` | Mục thống kê thời lượng đọc một ngày trong `ReadingTimeAdapter`. |
| `item_dict_word.xml` | Mục từ vựng (từ, phiên âm, loại từ, nghĩa) trong `AiDictionaryActivity`. |
| `item_spinner_provider.xml` | Layout item hiển thị tên nhà cung cấp AI trong `Spinner` của `AgentsActivity`. |

#### Bottom Sheets, Dialogs & Included Layouts (18 file)
| File XML | Vai trò |
|---|---|
| `bottom_sheet_reader_settings.xml` | Container `TabLayout` + `ViewPager`/container chứa 3 tab cài đặt trình đọc. |
| `layout_reader_settings_reading.xml` | Tab "Đọc": chọn chế độ cuộn/lật trang, hướng dẫn thao tác, toàn màn hình, giữ sáng màn hình, dịch chương. |
| `layout_reader_settings_appearance.xml` | Tab "Giao diện": chọn bảng màu nền/chữ (Light, Dark, Sepia, Cream, Midnight), độ sáng, màu chữ/nền tùy chỉnh. |
| `layout_reader_settings_typography.xml` | Tab "Kiểu chữ": chọn font chữ, nhập font ngoài, cỡ chữ, giãn dòng, khoảng cách đoạn, lề trái/phải và căn lề văn bản. |
| `bottom_sheet_toc_annotations.xml` | BottomSheet 3 tab: Mục lục, Dấu trang (Bookmarks) và Ghi chú/Highlight. |
| `bottom_sheet_book_search.xml` | BottomSheet tìm kiếm từ khóa trong nội dung sách đang đọc. |
| `bottom_sheet_book_options.xml` | BottomSheet tùy chọn nhanh cho sách trong Tủ sách (đọc, tải/xóa offline, chi tiết, chỉnh sửa/xóa). |
| `bottom_sheet_tts_settings.xml` | BottomSheet cài đặt giọng đọc TTS, tốc độ, cao độ và quy tắc phát âm. |
| `layout_bottom_sheet_playlist.xml` | BottomSheet danh sách chương phát trong `AudioPlayerActivity`. |
| `layout_bottom_sheet_timer.xml` | BottomSheet chọn hẹn giờ tắt khi nghe Audio. |
| `layout_global_audio_mini_bar.xml` | Layout thanh Mini Audio Player gắn ở đáy màn hình Dashboard & Tủ sách. |
| `layout_reader_ai_chat.xml` | Panel chat AI nhúng trực tiếp trong `ReaderActivity`. |
| `dialog_chapters.xml` | Hộp thoại chọn nhanh danh sách chương. |
| `dialog_language.xml` | Hộp thoại chọn ngôn ngữ Tiếng Việt / Tiếng Anh. |
| `dialog_ai_api_key.xml` | Hộp thoại nhập API Key OpenRouter. |
| `dialog_sleep_timer.xml` | Hộp thoại hẹn giờ tắt TTS. |
| `dialog_text_selection.xml` | Hộp thoại tùy chọn khi bôi đen đoạn văn (Highlight, Ghi chú, Dịch, Hỏi AI, Chép). |
| `dialog_reading_settings.xml` | Layout hộp thoại cài đặt đọc sách dạng popup gọn. |

### 3. Giao Diện Màn Hình Ngang (`res/layout-land/` — 5 file)
Các biến thể tối ưu cho màn hình xoay ngang (`landscape`):
- `layout-land/activity_audio_player.xml` (chia 2 cột ảnh bìa + điều khiển / transcript)
- `layout-land/bottom_sheet_book_search.xml`
- `layout-land/bottom_sheet_toc_annotations.xml`
- `layout-land/dialog_chapters.xml`
- `layout-land/layout_reader_ai_chat.xml`

### 4. Menu, Color Selectors, Values & Drawables
- **Menu (`res/menu/`)**:
  - `bottom_nav_menu.xml`: 3 mục điều hướng chính (`navHome` Trang chủ, `navLibrary` Tủ sách, `navProfile` Cá nhân).
- **Color Selectors (`res/color/`)**:
  - `switch_thumb.xml`, `switch_track.xml`, `switch_track_teal.xml`: Trạng thái màu bật/tắt cho các nút gạt `SwitchMaterial`.
- **Values (`res/values/`, `res/values-en/`, `res/values-night/`)**:
  - `values/colors.xml` & `values-night/colors.xml`: Bảng màu Material Design 3 Light/Dark đầy đủ (`primary`, `secondary`, `tertiary`, `surfaceContainer*`, trạng thái `status_success_*`, `status_warning_*`, màu dropzone/audio backdrop).
  - `values/themes.xml` & `values-night/themes.xml`: Theme `Theme.GROUP12` (`Theme.Material3.DayNight.NoActionBar`), `Theme.GROUP12.Dialog`, ShapeAppearance và BottomSheetDialog Overlay.
  - `values/dimens.xml`: Kích thước chuẩn dùng chung.
  - `values/strings.xml` & `values-en/strings.xml`: Toàn bộ chuỗi giao diện song ngữ Việt / Anh (`app_name = "Đọc sách"`).
  - `values/ic_launcher_background.xml`: Màu nền cho Adaptive Launcher Icon.
- **Mipmap (`res/mipmap-*/`)**:
  - `mipmap-anydpi-v26/ic_launcher.xml`, `ic_launcher_round.xml` cùng các ảnh `.webp` ở mật độ `mdpi`, `hdpi`, `xhdpi`, `xxhdpi`, `xxxhdpi`.
- **Drawables (`res/drawable/` — 88 file XML)**:
  - **Adaptive Launcher Icon**: `ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`.
  - **Nền & Hình khối trang trí (`bg_*`)**: `bg_audio_player_backdrop.xml`, `bg_book_cover_gold.xml`, `bg_book_cover_midnight.xml`, `bg_book_cover_sunset.xml`, `bg_bottom_sheet_top_rounded.xml`, `bg_circle_light_purple.xml`, `bg_circle_purple_solid.xml`, `bg_dashed_border.xml`, `bg_home_indicator.xml`, `bg_reader_pill.xml`, `bg_tag_pill.xml`.
  - **Vector Icons (`ic_*`)**:
    - *Điều hướng & thao tác chung*: `ic_add`, `ic_arrow_back`, `ic_arrow_north_east`, `ic_arrow_up`, `ic_back`, `ic_check_circle`, `ic_check_small`, `ic_chevron_left`, `ic_chevron_right`, `ic_close`, `ic_copy`, `ic_edit`, `ic_filter`, `ic_grid`, `ic_home`, `ic_library`, `ic_list`, `ic_logout`, `ic_more_vert`, `ic_person`, `ic_profile`, `ic_remove`, `ic_search`, `ic_settings`, `ic_share`, `ic_sort`, `ic_tune`.
    - *Đọc sách & Trình đọc*: `ic_align_center`, `ic_align_justify`, `ic_align_left`, `ic_align_right`, `ic_autoscroll`, `ic_book`, `ic_book_open`, `ic_bookmark`, `ic_bookmark_filled`, `ic_brightness`, `ic_image_quote`, `ic_moon`, `ic_quote`, `ic_star`, `ic_star_outline`.
    - *Audio & TTS*: `ic_audio_badge`, `ic_equalizer`, `ic_forward_15`, `ic_headphones`, `ic_mic`, `ic_pause`, `ic_play`, `ic_playlist`, `ic_replay_15`, `ic_skip_next`, `ic_skip_previous`, `ic_volume_up`.
    - *Mạng, Tập tin, AI & Tài khoản*: `ic_clock`, `ic_cloud_download`, `ic_cloud_upload`, `ic_download`, `ic_email`, `ic_email_sent`, `ic_facebook`, `ic_favorite`, `ic_favorite_border`, `ic_file_doc`, `ic_flame`, `ic_google`, `ic_lock`, `ic_reply`, `ic_send_paper`, `ic_shield`, `ic_sparkles`, `ic_sprout`, `ic_steam`, `ic_storage`, `ic_support`, `ic_thumb_up`, `ic_translate`, `ic_upload_file`, `ic_verified`, `ic_wifi_off`.

---

## 🌐 Backend & API (`server/` & `ApiClient`)

- **API Server chính**: `http://103.195.239.204/api/`
  - `POST auth/login`, `GET users/{id}`, `GET categories`
  - `GET/POST/PUT/DELETE books`, `GET books/{id}/download`
  - `GET books/{id}/chapters`, `GET books/{id}/chapters/{chapterNumber}`
  - `GET reading-history`, `POST reading-history`, `PUT reading-history/{id}`
  - `GET/PUT users/me/progress/{bookId}`
- **Mã nguồn mẫu Backend (`server/`)**:
  - `server/src/index.js`: Express server mount `/api/v1/books` và `/api/v1/users/me/progress`.
  - `server/src/routes/books.js`: Danh sách sách, upload EPUB qua `multer` kèm trích xuất OPF (`adm-zip`, `xml2js`), stream tải EPUB hỗ trợ HTTP Range.
  - `server/src/routes/progress.js`: Đồng bộ tiến độ đọc theo cơ chế Last-Write-Wins.
  - `server/schema.sql`: Lược đồ PostgreSQL tham khảo cho `users`, `books`, `user_reading_progress`.
  - `server/package.json`: Khai báo dependencies Node.js (`express`, `cors`, `multer`, `pg`, `@aws-sdk/client-s3`, `adm-zip`, `xml2js`).

---

## ⚙️ Yêu Cầu Hệ Thống, Build & Kiểm Thử

- **Yêu cầu**: Android Studio (JBR đi kèm), Android SDK 37, Gradle (AGP `9.5.3`), Java `11`.
- **Thiết bị mục tiêu**: Android 8.0+ (`minSdk 26`), tương thích tối ưu Android 12+ (API 31–37).

### Lệnh Build & Test (Gradle CLI)

```powershell
# Biên dịch bản Debug APK
.\gradlew.bat :app:assembleDebug

# Chạy toàn bộ Unit Tests
.\gradlew.bat :app:testDebugUnitTest

# Biên dịch Instrumentation Tests
.\gradlew.bat :app:compileDebugAndroidTestJavaWithJavac

# Đường dẫn APK đầu ra:
# app/build/outputs/apk/debug/app-debug.apk
```

### Cấu Hình AI Trong Ứng Dụng
1. Mở **Cá nhân → AI Agents**.
2. Nhà cung cấp mặc định là **OpenRouter** (`nvidia/nemotron-3-ultra-550b-a55b:free`).
3. Nhấn thiết lập **API Key** để bật tính năng dịch/phân tích/chat AI chất lượng cao (nếu không nhập API Key, hệ thống tự động dùng **Google Translate** khi dịch văn bản).
