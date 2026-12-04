Đặt các file .epub mẫu cần kiểm thử vào thư mục này (app/src/test/resources/epubs/),
hoặc truyền tham số Gradle:
  ./gradlew :app:testDebugUnitTest -Depub.test.dir="D:\path\to\your\epubs"
sau đó chạy EpubProvidedFilesAuditTest để kiểm tra chi tiết từng file EPUB.
