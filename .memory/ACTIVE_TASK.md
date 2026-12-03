# ACTIVE_TASK

## Trạng thái
- **COMPLETED (Android Client) / BLOCKED (Remote Server `103.195.239.204`)**: Đã chẩn đoán và sửa toàn bộ lỗi phía Android client cho luồng đọc sách từ Server. Đọc sách từ server hiện bị chặn ở backend VPS `103.195.239.204` (trả HTTP `404` / `502` không tải được EPUB từ Supabase).
- **COMPLETED (trước đó)**: Hoàn thành Giai đoạn 0-4 nâng cấp Book Reader (chuẩn hóa paragraph + giao diện Reader & `ReaderSettingsBottomSheet` 3 tab + sửa bug single-tap + sửa Media3 `TtsMediaPlayer` empty playlist), đã verify build, unit test, lint và ADB Emulator.

## Chẩn đoán Server thực tế (`http://103.195.239.204`)
- `GET /api/books` (có JWT `Bearer`): `200 OK` (30 sách, `BookID` 3..39, `EpubStoragePath` dạng `uploads/*.epub`).
- `GET /api/books/{id}/download`: `404 Not Found` (`Cannot GET /api/books/39/download`).
- `GET /api/books/{id}/chapters` (kiểm tra cả 30 sách `BookID` 3..39) & `GET /api/books/39/chapters/1`: `502 Bad Gateway` (`{"success":false,"message":"Khong the tai file EPUB tu Supabase"}`).
- `GET /uploads/...`: trả `200 OK text/html` (459 bytes React SPA `index.html`, không phải EPUB).
- `GET /api/users/me/progress/{id}`: `404 Not Found`.

## Sửa đổi phía Android Client đã hoàn thành
- `ApiClient` + `TramDocApplication`: gắn `Authorization: Bearer <token>` interceptor dùng chung cho Retrofit & `OkHttpClient`.
- `BooksApi`: sửa `@Path("bookId")` trên `getReadingProgress`.
- `BookRepository`: bỏ sync progress cho sách local (`bookId <= 0`), hỗ trợ `downloadEpub` cả URL `http(s)://` lẫn `/api/books/{id}/download`, ghi file `.tmp` an toàn, kiểm tra header ZIP (`PK`) & từ chối `text/html` / `application/json`, trích xuất thông báo lỗi JSON từ server.
- `ReaderViewModel`: thêm `loadOrDownloadBook`, xóa `errorMessage` cũ, chặn ghi cache JSON đĩa khi `BookContent` chỉ có stub rỗng từ API.
- `ReaderActivity` + `activity_reader.xml`: thêm overlay `layoutReaderState` (loading / error + nút `Quay lại` & `Thử lại` đồng bộ theme), hiển thị `txtBookTitle` ngay từ intent, tách bạch `bookId > 0` với local `bookId <= 0`, sửa `loadChapterContentFromApi` (multi-chapter stub + cập nhật đúng `currentChapterIndex` trước `displayChapter`).
- `BookDetailActivity`, `LibraryActivity`, `EbookSearchResultsActivity`, `CommunityLibraryActivity`, `CommunityBookItem`: sửa guard `bookId > 0`, truyền `book_id` và `book_epub_path`, nối listener nút tải trên danh sách thư viện.

## Next
- Phía backend VPS `103.195.239.204` cần sửa kết nối/bucket Supabase Storage cho `/api/books/:id/chapters` (và/hoặc mở route `/api/books/:id/download`).
- Sau khi backend khắc phục, bấm `Thử lại` trên `ReaderActivity` để nghiệm thu đọc sách server end-to-end.
