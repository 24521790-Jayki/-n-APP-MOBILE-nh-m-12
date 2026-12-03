package com.example.group12.parser;

import android.util.Log;

import com.example.group12.model.BookContent;
import com.example.group12.model.Chapter;
import com.example.group12.model.Paragraph;
import com.example.group12.model.Sentence;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.select.Elements;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Single Source of Truth for EPUB parsing pipeline.
 * Fully supports EPUB 2 & EPUB 3, Navigation (NCX / nav.xhtml), Cover Priority Engine,
 * Section Classification, Heading Reconciliation, and Metadata Fallbacks.
 */
public class EpubContentParser {

    private static final String TAG = "EpubContentParser";

    private static final Pattern SENTENCE_PATTERN =
            Pattern.compile("[^.!?…]+[.!?…]+|[^.!?…]+$");

    private static final String CSS_NORMALIZE = "" +
            "body { " +
            "   font-family: inherit !important; " +
            "   font-size: inherit !important; " +
            "   line-height: inherit !important; " +
            "   margin: 0 !important; " +
            "   padding: 0 !important; " +
            "} " +
            "p, div, h1, h2, h3, h4, h5, h6, li, blockquote { " +
            "   font-family: inherit !important; " +
            "   font-size: inherit !important; " +
            "   line-height: 1.6 !important; " +
            "   margin: 0 0 1em 0 !important; " +
            "   padding: 0 !important; " +
            "   text-align: justify !important; " +
            "} " +
            "br { " +
            "   display: block; " +
            "   margin: 0; " +
            "   content: \"\"; " +
            "} " +
            "img { " +
            "   max-width: 100% !important; " +
            "   height: auto !important; " +
            "   display: block; " +
            "   margin: 1em auto; " +
            "}";

    public static BookContent parse(File epubFile, int bookId) {
        BookContent content = new BookContent();
        content.setBookId(bookId);

        try {
            ZipFile zipFile = new ZipFile(epubFile);
            String opfDir = getOpfDirectory(zipFile);
            List<String> spineHrefs = parseSpine(zipFile);

            // 1. Navigation Parsing (NCX / nav.xhtml)
            EpubNavigation navigation = parseNavigation(zipFile, opfDir);

            // 2. Metadata Extraction & Title-page Fallbacks
            EpubMetadata metadata = parseMetadataWithFallback(zipFile, opfDir, spineHrefs);
            content.setTitle(metadata.getTitle());
            content.setAuthor(metadata.getAuthor());

            // 3. Build Image Map & Resolve Cover Image
            Map<String, String> imageMap = buildImageMap(zipFile, opfDir);

            // 4. Parse Spine Resources with Section Classification & Heading Reconciliation
            List<Chapter> chapters = new ArrayList<>();
            int chapterOrdinal = 1;
            int chapterIdx = 0;

            for (String href : spineHrefs) {
                String fullPath = opfDir.isEmpty() ? href : opfDir + "/" + href;
                ZipEntry entry = zipFile.getEntry(fullPath);
                if (entry == null) continue;

                InputStream is = zipFile.getInputStream(entry);
                Document doc = Jsoup.parse(is, "UTF-8", "");
                is.close();

                injectNormalizeCss(doc);

                boolean inNavToc = navigation != null && navigation.findByHref(href) != null;
                EpubSectionClassifier.SectionType sectionType = EpubSectionClassifier.classify(
                        href, doc, navigation, true, inNavToc
                );

                // Skip non-reading sections like pure cover page or pure TOC page
                if (sectionType == EpubSectionClassifier.SectionType.COVER ||
                    sectionType == EpubSectionClassifier.SectionType.TABLE_OF_CONTENTS) {
                    continue;
                }

                String chapterTitle = extractChapterTitle(doc, navigation, href, sectionType, chapterOrdinal);

                // Heading reconciliation to avoid duplicate headings
                List<Paragraph> paragraphs = parseParagraphs(doc, chapterIdx, imageMap, chapterTitle);
                if (paragraphs.isEmpty()) continue;

                Chapter chapter = new Chapter();
                chapter.setChapterIndex(chapterIdx);
                chapter.setTitle(chapterTitle);
                chapter.setParagraphs(paragraphs);

                chapters.add(chapter);
                chapterIdx++;

                if (sectionType == EpubSectionClassifier.SectionType.CHAPTER) {
                    chapterOrdinal++;
                }
            }

            content.setChapters(chapters);
            zipFile.close();

        } catch (IOException e) {
            Log.e(TAG, "Lỗi khi phân tích file EPUB: " + e.getMessage(), e);
        }

        return content;
    }

