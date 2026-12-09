package com.example.group12.parser;

import android.util.Log;

import com.example.group12.model.BookContent;
import com.example.group12.model.Chapter;
import com.example.group12.model.InlineSpan;
import com.example.group12.model.Paragraph;
import com.example.group12.model.Sentence;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.parser.Parser;
import org.jsoup.select.Elements;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Single Source of Truth for EPUB parsing pipeline (EPUB 2 & EPUB 3).
 * Supports charset detection, Zip-Slip-safe disk image extraction, cover resolution,
 * EPUB 3 nav.xhtml & nested EPUB 2 NCX, #fragment chapter splitting, inline rich-text spans,
 * blockquotes, scene-break dividers, and section classification.
 */
public class EpubContentParser {

    private static final String TAG = "EpubContentParser";
    private static final int FRONT_MATTER_MAX_CHARS = 65536;
    private static final ExecutorService CHAPTER_PARSE_POOL = Executors.newFixedThreadPool(
            Math.min(4, Math.max(2, Runtime.getRuntime().availableProcessors() - 1)),
            r -> {
                Thread t = new Thread(r, "epub-chapter-parse");
                t.setDaemon(true);
                return t;
            }
    );

    public static BookContent parse(File epubFile, int bookId) {
        File defaultAssetDir = null;
        if (epubFile != null && epubFile.getParentFile() != null) {
            defaultAssetDir = new File(epubFile.getParentFile(), "assets_" + Math.abs(bookId));
        }
        return parse(epubFile, bookId, defaultAssetDir);
    }

    public static EpubMetadata extractMetadataOnly(File epubFile, File assetOutputDir) {
        if (epubFile == null || !epubFile.exists()) {
            return null;
        }
        try (EpubArchiveReader archive = new EpubArchiveReader(epubFile)) {
            return extractMetadataOnly(archive, assetOutputDir);
        } catch (IOException e) {
            safeLogWarn("extractMetadataOnly failed: " + e.getMessage());
            return null;
        }
    }

    public static EpubMetadata extractMetadataOnly(EpubArchiveReader archive, File assetOutputDir) {
        if (archive == null) {
            return null;
        }
        try {
            String opfPath = findOpfPath(archive);
            if (opfPath == null || opfPath.isEmpty()) return null;
            String opfDir = EpubArchiveReader.getParentDirectory(opfPath);
            String opfXml = archive.readEntryText(opfPath);
            if (opfXml == null || opfXml.isEmpty()) return null;
            Document opfDoc = Jsoup.parse(opfXml, "", Parser.xmlParser());
            Map<String, ManifestItem> manifestById = parseManifest(opfDoc, opfDir);
            List<String> spineArchivePaths = parseSpinePaths(opfDoc, manifestById);
            return parseMetadataWithFallback(archive, opfDoc, manifestById, spineArchivePaths, assetOutputDir);
        } catch (IOException e) {
            safeLogWarn("extractMetadataOnly failed: " + e.getMessage());
            return null;
        }
    }

    public static String extractCoverOnly(File epubFile, File assetOutputDir) {
        if (epubFile == null || !epubFile.exists() || assetOutputDir == null) {
            return null;
        }
        EpubMetadata metadata = extractMetadataOnly(epubFile, assetOutputDir);
        if (metadata == null) return null;
        String coverPath = metadata.getCoverPath();
        return (coverPath != null && !coverPath.isEmpty()) ? coverPath : null;
    }

    public static BookContent parse(File epubFile, int bookId, File assetOutputDir) {
        BookContent content = new BookContent();
        content.setBookId(bookId);
        if (epubFile == null || !epubFile.exists()) {
            return content;
        }

        try (EpubArchiveReader archive = new EpubArchiveReader(epubFile)) {
            String opfPath = findOpfPath(archive);
            if (opfPath == null || opfPath.isEmpty()) {
                return content;
            }
            String opfDir = EpubArchiveReader.getParentDirectory(opfPath);
            String opfXml = archive.readEntryText(opfPath);
            if (opfXml == null || opfXml.isEmpty()) {
                return content;
            }
            Document opfDoc = Jsoup.parse(opfXml, "", Parser.xmlParser());

            Map<String, ManifestItem> manifestById = parseManifest(opfDoc, opfDir);
            List<String> spineArchivePaths = parseSpinePaths(opfDoc, manifestById);

            // 1. Navigation Parsing (EPUB 3 nav.xhtml first, fallback to nested EPUB 2 NCX)
            EpubNavigation navigation = parseNavigation(archive, opfDoc, manifestById, opfDir);

            // 2. Extract images to disk (zero Base64 JSON bloat)
            Map<String, String> imageMap = archive.extractImagesToDisk(opfDir, assetOutputDir);

            // 3. Metadata & Cover Image Resolution
            EpubMetadata metadata = parseMetadataWithFallback(archive, opfDoc, manifestById, spineArchivePaths, assetOutputDir);
            content.setTitle(metadata.getTitle());
            content.setAuthor(metadata.getAuthor());
            content.setDescription(metadata.getDescription());
            content.setCoverImagePath(metadata.getCoverPath());
            content.setGenres(metadata.getSubjects());

            // 4. Parse Spine Resources (parallelized across CPU cores for large EPUBs)
            int spineCount = spineArchivePaths.size();
            SpineParseOutcome[] outcomes = new SpineParseOutcome[spineCount];
            if (spineCount < 4) {
                for (int i = 0; i < spineCount; i++) {
                    outcomes[i] = parseSingleSpineItem(archive, spineArchivePaths.get(i), navigation, imageMap);
                }
            } else {
                // Warm O(1) navigation index before concurrent spine reads
                navigation.findByHref("");
                int workers = 4;
                AtomicInteger nextIdx = new AtomicInteger(0);
                List<Future<?>> futures = new ArrayList<>(workers);
                for (int w = 0; w < workers; w++) {
                    futures.add(CHAPTER_PARSE_POOL.submit(() -> {
                        int idx;
                        while ((idx = nextIdx.getAndIncrement()) < spineCount) {
                            outcomes[idx] = parseSingleSpineItem(archive, spineArchivePaths.get(idx), navigation, imageMap);
                        }
                    }));
                }
                for (Future<?> f : futures) {
                    try {
                        f.get();
                    } catch (Exception e) {
                        safeLogWarn("Parallel spine parse warning: " + e.getMessage());
                    }
                }
            }

            List<Chapter> chapters = new ArrayList<>(spineCount);
            int chapterOrdinal = 1;
            int chapterIdx = 0;
            for (int i = 0; i < spineCount; i++) {
                SpineParseOutcome outcome = outcomes[i];
                if (outcome == null) continue;
                if (outcome.splitChapters != null) {
                    for (Chapter splitChapter : outcome.splitChapters) {
                        if (splitChapter.getTitle() == null || splitChapter.getTitle().isEmpty()) {
                            splitChapter.setTitle("Chương " + (chapterIdx + 1));
                        }
                        assignChapterAndParagraphIds(splitChapter, chapterIdx);
                        chapters.add(splitChapter);
                        chapterIdx++;
                        chapterOrdinal++;
                    }
                } else if (outcome.singleChapter != null) {
                    if (outcome.usedDefaultOrdinalTitle) {
                        outcome.singleChapter.setTitle("Chương " + chapterOrdinal);
                    }
                    assignChapterAndParagraphIds(outcome.singleChapter, chapterIdx);
                    chapters.add(outcome.singleChapter);
                    chapterIdx++;
                    if (outcome.sectionType == EpubSectionClassifier.SectionType.CHAPTER) {
                        chapterOrdinal++;
                    }
                }
            }

            content.setChapters(chapters);

        } catch (IOException e) {
            safeLogError("Lỗi khi phân tích file EPUB: " + e.getMessage(), e);
        }

        return content;
    }

