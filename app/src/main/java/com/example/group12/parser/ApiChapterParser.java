package com.example.group12.parser;

import com.example.group12.model.BookContent;
import com.example.group12.model.Chapter;
import com.example.group12.model.ChapterContentResponse;
import com.example.group12.model.Paragraph;
import com.example.group12.model.Sentence;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.util.ArrayList;
import java.util.List;

/**
 * Parses HTML/plain-text chapter payloads returned by the REST API into the unified
 * BookContent / Chapter / Paragraph / Sentence domain model without mid-quote splitting.
 */
public final class ApiChapterParser {

    private ApiChapterParser() {
    }

    public static BookContent parseChapter(
            int bookId,
            String bookTitle,
            int currentChapterIndex,
            ChapterContentResponse.Data data
    ) {
        BookContent content = new BookContent();
        content.setBookId(bookId);
        content.setTitle(bookTitle != null ? bookTitle : "");

        Chapter chap = new Chapter();
        chap.setChapterIndex(currentChapterIndex);
        chap.setTitle(data != null && data.getTitle() != null && !data.getTitle().trim().isEmpty()
                ? data.getTitle().trim()
                : "Chương " + (data != null ? data.getChapterNumber() : (currentChapterIndex + 1)));

        List<Paragraph> paragraphs = new ArrayList<>();
        int paraIdx = 0;

        String rawContent = (data != null && data.getContent() != null) ? data.getContent() : "";
        if (!rawContent.trim().isEmpty()) {
            boolean looksLikeHtml = rawContent.indexOf('<') >= 0 && rawContent.indexOf('>') > rawContent.indexOf('<');
            if (looksLikeHtml) {
                Document doc = Jsoup.parse(rawContent);
                Element root = doc.body() != null ? doc.body() : doc;
                List<HtmlParagraphNormalizer.BlockCandidate> candidates =
                        HtmlParagraphNormalizer.collectCandidates(root, true);
                for (HtmlParagraphNormalizer.BlockCandidate c : candidates) {
                    String paragraphId = "chap_" + currentChapterIndex + "_para_" + paraIdx;
                    if ("divider".equals(c.kind)) {
                        paragraphs.add(new Paragraph(paragraphId, paraIdx, "", "divider", new ArrayList<>()));
                        paraIdx++;
                    } else if ("image".equals(c.kind) && c.imageElement != null) {
                        String src = extractImageSource(c.imageElement);
                        if (!src.isEmpty()) {
                            String alt = c.imageElement.attr("alt");
                            paragraphs.add(new Paragraph(
                                    paragraphId,
                                    paraIdx,
                                    src,
                                    !alt.trim().isEmpty() ? alt.trim() : "Hình ảnh"
                            ));
                            paraIdx++;
                        }
                    } else if (!c.text.isEmpty()) {
                        List<Sentence> sentences = HtmlParagraphNormalizer.splitSentences(c.text);
                        paragraphs.add(new Paragraph(paragraphId, paraIdx, c.text, c.paragraphType, sentences, c.spans));
                        paraIdx++;
                    }
                }
            } else {
                // Pure plain-text payload from API: split on newlines first, then quote-safe dialogue/prose boundaries
                String normalized = rawContent.replace("\r\n", "\n").replace('\r', '\n');
                String[] lines = normalized.split("\\n+");
                for (String rawLine : lines) {
                    String clean = rawLine.replaceAll("[ \\t\\u00A0]+", " ").trim();
                    if (clean.isEmpty()) continue;

                    List<String> chunks = HtmlParagraphNormalizer.splitUnformattedNovelText(clean);
                    for (String chunk : chunks) {
                        if (chunk.isEmpty()) continue;
                        String paragraphId = "chap_" + currentChapterIndex + "_para_" + paraIdx;
                        String type = HtmlParagraphNormalizer.isHeadingElement(null, chunk) ? "heading" : "body";
                        List<Sentence> sentences = HtmlParagraphNormalizer.splitSentences(chunk);
                        paragraphs.add(new Paragraph(paragraphId, paraIdx, chunk, type, sentences));
                        paraIdx++;
                    }
                }
            }
        }

        if (paragraphs.isEmpty()) {
            List<Sentence> sentences = new ArrayList<>();
            sentences.add(new Sentence(0, "Không có nội dung chương", 0, 24));
            paragraphs.add(new Paragraph("chap_" + currentChapterIndex + "_para_0", 0, "Không có nội dung chương", sentences));
        }

        chap.setParagraphs(paragraphs);
        List<Chapter> chapters = new ArrayList<>();
        chapters.add(chap);
        content.setChapters(chapters);
        return content;
    }

    private static String extractImageSource(Element imgEl) {
        String src = imgEl.attr("src");
        if (src.isEmpty()) src = imgEl.attr("data-src");
        if (src.isEmpty()) src = imgEl.attr("xlink:href");
        if (src.isEmpty()) src = imgEl.attr("href");
        return src.trim();
    }
}
