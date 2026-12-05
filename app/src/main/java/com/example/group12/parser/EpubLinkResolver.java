package com.example.group12.parser;

import com.example.group12.model.BookContent;
import com.example.group12.model.Chapter;
import com.example.group12.model.Paragraph;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Phân giải hyperlink nội bộ trong sách EPUB (<a href="...">) thành vị trí (chapterIndex, paragraphIndex).
 */
public final class EpubLinkResolver {

    public static final class LinkDestination {
        public final int chapterIndex;
        public final int paragraphIndex;

        public LinkDestination(int chapterIndex, int paragraphIndex) {
            this.chapterIndex = chapterIndex;
            this.paragraphIndex = paragraphIndex;
        }
    }

    private EpubLinkResolver() {
    }

    public static boolean isExternalUrl(String target) {
        if (target == null) return false;
        String lower = target.trim().toLowerCase(Locale.ROOT);
        return lower.startsWith("http://")
                || lower.startsWith("https://")
                || lower.startsWith("mailto:")
                || lower.startsWith("tel:");
    }

    public static LinkDestination resolveInternalLink(
            BookContent bookContent,
            int currentChapterIndex,
            String rawTarget
    ) {
        if (bookContent == null || bookContent.getChapters() == null || bookContent.getChapters().isEmpty()) {
            return null;
        }
        if (rawTarget == null) return null;
        String trimmed = rawTarget.trim();
        if (trimmed.isEmpty() || isExternalUrl(trimmed)) {
            return null;
        }

        List<Chapter> chapters = bookContent.getChapters();
        String currentArchivePath = null;
        if (currentChapterIndex >= 0 && currentChapterIndex < chapters.size()) {
            currentArchivePath = chapters.get(currentChapterIndex).getSourceArchivePath();
        }

        int hashIdx = trimmed.indexOf('#');
        String rawPath = hashIdx >= 0 ? trimmed.substring(0, hashIdx) : trimmed;
        String fragment = hashIdx >= 0 ? decodeFragment(trimmed.substring(hashIdx + 1)) : "";

        // Chuẩn hóa đường dẫn tương đối nếu còn chứa ../ hoặc ./
        String resolvedPath = "";
        if (!rawPath.isEmpty()) {
            String decodedPath = decodePath(rawPath);
            if (currentArchivePath != null && !currentArchivePath.isEmpty() && !decodedPath.startsWith("/")) {
                String baseDir = EpubArchiveReader.getParentDirectory(currentArchivePath);
                resolvedPath = EpubArchiveReader.resolveRelativePath(baseDir, decodedPath);
            } else {
                resolvedPath = EpubArchiveReader.normalizeArchivePath(decodedPath);
            }
        }

        // 1. Liên kết chỉ có #anchor (nhảy trong chương hiện tại hoặc tìm anchor toàn sách nếu đã tách file)
        if (resolvedPath.isEmpty()) {
            if (fragment.isEmpty()) return null;
            int localPara = findParagraphByAnchor(chapters, currentChapterIndex, fragment);
            if (localPara >= 0) {
                return new LinkDestination(currentChapterIndex, localPara);
            }
            for (int i = 0; i < chapters.size(); i++) {
                int p = findParagraphByAnchor(chapters, i, fragment);
                if (p >= 0) {
                    return new LinkDestination(i, p);
                }
            }
            return null;
        }

        // 2. Tìm các chương có sourceArchivePath khớp với file đích
        List<Integer> matchingChapterIndices = findMatchingChapterIndices(chapters, resolvedPath, decodePath(rawPath));
        if (!matchingChapterIndices.isEmpty()) {
            if (!fragment.isEmpty()) {
                for (int chapIdx : matchingChapterIndices) {
                    int paraIdx = findParagraphByAnchor(chapters, chapIdx, fragment);
                    if (paraIdx >= 0) {
                        return new LinkDestination(chapIdx, paraIdx);
                    }
                }
            }
            return new LinkDestination(matchingChapterIndices.get(0), 0);
        }

        // 3. Fallback: nếu file nguồn có tên khác sau tách chương, thử tìm #fragment trên toàn bộ các chương
        if (!fragment.isEmpty()) {
            for (int i = 0; i < chapters.size(); i++) {
                int p = findParagraphByAnchor(chapters, i, fragment);
                if (p >= 0) {
                    return new LinkDestination(i, p);
                }
            }
        }

        return null;
    }

    private static List<Integer> findMatchingChapterIndices(
            List<Chapter> chapters,
            String resolvedPath,
            String rawPath
    ) {
        List<Integer> exact = new ArrayList<>();
        String targetLower = resolvedPath.toLowerCase(Locale.ROOT);
        String rawNormLower = EpubArchiveReader.normalizeArchivePath(rawPath).toLowerCase(Locale.ROOT);

        for (int i = 0; i < chapters.size(); i++) {
            String src = chapters.get(i).getSourceArchivePath();
            if (src == null || src.isEmpty()) continue;
            String srcLower = EpubArchiveReader.normalizeArchivePath(src).toLowerCase(Locale.ROOT);
            if (srcLower.equals(targetLower) || (!rawNormLower.isEmpty() && srcLower.equals(rawNormLower))) {
                exact.add(i);
            }
        }
        if (!exact.isEmpty()) {
            return exact;
        }

        // So khớp theo phần đuôi hoặc basename nếu OPF path khác thư mục gốc
        String targetBase = basename(targetLower);
        List<Integer> suffixMatches = new ArrayList<>();
        List<Integer> baseMatches = new ArrayList<>();
        for (int i = 0; i < chapters.size(); i++) {
            String src = chapters.get(i).getSourceArchivePath();
            if (src == null || src.isEmpty()) continue;
            String srcLower = EpubArchiveReader.normalizeArchivePath(src).toLowerCase(Locale.ROOT);
            if ((!rawNormLower.isEmpty() && srcLower.endsWith("/" + rawNormLower))
                    || srcLower.endsWith("/" + targetLower)) {
                suffixMatches.add(i);
            } else if (!targetBase.isEmpty() && basename(srcLower).equals(targetBase)) {
                baseMatches.add(i);
            }
        }
        return !suffixMatches.isEmpty() ? suffixMatches : baseMatches;
    }

    private static int findParagraphByAnchor(List<Chapter> chapters, int chapterIdx, String anchor) {
        if (chapterIdx < 0 || chapterIdx >= chapters.size() || anchor == null || anchor.isEmpty()) {
            return -1;
        }
        List<Paragraph> paras = chapters.get(chapterIdx).getParagraphs();
        if (paras == null) return -1;
        for (int p = 0; p < paras.size(); p++) {
            List<String> anchors = paras.get(p).getAnchorIds();
            if (anchors != null) {
                for (String a : anchors) {
                    if (anchor.equals(a) || anchor.equalsIgnoreCase(a)) {
                        return p;
                    }
                }
            }
        }
        return -1;
    }

    private static String basename(String path) {
        if (path == null) return "";
        int slash = path.lastIndexOf('/');
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    private static String decodePath(String path) {
        try {
            return URLDecoder.decode(path, StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return path;
        }
    }

    private static String decodeFragment(String frag) {
        if (frag == null) return "";
        String trimmed = frag.trim();
        try {
            return URLDecoder.decode(trimmed, StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return trimmed;
        }
    }
}