    private static class SpineParseOutcome {
        final List<Chapter> splitChapters;
        final Chapter singleChapter;
        final EpubSectionClassifier.SectionType sectionType;
        final boolean usedDefaultOrdinalTitle;

        SpineParseOutcome(List<Chapter> splitChapters) {
            this.splitChapters = splitChapters;
            this.singleChapter = null;
            this.sectionType = EpubSectionClassifier.SectionType.CHAPTER;
            this.usedDefaultOrdinalTitle = false;
        }

        SpineParseOutcome(Chapter singleChapter, EpubSectionClassifier.SectionType sectionType, boolean usedDefaultOrdinalTitle) {
            this.splitChapters = null;
            this.singleChapter = singleChapter;
            this.sectionType = sectionType;
            this.usedDefaultOrdinalTitle = usedDefaultOrdinalTitle;
        }
    }

    private static SpineParseOutcome parseSingleSpineItem(
            EpubArchiveReader archive,
            String archivePath,
            EpubNavigation navigation,
            Map<String, String> imageMap
    ) {
        try {
            String html = archive.readEntryText(archivePath);
            if (html == null || html.trim().isEmpty()) return null;

            Document doc = Jsoup.parse(html);
            String chapterDir = EpubArchiveReader.getParentDirectory(archivePath);

            List<EpubNavigation.NavPoint> matchingNavPoints = navigation.findAllByBaseHref(archivePath);
            boolean inNavToc = !matchingNavPoints.isEmpty();

            EpubSectionClassifier.SectionType sectionType = EpubSectionClassifier.classify(
                    archivePath, doc, navigation, true, inNavToc
            );

            // Skip non-reading sections like pure cover page or pure TOC page
            if (sectionType == EpubSectionClassifier.SectionType.COVER
                    || sectionType == EpubSectionClassifier.SectionType.TABLE_OF_CONTENTS) {
                return null;
            }

            // Check if this XHTML contains multiple distinct #fragment TOC targets
            List<EpubNavigation.NavPoint> fragmentNavPoints = collectDistinctFragmentNavPoints(matchingNavPoints, doc);
            if (fragmentNavPoints.size() >= 2) {
                List<Chapter> splitChapters = splitDocumentByFragments(
                        doc, fragmentNavPoints, archivePath, chapterDir, imageMap, 0
                );
                if (!splitChapters.isEmpty()) {
                    return new SpineParseOutcome(splitChapters);
                }
            }

            String explicitTitle = extractExplicitChapterTitle(doc, navigation, archivePath, sectionType);
            boolean usedDefaultOrdinalTitle = (explicitTitle == null);
            int chapterDepth = (!matchingNavPoints.isEmpty()) ? matchingNavPoints.get(0).getDepth() : 0;

            List<Paragraph> paragraphs = parseParagraphs(doc.body(), 0, archivePath, chapterDir, imageMap);
            if (paragraphs.isEmpty()) return null;

            Chapter chapter = new Chapter();
            chapter.setChapterIndex(0);
            chapter.setTitle(explicitTitle != null ? explicitTitle : "");
            chapter.setDepth(chapterDepth);
            chapter.setSourceArchivePath(archivePath);
            chapter.setParagraphs(paragraphs);

            return new SpineParseOutcome(chapter, sectionType, usedDefaultOrdinalTitle);
        } catch (IOException e) {
            safeLogWarn("Error reading spine entry " + archivePath + ": " + e.getMessage());
            return null;
        }
    }

    private static void assignChapterAndParagraphIds(Chapter chapter, int chapterIdx) {
        chapter.setChapterIndex(chapterIdx);
        List<Paragraph> paragraphs = chapter.getParagraphs();
        if (paragraphs == null) return;
        String prefix = "chap_" + chapterIdx + "_para_";
        for (int p = 0; p < paragraphs.size(); p++) {
            Paragraph para = paragraphs.get(p);
            para.setParagraphId(prefix + para.getParagraphIndex());
        }
    }

    private static class ManifestItem {
        final String id;
        final String rawHref;
        final String archivePath;
        final String mediaType;
        final String properties;

        ManifestItem(String id, String rawHref, String archivePath, String mediaType, String properties) {
            this.id = id;
            this.rawHref = rawHref;
            this.archivePath = archivePath;
            this.mediaType = mediaType != null ? mediaType : "";
            this.properties = properties != null ? properties : "";
        }
    }

    private static String findOpfPath(EpubArchiveReader archive) throws IOException {
        String containerXml = archive.readEntryText("META-INF/container.xml");
        if (containerXml == null || containerXml.isEmpty()) return null;
        Document doc = Jsoup.parse(containerXml, "", Parser.xmlParser());
        Element rootfile = doc.selectFirst("rootfile[full-path]");
        if (rootfile != null) {
            return EpubArchiveReader.normalizeArchivePath(rootfile.attr("full-path"));
        }
        return null;
    }

    private static Map<String, ManifestItem> parseManifest(Document opfDoc, String opfDir) {
        Map<String, ManifestItem> map = new LinkedHashMap<>();
        Elements items = opfDoc.select("manifest > item");
        for (Element item : items) {
            String id = item.attr("id");
            String href = item.attr("href");
            if (id.isEmpty() || href.isEmpty()) continue;
            String archivePath = EpubArchiveReader.resolveRelativePath(opfDir, href);
            map.put(id, new ManifestItem(
                    id,
                    href,
                    archivePath,
                    item.attr("media-type"),
                    item.attr("properties")
            ));
        }
        return map;
    }

    private static List<String> parseSpinePaths(Document opfDoc, Map<String, ManifestItem> manifestById) {
        List<String> paths = new ArrayList<>();
        Elements spineItems = opfDoc.select("spine > itemref");
        for (Element itemref : spineItems) {
            String idref = itemref.attr("idref");
            ManifestItem item = manifestById.get(idref);
            if (item != null && !item.archivePath.isEmpty()) {
                paths.add(item.archivePath);
            }
        }
        return paths;
    }

    // === Navigation Parsing (EPUB 3 nav.xhtml + Nested EPUB 2 NCX) ===

    private static EpubNavigation parseNavigation(
            EpubArchiveReader archive,
            Document opfDoc,
            Map<String, ManifestItem> manifestById,
            String opfDir
    ) {
        EpubNavigation nav = new EpubNavigation();
        int[] orderCounter = new int[]{1};

        // 1. Prefer EPUB 3 nav.xhtml (manifest item with properties containing "nav")
        ManifestItem navItem = null;
        for (ManifestItem item : manifestById.values()) {
            String[] props = item.properties.trim().split("\\s+");
            for (String p : props) {
                if ("nav".equalsIgnoreCase(p)) {
                    navItem = item;
                    break;
                }
            }
            if (navItem != null) break;
        }

        if (navItem != null) {
            try {
                String navHtml = archive.readEntryText(navItem.archivePath);
                if (navHtml != null && !navHtml.isEmpty()) {
                    Document navDoc = Jsoup.parse(navHtml);
                    Element tocNav = navDoc.selectFirst("nav[epub\\:type~='toc'], nav[type~='toc'], nav#toc, nav.toc, nav");
                    if (tocNav != null) {
                        Element rootOl = tocNav.selectFirst("ol");
                        String navDir = EpubArchiveReader.getParentDirectory(navItem.archivePath);
                        if (rootOl != null) {
                            parseNavOlRecursive(rootOl, navDir, 0, orderCounter, nav.getNavPoints());
                        }
                    }
                }
            } catch (Exception e) {
                safeLogWarn("Error parsing EPUB 3 nav.xhtml: " + e.getMessage());
            }
        }

        if (!nav.isEmpty()) {
            return nav;
        }

        // 2. Fallback to EPUB 2 NCX (recursive nested navPoint support)
        try {
            ManifestItem ncxItem = null;
            Element spine = opfDoc.selectFirst("spine");
            if (spine != null && spine.hasAttr("toc")) {
                ncxItem = manifestById.get(spine.attr("toc"));
            }
            if (ncxItem == null) {
                for (ManifestItem item : manifestById.values()) {
                    if (item.mediaType.toLowerCase(Locale.ROOT).contains("ncx")
                            || item.archivePath.toLowerCase(Locale.ROOT).endsWith(".ncx")) {
                        ncxItem = item;
                        break;
                    }
                }
            }

            if (ncxItem != null) {
                String ncxXml = archive.readEntryText(ncxItem.archivePath);
                if (ncxXml != null && !ncxXml.isEmpty()) {
                    Document ncxDoc = Jsoup.parse(ncxXml, "", Parser.xmlParser());
                    String ncxDir = EpubArchiveReader.getParentDirectory(ncxItem.archivePath);
                    Element navMap = ncxDoc.selectFirst("navMap");
                    if (navMap != null) {
                        parseNcxNavPointsRecursive(navMap, ncxDir, 0, orderCounter, nav.getNavPoints());
                    }
                }
            }
        } catch (Exception e) {
            safeLogWarn("Error parsing EPUB 2 NCX navigation: " + e.getMessage());
        }

        return nav;
    }

