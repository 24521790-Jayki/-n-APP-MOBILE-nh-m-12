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

// Lop phan tich file epub - Single Source of Truth
// Chuyen doi file .epub thanh BookContent -> List<Chapter> -> List<Paragraph> -> List<Sentence>
public class EpubContentParser {

    private static final String TAG = "EpubContentParser";

    // Regex tach cau tieng Viet: ket thuc bang dau cham, cham hoi, cham than
    private static final Pattern SENTENCE_PATTERN =
            Pattern.compile("[^.!?…]+[.!?…]+|[^.!?…]+$");

    // CSS Override de chuan hoa hien thi cho cac file EPUB moi
    // Loai bo font-family, font-size, line-height, margin, padding tu file EPUB goc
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
            "   /* text-indent preserved from original EPUB */" +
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

    // Phan tich file epub va tra ve BookContent
    public static BookContent parse(File epubFile, int bookId) {
        BookContent content = new BookContent();
        content.setBookId(bookId);

        try {
            ZipFile zipFile = new ZipFile(epubFile);
            List<String> spineHrefs = parseSpine(zipFile);
            String opfDir = getOpfDirectory(zipFile);

            // Doc metadata tu content.opf
            parseMetadata(zipFile, opfDir, content);

            // Build image map: href -> base64 data URI
            Map<String, String> imageMap = buildImageMap(zipFile, opfDir);

            List<Chapter> chapters = new ArrayList<>();
            int chapterIdx = 0;

            for (String href : spineHrefs) {
                String fullPath = opfDir.isEmpty() ? href : opfDir + "/" + href;
                ZipEntry entry = zipFile.getEntry(fullPath);
                if (entry == null) continue;

                InputStream is = zipFile.getInputStream(entry);
                Document doc = Jsoup.parse(is, "UTF-8", "");
                is.close();

                // TIEM CSS CHUAN HOA DE GHI DE CAU HINH TU EPUB GOC
                injectNormalizeCss(doc);

                // Bo qua trang thong tin (credits) va muc luc (TOC) de khong tinh la chuong
                if (shouldSkipNonContentPage(doc)) continue;

                Chapter chapter = new Chapter();
                chapter.setChapterIndex(chapterIdx);

                // Lay tieu de chuong tu the <title> hoac <h1>, <h2>
                String title = extractChapterTitle(doc, chapterIdx);
                chapter.setTitle(title);

                // Parse cac doan van tu body (Bao toan dinh dang doan va thu le) + images
                List<Paragraph> paragraphs = parseParagraphs(doc, chapterIdx, imageMap);
                chapter.setParagraphs(paragraphs);

                if (!paragraphs.isEmpty()) {
                    chapters.add(chapter);
                    chapterIdx++;
                }
            }

            content.setChapters(chapters);
            zipFile.close();

        } catch (IOException e) {
            Log.e(TAG, "Loi khi phan tich file epub: " + e.getMessage(), e);
        }

        return content;
    }

    // Xay dung map anh: relative path -> base64 data URI
    private static Map<String, String> buildImageMap(ZipFile zipFile, String opfDir) {
        Map<String, String> imageMap = new HashMap<>();
        try {
            // Duyet tat ca entries trong zip de tim file anh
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
                        byte[] bytes = is.readAllBytes();
                        String mimeType = getMimeType(fullPath);
                        String base64 = Base64.getEncoder().encodeToString(bytes);
                        String dataUri = "data:" + mimeType + ";base64," + base64;
                        imageMap.put(relPath, dataUri);
                        // Also store with just filename for matching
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

    private static String getMimeType(String fileName) {
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".bmp")) return "image/bmp";
        return "image/jpeg";
    }

    // Tiem CSS chuan hoa vao document de ghi de cac quy tac CSS cua EPUB goc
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

