package com.example.group12;

import com.example.group12.model.BookContent;
import com.example.group12.model.ChapterContentResponse;
import com.example.group12.model.InlineSpan;
import com.example.group12.model.Paragraph;
import com.example.group12.model.Sentence;
import com.example.group12.parser.ApiChapterParser;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class ApiChapterParserTest {

    private static ChapterContentResponse.Data makeData(String title, String content) {
        JsonObject obj = new JsonObject();
        obj.addProperty("chapterNumber", 1);
        obj.addProperty("title", title);
        obj.addProperty("content", content);
        return new Gson().fromJson(obj, ChapterContentResponse.Data.class);
    }

    @Test
    public void parseUnformattedDialogue_neverSplitsMidQuote() {
        String raw = "Chương 1 : Nơi đó là thành phố ở đầu chiến tuyến (TN: ghi chú dịch) "
                + "Vào một ngày nọ sau khi nhóm Hajime đã trở về trái đất được khoảng vài tháng. "
                + "「Shia...... Em thật sự sẽ đi một mình sao?」 "
                + "Giọng nói tỏ vẻ lo lắng của Hajime, vang lên trong phòng khách nhà Nagumo. "
                + "Vừa cho những thứ như ví tiền và phụ kiện vào chiếc túi thỏ, Shia vừa đáp lời với nét mặt mệt mỏi. "
                + "「N mou-. Hajime-san thiệt là, anh lo lắng quá rồi desuu! Anh nghĩ là em mấy tuổi vậy.」 "
                + "「Dù em có nói thế đi nữa...... Em, vẫn còn chưa quen hẳn với văn hóa và giá trị quan ở đây đúng chứ?」";

        ChapterContentResponse.Data data = makeData("Chương 1", raw);

        BookContent bc = ApiChapterParser.parseChapter(23, "Arifureta", 0, data);
        List<Paragraph> paras = bc.getChapters().get(0).getParagraphs();

        assertTrue("Should split into multiple distinct paragraphs", paras.size() >= 4);
        for (Paragraph p : paras) {
            String t = p.getFullText();
            long opens = t.chars().filter(ch -> ch == '「').count();
            long closes = t.chars().filter(ch -> ch == '」').count();
            assertEquals("Paragraph must never have unmatched opening/closing dialogue quote: " + t, opens, closes);
            for (Sentence s : p.getSentences()) {
                assertTrue(s.getCharStart() >= 0 && s.getCharEnd() <= t.length());
                assertEquals(s.getText(), t.substring(s.getCharStart(), s.getCharEnd()));
            }
        }
    }

    @Test
    public void parseRichHtml_preservesNestedDivsAndInlineSpansAndBrBreaks() {
        String html = "<div class='wrapper'>"
                + "<h2>Lời mở đầu</h2>"
                + "<div><p>Đoạn thứ nhất có <strong>in đậm</strong> và <em>in nghiêng</em>.</p></div>"
                + "<div>Đoạn A<br/>Đoạn B<br/><br/>Đoạn C</div>"
                + "</div>";

        ChapterContentResponse.Data data = makeData("Mở đầu", html);

        BookContent bc = ApiChapterParser.parseChapter(1, "Test", 0, data);
        List<Paragraph> paras = bc.getChapters().get(0).getParagraphs();

        assertEquals("heading", paras.get(0).getParagraphType());
        assertEquals("Lời mở đầu", paras.get(0).getFullText());

        Paragraph p1 = paras.get(1);
        assertEquals("Đoạn thứ nhất có in đậm và in nghiêng.", p1.getFullText());
        assertEquals(2, p1.getInlineSpans().size());
        assertEquals(InlineSpan.TYPE_BOLD, p1.getInlineSpans().get(0).getType());
        assertEquals(InlineSpan.TYPE_ITALIC, p1.getInlineSpans().get(1).getType());

        assertEquals("Đoạn A", paras.get(2).getFullText());
        assertEquals("Đoạn B", paras.get(3).getFullText());
        assertEquals("Đoạn C", paras.get(4).getFullText());
    }

    @Test
    public void epubDownloadValidation_rejectsHtmlAndNonZipHeaders() {
        byte[] zipBytes = new byte[]{0x50, 0x4B, 0x03, 0x04};
        byte[] htmlBytes = new byte[]{'<', '!', 'd', 'o'};
        assertTrue(com.example.group12.repository.BookRepository.isZipHeader(zipBytes, zipBytes.length));
        assertFalse(com.example.group12.repository.BookRepository.isZipHeader(htmlBytes, htmlBytes.length));
        assertFalse(com.example.group12.repository.BookRepository.isZipHeader(zipBytes, 2));

        assertTrue(com.example.group12.repository.BookRepository.isNonEpubTextContentType("text/html; charset=utf-8"));
        assertTrue(com.example.group12.repository.BookRepository.isNonEpubTextContentType("application/json"));
        assertFalse(com.example.group12.repository.BookRepository.isNonEpubTextContentType("application/epub+zip"));
    }

    @Test
    public void extractServerErrorMessage_parsesPlainAndFallbackBodies() {
        assertEquals(
                "HTTP 404: Cannot GET /api/books/39/download",
                com.example.group12.repository.BookRepository.extractServerErrorMessage(
                        404, "Cannot GET /api/books/39/download"
                )
        );
        assertEquals(
                "HTTP 502",
                com.example.group12.repository.BookRepository.extractServerErrorMessage(502, "")
        );
    }
}