    private static void parseNavOlRecursive(
            Element ol,
            String navDir,
            int depth,
            int[] orderCounter,
            List<EpubNavigation.NavPoint> targetList
    ) {
        for (Element li : ol.children()) {
            if (!"li".equalsIgnoreCase(li.tagName())) continue;

            Element link = li.selectFirst("> a[href], > span > a[href]");
            Element nestedOl = li.selectFirst("> ol");

            if (link != null) {
                String label = link.text().trim();
                String resolvedHref = resolveHrefKeepingFragment(navDir, link.attr("href"));
                EpubNavigation.NavPoint np = new EpubNavigation.NavPoint(
                        "nav_" + orderCounter[0],
                        label,
                        resolvedHref,
                        orderCounter[0]++,
                        depth
                );
                if (nestedOl != null) {
                    parseNavOlRecursive(nestedOl, navDir, depth + 1, orderCounter, np.getChildren());
                }
                targetList.add(np);
            } else if (nestedOl != null) {
                parseNavOlRecursive(nestedOl, navDir, depth, orderCounter, targetList);
            }
        }
    }

    private static void parseNcxNavPointsRecursive(
            Element parent,
            String ncxDir,
            int depth,
            int[] orderCounter,
            List<EpubNavigation.NavPoint> targetList
    ) {
        for (Element child : parent.children()) {
            if (!"navPoint".equalsIgnoreCase(child.tagName())) continue;

            String id = child.attr("id");
            Element labelText = child.selectFirst("> navLabel > text");
            Element contentEl = child.selectFirst("> content");
            String label = labelText != null ? labelText.text().trim() : "";
            String src = contentEl != null ? contentEl.attr("src").trim() : "";

            if (!src.isEmpty()) {
                String resolvedHref = resolveHrefKeepingFragment(ncxDir, src);
                EpubNavigation.NavPoint np = new EpubNavigation.NavPoint(
                        id,
                        label,
                        resolvedHref,
                        orderCounter[0]++,
                        depth
                );
                parseNcxNavPointsRecursive(child, ncxDir, depth + 1, orderCounter, np.getChildren());
                targetList.add(np);
            } else {
                parseNcxNavPointsRecursive(child, ncxDir, depth, orderCounter, targetList);
            }
        }
    }

    private static String resolveHrefKeepingFragment(String baseDir, String rawHref) {
        if (rawHref == null || rawHref.isEmpty()) return "";
        int hash = rawHref.indexOf('#');
        String pathPart = hash >= 0 ? rawHref.substring(0, hash) : rawHref;
        String fragmentPart = hash >= 0 ? rawHref.substring(hash) : "";
        String resolvedBase = EpubArchiveReader.resolveRelativePath(baseDir, pathPart);
        return resolvedBase + fragmentPart;
    }

    // === Fragment-Based Chapter Splitting ===

    private static List<EpubNavigation.NavPoint> collectDistinctFragmentNavPoints(
            List<EpubNavigation.NavPoint> navPoints,
            Document doc
    ) {
        List<EpubNavigation.NavPoint> valid = new ArrayList<>();
        Set<String> seenFragments = new HashSet<>();
        Map<String, Element> namedMap = null;
        for (EpubNavigation.NavPoint np : navPoints) {
            String frag = np.getFragment();
            if (frag.isEmpty()) continue;
            if (seenFragments.contains(frag)) continue;
            Element target = doc.getElementById(frag);
            if (target == null) {
                if (namedMap == null) {
                    namedMap = buildNamedElementsMap(doc);
                }
                target = namedMap.get(frag);
            }
            if (target != null) {
                seenFragments.add(frag);
                valid.add(np);
            }
        }
        return valid;
    }

    private static Map<String, Element> buildNamedElementsMap(Document doc) {
        Map<String, Element> map = new HashMap<>();
        if (doc == null) return map;
        for (Element el : doc.select("[name]")) {
            String name = el.attr("name");
            if (!name.isEmpty()) {
                map.putIfAbsent(name, el);
            }
        }
        return map;
    }

    private static List<Chapter> splitDocumentByFragments(
            Document doc,
            List<EpubNavigation.NavPoint> fragmentNavPoints,
            String archivePath,
            String chapterDir,
            Map<String, String> imageMap,
            int startingChapterIdx
    ) {
        List<Chapter> result = new ArrayList<>();
        if (doc == null || doc.body() == null) return result;

        List<HtmlParagraphNormalizer.BlockCandidate> orderedCandidates =
                HtmlParagraphNormalizer.collectCandidates(doc.body(), false);
        if (orderedCandidates.isEmpty()) return result;

        Map<String, Integer> anchorToCandidateIdx = new HashMap<>(orderedCandidates.size());
        for (int i = 0; i < orderedCandidates.size(); i++) {
            for (String anchorId : orderedCandidates.get(i).anchorIds) {
                anchorToCandidateIdx.putIfAbsent(anchorId, i);
            }
        }
        Map<String, Element> lazyNamedMap = null;

        List<int[]> anchorPositions = new ArrayList<>(); // [candidateIndex, navPointIndex]
        for (int i = 0; i < fragmentNavPoints.size(); i++) {
            String frag = fragmentNavPoints.get(i).getFragment();
            Integer mapped = anchorToCandidateIdx.get(frag);
            int candPos;
            if (mapped != null) {
                candPos = mapped;
            } else {
                Element anchorEl = doc.getElementById(frag);
                if (anchorEl == null) {
                    if (lazyNamedMap == null) {
                        lazyNamedMap = buildNamedElementsMap(doc);
                    }
                    anchorEl = lazyNamedMap.get(frag);
                }
                candPos = findCandidatePositionByAnchorText(orderedCandidates, anchorEl);
            }
            if (candPos >= 0) {
                anchorPositions.add(new int[]{candPos, i});
            }
        }

        if (anchorPositions.size() < 2) {
            return result;
        }

        anchorPositions.sort((a, b) -> Integer.compare(a[0], b[0]));
        List<int[]> deduped = new ArrayList<>();
        for (int[] pair : anchorPositions) {
            if (deduped.isEmpty() || deduped.get(deduped.size() - 1)[0] < pair[0]) {
                deduped.add(pair);
            }
        }
        if (deduped.size() < 2) return result;

        int chapOffset = 0;
        for (int i = 0; i < deduped.size(); i++) {
            // Preserve any preface blocks before the first fragment anchor inside the first chapter
            int startBlock = (i == 0) ? 0 : deduped.get(i)[0];
            int endBlock = (i + 1 < deduped.size()) ? deduped.get(i + 1)[0] : orderedCandidates.size();
            EpubNavigation.NavPoint np = fragmentNavPoints.get(deduped.get(i)[1]);

            List<HtmlParagraphNormalizer.BlockCandidate> slice = orderedCandidates.subList(startBlock, endBlock);
            int curChapIdx = startingChapterIdx + chapOffset;
            List<Paragraph> paragraphs = candidatesToParagraphs(slice, curChapIdx, archivePath, chapterDir, imageMap);
            if (paragraphs.isEmpty()) continue;

            Chapter chapter = new Chapter();
            chapter.setChapterIndex(curChapIdx);
            chapter.setTitle(!np.getLabel().isEmpty() ? np.getLabel() : "");
            chapter.setDepth(np.getDepth());
            chapter.setSourceArchivePath(archivePath);
            chapter.setParagraphs(paragraphs);
            result.add(chapter);
            chapOffset++;
        }

        return result;
    }

