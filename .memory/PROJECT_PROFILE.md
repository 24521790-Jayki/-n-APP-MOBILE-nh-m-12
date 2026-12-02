# PROJECT_PROFILE

## Mục tiêu
Ứng dụng đọc sách Android "Trạm đọc": đọc EPUB, nghe TTS, tra từ/dịch AI, quản lý thư viện, streak/thống kê.

## Stack & phiên bản
- Java (compileOptions 11), XML + Material 3, ViewBinding.
- minSdk 26, compileSdk/targetSdk 37, AGP 9.5.3, JDK 25 (Android Studio JBR).
- Room, Retrofit + Gson, Media3 Session, ML Kit GenAI Prompt API (genai-prompt 1.0.0-beta4), Jsoup, epublib, commons-compress.

## Build / Run
- Build: `gradlew.bat assembleDebug` (JAVA_HOME = Android Studio JBR).
- APK: `app/build/outputs/apk/debug/app-debug.apk`.
- Cài: `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

## JAVA_HOME & Build (ĐÃ KIỂM CHỨNG — tránh lỗi)
- JAVA_HOME = `C:\Program Files\Android\Android Studio\jbr`.
- Đường dẫn ngắn (8.3) dùng được trong cmd/PowerShell: `C:\Progra~1\Android\ANDROI~1\jbr`.
- Lệnh build CHẠY ĐƯỢC (gọi thẳng java.exe, KHÔNG dùng gradlew.bat vì shell hay lỗi set JAVA_HOME):
  `& 'C:\Progra~1\Android\ANDROI~1\jbr\bin\java.exe' -Xmx2048m -jar 'gradle\wrapper\gradle-wrapper.jar' assembleDebug`
  (chạy từ thư mục gốc dự án; log ra file rồi đọc tail để tránh timeout 30s).
- Tránh: `set JAVA_HOME=...` trong cmd rồi gọi gradlew.bat (dễ báo invalid directory / forward-slash). Dùng đường dẫn ngắn + gọi java.exe trực tiếp.

## Đường dẫn quan trọng
- Package: `com.example.group12` tại `app/src/main/java/com/example/group12/`.
- Server: `server/` (Node.js). API chính: `http://103.195.239.204/api/`.
- DB Room: `group12_reader_db` (reading_progress, reading_sessions, books).

## Ràng buộc
- minSdk 26 (ML Kit GenAI). HTTP cleartext (server chưa HTTPS).
- Không chạy giả lập trừ khi được yêu cầu (theo user).