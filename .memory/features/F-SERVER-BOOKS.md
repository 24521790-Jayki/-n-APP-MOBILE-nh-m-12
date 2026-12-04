# F-SERVER-BOOKS — Tải và đọc sách từ Server

## Feature ID & Name
- ID: F-SERVER-BOOKS
- Status: BLOCKED
- Date: 2026-12-03

## Purpose & Acceptance
- User-visible purpose: Tải file EPUB hoặc nội dung từng chương của sách có `bookId > 0` từ server `http://103.195.239.204` về đọc trong `ReaderActivity`.
- Acceptance criteria:
  - Mọi request tới API server mang header `Authorization: Bearer <token>` từ `SessionManager`.
  - File tải về chỉ lưu thành `source.epub` khi đạt magic header ZIP (`PK`) và không phải phản hồi `text/html` / `application/json`.
  - Khi server lỗi (ví dụ `404`/`502`), `ReaderActivity` hiển thị rõ nguyên nhân trong `layoutReaderState` kèm nút `Quay lại` và `Thử lại`.
  - Khi server khôi phục cung cấp EPUB hoặc nội dung chương, người dùng mở và đọc sách nhiều chương bình thường.

## Contracts
- Network/API: `ApiClient` (`OkHttpClient` auth interceptor), `ApiService`, `BooksApi` (`@Path("bookId")` cho `getReadingProgress`).
- Repository/ViewModel: `BookRepository.downloadEpub(bookId, remoteEpubPath, callback)`, `BookRepository.extractServerErrorMessage`, `ReaderViewModel.loadOrDownloadBook`.
- UI/Extras: Truyền `book_id` (`> 0` cho sách server) và `book_epub_path` qua `LibraryActivity`, `BookDetailActivity`, `EbookSearchResultsActivity`, `CommunityLibraryActivity`, `ReaderActivity`.

## Source
- Files/modules: `ApiClient.java`, `TramDocApplication.java`, `BooksApi.java`, `BookRepository.java`, `ReaderViewModel.java`, `ReaderActivity.java`, `BookDetailActivity.java`, `LibraryActivity.java`, `EbookSearchResultsActivity.java`, `CommunityLibraryActivity.java`, `CommunityBookItem.java`, `activity_reader.xml`.

## Known Blockers (Remote Server)
- Đã kiểm tra trực tiếp VPS `http://103.195.239.204` ngày 2026-12-03 bằng JWT hợp lệ (`userId=3`):
  - `GET /api/books` -> `200 OK` (30 sách, `BookID` 3..39).
  - `GET /api/books/{id}/download` -> `404 Not Found` (`Cannot GET /api/books/39/download`).
  - `GET /api/books/{id}/chapters` (cả 30 sách `BookID` 3..39) & `GET /api/books/39/chapters/1` -> `502 Bad Gateway` (`{"success":false,"message":"Khong the tai file EPUB tu Supabase"}`).
  - `GET /uploads/...` -> `200 OK text/html` (React SPA `index.html`), không phải file EPUB.

## Tests
- Automated: `ApiChapterParserTest#epubDownloadValidation_rejectsHtmlAndNonZipHeaders`, `ApiChapterParserTest#extractServerErrorMessage_parsesPlainAndFallbackBodies` (`.\gradlew.bat :app:testDebugUnitTest` -> PASS, 2026-12-03).
- Manual (adb): T17 trên Emulator `127.0.0.1:16384` (PASS hiển thị lỗi HTTP 502 Supabase + nút `Quay lại`/`Thử lại`; BLOCKED đọc nội dung thật do remote server).