    private static int findCandidatePositionByAnchorText(
            List<HtmlParagraphNormalizer.BlockCandidate> candidates,
            Element anchorEl
    ) {
        if (anchorEl != null) {
            String anchorText = anchorEl.text().trim();
            if (!anchorText.isEmpty()) {
                for (int i = 0; i < candidates.size(); i++) {
                    if (candidates.get(i).text.contains(anchorText)) {
                        return i;
                    }
                }
            }
        }
        return -1;
    }

    // === Metadata & Cover Resolution ===

    private static final Pattern GENRE_LINE_PATTERN = Pattern.compile(
            "^(?:thể\\s*loại|the\\s*loai|genres?|tags?)\\s*:\\s*(.+)$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern AUTHOR_LINE_PATTERN = Pattern.compile(
            "^(?:tác\\s*giả|tac\\s*gia|author)\\s*:\\s*(.+)$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern DESCRIPTION_LINE_PATTERN = Pattern.compile(
            "^(?:tóm\\s*tắt|giới\\s*thiệu(?:\\s*nội\\s*dung)?|sơ\\s*lược|synopsis|summary|description)\\s*:\\s*(.+)$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern INTRO_CONTENT_LINE_PATTERN = Pattern.compile(
            "^(?:tóm\\s*tắt|giới\\s*thiệu(?:\\s*nội\\s*dung)?|nội\\s*dung|sơ\\s*lược|synopsis|summary|description)\\s*:\\s*(.+)$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern SUMMARY_HEADING_PATTERN = Pattern.compile(
            "^(?:tóm\\s*tắt|giới\\s*thiệu(?:\\s*nội\\s*dung)?|nội\\s*dung|sơ\\s*lược|synopsis|summary|description|about\\s*this\\s*book)\\s*:?$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern METADATA_CREDIT_LINE_PATTERN = Pattern.compile(
            "^(?:tác\\s*giả|tac\\s*gia|author|thể\\s*loại|the\\s*loai|genres?|tags?|người\\s*dịch|nhóm\\s*dịch|nhom\\s*dich|dịch\\s*giả|biên\\s*tập|editor|translator|nguồn|source|convert(?:ed)?(?:\\s*by)?|ebook|chuyển\\s*sang\\s*epub|bản\\s*dịch|tình\\s*trạng|trạng\\s*thái|status|số\\s*chương|cập\\s*nhật|minh\\s*họa|họa\\s*sĩ|illustrator|nhà\\s*xuất\\s*bản|publisher)(?:\\s*[:\\-]|\\s+(?:của|bởi)\\b).*$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );
    private static final Pattern CHAPTER_HEADING_PATTERN = Pattern.compile(
            "^(?:chương|chuong|chapter|hồi|hoi|phần|phan|mục\\s*lục|table\\s*of\\s*contents)\\b.*$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    public static boolean isUsableTitle(String title) {
        if (title == null) return false;
        String t = title.trim();
        if (t.isEmpty()) return false;
        if (t.equalsIgnoreCase("Unknown")
                || t.equalsIgnoreCase("null")
                || t.equalsIgnoreCase("Untitled")
                || t.equalsIgnoreCase("Chưa có tiêu đề")
                || t.equalsIgnoreCase("Không tiêu đề")) {
            return false;
        }
        return !t.matches("(?i)^Sách\\s*#\\d+$");
    }

    public static boolean isUsableAuthor(String author) {
        if (author == null) return false;
        String a = author.trim();
        if (a.isEmpty() || a.contains("@")) return false;
        return !a.equalsIgnoreCase("Unknown")
                && !a.equalsIgnoreCase("null")
                && !a.equalsIgnoreCase("Tác giả chưa xác định")
                && !a.equalsIgnoreCase("Khuyết danh");
    }

    public static boolean isUsableDescription(String description) {
        if (description == null) return false;
        String d = description.trim();
        if (d.isEmpty() || isDividerLine(d)) return false;
        String lower = d.toLowerCase(Locale.ROOT);
        return !lower.equals("unknown")
                && !lower.equals("null")
                && !lower.equals("none")
                && !lower.equals("n/a")
                && !lower.equals("updating")
                && !lower.equals("updating...")
                && !lower.equals("đang cập nhật")
                && !lower.equals("đang cập nhật...")
                && !lower.equals("chưa có mô tả")
                && !lower.equals("chưa có giới thiệu nội dung")
                && !lower.equals("chưa có giới thiệu nội dung.")
                && !lower.equals("mô tả nội dung cuốn sách...")
                && !lower.equals("book description...")
                && !lower.equals("no description available for this book.");
    }

    public static List<String> parseGenreTokens(String raw) {
        List<String> result = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) {
            return result;
        }
        String[] parts = raw.split("[,;|•]");
        Set<String> seenLower = new HashSet<>();
        for (String part : parts) {
            if (part == null) continue;
            String clean = part.trim().replaceAll("^[.,;:]+|[.,;:]+$", "").trim();
            if (clean.isEmpty()) continue;
            String lower = clean.toLowerCase(Locale.ROOT);
            if (seenLower.add(lower)) {
                result.add(clean);
            }
        }
        return result;
    }

