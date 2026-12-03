# 📚 Trạm Đọc (GROUP 12) — Smart E-Reader & Audio App

Ứng dụng đọc sách thông minh trên nền tảng Android (Java/XML/Material 3), tích hợp đọc EPUB ngoại tuyến, nghe sách nói (TTS + Media3), tra từ điển & dịch thuật hỗ trợ AI đa tầng (Gemini Nano on-device, Google Gemini, OpenAI, OpenRouter, Google Translate), quản lý thư viện và theo dõi thói quen đọc (Streak & Thống kê).

---

## ✨ Tính Năng Chính

- **📖 Đọc Sách EPUB Nâng Cao**: 
  - Tự động tải và phân tích file EPUB (`EpubContentParser`), chia chương, đoạn và câu chi tiết.
  - Tô đậm câu đang đọc (TTS Sync), hỗ trợ đa dạng giao diện (Light, Dark, Sepia, Cream, Midnight, System), tùy chỉnh font chữ (Serif, Sans, Mono, Cursive), cỡ chữ, và lưu tự động tiến độ đọc.
- **🎧 Sách Nói & Text-To-Speech (TTS)**:
  - Tích hợp Android Media3 `MediaSession` & `TtsMediaSessionService` chạy nền, điều khiển trực tiếp từ Notification.
  - Tùy chỉnh giọng đọc, tốc độ, bộ lọc cache âm thanh (`TtsAudioCache`).
- **🤖 Pipeline Dịch Thuật & Trợ Lý AI 3 Lớp**:
  - **Lớp 1 (On-device)**: Gemini Nano (ML Kit GenAI Prompt API) không cần Internet.
  - **Lớp 2 (Cloud AI)**: Google Gemini, OpenAI, OpenRouter (hỗ trợ tùy chỉnh model và API Key linh hoạt qua màn hình Cá nhân → Agents).
  - **Lớp 3 (Fallback)**: Google Translate API (hoạt động ngầm khi không có mạng hoặc chưa cấu hình AI).
  - Hỗ trợ phân tích ngữ cảnh, tra từ vựng trực tiếp trong sách và trợ lý chat tóm tắt nội dung chương sách.
- **📂 Quản Lý Thư Viện & Cá Nhân**:
  - Tủ sách cá nhân, tìm kiếm nâng cao, lọc và sắp xếp sách theo nhiều tiêu chuẩn.
  - Theo dõi thói quen đọc sách (Reading Streak & Thống kê thời gian đọc theo ngày/tuần).
  - Tải lên sách EPUB, trích xuất Quote, AI Dictionary, Báo cáo tiến độ.

---

## 🛠️ Kiến Trúc & Cải Tiến SOLID (Mới Cập Nhật)

Dự án vừa được kiểm toán và tái cấu trúc toàn diện theo các nguyên tắc **SOLID**:
- **[S] Single Responsibility Principle**: Tách bạch rõ ràng các tầng UI (Activities), Domain/State (ViewModels), Data Access (Repositories/DAO), Network (Retrofit APIs), và Parsing/Storage.
- **[O] Open/Closed Principle & [D] Dependency Inversion Principle**: 
  - Tách các engine dịch thuật thành `TranslatorEngine` (thuần dịch) và `GenerativeEngine` (hỗ trợ AI/phân tích).
  - Các coordinator (`MetadataSearchCoordinator`, `TranslatorRepository`) hỗ trợ Constructor Injection (Dependency Injection) cho phép mở rộng linh hoạt các engine mới mà không cần sửa code cũ.
- **[L] Liskov Substitution Principle & [I] Interface Segregation Principle**: 
  - Loại bỏ hoàn toàn các phương thức ném ngoại lệ giả định (`UnsupportedOperationException`) ở các interface cơ sở, đảm bảo tính thay thế hoàn hảo của các implementor.

---

## 📁 Cấu Trúc Mã Nguồn

```
app/src/main/java/com/example/group12/
├── *Activity.java            # Các màn hình chính (Reader, Dashboard, Library, Profile, Agents, AiDictionary...)
├── adapter/                  # RecyclerView Adapters cho danh sách sách, tìm kiếm, thời gian đọc
├── api/                      # Retrofit REST Clients & Interfaces (ApiClient, BooksApi, SessionManager)
├── db/                       # Room Database (AppDatabase, DAOs, Entities cho tiến độ & phiên đọc)
├── di/                       # Module cấu hình Dependency Injection
├── metadata/                 # Bộ điều phối và các Provider tìm kiếm metadata sách trực tuyến
├── model/                    # Data models (BookContent, Chapter, Paragraph, Sentence, AiAnalysis...)
├── parser/                   # EpubContentParser (Giải mã EPUB & phân loại section)
├── repository/               # BookRepository & LocalBookStorageManager (Room + Retrofit + File storage)
├── service/                  # TtsMediaSessionService & TtsMediaPlayer (Media3 Audio playback)
├── translate/                # Pipeline dịch thuật đa tầng (GeminiNano, ExternalGemini, GoogleTranslate, Repository)
└── ui/                       # reader/ (ReaderViewModel), tts/ (TtsSettingsBottomSheet)
server/                       # Backend Node.js (package.json, schema.sql, src)
```

---

## ⚙️ Yêu Cầu Hệ Thống & Cài Đặt

- **Môi trường**: Android Studio (JBR 25), Android SDK 37, JDK 25, Gradle (AGP 9.5.3).
- **Thiết bị**: Android 8.0+ (API 26+). Gemini Nano yêu cầu thiết bị phần cứng hỗ trợ AICore (Pixel 8+, Galaxy S24+, Android 16...).

### Build & Chạy Ứng Dụng (Gradle CLI)
```bash
# Windows (PowerShell / CMD)
gradlew.bat assembleDebug

# File APK đầu ra:
# app/build/outputs/apk/debug/app-debug.apk

# Cài đặt lên thiết bị / Emulator:
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## 🤖 Hướng Dẫn Cấu Hình AI
Vào mục **Cá nhân → Agents** trong ứng dụng:
1. **Nhà cung cấp**: Chọn Google Gemini, OpenAI hoặc OpenRouter.
2. **Model**: Nhập tên model (ví dụ: `gemini-2.0-flash`, `gpt-4o-mini`).
3. **API Key**: Nhập khóa API tương ứng (được lưu an toàn trong `SharedPreferences`).
4. Nếu thiết bị hỗ trợ Gemini Nano, ứng dụng sẽ tự động gợi ý tải model on-device. Nếu không cấu hình, hệ thống sẽ sử dụng **Google Translate** làm cơ chế mặc định.

---

## 🌐 Server & API
- Backend Node.js nằm trong thư mục `server/`.
- Endpoint API chính: `http103.195.239.204/api/` (Retrofit).
- Hỗ trợ đồng bộ hóa sách, tải file EPUB, ghi nhận tiến độ đọc và upload sách trực tuyến.
