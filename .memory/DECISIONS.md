# DECISIONS

- D-1: EPUB là Single Source of Truth (EpubContentParser). Cache JSON version hóa (CACHE_VERSION) để tự huỷ khi đổi parse.
- D-2: Dịch 3 lớp Nano → AI API → Google; cấu hình provider/model/key trong Agents (SharedPreferences ai_settings).
- D-3: minSdk 26 (ML Kit GenAI). (Thay: minSdk 24 trước đó.)
- D-4: Gộp series: BookEntity.seriesName/seriesIndex + BookAdapter.setGroups; 1 thẻ đại diện/bộ.
- D-5: changeChapter dùng size thực; fallback API dùng totalChapters từ getBookChapters; restore clamp chỉ số chương.
- D-6: Theme Dialog full-screen translucent (bỏ windowIsFloating) để hết viền đen.
- D-7: Preload EPUB khi mở BookDetail (không chờ Reader).
- (Các quyết định cũ giữ nguyên, không xoá.)