    private static EpubMetadata parseMetadataWithFallback(
            EpubArchiveReader archive,
            Document opfDoc,
            Map<String, ManifestItem> manifestById,
            List<String> spineArchivePaths,
            File assetOutputDir
    ) {
        EpubMetadata metadata = new EpubMetadata();
        try {
            Element titleEl = opfDoc.selectFirst("dc\\:title, title");
            if (titleEl != null) {
                String t = titleEl.text().trim();
                if (isUsableTitle(t)) {
                    metadata.setTitle(t, EpubMetadata.Provenance.EPUB_OPF);
                }
            }

            Element authorEl = opfDoc.selectFirst("dc\\:creator, creator");
            if (authorEl != null) {
                String a = authorEl.text().trim();
                if (isUsableAuthor(a)) {
                    metadata.setAuthor(a, EpubMetadata.Provenance.EPUB_OPF);
                }
            }

            for (Element subjectEl : opfDoc.select("dc\\:subject, subject")) {
                metadata.addSubjects(parseGenreTokens(subjectEl.text()));
            }

            Element langEl = opfDoc.selectFirst("dc\\:language, language");
            if (langEl != null) {
                metadata.setLanguage(langEl.text(), EpubMetadata.Provenance.EPUB_OPF);
            }

            Element descEl = opfDoc.selectFirst("dc\\:description, description");
            if (descEl != null) {
                String cleanedDesc = cleanOpfDescription(descEl);
                if (isUsableDescription(cleanedDesc)) {
                    metadata.setDescription(cleanedDesc);
                }
            }

            // Cover Priority Engine: EPUB 3 cover-image -> EPUB 2 meta[name=cover] -> manifest cover -> first spine cover img
            resolveCoverImage(archive, opfDoc, manifestById, spineArchivePaths, assetOutputDir, metadata);

            // Scan front-matter documents for fallback title/author/description and embedded genres (e.g. intro.xhtml)
            Set<String> frontDocs = new LinkedHashSet<>();
            Set<String> titleCandidateDocs = new HashSet<>();
            for (int i = 0; i < Math.min(3, spineArchivePaths.size()); i++) {
                String p = spineArchivePaths.get(i);
                frontDocs.add(p);
                if (i < 2) {
                    titleCandidateDocs.add(p);
                }
            }
            for (ManifestItem item : manifestById.values()) {
                String lowerPath = item.archivePath.toLowerCase(Locale.ROOT);
                String lowerId = item.id.toLowerCase(Locale.ROOT);
                boolean isHtml = item.mediaType.toLowerCase(Locale.ROOT).contains("html")
                        || lowerPath.endsWith(".xhtml")
                        || lowerPath.endsWith(".html")
                        || lowerPath.endsWith(".htm");
                if (!isHtml) continue;
                if (lowerPath.contains("nav.") || lowerPath.contains("toc.") || "nav".equalsIgnoreCase(item.properties)) {
                    continue;
                }
                if (isDedicatedIntroPath(lowerPath, lowerId)
                        || lowerPath.contains("title")) {
                    frontDocs.add(item.archivePath);
                }
            }

            for (String docPath : frontDocs) {
                String html = archive.readEntryText(docPath);
                if (html == null || html.trim().isEmpty()) continue;
                if (html.length() > FRONT_MATTER_MAX_CHARS) {
                    html = html.substring(0, FRONT_MATTER_MAX_CHARS);
                }
                Document doc = Jsoup.parse(html);

                if (metadata.getTitle().isEmpty() && titleCandidateDocs.contains(docPath)) {
                    Element h1 = doc.selectFirst("h1, h2, p.title");
                    if (h1 != null && isUsableTitle(h1.text())) {
                        metadata.setTitle(h1.text().trim(), EpubMetadata.Provenance.EPUB_TITLE_PAGE);
                    }
                }

                extractGenresFromDocument(doc, metadata);

                if (metadata.getAuthor().isEmpty()) {
                    String foundAuthor = extractAuthorFromDocument(doc);
                    if (isUsableAuthor(foundAuthor)) {
                        metadata.setAuthor(foundAuthor, EpubMetadata.Provenance.EPUB_TITLE_PAGE);
                    }
                }

                if (!isUsableDescription(metadata.getDescription())) {
                    String foundDesc = extractDescriptionFromDocument(doc, docPath, metadata.getTitle());
                    if (isUsableDescription(foundDesc)) {
                        metadata.setDescription(foundDesc);
                    }
                }
            }
        } catch (Exception e) {
            safeLogWarn("Metadata extraction fallback error: " + e.getMessage());
        }

        if (metadata.getTitle().isEmpty()) {
            metadata.setTitle("Chưa có tiêu đề", EpubMetadata.Provenance.INFERRED);
        }
        if (metadata.getAuthor().isEmpty()) {
            metadata.setAuthor("Tác giả chưa xác định", EpubMetadata.Provenance.INFERRED);
        }

        return metadata;
    }

    private static boolean isDedicatedIntroPath(String lowerPath, String lowerId) {
        return lowerPath.contains("intro")
                || lowerPath.contains("info")
                || lowerPath.contains("gioithieu")
                || lowerPath.contains("gioi-thieu")
                || lowerPath.contains("gioi_thieu")
                || lowerPath.contains("tomtat")
                || lowerPath.contains("tom-tat")
                || lowerPath.contains("tom_tat")
                || lowerPath.contains("synopsis")
                || lowerPath.contains("summary")
                || lowerPath.contains("description")
                || lowerPath.contains("about")
                || lowerPath.contains("preface")
                || lowerId.contains("intro")
                || lowerId.contains("info")
                || lowerId.contains("synopsis")
                || lowerId.contains("summary");
    }

    private static String cleanOpfDescription(Element descEl) {
        if (descEl == null) return "";
        String rawHtml = descEl.children().isEmpty() ? descEl.text() : descEl.html();
        if (rawHtml == null || rawHtml.trim().isEmpty()) return "";
        Document frag = Jsoup.parseBodyFragment(rawHtml);
        List<String> paragraphs = new ArrayList<>();
        Elements blocks = frag.body().select("p, li, div");
        boolean collectedBlock = false;
        for (Element block : blocks) {
            if (!block.children().select("p, li, div").isEmpty()) {
                continue;
            }
            for (String line : extractBrLines(block)) {
                if (!line.isEmpty() && !isDividerLine(line)) {
                    paragraphs.add(line);
                    collectedBlock = true;
                }
            }
        }
        if (!collectedBlock) {
            for (String line : extractBrLines(frag.body())) {
                if (!line.isEmpty() && !isDividerLine(line)) {
                    paragraphs.add(line);
                }
            }
        }
        if (paragraphs.isEmpty()) {
            String plain = normalizeWhitespaceTrim(frag.body().text());
            return isDividerLine(plain) ? "" : plain;
        }
        return String.join("\n\n", paragraphs).trim();
    }