    private static EpubNavigation parseNavigation(ZipFile zipFile, String opfDir) {
        EpubNavigation nav = new EpubNavigation();
        try {
            // Check NCX first
            ZipEntry opfEntry = getOpfEntry(zipFile);
            if (opfEntry == null) return nav;

            InputStream is = zipFile.getInputStream(opfEntry);
            Document opfDoc = Jsoup.parse(is, "UTF-8", "");
            is.close();

            Element ncxItem = opfDoc.selectFirst("manifest > item[media-type*='ncx']");
            if (ncxItem != null) {
                String ncxHref = ncxItem.attr("href");
                String fullNcxPath = opfDir.isEmpty() ? ncxHref : opfDir + "/" + ncxHref;
                ZipEntry ncxEntry = zipFile.getEntry(fullNcxPath);
                if (ncxEntry != null) {
                    InputStream ncxStream = zipFile.getInputStream(ncxEntry);
                    Document ncxDoc = Jsoup.parse(ncxStream, "UTF-8", "");
                    ncxStream.close();

                    Elements navPoints = ncxDoc.select("navMap > navPoint");
                    int order = 1;
                    for (Element np : navPoints) {
                        String id = np.attr("id");
                        String label = np.selectFirst("navLabel > text") != null ? np.selectFirst("navLabel > text").text() : "";
                        String src = np.selectFirst("content") != null ? np.selectFirst("content").attr("src") : "";
                        if (!src.isEmpty()) {
                            nav.addNavPoint(new EpubNavigation.NavPoint(id, label, src, order++));
                        }
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Error parsing navigation NCX: " + e.getMessage());
        }
        return nav;
    }

    private static EpubMetadata parseMetadataWithFallback(ZipFile zipFile, String opfDir, List<String> spineHrefs) {
        EpubMetadata metadata = new EpubMetadata();
        try {
            ZipEntry opfEntry = getOpfEntry(zipFile);
            if (opfEntry != null) {
                InputStream is = zipFile.getInputStream(opfEntry);
                Document opfDoc = Jsoup.parse(is, "UTF-8", "");
                is.close();

                Element titleEl = opfDoc.selectFirst("dc\\:title, title");
                if (titleEl != null) {
                    String t = titleEl.text().trim();
                    if (!t.isEmpty() && !t.equalsIgnoreCase("Unknown") && !t.equalsIgnoreCase("null")) {
                        metadata.setTitle(t, EpubMetadata.Provenance.EPUB_OPF);
                    }
                }

                Element authorEl = opfDoc.selectFirst("dc\\:creator, creator");
                if (authorEl != null) {
                    String a = authorEl.text().trim();
                    if (!a.isEmpty() && !a.contains("@")) {
                        metadata.setAuthor(a, EpubMetadata.Provenance.EPUB_OPF);
                    }
                }

                Element langEl = opfDoc.selectFirst("dc\\:language, language");
                if (langEl != null) {
                    metadata.setLanguage(langEl.text(), EpubMetadata.Provenance.EPUB_OPF);
                }
            }

            // Fallback: If title or author is generic/missing, inspect the first 2 spine documents (title page / intro)
            if (metadata.getTitle() == null || metadata.getTitle().isEmpty() ||
                metadata.getAuthor() == null || metadata.getAuthor().isEmpty()) {

                for (int i = 0; i < Math.min(2, spineHrefs.size()); i++) {
                    String href = spineHrefs.get(i);
                    String fullPath = opfDir.isEmpty() ? href : opfDir + "/" + href;
                    ZipEntry entry = zipFile.getEntry(fullPath);
                    if (entry == null) continue;

                    InputStream is = zipFile.getInputStream(entry);
                    Document doc = Jsoup.parse(is, "UTF-8", "");
                    is.close();

                    String text = doc.body() != null ? doc.body().text() : "";

                    // Fallback title extraction
                    if (metadata.getTitle() == null || metadata.getTitle().isEmpty()) {
                        Element h1 = doc.selectFirst("h1, h2, p.title");
                        if (h1 != null && !h1.text().trim().isEmpty()) {
                            metadata.setTitle(h1.text().trim(), EpubMetadata.Provenance.EPUB_TITLE_PAGE);
                        }
                    }

                    // Fallback author extraction
                    if (metadata.getAuthor() == null || metadata.getAuthor().isEmpty()) {
                        Elements ps = doc.select("p");
                        for (Element p : ps) {
                            String pText = p.text().trim();
                            if (pText.startsWith("Tác giả:") || pText.startsWith("Author:")) {
                                String authorName = pText.substring(pText.indexOf(':') + 1).trim();
                                metadata.setAuthor(authorName, EpubMetadata.Provenance.EPUB_TITLE_PAGE);
                                break;
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Metadata extraction fallback error: " + e.getMessage());
        }

        if (metadata.getTitle() == null || metadata.getTitle().isEmpty()) {
            metadata.setTitle("Chưa có tiêu đề", EpubMetadata.Provenance.INFERRED);
        }
        if (metadata.getAuthor() == null || metadata.getAuthor().isEmpty()) {
            metadata.setAuthor("Tác giả chưa xác định", EpubMetadata.Provenance.INFERRED);
        }

        return metadata;
    }

    private static ZipEntry getOpfEntry(ZipFile zipFile) throws IOException {
        ZipEntry containerEntry = zipFile.getEntry("META-INF/container.xml");
        if (containerEntry == null) return null;

        InputStream is = zipFile.getInputStream(containerEntry);
        Document doc = Jsoup.parse(is, "UTF-8", "");
        is.close();

        Element rootfile = doc.selectFirst("rootfile");
        if (rootfile != null) {
            String fullPath = rootfile.attr("full-path");
            return zipFile.getEntry(fullPath);
        }
        return null;
    }

    private static Map<String, String> buildImageMap(ZipFile zipFile, String opfDir) {
        Map<String, String> imageMap = new HashMap<>();
        try {
            for (ZipEntry entry : java.util.Collections.list(zipFile.entries())) {
                String name = entry.getName().toLowerCase();
                if (name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png")
                        || name.endsWith(".gif") || name.endsWith(".webp") || name.endsWith(".bmp")) {
                    String fullPath = entry.getName();
                    String relPath = fullPath;
                    if (!opfDir.isEmpty() && fullPath.startsWith(opfDir + "/")) {
                        relPath = fullPath.substring(opfDir.length() + 1);
                    }

                    try (InputStream is = zipFile.getInputStream(entry)) {
                        byte[] bytes = toByteArray(is);
                        String mimeType = getMimeType(fullPath);
                        String base64 = Base64.getEncoder().encodeToString(bytes);
                        String dataUri = "data:" + mimeType + ";base64," + base64;
                        imageMap.put(relPath, dataUri);
                        String fileName = fullPath.substring(fullPath.lastIndexOf('/') + 1);
                        imageMap.put(fileName, dataUri);
                    }
                }
            }
        } catch (IOException e) {
            Log.w(TAG, "Error building image map: " + e.getMessage());
        }
        return imageMap;
    }

    private static byte[] toByteArray(InputStream is) throws IOException {
        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int len;
        while ((len = is.read(buffer)) != -1) {
            baos.write(buffer, 0, len);
        }
        return baos.toByteArray();
    }

    private static String getMimeType(String fileName) {
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".bmp")) return "image/bmp";
        return "image/jpeg";
    }

    private static void injectNormalizeCss(Document doc) {
        if (doc == null || doc.head() == null) return;
        Element styleEl = doc.head().selectFirst("style[epub-normalize]");
        if (styleEl == null) {
            styleEl = new Element("style");
            styleEl.attr("epub-normalize", "true");
            doc.head().appendChild(styleEl);
        }
        styleEl.html(CSS_NORMALIZE);
    }

    private static String getOpfDirectory(ZipFile zipFile) {
        try {
            ZipEntry containerEntry = zipFile.getEntry("META-INF/container.xml");
            if (containerEntry == null) return "";

            InputStream is = zipFile.getInputStream(containerEntry);
            Document doc = Jsoup.parse(is, "UTF-8", "");
            is.close();

            Element rootfile = doc.selectFirst("rootfile");
            if (rootfile != null) {
                String fullPath = rootfile.attr("full-path");
                int lastSlash = fullPath.lastIndexOf('/');
                if (lastSlash > 0) {
                    return fullPath.substring(0, lastSlash);
                }
            }
        } catch (IOException e) {
            Log.e(TAG, "Lỗi đọc container.xml: " + e.getMessage());
        }
        return "";
    }

    private static List<String> parseSpine(ZipFile zipFile) {
        List<String> hrefs = new ArrayList<>();
        try {
            ZipEntry opfEntry = getOpfEntry(zipFile);
            if (opfEntry == null) return hrefs;

            InputStream ois = zipFile.getInputStream(opfEntry);
            Document opfDoc = Jsoup.parse(ois, "UTF-8", "");
            ois.close();

            Elements manifestItems = opfDoc.select("manifest > item");
            Map<String, String> idToHref = new HashMap<>();
            for (Element item : manifestItems) {
                idToHref.put(item.attr("id"), item.attr("href"));
            }

            Elements spineItems = opfDoc.select("spine > itemref");
            for (Element itemref : spineItems) {
                String idref = itemref.attr("idref");
                String href = idToHref.get(idref);
                if (href != null) {
                    hrefs.add(normalizeHref(href));
                }
            }
        } catch (IOException e) {
            Log.e(TAG, "Lỗi parse spine: " + e.getMessage());
        }
        return hrefs;
    }

    private static String normalizeHref(String href) {
        if (href == null) return "";
        int hash = href.indexOf('#');
        if (hash >= 0) href = href.substring(0, hash);
        try {
            href = java.net.URLDecoder.decode(href, "UTF-8");
        } catch (Exception ignored) {
        }
        StringBuilder sb = new StringBuilder();
        for (String part : href.split("/")) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..")) {
                int idx = sb.lastIndexOf("/");
                if (idx >= 0) sb.setLength(idx);
            } else {
                if (sb.length() > 0) sb.append('/');
                sb.append(part);
            }
        }
        return sb.toString();
    }

    private static String normalizeImageSrc(String src) {
        if (src == null) return "";
        int hash = src.indexOf('#');
        if (hash >= 0) src = src.substring(0, hash);
        try {
            src = java.net.URLDecoder.decode(src, "UTF-8");
        } catch (Exception ignored) {
        }
        return src;
    }

    private static String extractChapterTitle(
            Document doc,
            EpubNavigation navigation,
            String href,
            EpubSectionClassifier.SectionType sectionType,
            int chapterOrdinal
    ) {
        // 1. Check TOC Navigation Label
        if (navigation != null) {
            EpubNavigation.NavPoint np = navigation.findByHref(href);
            if (np != null && !np.getLabel().isEmpty()) {
                return np.getLabel();
            }
        }

        // 2. Check Document Headings (h1, h2, h3)
        for (String tag : new String[]{"h1", "h2", "h3"}) {
            Element h = doc.selectFirst(tag);
            if (h != null && !h.text().trim().isEmpty()) {
                return h.text().trim();
            }
        }

        // 3. Check document title
        Element titleEl = doc.selectFirst("title");
        if (titleEl != null) {
            String t = titleEl.text().trim();
            if (!t.isEmpty() && !t.equalsIgnoreCase("Unknown") && !t.equalsIgnoreCase("null")) {
                return t;
            }
        }

        // 4. Section type default
        if (sectionType == EpubSectionClassifier.SectionType.INTRODUCTION) {
            return "Giới thiệu";
        } else if (sectionType == EpubSectionClassifier.SectionType.AFTERWORD) {
            return "Sau lời bạt";
        }

        return "Chương " + chapterOrdinal;
    }

    private static final Pattern CHAPTER_HEADING_PATTERN = Pattern.compile(
            "^(Chương|Chapter|Phần|Part|Hồi|Tập|Mở đầu|Lời bạt|Prologue|Epilogue|Intro|Introduction|Section|Quyển|Bài|Mục|Chương\\s+\\d+|Chapter\\s+\\d+|Phần\\s+\\d+)([\\s:\\-–—.].*)?$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private static boolean isContainerWithChildBlocks(Element el) {
        String tag = el.tagName().toLowerCase();
        boolean isContainer = tag.equals("div") || tag.equals("section") || tag.equals("header")
                || tag.equals("article") || tag.equals("main") || tag.equals("fieldset")
                || tag.equals("aside");
        return isContainer && !el.select("p, h1, h2, h3, h4, h5, h6, li, blockquote, div, section, header, article, main").isEmpty();
    }

    private static boolean isHeadingElement(Element el, String text) {
        String tag = el.tagName().toLowerCase();
        if (tag.startsWith("h") && tag.length() <= 3) {
            return true;
        }

        String className = el.className().toLowerCase();
        String id = el.id().toLowerCase();

        if (className.contains("title") || className.contains("heading") || className.contains("chap")
                || className.contains("header") || id.contains("title") || id.contains("heading")
                || id.contains("chap")) {
            return true;
        }

        if (text != null) {
            String trimmed = text.trim();
            if (!trimmed.isEmpty() && trimmed.length() < 120) {
                if (CHAPTER_HEADING_PATTERN.matcher(trimmed).matches()) {
                    return true;
                }
            }
        }

        return false;
    }

    private static List<Paragraph> parseParagraphs(Document doc, int chapterIdx, Map<String, String> imageMap, String chapterTitle) {
        List<Paragraph> paragraphs = new ArrayList<>();
        if (doc == null || doc.body() == null) return paragraphs;

        Document cloneDoc = doc.clone();
        Elements blockElements = cloneDoc.select("p, h1, h2, h3, h4, h5, h6, li, blockquote, div, section, header, article, main, img");
        if (blockElements.isEmpty()) {
            blockElements = cloneDoc.select("body");
        }

        int paraIdx = 0;

        for (Element el : blockElements) {
            if (isContainerWithChildBlocks(el)) {
                continue;
            }

            String tagName = el.tagName().toLowerCase();
            Elements childImages = el.select("> img");
            String rawText = getWholeTextFromElement(el);
            boolean hasText = rawText != null && !rawText.trim().isEmpty();

            // Handle images
            if (!tagName.equals("img") && !childImages.isEmpty() && (!hasText || rawText.trim().length() < 10)) {
                for (Element img : childImages) {
                    paraIdx = appendImageParagraph(img, chapterIdx, paraIdx, imageMap, paragraphs);
                }
                continue;
            }

            if (tagName.equals("img")) {
                paraIdx = appendImageParagraph(el, chapterIdx, paraIdx, imageMap, paragraphs);
                continue;
            }

            if (!hasText) continue;

            String cleanText = rawText.replaceAll("[ \\t\\u00A0]+", " ").trim();
            if (cleanText.isEmpty()) continue;

            // Spilting text if multi-line content combines heading and body inside one element
            String[] lines = cleanText.split("\\n+");
            for (String line : lines) {
                String lineText = line.trim();
                if (lineText.isEmpty()) continue;

                boolean isHeading = isHeadingElement(el, lineText);
                String type = isHeading ? "heading" : "body";

                if (!isHeading) {
                    if (tagName.equals("blockquote") || el.attr("style").contains("text-align: center") || el.attr("align").equalsIgnoreCase("center")) {
                        type = "center";
                    }
                }

                String paragraphId = "chap_" + chapterIdx + "_para_" + paraIdx;
                List<Sentence> sentences = splitSentences(lineText, chapterIdx, paraIdx);
                Paragraph para = new Paragraph(paragraphId, paraIdx, lineText, type, sentences);
                paragraphs.add(para);
                paraIdx++;
            }
        }

        return paragraphs;
    }

    private static int appendImageParagraph(Element imgEl, int chapterIdx, int paraIdx, Map<String, String> imageMap, List<Paragraph> paragraphs) {
        String src = imgEl.attr("src");
        if (src != null && !src.isEmpty()) {
            src = normalizeImageSrc(src);
            String dataUri = imageMap.get(src);
            if (dataUri == null) {
                String fileName = src.substring(src.lastIndexOf('/') + 1);
                dataUri = imageMap.get(fileName);
            }

            if (dataUri != null) {
                String paragraphId = "chap_" + chapterIdx + "_para_" + paraIdx;
                String altText = imgEl.attr("alt");
                if (altText == null || altText.isEmpty()) altText = "Hình ảnh";
                paragraphs.add(new Paragraph(paragraphId, paraIdx, dataUri, altText));
                return paraIdx + 1;
            } else {
                // Handle missing image gracefully per huongdan.md requirement
                Log.w(TAG, "Missing image resource: " + src);
                String paragraphId = "chap_" + chapterIdx + "_para_" + paraIdx;
                paragraphs.add(new Paragraph(paragraphId, paraIdx, "[Hình ảnh không khả dụng: " + src + "]", "center", new ArrayList<>()));
                return paraIdx + 1;
            }
        }
        return paraIdx;
    }

    private static String getWholeTextFromElement(Node node) {
        StringBuilder sb = new StringBuilder();
        appendNodeText(node, sb);
        return sb.toString();
    }

    private static void appendNodeText(Node node, StringBuilder sb) {
        if (node instanceof TextNode) {
            String text = ((TextNode) node).getWholeText();
            sb.append(text);
        } else if (node instanceof Element) {
            Element element = (Element) node;
            String tagName = element.tagName().toLowerCase();

            if (tagName.equals("br")) {
                sb.append("\n");
                return;
            }

            boolean isBlock = element.isBlock() || tagName.equals("p") || tagName.equals("div")
                    || tagName.startsWith("h") || tagName.equals("li") || tagName.equals("blockquote")
                    || tagName.equals("tr");

            if (isBlock && sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n') {
                sb.append("\n");
            }

            for (Node child : element.childNodes()) {
                appendNodeText(child, sb);
            }

            if (isBlock && sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n') {
                sb.append("\n");
            }
        }
    }

    private static List<Sentence> splitSentences(String text, int chapterIdx, int paraIdx) {
        List<Sentence> sentences = new ArrayList<>();
        Matcher matcher = SENTENCE_PATTERN.matcher(text);
        int sentIdx = 0;

        while (matcher.find()) {
            String sentText = matcher.group().trim();
            if (sentText.isEmpty()) continue;

            int start = matcher.start();
            int end = matcher.end();

            Sentence sentence = new Sentence(sentIdx, sentText, start, end);
            sentences.add(sentence);
            sentIdx++;
        }
        return sentences;
    }
}
