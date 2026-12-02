# STABLE_FEATURES

| ID | Tính năng | Trạng thái | Ghi chú |
|----|-----------|-----------|---------|
| F-READER | Đọc EPUB (chương/đoạn/câu, tô đậm TTS, theme, font) | VERIFIED | ReaderActivity + EpubContentParser |
| F-TTS | Đọc TTS nền (Media3) | VERIFIED | TtsMediaSessionService |
| F-TRANSLATE | Tra từ/dịch 3 lớp | IMPLEMENTED | translate/ (Nano/Gemini/OpenAI/OpenRouter/Google) |
| F-AI-CHAT | Trợ lý AI trong Reader | IMPLEMENTED | cardAiChat |
| F-LIBRARY | Tủ sách (chip lọc, sort, settings, upload) | IMPLEMENTED | LibraryActivity; nút sort/filter/upload đã khôi phục listener |
| F-PROGRESS | Lưu tiến độ + streak | VERIFIED | Room reading_progress/reading_sessions |
| F-SERIES | Gộp bộ truyện (series) | IMPLEMENTED | BookGroup/BookAdapter.setGroups; BookEntity seriesName/seriesIndex |
| F-AGENTS | Cấu hình AI (provider/model/key, Nano) | IMPLEMENTED | AgentsActivity |

> Cần user xác nhận baseline để promote lên STABLE. Chưa có test harness tự động; kiểm thử chủ yếu qua adb/build.