    private static String extractDescriptionFromDocument(Document doc, String docPath, String knownTitle) {
        if (doc == null || doc.body() == null) return "";
        String lowerPath = docPath != null ? docPath.toLowerCase(Locale.ROOT) : "";
        boolean dedicatedIntro = isDedicatedIntroPath(lowerPath, "");

        if (isTocDocument(doc)) {
            return "";
        }

        // Skip chapter documents unless they explicitly carry an intro summary marker
        Element firstHeading = doc.body().selectFirst("h1, h2, h3");
        if (!dedicatedIntro && firstHeading != null && CHAPTER_HEADING_PATTERN.matcher(firstHeading.text().trim()).matches()) {
            return "";
        }

        // 1. Explicit summary container (.summary-content, .summary-box, .synopsis, .description, etc.)
        Element summaryContainer = doc.body().selectFirst(
                ".summary-content, #summary, #synopsis, #description, .synopsis, .description"
        );
        if (summaryContainer == null) {
            summaryContainer = doc.body().selectFirst(".summary-box, .summary");
        }
        if (summaryContainer != null) {
            String extracted = collectParagraphsFromContainer(summaryContainer, knownTitle);
            if (isUsableDescription(extracted)) {
                return extracted;
            }
        }

        // 2. Explicit summary heading (e.g. <h4>Tóm tắt</h4> followed by sibling paragraphs)
        for (Element heading : doc.body().select("h1, h2, h3, h4, h5, h6, p, div")) {
            if (!heading.children().select("p, div, h1, h2, h3, h4, h5, h6").isEmpty()) {
                continue;
            }
            String hText = normalizeWhitespaceTrim(heading.text());
            if (!SUMMARY_HEADING_PATTERN.matcher(hText).matches()) {
                continue;
            }
            List<String> collected = new ArrayList<>();
            Element sibling = heading.nextElementSibling();
            while (sibling != null) {
                String tag = sibling.tagName().toLowerCase(Locale.ROOT);
                if (tag.matches("h[1-6]")) {
                    break;
                }
                String sibText = collectParagraphsFromContainer(sibling, knownTitle);
                if (!sibText.isEmpty()) {
                    collected.add(sibText);
                }
                sibling = sibling.nextElementSibling();
            }
            String joined = String.join("\n\n", collected).trim();
            if (isUsableDescription(joined)) {
                return joined;
            }
        }

        // 3. Inline summary label (e.g. <p><b>Tóm tắt:</b> ...</p> or <br/>Tóm tắt: ...)
        Pattern inlinePattern = dedicatedIntro ? INTRO_CONTENT_LINE_PATTERN : DESCRIPTION_LINE_PATTERN;
        for (Element el : doc.body().select("p, li, div")) {
            if (!el.children().select("p, li, div").isEmpty()) {
                continue;
            }
            for (String line : extractBrLines(el)) {
                Matcher m = inlinePattern.matcher(line);
                if (m.matches()) {
                    String candidate = normalizeWhitespaceTrim(m.group(1));
                    if (isUsableDescription(candidate) && !isMetadataOrCreditLine(candidate)) {
                        List<String> parts = new ArrayList<>();
                        parts.add(candidate);
                        // Also append subsequent sibling <p> blocks if inside the same non-body container
                        Element parent = el.parent();
                        if ("p".equalsIgnoreCase(el.tagName()) && parent != null && !"body".equalsIgnoreCase(parent.tagName())) {
                            Element sib = el.nextElementSibling();
                            while (sib != null && "p".equalsIgnoreCase(sib.tagName())) {
                                String sibText = normalizeWhitespaceTrim(sib.text());
                                if (!sibText.isEmpty() && !isDividerLine(sibText)
                                        && !isMetadataOrCreditLine(sibText)
                                        && !SUMMARY_HEADING_PATTERN.matcher(sibText).matches()) {
                                    parts.add(sibText);
                                }
                                sib = sib.nextElementSibling();
                            }
                        }
                        return String.join("\n\n", parts).trim();
                    }
                }
            }
        }

        // 4. Dedicated intro/info file fallback: narrative <p> blocks after metadata lines
        if (dedicatedIntro) {
            List<String> narrative = new ArrayList<>();
            for (Element p : doc.body().select("p")) {
                if (!p.children().select("p").isEmpty()) {
                    continue;
                }
                for (String line : extractBrLines(p)) {
                    if (line.isEmpty() || isDividerLine(line)
                            || isMetadataOrCreditLine(line)
                            || SUMMARY_HEADING_PATTERN.matcher(line).matches()) {
                        continue;
                    }
                    if (knownTitle != null && !knownTitle.isEmpty() && line.equalsIgnoreCase(knownTitle.trim())) {
                        continue;
                    }
                    narrative.add(line);
                }
            }
            String joined = String.join("\n\n", narrative).trim();
            if (joined.length() >= 25 && isUsableDescription(joined)) {
                return joined;
            }
        }

        return "";
    }

    private static String collectParagraphsFromContainer(Element container, String knownTitle) {
        if (container == null) return "";
        List<String> paragraphs = new ArrayList<>();
        Elements leafBlocks = container.select("p, li");
        if (!leafBlocks.isEmpty()) {
            for (Element block : leafBlocks) {
                if (!block.children().select("p, li").isEmpty()) {
                    continue;
                }
                for (String line : extractBrLines(block)) {
                    if (line.isEmpty() || isDividerLine(line)
                            || isMetadataOrCreditLine(line)
                            || SUMMARY_HEADING_PATTERN.matcher(line).matches()) {
                        continue;
                    }
                    if (knownTitle != null && !knownTitle.isEmpty() && line.equalsIgnoreCase(knownTitle.trim())) {
                        continue;
                    }
                    paragraphs.add(line);
                }
            }
        } else if (!container.tagName().toLowerCase(Locale.ROOT).matches("h[1-6]")) {
            for (String line : extractBrLines(container)) {
                if (!line.isEmpty() && !isDividerLine(line)
                        && !isMetadataOrCreditLine(line)
                        && !SUMMARY_HEADING_PATTERN.matcher(line).matches()) {
                    paragraphs.add(line);
                }
            }
        }
        return String.join("\n\n", paragraphs).trim();
    }

    private static boolean isTocDocument(Document doc) {
        if (doc == null || doc.body() == null) return false;
        if (doc.selectFirst("nav[epub\\:type~='toc'], nav#toc, nav.toc") != null) {
            return true;
        }
        Elements links = doc.body().select("a[href]");
        if (links.size() < 4) return false;
        String totalText = normalizeWhitespaceTrim(doc.body().text());
        String linkText = normalizeWhitespaceTrim(links.text());
        return !totalText.isEmpty() && linkText.length() >= (totalText.length() * 0.65);
    }

    private static boolean isDividerLine(String line) {
        if (line == null) return true;
        String t = line.trim();
        return t.isEmpty() || t.matches("^[\\-*_=~•·.\\s]{2,}$");
    }

    private static boolean isMetadataOrCreditLine(String line) {
        if (line == null) return false;
        return METADATA_CREDIT_LINE_PATTERN.matcher(line.trim()).matches();
    }

    private static void extractGenresFromDocument(Document doc, EpubMetadata metadata) {
        if (doc == null || metadata == null) return;
        for (Element el : doc.select("p, li, div")) {
            if (!el.children().select("p, li, div").isEmpty()) {
                continue;
            }
            for (String line : extractBrLines(el)) {
                Matcher m = GENRE_LINE_PATTERN.matcher(line);
                if (m.matches()) {
                    metadata.addSubjects(parseGenreTokens(m.group(1)));
                }
            }
        }
    }

    private static String extractAuthorFromDocument(Document doc) {
        if (doc == null) return null;
        for (Element el : doc.select("p, li, div")) {
            if (!el.children().select("p, li, div").isEmpty()) {
                continue;
            }
            for (String line : extractBrLines(el)) {
                Matcher m = AUTHOR_LINE_PATTERN.matcher(line);
                if (m.matches()) {
                    String rawGroup = m.group(1);
                    String candidate = rawGroup != null ? rawGroup.trim() : "";
                    if (isUsableAuthor(candidate)) {
                        return candidate;
                    }
                }
            }
        }
        return null;
    }

    private static List<String> extractBrLines(Element el) {
        List<String> lines = new ArrayList<>();
        if (el == null) return lines;
        StringBuilder current = new StringBuilder();
        collectBrLines(el, current, lines);
        String tail = normalizeWhitespaceTrim(current.toString());
        if (!tail.isEmpty()) {
            lines.add(tail);
        }
        return lines;
    }

    private static void collectBrLines(Node node, StringBuilder current, List<String> lines) {
        for (Node child : node.childNodes()) {
            if (child instanceof TextNode) {
                current.append(((TextNode) child).getWholeText());
            } else if (child instanceof Element) {
                Element childEl = (Element) child;
                if ("br".equalsIgnoreCase(childEl.tagName())) {
                    String line = normalizeWhitespaceTrim(current.toString());
                    if (!line.isEmpty()) {
                        lines.add(line);
                    }
                    current.setLength(0);
                } else {
                    collectBrLines(childEl, current, lines);
                }
            }
        }
    }

