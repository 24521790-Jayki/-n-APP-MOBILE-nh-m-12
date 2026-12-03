# PROJECT PROFILE

## Mục tiêu
Ứng dụng đọc sách Android "Trạm đọc": đọc EPUB (với pipeline tái cấu trúc đầy đủ NCX/Nav, Cover, Section Classifier, Heading Reconciler), nghe TTS, tra từ/dịch AI, quản lý thư viện (hỗ trợ nhập EPUB từ thiết bị qua SAF), tra cứu metadata trực tuyến, streak/thống kê.

## Stack & phiên bản
- Java (compileOptions 11), XML + Material 3, ViewBinding.
- minSdk 26, compileSdk/targetSdk 37, AGP 9.5.3, JDK 25 (Android Studio JBR).
- Room (Database v5), Retrofit + Gson, Media3 Session, ML Kit GenAI Prompt API (genai-prompt 1.0.0-beta4), Jsoup, epublib, commons-compress, Glide, CommonMark.

## Build / Run
- Build & Test: `$env:JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug`
- APK: `app/build/outputs/apk/debug/app-debug.apk`.
- Cài: `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

## JAVA_HOME & Build
- JAVA_HOME = `C:\Program Files\Android\Android Studio\jbr` (đường dẫn ngắn: `C:\Progra~1\Android\ANDROI~1\jbr`).

## Đường dẫn quan trọng
- Package: `com.example.group12` tại `app/src/main/java/com/example/group12/`.
- Server: `server/` (Node.js). API chính: `http://103.195.239.204/api/`.
- DB Room: `group12_reader_db` (reading_progress, reading_sessions, books, bookmarks, highlights, custom_fonts — v5).

## Ràng buộc
- minSdk 26 (ML Kit GenAI). HTTP cleartext (server chưa HTTPS).
- 100% Java + XML thuần túy. Tuyệt đối không sử dụng Kotlin source code hay Jetpack Compose.
- Comment tiếng Việt trong Java/XML dùng tiếng Việt không dấu.
