# Trạm đọc (GROUP 12)

Ứng dụng đọc sách thông minh trên Android: đọc EPUB, nghe TTS, tra từ & dịch AI, quản lý thư viện và theo dõi thói quen đọc.

## ✨ Tính năng chính
- **Đọc sách EPUB**: tự tải/parse EPUB, chia chương/đoạn/câu, tô đậm câu đang đọc, đổi theme (Light/Dark/Sepia/Cream/Midnight/System), đổi font (Serif/Sans/Mono/Cursive) & cỡ chữ, lưu tiến độ đọc.
- **Nghe TTS**: TextToSpeech + Media3 MediaSession (chạy nền, điều khiển từ thông báo), chọn giọng/tốc độ/engine.
- **Tra từ & Dịch AI**: pipeline 3 lớp — **Gemini Nano (on-device)** → **AI API (Gemini / OpenAI / OpenRouter)** → **Google Translate** (fallback). Chọn ngôn ngữ, từ điển động, giải thích ngữ cảnh do AI sinh.
- **Trợ lý AI trong Reader**: popup chat, mặc định tóm tắt chương đang đọc.
- **Thư viện & Cá nhân**: tìm kiếm/lọc/sắp xếp, sách đã tải lên, offline, streak & thống kê, Agents (cấu hình AI).
- **Khác**: upload sách, tạo quote, AI chat, báo cáo.

## 🛠️ Công nghệ
- **Ngôn ngữ**: Java (minSdk 26, compileSdk/targetSdk 37), XML + Material 3, ViewBinding.
- **Thư viện**: Room (DB tiến độ/phiên đọc), Retrofit + Gson (REST), Media3 Session, ML Kit GenAI Prompt API (`com.google.mlkit:genai-prompt`), Jsoup, epublib, commons-compress.
- **Build**: Gradle (AGP 9.5.3), JDK 25 (Android Studio JBR).

## 📁 Cấu trúc
```
app/src/main/java/com/example/group12/
├── *Activity.java            # Màn hình (Reader, Dashboard, Library, Profile, Agents, AiDictionary...)
├── adapter/                  # Adapter RecyclerView
├── api/                      # Retrofit (ApiClient, ApiService, BooksApi, SessionManager)
├── db/                       # Room (AppDatabase, DAO, entity)
├── model/                    # Model dữ liệu (BookContent, Chapter, Paragraph, Sentence...)
├── parser/                   # EpubContentParser (EPUB -> BookContent)
├── repository/               # BookRepository (Room + Retrofit + File)
├── service/                  # TtsMediaSessionService, TtsMediaPlayer
├── translate/                # Pipeline dịch (TranslatorEngine/Repository, Gemini/OpenAI/OpenRouter/Google)
└── ui/                       # reader/ (ViewModel, Adapter), tts/ (BottomSheet)
server/                       # Backend Node.js (package.json, schema.sql, src)
```

## ⚙️ Yêu cầu
- Android Studio (JBR 25), Android SDK 37, JDK 25.
- Thiết bị/emulator Android 8.0+ (API 26+).
- Gemini Nano on-device cần máy hỗ trợ AICore (Pixel 8+/Galaxy S24+/Android 16...). Máy không hỗ trợ sẽ tự fallback Google Translate.

## 🚀 Build & chạy
```bash
# Windows (PowerShell/CMD)
gradlew.bat assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
# Cài: adb install -r app/build/outputs/apk/debug/app-debug.apk
```
Nếu `JAVA_HOME` chưa đặt: trỏ tới JBR của Android Studio.

## 🤖 Cấu hình AI (Cá nhân → Agents)
- **Nhà cung cấp**: Google Gemini / OpenAI / OpenRouter.
- **Model**: nhập tay (vd `gemini-2.0-flash`, `gpt-4o-mini`, `openai/gpt-4o-mini`).
- **API key**: nhập key tương ứng (lưu tại `SharedPreferences("ai_settings")`).
- **Gemini Nano**: Agents tự kiểm tra & cho tải model nếu thiết bị hỗ trợ.
- Không cấu hình AI → dùng Google Translate.

## 🌐 Server/API
- Backend Node.js trong `server/` (schema.sql).
- API chính: `http://103.195.239.204/api/` (Retrofit, `ApiClient`).
- Chức năng: sách, chương, tải EPUB, tiến độ đọc, upload.

## 📝 Ghi chú
- `minSdk=26` (yêu cầu cho ML Kit GenAI).
- Cache EPUB/nội dung: `files/epubs`, `cache/book_content_cache` (có version để tự làm mới khi đổi logic parse).
- Ứng dụng dùng HTTP (cleartext) do server chưa HTTPS.