    private static String normalizeWhitespaceTrim(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(raw.length());
        boolean lastWasSpace = true;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\f') {
                if (!lastWasSpace) {
                    sb.append(' ');
                    lastWasSpace = true;
                }
            } else {
                sb.append(c);
                lastWasSpace = false;
            }
        }
        int len = sb.length();
        if (len > 0 && sb.charAt(len - 1) == ' ') {
            sb.setLength(len - 1);
        }
        return sb.toString();
    }

    private static void resolveCoverImage(
            EpubArchiveReader archive,
            Document opfDoc,
            Map<String, ManifestItem> manifestById,
            List<String> spineArchivePaths,
            File assetOutputDir,
            EpubMetadata metadata
    ) {
        if (assetOutputDir == null) return;

        String coverArchivePath = null;
        String coverType = "NONE";

        // 1. EPUB 3 manifest property "cover-image"
        for (ManifestItem item : manifestById.values()) {
            String[] props = item.properties.trim().split("\\s+");
            for (String p : props) {
                if ("cover-image".equalsIgnoreCase(p)) {
                    coverArchivePath = item.archivePath;
                    coverType = "EPUB3_PROPERTY";
                    break;
                }
            }
            if (coverArchivePath != null) break;
        }

        // 2. EPUB 2 <meta name="cover" content="cover-id"/>
        if (coverArchivePath == null) {
            Element coverMeta = opfDoc.selectFirst("metadata > meta[name='cover'], meta[name='cover']");
            if (coverMeta != null) {
                String coverId = coverMeta.attr("content").trim();
                ManifestItem item = manifestById.get(coverId);
                if (isImageManifestItem(item)) {
                    coverArchivePath = item.archivePath;
                    coverType = "EPUB2_META";
                } else if (!coverId.isEmpty()) {
                    // Fallback: some EPUBs put href or filename in meta[name=cover] content
                    String opfBase = findOpfDirFromManifest(manifestById);
                    String resolvedCandidate = EpubArchiveReader.resolveRelativePath(opfBase, coverId);
                    for (ManifestItem cand : manifestById.values()) {
                        if (isImageManifestItem(cand) && (cand.archivePath.equalsIgnoreCase(resolvedCandidate)
                                || cand.rawHref.equalsIgnoreCase(coverId)
                                || cand.archivePath.toLowerCase(Locale.ROOT).endsWith("/" + coverId.toLowerCase(Locale.ROOT)))) {
                            coverArchivePath = cand.archivePath;
                            coverType = "EPUB2_META";
                            break;
                        }
                    }
                }
            }
        }

        // 3. Manifest image item whose id or href contains "cover"
        if (coverArchivePath == null) {
            for (ManifestItem item : manifestById.values()) {
                if (isImageManifestItem(item)
                        && (item.id.toLowerCase(Locale.ROOT).contains("cover")
                        || item.archivePath.toLowerCase(Locale.ROOT).contains("cover"))) {
                    coverArchivePath = item.archivePath;
                    coverType = "MANIFEST_HEURISTIC";
                    break;
                }
            }
        }

        // 4. OPF <guide><reference type="cover" href="..."/></guide>
        if (coverArchivePath == null) {
            Element guideCover = opfDoc.selectFirst("guide > reference[type~='cover'][href], reference[type='cover'][href]");
            if (guideCover != null) {
                String href = guideCover.attr("href").trim();
                if (!href.isEmpty()) {
                    String opfBase = findOpfDirFromManifest(manifestById);
                    String refPath = EpubArchiveReader.resolveRelativePath(opfBase, href);
                    if (EpubArchiveReader.isImageFile(refPath.toLowerCase(Locale.ROOT))) {
                        coverArchivePath = refPath;
                        coverType = "OPF_GUIDE";
                    } else {
                        String extractedFromRef = extractFirstImageFromHtmlEntry(archive, refPath);
                        if (extractedFromRef != null) {
                            coverArchivePath = extractedFromRef;
                            coverType = "OPF_GUIDE";
                        }
                    }
                }
            }
        }

        // 5. First image inside the first spine document (title/cover XHTML)
        if (coverArchivePath == null && !spineArchivePaths.isEmpty()) {
            String extractedFromSpine = extractFirstImageFromHtmlEntry(archive, spineArchivePaths.get(0));
            if (extractedFromSpine != null) {
                coverArchivePath = extractedFromSpine;
                coverType = "TITLE_PAGE";
            }
        }

        // If cover points to an SVG wrapper, unwrap inner bitmap <image> if present
        if (coverArchivePath != null && coverArchivePath.toLowerCase(Locale.ROOT).endsWith(".svg")) {
            String innerBitmap = extractFirstImageFromHtmlEntry(archive, coverArchivePath);
            if (innerBitmap != null && !innerBitmap.toLowerCase(Locale.ROOT).endsWith(".svg")) {
                coverArchivePath = innerBitmap;
            }
        }

        if (coverArchivePath != null && !coverArchivePath.isEmpty()) {
            String ext = extractSafeCoverExtension(coverArchivePath);
            File coverFile = new File(assetOutputDir, "cover" + ext);
            cleanupOtherCoverFiles(assetOutputDir, coverFile.getName());
            if (archive.extractEntryToFile(coverArchivePath, coverFile)) {
                metadata.setCoverPath(coverFile.getAbsolutePath());
                metadata.setCoverType(coverType);
            }
        }
    }

    private static boolean isImageManifestItem(ManifestItem item) {
        if (item == null) return false;
        String mt = item.mediaType.toLowerCase(Locale.ROOT);
        if (mt.startsWith("image/") && !mt.contains("svg")) {
            return true;
        }
        String lowerPath = item.archivePath.toLowerCase(Locale.ROOT);
        return EpubArchiveReader.isImageFile(lowerPath) && !lowerPath.endsWith(".svg");
    }

    private static String findOpfDirFromManifest(Map<String, ManifestItem> manifestById) {
        for (ManifestItem item : manifestById.values()) {
            if (item.archivePath != null && item.rawHref != null) {
                String normHref = EpubArchiveReader.normalizeArchivePath(item.rawHref);
                if (!normHref.isEmpty() && item.archivePath.endsWith(normHref)) {
                    int prefixLen = item.archivePath.length() - normHref.length();
                    if (prefixLen > 1 && item.archivePath.charAt(prefixLen - 1) == '/') {
                        return item.archivePath.substring(0, prefixLen - 1);
                    }
                    return "";
                }
            }
        }
        return "";
    }

    private static String extractFirstImageFromHtmlEntry(EpubArchiveReader archive, String entryPath) {
        if (archive == null || entryPath == null || entryPath.isEmpty()) return null;
        try {
            String html = archive.readEntryText(entryPath);
            if (html == null || html.isEmpty()) return null;
            if (html.length() > FRONT_MATTER_MAX_CHARS) {
                html = html.substring(0, FRONT_MATTER_MAX_CHARS);
            }
            Document doc = Jsoup.parse(html);
            String entryDir = EpubArchiveReader.getParentDirectory(entryPath);
            for (Element img : doc.select("img, image")) {
                String src = extractImageSourceAttr(img);
                if (!src.isEmpty() && !src.startsWith("data:") && !src.startsWith("http://") && !src.startsWith("https://")) {
                    return EpubArchiveReader.resolveRelativePath(entryDir, src);
                }
            }
        } catch (IOException ignored) {
        }
        return null;
    }

    private static String extractSafeCoverExtension(String archivePath) {
        int lastSlash = archivePath.lastIndexOf('/');
        int dot = archivePath.lastIndexOf('.');
        if (dot > lastSlash && dot < archivePath.length() - 1) {
            String candidate = archivePath.substring(dot).toLowerCase(Locale.ROOT);
            if (".jpg".equals(candidate) || ".jpeg".equals(candidate) || ".png".equals(candidate)
                    || ".webp".equals(candidate) || ".gif".equals(candidate) || ".bmp".equals(candidate)) {
                return candidate;
            }
        }
        return ".jpg";
    }

    private static void cleanupOtherCoverFiles(File assetOutputDir, String keepFileName) {
        if (assetOutputDir == null || !assetOutputDir.isDirectory()) return;
        File[] files = assetOutputDir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isFile() && f.getName().startsWith("cover.") && !f.getName().equals(keepFileName)) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
    }

    // === Chapter Title & Paragraph Extraction (with Inline Rich-Text Spans) ===

    private static String extractExplicitChapterTitle(
            Document doc,
            EpubNavigation navigation,
            String archivePath,
            EpubSectionClassifier.SectionType sectionType
    ) {
        if (navigation != null) {
            EpubNavigation.NavPoint np = navigation.findByHref(archivePath);
            if (np != null && !np.getLabel().isEmpty()) {
                return np.getLabel();
            }
        }

        for (String tag : new String[]{"h1", "h2", "h3"}) {
            Element h = doc.selectFirst(tag);
            if (h != null && !h.text().trim().isEmpty()) {
                return h.text().trim();
            }
        }

        Element titleEl = doc.selectFirst("title");
        if (titleEl != null) {
            String t = titleEl.text().trim();
            if (!t.isEmpty() && !t.equalsIgnoreCase("Unknown") && !t.equalsIgnoreCase("null")) {
                return t;
            }
        }

        if (sectionType == EpubSectionClassifier.SectionType.INTRODUCTION) {
            return "Giới thiệu";
        } else if (sectionType == EpubSectionClassifier.SectionType.AFTERWORD) {
            return "Sau lời bạt";
        }

        return null;
    }

    private static List<Paragraph> parseParagraphs(
            Element body,
            int chapterIdx,
            String archivePath,
            String chapterDir,
            Map<String, String> imageMap
    ) {
        if (body == null) return new ArrayList<>();
        List<HtmlParagraphNormalizer.BlockCandidate> candidates =
                HtmlParagraphNormalizer.collectCandidates(body, false);
        return candidatesToParagraphs(candidates, chapterIdx, archivePath, chapterDir, imageMap);
    }

    private static List<Paragraph> candidatesToParagraphs(
            List<HtmlParagraphNormalizer.BlockCandidate> candidates,
            int chapterIdx,
            String archivePath,
            String chapterDir,
            Map<String, String> imageMap
    ) {
        List<Paragraph> paragraphs = new ArrayList<>();
        Set<Element> handledImages = new HashSet<>();
        int paraIdx = 0;

        for (HtmlParagraphNormalizer.BlockCandidate candidate : candidates) {
            if ("divider".equals(candidate.kind)) {
                String paragraphId = "chap_" + chapterIdx + "_para_" + paraIdx;
                Paragraph divPara = new Paragraph(paragraphId, paraIdx, "", "divider", new ArrayList<>());
                if (!candidate.anchorIds.isEmpty()) {
                    divPara.setAnchorIds(new ArrayList<>(candidate.anchorIds));
                }
                paragraphs.add(divPara);
                paraIdx++;
                continue;
            }

            if ("image".equals(candidate.kind) && candidate.imageElement != null) {
                if (handledImages.add(candidate.imageElement)) {
                    paraIdx = appendImageParagraph(candidate.imageElement, chapterIdx, paraIdx, chapterDir, imageMap, paragraphs);
                }
                continue;
            }

            if (candidate.text.isEmpty()) continue;

            String paragraphId = "chap_" + chapterIdx + "_para_" + paraIdx;
            List<Sentence> sentences = HtmlParagraphNormalizer.splitSentences(candidate.text);
            List<InlineSpan> resolvedSpans = resolveLinkSpans(candidate.spans, archivePath, chapterDir);
            Paragraph para = new Paragraph(paragraphId, paraIdx, candidate.text, candidate.paragraphType, sentences, resolvedSpans);
            if (!candidate.anchorIds.isEmpty()) {
                para.setAnchorIds(new ArrayList<>(candidate.anchorIds));
            }
            paragraphs.add(para);
            paraIdx++;
        }

        return paragraphs;
    }

    private static List<InlineSpan> resolveLinkSpans(
            List<InlineSpan> spans,
            String archivePath,
            String chapterDir
    ) {
        if (spans == null || spans.isEmpty()) return new ArrayList<>();
        List<InlineSpan> result = new ArrayList<>(spans.size());
        for (InlineSpan span : spans) {
            if (InlineSpan.TYPE_LINK.equals(span.getType()) && span.getTarget() != null) {
                String raw = span.getTarget().trim();
                String resolved = raw;
                if (!raw.isEmpty() && !EpubLinkResolver.isExternalUrl(raw)) {
                    if (raw.startsWith("#")) {
                        resolved = (archivePath != null && !archivePath.isEmpty())
                                ? archivePath + raw
                                : raw;
                    } else {
                        resolved = resolveHrefKeepingFragment(chapterDir, raw);
                    }
                }
                result.add(new InlineSpan(span.getStart(), span.getEnd(), span.getType(), resolved));
            } else {
                result.add(span);
            }
        }
        return result;
    }

    private static int appendImageParagraph(
            Element imgEl,
            int chapterIdx,
            int paraIdx,
            String chapterDir,
            Map<String, String> imageMap,
            List<Paragraph> paragraphs
    ) {
        String rawSrc = extractImageSourceAttr(imgEl);
        if (rawSrc.isEmpty()) return paraIdx;

        String resolved = resolveImageFromMap(rawSrc, chapterDir, imageMap);
        String paragraphId = "chap_" + chapterIdx + "_para_" + paraIdx;
        if (resolved != null) {
            String altText = imgEl.attr("alt");
            if (altText.trim().isEmpty()) altText = "Hình ảnh";
            paragraphs.add(new Paragraph(paragraphId, paraIdx, resolved, altText));
            return paraIdx + 1;
        } else {
            safeLogWarn("Missing image resource: " + rawSrc);
            paragraphs.add(new Paragraph(paragraphId, paraIdx, "[Hình ảnh không khả dụng: " + rawSrc + "]", "center", new ArrayList<>()));
            return paraIdx + 1;
        }
    }

    private static String extractImageSourceAttr(Element imgEl) {
        String src = imgEl.attr("src");
        if (src.isEmpty()) src = imgEl.attr("data-src");
        if (src.isEmpty()) src = imgEl.attr("xlink:href");
        if (src.isEmpty()) src = imgEl.attr("href");
        return src.trim();
    }

    private static String resolveImageFromMap(String rawSrc, String chapterDir, Map<String, String> imageMap) {
        if (imageMap == null || imageMap.isEmpty() || rawSrc == null || rawSrc.isEmpty()) return null;
        if (rawSrc.startsWith("http://") || rawSrc.startsWith("https://") || rawSrc.startsWith("data:")) {
            return rawSrc;
        }

        // 1. Resolve relative to the current chapter's archive directory
        String resolvedRel = EpubArchiveReader.resolveRelativePath(chapterDir, rawSrc);
        String hit = imageMap.get(resolvedRel);
        if (hit != null) return hit;
        hit = imageMap.get(resolvedRel.toLowerCase(Locale.ROOT));
        if (hit != null) return hit;

        // 2. Try normalized rawSrc directly (OPF-relative)
        String normSrc = EpubArchiveReader.normalizeArchivePath(rawSrc);
        hit = imageMap.get(normSrc);
        if (hit != null) return hit;
        hit = imageMap.get(normSrc.toLowerCase(Locale.ROOT));
        if (hit != null) return hit;

        // 3. Fallback by basename
        int slash = normSrc.lastIndexOf('/');
        String fileName = slash >= 0 ? normSrc.substring(slash + 1) : normSrc;
        hit = imageMap.get(fileName);
        if (hit != null) return hit;
        return imageMap.get(fileName.toLowerCase(Locale.ROOT));
    }

    private static void safeLogWarn(String msg) {
        try {
            Log.w(TAG, msg);
        } catch (Throwable ignored) {
        }
    }

    private static void safeLogError(String msg, Throwable t) {
        try {
            Log.e(TAG, msg, t);
        } catch (Throwable ignored) {
        }
    }
}
