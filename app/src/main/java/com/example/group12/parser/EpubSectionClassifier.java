package com.example.group12.parser;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.select.Elements;

import java.util.Locale;

/**
 * Semantic section classifier for EPUB spine resources according to huongdan.md specs.
 * Prevents treating non-chapter resources (cover, TOC, introduction, afterword) as Chapter 1, 2...
 */
public class EpubSectionClassifier {

    public enum SectionType {
        COVER,
        TITLE_PAGE,
        FRONT_MATTER,
        TABLE_OF_CONTENTS,
        INTRODUCTION,
        CHAPTER,
        APPENDIX,
        EPILOGUE,
        AFTERWORD,
        BACK_MATTER,
        UNLISTED_SPINE_CONTENT,
        UNKNOWN
    }

    public static SectionType classify(
            String href,
            Document doc,
            EpubNavigation navigation,
            boolean inSpine,
            boolean inNavToc
    ) {
        if (doc == null) return SectionType.UNKNOWN;

        String lowerHref = href != null ? href.toLowerCase(Locale.ROOT) : "";
        boolean isPotentialTitlePage = lowerHref.contains("intro")
                || lowerHref.contains("title")
                || lowerHref.contains("split_000");
        String bodyPreview = extractTextPreview(doc.body(), isPotentialTitlePage ? 2048 : 350);

        // 1. Cover page check (match cover token on filename boundary, never inside words like "discover")
        int lastSlash = lowerHref.lastIndexOf('/');
        String baseName = lastSlash >= 0 ? lowerHref.substring(lastSlash + 1) : lowerHref;
        int dotIdx = baseName.lastIndexOf('.');
        String fileName = dotIdx > 0 ? baseName.substring(0, dotIdx) : baseName;
        boolean isCoverFileName = fileName.equals("cover")
                || fileName.matches("^(?:cover[-_]?page|page[-_]?cover|book[-_]?cover|front[-_]?cover|cover[-_]?\\d+|title[-_]?cover)$");

        Elements headings = doc.select("h1, h2, h3, p.heading, p.title");
        if ((isCoverFileName || (bodyPreview.length() < 100
                && doc.selectFirst("img[src~=(?i)(?:^|/)cover[^/]*\\.]") != null))
                && bodyPreview.length() < 100) {
            boolean hasChapterHeading = false;
            for (Element h : headings) {
                String tag = h.normalName();
                if (!("h1".equals(tag) || "h2".equals(tag) || "h3".equals(tag))) continue;
                String ht = h.text().trim().toLowerCase(Locale.ROOT);
                if (ht.contains("chương") || ht.contains("chapter")
                        || ht.contains("prologue") || ht.contains("epilogue")) {
                    hasChapterHeading = true;
                    break;
                }
            }
            if (!hasChapterHeading) {
                return SectionType.COVER;
            }
        }

        // 2. Navigation / TOC check
        if (lowerHref.contains("nav") || lowerHref.contains("toc")) {
            if (isTocDocument(doc, headings, bodyPreview)) {
                return SectionType.TABLE_OF_CONTENTS;
            }
        }

        // Check if TOC explicitly labels this resource
        if (navigation != null) {
            EpubNavigation.NavPoint navPoint = navigation.findByHref(href);
            if (navPoint != null) {
                String label = navPoint.getLabel().toLowerCase(Locale.ROOT);
                if (label.contains("lời bạt") || label.contains("afterword") || label.contains("bạt")) {
                    return SectionType.AFTERWORD;
                }
                if (label.contains("lời nói đầu") || label.contains("giới thiệu") || label.contains("thư gửi từ") || label.contains("introduction")) {
                    return SectionType.INTRODUCTION;
                }
                if (label.contains("chương") || label.contains("chapter") || label.startsWith("chương") || label.contains("phần")) {
                    return SectionType.CHAPTER;
                }
            }
        }

        // 3. Title page / Front matter check
        if (isPotentialTitlePage) {
            if (bodyPreview.contains("Tác giả") || bodyPreview.contains("Bản dịch")
                    || bodyPreview.contains("Chuyển sang Epub") || bodyPreview.contains("Epub bởi")
                    || bodyPreview.contains("Người dịch") || bodyPreview.contains("Thể loại")) {
                if (bodyPreview.contains("Thư gửi từ") || bodyPreview.contains("Lời nói đầu") || bodyPreview.contains("Giới thiệu")) {
                    return SectionType.INTRODUCTION;
                }
                return SectionType.TITLE_PAGE;
            }
        }

        // 4. Inspect Heading elements (h1, h2, h3, or p.heading / p.title)
        for (Element h : headings) {
            String hText = h.text().trim().toLowerCase(Locale.ROOT);
            if (hText.contains("sau lời bạt") || hText.contains("lời bạt") || hText.contains("epilogue") || hText.contains("afterword")) {
                return SectionType.AFTERWORD;
            }
            if (hText.contains("lời nói đầu") || hText.contains("giới thiệu") || hText.contains("preface") || hText.contains("introduction")) {
                return SectionType.INTRODUCTION;
            }
            if (hText.contains("mục lục") || hText.contains("table of contents")) {
                return SectionType.TABLE_OF_CONTENTS;
            }
            if (hText.contains("chương") || hText.contains("chapter") || hText.matches("^chương\\s+\\d+.*") || hText.matches("^chapter\\s+\\d+.*")) {
                return SectionType.CHAPTER;
            }
        }

        // 5. Unlisted spine content check
        if (inSpine && !inNavToc) {
            if (bodyPreview.length() > 200) {
                return SectionType.UNLISTED_SPINE_CONTENT;
            }
        }

        // Default: If it has substantial narrative text, classify as CHAPTER
        if (bodyPreview.length() > 300) {
            return SectionType.CHAPTER;
        }

        return SectionType.UNKNOWN;
    }