    // Tim thu muc chua file content.opf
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
            Log.e(TAG, "Loi doc container.xml: " + e.getMessage());
        }
        return "";
    }

    // Doc danh sach cac file XHTML tu spine trong content.opf
    private static List<String> parseSpine(ZipFile zipFile) {
        List<String> hrefs = new ArrayList<>();
        try {
            ZipEntry containerEntry = zipFile.getEntry("META-INF/container.xml");
            if (containerEntry == null) return hrefs;

            InputStream cis = zipFile.getInputStream(containerEntry);
            Document containerDoc = Jsoup.parse(cis, "UTF-8", "");
            cis.close();

            Element rootfile = containerDoc.selectFirst("rootfile");
            if (rootfile == null) return hrefs;

            String opfPath = rootfile.attr("full-path");
            ZipEntry opfEntry = zipFile.getEntry(opfPath);
            if (opfEntry == null) return hrefs;

            InputStream ois = zipFile.getInputStream(opfEntry);
            Document opfDoc = Jsoup.parse(ois, "UTF-8", "");
            ois.close();

            // Lay manifest items
            Elements manifestItems = opfDoc.select("manifest > item");
            java.util.Map<String, String> idToHref = new java.util.HashMap<>();
            for (Element item : manifestItems) {
                idToHref.put(item.attr("id"), item.attr("href"));
            }

            // Lay spine itemrefs theo thu tu
            Elements spineItems = opfDoc.select("spine > itemref");
            for (Element itemref : spineItems) {
                String idref = itemref.attr("idref");
                String href = idToHref.get(idref);
                if (href != null) {
                    // Chuan hoa href: bo #fragment, giai ma URL (vd %20), chuan hoa ../
                    href = normalizeHref(href);
                    hrefs.add(href);
                }
            }
        } catch (IOException e) {
            Log.e(TAG, "Loi parse spine: " + e.getMessage());
        }
        return hrefs;
    }

    // Chuan hoa duong dan href cua spine: bo #fragment, giai ma URL, xu ly ../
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

    // Chuan hoa duong dan anh: giai ma URL, xoa fragment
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

    // Doc metadata (title, author) tu content.opf
    private static void parseMetadata(ZipFile zipFile, String opfDir, BookContent content) {
        try {
            ZipEntry containerEntry = zipFile.getEntry("META-INF/container.xml");
            if (containerEntry == null) return;

            InputStream cis = zipFile.getInputStream(containerEntry);
            Document containerDoc = Jsoup.parse(cis, "UTF-8", "");
            cis.close();

            Element rootfile = containerDoc.selectFirst("rootfile");
            if (rootfile == null) return;

            String opfPath = rootfile.attr("full-path");
            ZipEntry opfEntry = zipFile.getEntry(opfPath);
            if (opfEntry == null) return;

            InputStream ois = zipFile.getInputStream(opfEntry);
            Document opfDoc = Jsoup.parse(ois, "UTF-8", "");
            ois.close();

            Element titleEl = opfDoc.selectFirst("dc\\:title, title");
            if (titleEl != null) {
                String t = titleEl.text().trim();
                if (!t.isEmpty() && !t.equalsIgnoreCase("Unknown") && !t.equalsIgnoreCase("null")) {
                    content.setTitle(t);
                }
            }

            Element authorEl = opfDoc.selectFirst("dc\\:creator, creator");
            if (authorEl != null) {
                content.setAuthor(authorEl.text());
            }
        } catch (IOException e) {
            Log.e(TAG, "Loi doc metadata: " + e.getMessage());
        }
    }

    // Phat hien trang khong phai noi dung (credits / muc luc) de bo qua
    private static boolean shouldSkipNonContentPage(Document doc) {
        if (doc == null || doc.body() == null) return true;
        Elements ps = doc.select("p");
        if (ps.isEmpty()) return false;

        // Dem so doan van ma noi dung chinh la mot lien ket <a href> (dang muc luc)
        int linkParas = 0;
        for (Element p : ps) {
            Element a = p.selectFirst("a[href]");
            if (a != null) {
                String pText = p.text().trim();
                String aText = a.text().trim();
                if (pText.length() > 0 && aText.length() >= pText.length() * 0.5) {
                    linkParas++;
                }
            }
        }
        // Muc luc: da so doan la lien ket ( den file khac ) -> bo qua
        if (linkParas >= 3 && linkParas * 10 >= ps.size() * 6) {
            return true;
        }

        // Trang thong tin (credits): it doan + chua tu khoa gioi thieu
        if (ps.size() <= 8) {
            String bodyText = doc.body().text();
            if (bodyText.contains("Tác giả") || bodyText.contains("Bản dịch")
                    || bodyText.contains("Chuyển sang Epub") || bodyText.contains("Epub bởi")
                    || bodyText.contains("Tôi dịch") || bodyText.contains("Người dịch")) {
                return true;
            }
        }
        return false;
    }

    // Trich xuat tieu de chuong
    private static String extractChapterTitle(Document doc, int chapterIdx) {
        // Uu tien the <title> hop le (bo qua "Unknown"/rong)
        Element titleEl = doc.selectFirst("title");
        if (titleEl != null) {
            String t = titleEl.text().trim();
            if (!t.isEmpty() && !t.equalsIgnoreCase("Unknown") && !t.equalsIgnoreCase("null")) {
                return t;
            }
        }
        // Sau do uu tien heading <h1>/<h2>/<h3>
        for (String tag : new String[]{"h1", "h2", "h3"}) {
            Element h = doc.selectFirst(tag);
            if (h != null && !h.text().trim().isEmpty()) {
                return h.text().trim();
            }
        }
        // Roi den doan <p> dau tien co noi dung dang tieu de (vd: "Chương 1 : ...")
        Element firstP = doc.selectFirst("p");
        if (firstP != null) {
            String t = firstP.text().trim();
            if (!t.isEmpty() && t.length() <= 120) {
                return t;
            }
        }
        return "Chương " + (chapterIdx + 1);
    }

    // Parse cac doan van (paragraph) tu body cua file XHTML
    private static List<Paragraph> parseParagraphs(Document doc, int chapterIdx, Map<String, String> imageMap) {
        List<Paragraph> paragraphs = new ArrayList<>();
        if (doc == null || doc.body() == null) return paragraphs;

        Document cloneDoc = doc.clone();

        // Trich xuat van ban theo DOM (bao toan whitespace goc, khong chen space may moc).
        // Include img tags in selection
        Elements blockElements = cloneDoc.select("p, h1, h2, h3, h4, h5, h6, li, blockquote, div, img");
        if (blockElements.isEmpty()) {
            blockElements = cloneDoc.select("body");
        }

        int paraIdx = 0;
        for (Element el : blockElements) {
            if (el.tagName().equalsIgnoreCase("div") && !el.select("p, h1, h2, h3, h4, h5, h6, li, blockquote").isEmpty()) {
                continue;
            }

            String tagName = el.tagName().toLowerCase();
            
            // Check if this element contains only images (no text)
            Elements childImages = el.select("> img");
            String rawText = getWholeTextFromElement(el);
            boolean hasText = rawText != null && !rawText.trim().isEmpty();
            
            // If element is <p> or <div> containing images but no/minimal text, extract images
            if (!tagName.equals("img") && !childImages.isEmpty() && (!hasText || rawText.trim().length() < 10)) {
                // Extract all images from this container
                for (Element img : childImages) {
                    String src = img.attr("src");
                    if (src != null && !src.isEmpty()) {
                        src = normalizeImageSrc(src);
                        String dataUri = imageMap.get(src);
                        if (dataUri == null) {
                            String fileName = src.substring(src.lastIndexOf('/') + 1);
                            dataUri = imageMap.get(fileName);
                        }
                        if (dataUri != null) {
                            String paragraphId = "chap_" + chapterIdx + "_para_" + paraIdx;
                            String altText = img.attr("alt");
                            if (altText == null || altText.isEmpty()) {
                                altText = "Hình ảnh";
                            }
                            Paragraph imgPara = new Paragraph(paragraphId, paraIdx, dataUri, altText);
                            paragraphs.add(imgPara);
                            paraIdx++;
                        }
                    }
                }
                continue; // Skip text processing for this element
            }
            
            // Handle standalone <img> tags
            if (tagName.equals("img")) {
                String src = el.attr("src");
                if (src != null && !src.isEmpty()) {
                    src = normalizeImageSrc(src);
                    String dataUri = imageMap.get(src);
                    if (dataUri == null) {
                        String fileName = src.substring(src.lastIndexOf('/') + 1);
                        dataUri = imageMap.get(fileName);
                    }
                    if (dataUri != null) {
                        String paragraphId = "chap_" + chapterIdx + "_para_" + paraIdx;
                        String altText = el.attr("alt");
                        if (altText == null || altText.isEmpty()) {
                            altText = "Hình ảnh";
                        }
                        Paragraph imgPara = new Paragraph(paragraphId, paraIdx, dataUri, altText);
                        paragraphs.add(imgPara);
                        paraIdx++;
                    }
                }
                continue;
            }

            // Process text paragraphs
            if (!hasText) continue;

            String type = "body";
            if (tagName.startsWith("h")) {
                type = "heading";
            } else if (tagName.equals("blockquote") || el.attr("style").contains("text-align: center") || el.attr("align").equalsIgnoreCase("center")) {
                type = "center";
            }

            String[] lines = rawText.split("\\r?\\n+");
            for (String line : lines) {
                String cleanText = line.replaceAll("[ \\t\\u00A0]+", " ").trim();
                if (cleanText.isEmpty()) continue;

                // Khong chen 4 space thu le; viec thut dau dong duoc xu ly o tang trinh bay (Reader).
                String formattedText = cleanText;
                String paragraphId = "chap_" + chapterIdx + "_para_" + paraIdx;
                List<Sentence> sentences = splitSentences(formattedText, chapterIdx, paraIdx);

                Paragraph para = new Paragraph(paragraphId, paraIdx, formattedText, type, sentences);
                paragraphs.add(para);
                paraIdx++;
            }
        }

        // Fallback neu van chua co doan van nao hoac chi co 1 doan van do file epub bi loi the
        if (paragraphs.isEmpty()) {
            String fullText = getWholeTextFromElement(cloneDoc.body());
            if (!fullText.trim().isEmpty()) {
                String[] lines = fullText.split("\\r?\\n+");
                for (String line : lines) {
                    String cleanText = line.replaceAll("[ \\t\\u00A0]+", " ").trim();
                    if (cleanText.isEmpty()) continue;

                    String formattedText = cleanText;
                    String paragraphId = "chap_" + chapterIdx + "_para_" + paraIdx;
                    List<Sentence> sentences = splitSentences(formattedText, chapterIdx, paraIdx);

                    Paragraph para = new Paragraph(paragraphId, paraIdx, formattedText, "body", sentences);
                    paragraphs.add(para);
                    paraIdx++;
                }
            }
        }

        return paragraphs;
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

    // Tach van ban thanh cac cau rieng le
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
