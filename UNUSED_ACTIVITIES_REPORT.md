# Báo cáo kiểm tra các Activity không được sử dụng

**Ngày kiểm tra:** 2026-12-05  
**Phạm vi:** Toàn bộ 36 Activity cụ thể (và lớp cơ sở `BaseActivity`) khai báo trong `app/src/main/AndroidManifest.xml` cùng toàn bộ mã nguồn Java và XML trong `app/src/main`.

## Tóm tắt

* **Tổng số Activity cụ thể:** 36
* **Số Activity không được sử dụng / không thể truy cập:** **7**
  * **6 Activity** hoàn toàn không có nơi gọi (`0` tham chiếu `Intent` / `startActivity`).
  * **1 Activity** chỉ được gọi từ một Activity chưa dùng ở trên (không thể truy cập gián tiếp).
* Tất cả 7 Activity này đều cấu hình `android:exported="false"` trong `AndroidManifest.xml` nên cũng không thể khởi chạy từ ứng dụng bên ngoài.

---

## 1. Các Activity hoàn toàn không có nơi gọi (0 tham chiếu)

| STT | Tên Activity | File Java | Layout XML | Dòng Manifest | Ghi chú |
|---:|---|---|---|---|---|
| 1 | `AudioSearchResultsActivity` | `app/src/main/java/com/example/group12/AudioSearchResultsActivity.java` (94 dòng) | `app/src/main/res/layout/activity_audio_search_results.xml` | `AndroidManifest.xml:71` | Màn kết quả tìm kiếm sách nói riêng; luồng tìm kiếm hiện dùng chung `SearchResultsActivity` và `AdvancedSearchResultsActivity`. |
| 2 | `EbookSearchResultsActivity` | `app/src/main/java/com/example/group12/EbookSearchResultsActivity.java` (95 dòng) | `app/src/main/res/layout/activity_ebook_search_results.xml` | `AndroidManifest.xml:72` | Màn kết quả tìm kiếm E-Book riêng, không có màn nào mở tới. |
| 3 | `AuthorSearchResultsActivity` | `app/src/main/java/com/example/group12/AuthorSearchResultsActivity.java` (98 dòng) | `app/src/main/res/layout/activity_author_search_results.xml` | `AndroidManifest.xml:73` | Màn kết quả tìm kiếm theo tác giả riêng, không có màn nào mở tới. |
| 4 | `CommunityLibraryActivity` | `app/src/main/java/com/example/group12/CommunityLibraryActivity.java` (104 dòng) | `app/src/main/res/layout/activity_community_library.xml` | `AndroidManifest.xml:61` | Màn Thư viện cộng đồng, không được mở từ `DashboardActivity`, `LibraryActivity` hay `ProfileActivity`. |
| 5 | `StreakActivity` | `app/src/main/java/com/example/group12/StreakActivity.java` (273 dòng) | `app/src/main/res/layout/activity_streak.xml` | `AndroidManifest.xml:80` | Màn thống kê chuỗi ngày đọc, không có màn nào gọi tới (bên trong có nút gọi `ReaderActivity` không truyền `bookId`). |
| 6 | `BookReviewsActivity` | `app/src/main/java/com/example/group12/BookReviewsActivity.java` (37 dòng) | `app/src/main/res/layout/activity_book_reviews.xml` | `AndroidManifest.xml:81` | Màn đánh giá sách (UI tĩnh), không được gọi từ `BookDetailActivity` hay nơi nào khác. |

---

## 2. Activity không thể truy cập gián tiếp

| STT | Tên Activity | File Java | Layout XML | Dòng Manifest | Nguồn gọi duy nhất |
|---:|---|---|---|---|---|
| 7 | `ReviewRepliesActivity` | `app/src/main/java/com/example/group12/ReviewRepliesActivity.java` (42 dòng) | `app/src/main/res/layout/activity_review_replies.xml` | `AndroidManifest.xml:82` | Chỉ được gọi tại `BookReviewsActivity.java:32`, mà `BookReviewsActivity` không được sử dụng nên không thể truy cập trong app. |

---

## 3. Ghi chú thêm: Activity vẫn có nơi gọi nhưng đang là màn hình tĩnh / stub

Các Activity dưới đây **vẫn có luồng mở từ UI**, nhưng nội dung bên trong mới dừng ở mức giả lập/tĩnh (nêu riêng để phân biệt với nhóm không dùng ở trên):

* **`AiChatActivity`** (`app/src/main/java/com/example/group12/AiChatActivity.java`): Được gọi từ nút `btnAiChat` trên thanh nổi khi bôi đen văn bản trong `ReaderActivity.java:1621`, nhưng mới chỉ hiển thị `Toast` giả lập (tính năng chat AI thực tế đang chạy trong panel tích hợp của `ReaderActivity`).
* **`ReportActivity`** (`app/src/main/java/com/example/group12/ReportActivity.java`): Được gọi từ `ProfileActivity.java:200` và `OfflineLibraryActivity.java:305`, nhưng mới hiển thị `Toast` cảm ơn rồi `finish()`.
* **`ForgotPasswordActivity`** & **`ForgotPasswordSentActivity`** (`LoginActivity.java:89`): Được gọi từ màn đăng nhập, nhưng mới chuyển qua lại UI tĩnh chưa gắn API đặt lại mật khẩu.