    private static String extractTextPreview(Element root, int maxChars) {
        if (root == null || maxChars <= 0) return "";
        StringBuilder sb = new StringBuilder(Math.min(maxChars, 256));
        collectTextPreview(root, sb, maxChars);
        return sb.toString().trim();
    }

    private static void collectTextPreview(Node node, StringBuilder sb, int maxChars) {
        if (sb.length() >= maxChars) return;
        for (Node child : node.childNodes()) {
            if (child instanceof TextNode) {
                String t = ((TextNode) child).getWholeText().trim();
                if (!t.isEmpty()) {
                    if (sb.length() > 0) sb.append(' ');
                    int remaining = maxChars - sb.length();
                    if (t.length() >= remaining) {
                        sb.append(t, 0, remaining);
                        return;
                    }
                    sb.append(t);
                }
            } else if (child instanceof Element) {
                collectTextPreview(child, sb, maxChars);
                if (sb.length() >= maxChars) return;
            }
        }
    }

    private static boolean isTocDocument(Document doc, Elements headings, String bodyPreview) {
        if (doc == null || doc.body() == null) return false;

        // 1. Explicit HTML5 nav TOC tag
        if (doc.selectFirst("nav[epub\\:type='toc'], nav#toc, nav.toc") != null) {
            return true;
        }

        // 2. Check headings for TOC keyword
        if (headings != null) {
            for (Element h : headings) {
                String ht = h.text().toLowerCase(Locale.ROOT).trim();
                if (ht.contains("mục lục") || ht.contains("table of contents") || ht.equals("contents") || ht.equals("toc")) {
                    return true;
                }
            }
        }

        // 3. Only classify as TOC if links dominate the page and page contains "mục lục" / "contents"
        Elements links = doc.select("a[href]");
        Elements ps = doc.select("p");
        String text = bodyPreview != null ? bodyPreview.toLowerCase(Locale.ROOT) : "";
        if (links.size() >= 10 && ps.size() > 0 && links.size() >= ps.size() * 2) {
            if (text.contains("mục lục") || text.contains("contents") || text.contains("chương")) {
                return true;
            }
        }

        return false;
    }
}
