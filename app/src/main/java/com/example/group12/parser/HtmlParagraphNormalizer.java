package com.example.group12.parser;

import com.example.group12.model.InlineSpan;
import com.example.group12.model.Sentence;

import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shared DOM-to-Paragraph normalizer for both EPUB XHTML chapters and REST API HTML chapters.
 * Uses recursive container traversal with inline-buffer flushing so nested blocks, mixed content,
 * double <br> breaks, <pre> whitespace, <dl>/<figure>/<table>, and nested lists are preserved cleanly.
 */
final class HtmlParagraphNormalizer {

    // Includes trailing closing quotes/brackets with sentence-ending punctuation
    static final Pattern SENTENCE_PATTERN =
            Pattern.compile("[^.!?…\\n]+[.!?…]+[\"'”’»」』)\\]]*|[^.!?…\\n]+");

    private static final Pattern STRICT_CHAPTER_HEADING_PATTERN = Pattern.compile(
            "^(?:(?:Chương|Chapter|Hồi|Quyển|Prologue|Epilogue|Lời bạt|Lời nói đầu|Mở đầu|Sau lời bạt)"
                    + "(?:\\s+(?:\\d+|[IVXLCDM]+)|\\s*[:\\-–—].*)?"
                    + "|(?:Phần|Part|Tập|Bài|Mục)\\s+(?:\\d+|[IVXLCDM]+)(?:\\s*[:\\-–—.].*)?)$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private static final Set<String> NON_RENDERABLE_TAGS = new HashSet<>();
    private static final Set<String> CONTAINER_TAGS = new HashSet<>();
    private static final Set<String> LEAF_OR_MIXED_BLOCK_TAGS = new HashSet<>();
    private static final Set<String> ALL_BLOCK_TAGS = new HashSet<>();

    static {
        java.util.Collections.addAll(NON_RENDERABLE_TAGS,
                "script", "style", "noscript", "title", "head", "meta", "link");
        java.util.Collections.addAll(CONTAINER_TAGS,
                "body", "div", "section", "header", "footer", "article", "main", "aside",
                "fieldset", "figure", "dl", "table", "thead", "tbody", "tfoot", "tr");
        java.util.Collections.addAll(LEAF_OR_MIXED_BLOCK_TAGS,
                "p", "h1", "h2", "h3", "h4", "h5", "h6", "blockquote", "pre",
                "ul", "ol", "li", "dt", "dd", "figcaption", "caption", "td", "th", "hr");
        ALL_BLOCK_TAGS.addAll(CONTAINER_TAGS);
        ALL_BLOCK_TAGS.addAll(LEAF_OR_MIXED_BLOCK_TAGS);
        ALL_BLOCK_TAGS.add("img");
        ALL_BLOCK_TAGS.add("image");
        ALL_BLOCK_TAGS.add("svg");
        ALL_BLOCK_TAGS.add("picture");
    }

    private HtmlParagraphNormalizer() {
    }

    static class BlockCandidate {
        final String kind; // "text", "pre", "image", "divider"
        final String text;
        final List<InlineSpan> spans;
        final String paragraphType; // "heading", "center", "blockquote", "pre", "body", "image", "divider"
        final Element imageElement;
        final Set<String> anchorIds;

        BlockCandidate(
                String kind,
                String text,
                List<InlineSpan> spans,
                String paragraphType,
                Element imageElement,
                Set<String> anchorIds
        ) {
            this.kind = kind;
            this.text = text != null ? text : "";
            this.spans = spans != null ? spans : new ArrayList<>();
            this.paragraphType = paragraphType != null ? paragraphType : "body";
            this.imageElement = imageElement;
            this.anchorIds = anchorIds != null ? anchorIds : new LinkedHashSet<>();
        }
    }

    static List<BlockCandidate> collectCandidates(Element root, boolean splitSingleLineBreaks) {
        List<BlockCandidate> out = new ArrayList<>();
        if (root == null) return out;
        List<String> pendingAnchors = new ArrayList<>();
        walkContainer(root, false, false, splitSingleLineBreaks, null, pendingAnchors, out);
        return out;
    }

    static List<Sentence> splitSentences(String text) {
        List<Sentence> sentences = new ArrayList<>();
        if (text == null || text.isEmpty()) return sentences;
        int len = text.length();
        int sentIdx = 0;
        int i = 0;

        while (i < len) {
            while (i < len && isSentenceDelimiterOrNewline(text.charAt(i))) {
                i++;
            }
            if (i >= len) break;

            int matchStart = i;
            while (i < len && !isSentenceDelimiterOrNewline(text.charAt(i))) {
                i++;
            }
            if (i < len && isSentencePunct(text.charAt(i))) {
                while (i < len && isSentencePunct(text.charAt(i))) {
                    i++;
                }
                while (i < len && isClosingSentenceTrail(text.charAt(i))) {
                    i++;
                }
            }
            int matchEnd = i;

            int start = matchStart;
            while (start < matchEnd && Character.isWhitespace(text.charAt(start))) {
                start++;
            }
            int end = matchEnd;
            while (end > start && Character.isWhitespace(text.charAt(end - 1))) {
                end--;
            }
            if (end > start) {
                sentences.add(new Sentence(sentIdx++, text.substring(start, end), start, end));
            }
        }
        return sentences;
    }

    private static boolean isSentenceDelimiterOrNewline(char c) {
        return c == '.' || c == '!' || c == '?' || c == '…' || c == '\n';
    }

    private static boolean isClosingSentenceTrail(char c) {
        return c == '"' || c == '\'' || c == '”' || c == '’' || c == '»'
                || c == '」' || c == '』' || c == ')' || c == ']';
    }

    private static void walkContainer(
            Element container,
            boolean insideBlockquote,
            boolean insidePre,
            boolean splitSingleLineBreaks,
            String listPrefixForFirstBlock,
            List<String> pendingAnchors,
            List<BlockCandidate> out
    ) {
        collectAnchorId(container, pendingAnchors);
        if (isHiddenByStyle(container)) return;

        boolean nextQuote = insideBlockquote || "blockquote".equalsIgnoreCase(container.tagName());
        boolean nextPre = insidePre || "pre".equalsIgnoreCase(container.tagName());
        List<Node> inlineBuffer = new ArrayList<>();
        String[] prefixHolder = new String[]{listPrefixForFirstBlock};

        List<Node> children = container.childNodes();
        for (int i = 0; i < children.size(); i++) {
            Node child = children.get(i);
            if (child instanceof TextNode) {
                inlineBuffer.add(child);
                continue;
            }
            if (!(child instanceof Element)) continue;

            Element el = (Element) child;
            String tag = el.normalName();
            if (NON_RENDERABLE_TAGS.contains(tag) || isHiddenByStyle(el)) {
                continue;
            }
            collectAnchorId(el, pendingAnchors);

            if ("br".equals(tag)) {
                int nextNonWs = findNextNonWhitespaceNode(children, i + 1);
                if (nextNonWs >= 0 && children.get(nextNonWs) instanceof Element
                        && "br".equalsIgnoreCase(((Element) children.get(nextNonWs)).tagName())) {
                    // Two or more consecutive <br> act as a paragraph break
                    flushInlineBuffer(
                            inlineBuffer, container, nextQuote, nextPre,
                            splitSingleLineBreaks, prefixHolder, pendingAnchors, out
                    );
                    while (nextNonWs >= 0 && children.get(nextNonWs) instanceof Element
                            && "br".equalsIgnoreCase(((Element) children.get(nextNonWs)).tagName())) {
                        i = nextNonWs;
                        nextNonWs = findNextNonWhitespaceNode(children, i + 1);
                    }
                } else {
                    inlineBuffer.add(el);
                }
                continue;
            }

            if ("hr".equals(tag)) {
                flushInlineBuffer(inlineBuffer, container, nextQuote, nextPre, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
                out.add(new BlockCandidate("divider", "", null, "divider", null, consumeAnchors(pendingAnchors)));
                continue;
            }

            if ("img".equals(tag) || "image".equals(tag)) {
                flushInlineBuffer(inlineBuffer, container, nextQuote, nextPre, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
                out.add(new BlockCandidate("image", "", null, "image", el, consumeAnchors(pendingAnchors)));
                continue;
            }

            if ("svg".equals(tag)) {
                flushInlineBuffer(inlineBuffer, container, nextQuote, nextPre, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
                Element innerImg = el.selectFirst("image[xlink\\:href], image[href], img[src]");
                if (innerImg != null) {
                    out.add(new BlockCandidate("image", "", null, "image", innerImg, consumeAnchors(pendingAnchors)));
                }
                continue;
            }

            if ("picture".equals(tag)) {
                flushInlineBuffer(inlineBuffer, container, nextQuote, nextPre, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
                Element innerImg = el.selectFirst("img[src]");
                if (innerImg != null) {
                    out.add(new BlockCandidate("image", "", null, "image", innerImg, consumeAnchors(pendingAnchors)));
                }
                continue;
            }

            if ("ul".equals(tag) || "ol".equals(tag)) {
                flushInlineBuffer(inlineBuffer, container, nextQuote, nextPre, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
                processList(el, nextQuote, splitSingleLineBreaks, pendingAnchors, out);
                continue;
            }

            if ("pre".equals(tag)) {
                flushInlineBuffer(inlineBuffer, container, nextQuote, nextPre, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
                emitElementAsLeaf(el, nextQuote, true, false, prefixHolder, pendingAnchors, out);
                continue;
            }

            if (tag.startsWith("h") && tag.length() == 2 && Character.isDigit(tag.charAt(1))) {
                flushInlineBuffer(inlineBuffer, container, nextQuote, nextPre, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
                if (hasBlockChildOrImage(el)) {
                    walkContainer(el, nextQuote, nextPre, splitSingleLineBreaks, prefixHolder[0], pendingAnchors, out);
                    prefixHolder[0] = null;
                } else {
                    emitElementAsLeaf(el, nextQuote, nextPre, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
                }
                continue;
            }

            if ("blockquote".equals(tag)) {
                flushInlineBuffer(inlineBuffer, container, nextQuote, nextPre, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
                if (hasBlockChildOrImage(el)) {
                    walkContainer(el, true, nextPre, splitSingleLineBreaks, prefixHolder[0], pendingAnchors, out);
                    prefixHolder[0] = null;
                } else {
                    emitElementAsLeaf(el, true, nextPre, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
                }
                continue;
            }

            if (CONTAINER_TAGS.contains(tag)) {
                flushInlineBuffer(inlineBuffer, container, nextQuote, nextPre, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
                walkContainer(el, nextQuote, nextPre, splitSingleLineBreaks, prefixHolder[0], pendingAnchors, out);
                prefixHolder[0] = null;
                continue;
            }

            if (LEAF_OR_MIXED_BLOCK_TAGS.contains(tag)) {
                flushInlineBuffer(inlineBuffer, container, nextQuote, nextPre, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
                if (hasBlockChildOrImage(el)) {
                    walkContainer(el, nextQuote, nextPre, splitSingleLineBreaks, prefixHolder[0], pendingAnchors, out);
                    prefixHolder[0] = null;
                } else {
                    emitElementAsLeaf(el, nextQuote, nextPre, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
                }
                continue;
            }

            if (hasBlockChildOrImage(el)) {
                flushInlineBuffer(inlineBuffer, container, nextQuote, nextPre, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
                walkContainer(el, nextQuote, nextPre, splitSingleLineBreaks, prefixHolder[0], pendingAnchors, out);
                prefixHolder[0] = null;
                continue;
            }

            // Pure inline element (span, em, strong, a, ...)
            inlineBuffer.add(el);
        }

        flushInlineBuffer(inlineBuffer, container, nextQuote, nextPre, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
    }

    private static void processList(
            Element listEl,
            boolean insideBlockquote,
            boolean splitSingleLineBreaks,
            List<String> pendingAnchors,
            List<BlockCandidate> out
    ) {
        collectAnchorId(listEl, pendingAnchors);
        boolean ordered = "ol".equalsIgnoreCase(listEl.tagName());
        int ordinal = 1;
        String startAttr = listEl.attr("start");
        if (!startAttr.isEmpty()) {
            try {
                ordinal = Integer.parseInt(startAttr.trim());
            } catch (NumberFormatException ignored) {
            }
        }

        for (Element child : listEl.children()) {
            if (!"li".equalsIgnoreCase(child.tagName())) continue;
            if (isHiddenByStyle(child)) continue;

            collectAnchorId(child, pendingAnchors);
            String valAttr = child.attr("value");
            if (!valAttr.isEmpty()) {
                try {
                    ordinal = Integer.parseInt(valAttr.trim());
                } catch (NumberFormatException ignored) {
                }
            }

            String marker = ordered ? (ordinal + ". ") : "• ";
            ordinal++;

            // Process non-nested-list nodes inside <li> first, then recurse into nested <ul>/<ol>
            List<Element> nestedLists = new ArrayList<>();
            List<Node> directNodes = new ArrayList<>();
            for (Node n : child.childNodes()) {
                if (n instanceof Element) {
                    String nTag = ((Element) n).tagName().toLowerCase(Locale.ROOT);
                    if ("ul".equals(nTag) || "ol".equals(nTag)) {
                        nestedLists.add((Element) n);
                        continue;
                    }
                }
                directNodes.add(n);
            }

            if (!directNodes.isEmpty()) {
                String[] prefixHolder = new String[]{marker};
                List<Node> inlineBuffer = new ArrayList<>();
                for (int i = 0; i < directNodes.size(); i++) {
                    Node n = directNodes.get(i);
                    if (n instanceof Element) {
                        Element nel = (Element) n;
                        String nTag = nel.normalName();
                        if (NON_RENDERABLE_TAGS.contains(nTag) || isHiddenByStyle(nel)) continue;
                        collectAnchorId(nel, pendingAnchors);
                        if ("hr".equals(nTag)) {
                            flushInlineBuffer(inlineBuffer, child, insideBlockquote, false, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
                            out.add(new BlockCandidate("divider", "", null, "divider", null, consumeAnchors(pendingAnchors)));
                            continue;
                        }
                        if ("img".equals(nTag) || "image".equals(nTag)) {
                            flushInlineBuffer(inlineBuffer, child, insideBlockquote, false, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
                            out.add(new BlockCandidate("image", "", null, "image", nel, consumeAnchors(pendingAnchors)));
                            continue;
                        }
                        if (CONTAINER_TAGS.contains(nTag) || LEAF_OR_MIXED_BLOCK_TAGS.contains(nTag) || hasBlockChildOrImage(nel)) {
                            flushInlineBuffer(inlineBuffer, child, insideBlockquote, false, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
                            walkContainer(nel, insideBlockquote, false, splitSingleLineBreaks, prefixHolder[0], pendingAnchors, out);
                            prefixHolder[0] = null;
                            continue;
                        }
                    }
                    inlineBuffer.add(n);
                }
                flushInlineBuffer(inlineBuffer, child, insideBlockquote, false, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
            }

            for (Element nested : nestedLists) {
                processList(nested, insideBlockquote, splitSingleLineBreaks, pendingAnchors, out);
            }
        }
    }

    private static void emitElementAsLeaf(
            Element el,
            boolean insideBlockquote,
            boolean preserveWhitespace,
            boolean splitSingleLineBreaks,
            String[] prefixHolder,
            List<String> pendingAnchors,
            List<BlockCandidate> out
    ) {
        ExtractedText extracted = extractInlineContent(el.childNodes(), preserveWhitespace);
        if (extracted.text.isEmpty()) return;

        String type = resolveParagraphType(el, extracted.text, insideBlockquote, preserveWhitespace);
        emitNormalizedParagraphs(extracted, type, preserveWhitespace, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
    }

    private static void flushInlineBuffer(
            List<Node> inlineBuffer,
            Element hostContainer,
            boolean insideBlockquote,
            boolean preserveWhitespace,
            boolean splitSingleLineBreaks,
            String[] prefixHolder,
            List<String> pendingAnchors,
            List<BlockCandidate> out
    ) {
        if (inlineBuffer.isEmpty()) return;
        List<Node> snapshot = new ArrayList<>(inlineBuffer);
        inlineBuffer.clear();

        ExtractedText extracted = extractInlineContent(snapshot, preserveWhitespace);
        if (extracted.text.isEmpty()) return;

        String type = resolveParagraphType(hostContainer, extracted.text, insideBlockquote, preserveWhitespace);
        emitNormalizedParagraphs(extracted, type, preserveWhitespace, splitSingleLineBreaks, prefixHolder, pendingAnchors, out);
    }

    private static void emitNormalizedParagraphs(
            ExtractedText extracted,
            String baseType,
            boolean preserveWhitespace,
            boolean splitSingleLineBreaks,
            String[] prefixHolder,
            List<String> pendingAnchors,
            List<BlockCandidate> out
    ) {
        String text = extracted.text;
        List<InlineSpan> spans = extracted.spans;

        // Apply list marker prefix if present
        String prefix = (prefixHolder != null) ? prefixHolder[0] : null;
        if (prefix != null && !prefix.isEmpty()) {
            prefixHolder[0] = null;
            int shift = prefix.length();
            List<InlineSpan> shifted = new ArrayList<>(spans.size());
            for (InlineSpan s : spans) {
                shifted.add(new InlineSpan(s.getStart() + shift, s.getEnd() + shift, s.getType(), s.getTarget()));
            }
            text = prefix + text;
            spans = shifted;
        }

        // Preserve <pre> intact
        if (preserveWhitespace) {
            out.add(new BlockCandidate("pre", text, spans, "pre", null, consumeAnchors(pendingAnchors)));
            return;
        }

        // Split on explicit blank lines (\n\n+) always; split on single \n when requested (e.g., API web-novel HTML)
        if (text.contains("\n\n") || (splitSingleLineBreaks && text.contains("\n"))) {
            String regex = splitSingleLineBreaks ? "\\n+" : "\\n{2,}";
            Matcher sep = Pattern.compile(regex).matcher(text);
            int cursor = 0;
            boolean emittedAny = false;
            while (sep.find()) {
                int end = sep.start();
                if (end > cursor) {
                    emitTextSubrange(text, spans, cursor, end, baseType, pendingAnchors, out);
                    emittedAny = true;
                }
                cursor = sep.end();
            }
            if (cursor < text.length()) {
                emitTextSubrange(text, spans, cursor, text.length(), baseType, pendingAnchors, out);
                emittedAny = true;
            }
            if (emittedAny) return;
        }

        // For unformatted long web-novel blobs (API chapters with no HTML/newline breaks),
        // split cleanly at quote/dialogue turn boundaries without ever cutting inside open quotes.
        if (splitSingleLineBreaks && "body".equals(baseType) && text.length() > 260 && spans.isEmpty()) {
            List<String> splitChunks = splitUnformattedNovelText(text);
            if (splitChunks.size() > 1) {
                for (String chunk : splitChunks) {
                    out.add(new BlockCandidate("text", chunk, new ArrayList<>(), baseType, null, consumeAnchors(pendingAnchors)));
                }
                return;
            }
        }

        out.add(new BlockCandidate("text", text, spans, baseType, null, consumeAnchors(pendingAnchors)));
    }

    private static void emitTextSubrange(
            String fullText,
            List<InlineSpan> spans,
            int rangeStart,
            int rangeEnd,
            String baseType,
            List<String> pendingAnchors,
            List<BlockCandidate> out
    ) {
        int s = rangeStart;
        int e = rangeEnd;
        while (s < e && Character.isWhitespace(fullText.charAt(s))) s++;
        while (e > s && Character.isWhitespace(fullText.charAt(e - 1))) e--;
        if (e <= s) return;

        String sub = fullText.substring(s, e);
        List<InlineSpan> subSpans = new ArrayList<>();
        for (InlineSpan sp : spans) {
            int ns = Math.max(sp.getStart(), s) - s;
            int ne = Math.min(sp.getEnd(), e) - s;
            if (ne > ns) {
                subSpans.add(new InlineSpan(ns, ne, sp.getType(), sp.getTarget()));
            }
        }
        out.add(new BlockCandidate("text", sub, subSpans, baseType, null, consumeAnchors(pendingAnchors)));
    }

    /**
     * Splits unformatted single-line web-novel blocks at dialogue and natural sentence boundaries
     * while strictly respecting open quotation marks (「...」, 『...』, “...”, "...", (...)).
     */
    static List<String> splitUnformattedNovelText(String text) {
        List<String> result = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) return result;

        String trimmed = text.trim();
        if (trimmed.length() <= 260) {
            result.add(trimmed);
            return result;
        }

        int len = trimmed.length();
        int chunkStart = 0;
        int bracketDepth = 0; // 「...」 or 『...』
        int curlyDepth = 0;   // “...”
        int parenDepth = 0;   // (...)
        boolean inStraightDoubleQuote = false;
        int sentenceCountInRun = 0;

        for (int i = 0; i < len; i++) {
            char c = trimmed.charAt(i);
            if (c == '「' || c == '『') {
                // Break right before an opening dialogue quote if we already have prior text outside quotes
                if (bracketDepth == 0 && curlyDepth == 0 && !inStraightDoubleQuote && parenDepth == 0
                        && i > chunkStart + 12 && Character.isWhitespace(trimmed.charAt(i - 1))) {
                    String piece = trimmed.substring(chunkStart, i).trim();
                    if (!piece.isEmpty()) {
                        result.add(piece);
                        chunkStart = i;
                        sentenceCountInRun = 0;
                    }
                }
                bracketDepth++;
                continue;
            }
            if (c == '」' || c == '』') {
                if (bracketDepth > 0) bracketDepth--;
                // Break right after a closing dialogue quote when followed by whitespace
                if (bracketDepth == 0 && curlyDepth == 0 && !inStraightDoubleQuote && parenDepth == 0
                        && i + 1 < len && Character.isWhitespace(trimmed.charAt(i + 1))) {
                    String piece = trimmed.substring(chunkStart, i + 1).trim();
                    if (!piece.isEmpty()) {
                        result.add(piece);
                        chunkStart = i + 1;
                        while (chunkStart < len && Character.isWhitespace(trimmed.charAt(chunkStart))) {
                            chunkStart++;
                        }
                        i = Math.max(i, chunkStart - 1);
                        sentenceCountInRun = 0;
                    }
                }
                continue;
            }
            if (c == '“') {
                if (bracketDepth == 0 && curlyDepth == 0 && !inStraightDoubleQuote && parenDepth == 0
                        && i > chunkStart + 12 && Character.isWhitespace(trimmed.charAt(i - 1))) {
                    char prevNonWs = previousNonWhitespaceChar(trimmed, i - 1);
                    if (isSentencePunct(prevNonWs) || prevNonWs == ':') {
                        String piece = trimmed.substring(chunkStart, i).trim();
                        if (!piece.isEmpty()) {
                            result.add(piece);
                            chunkStart = i;
                            sentenceCountInRun = 0;
                        }
                    }
                }
                curlyDepth++;
                continue;
            }
            if (c == '”') {
                if (curlyDepth > 0) curlyDepth--;
                if (bracketDepth == 0 && curlyDepth == 0 && !inStraightDoubleQuote && parenDepth == 0
                        && i + 1 < len && Character.isWhitespace(trimmed.charAt(i + 1))) {
                    char prev = i > 0 ? trimmed.charAt(i - 1) : '\0';
                    if (isSentencePunct(prev)) {
                        String piece = trimmed.substring(chunkStart, i + 1).trim();
                        if (!piece.isEmpty()) {
                            result.add(piece);
                            chunkStart = i + 1;
                            while (chunkStart < len && Character.isWhitespace(trimmed.charAt(chunkStart))) {
                                chunkStart++;
                            }
                            i = Math.max(i, chunkStart - 1);
                            sentenceCountInRun = 0;
                        }
                    }
                }
                continue;
            }
            if (c == '"') {
                inStraightDoubleQuote = !inStraightDoubleQuote;
                continue;
            }
            if (c == '(') {
                parenDepth++;
                continue;
            }
            if (c == ')') {
                if (parenDepth > 0) parenDepth--;
                // If closing a translator note right at start of chapter (TN: ...) before narrative
                if (parenDepth == 0 && chunkStart == 0 && i + 1 < len && Character.isWhitespace(trimmed.charAt(i + 1))) {
                    String prefixHead = trimmed.substring(0, i + 1).trim();
                    if (prefixHead.startsWith("Chương ") || prefixHead.startsWith("Chapter ")) {
                        result.add(prefixHead);
                        chunkStart = i + 1;
                        while (chunkStart < len && Character.isWhitespace(trimmed.charAt(chunkStart))) {
                            chunkStart++;
                        }
                        i = Math.max(i, chunkStart - 1);
                        sentenceCountInRun = 0;
                    }
                }
                continue;
            }

            if (isSentencePunct(c)
                    && bracketDepth == 0 && curlyDepth == 0 && !inStraightDoubleQuote && parenDepth == 0) {
                // Skip ellipsis dots until final dot
                if (i + 1 < len && isSentencePunct(trimmed.charAt(i + 1))) {
                    continue;
                }
                if (i + 1 < len && Character.isWhitespace(trimmed.charAt(i + 1))) {
                    sentenceCountInRun++;
                    int runLen = (i + 1) - chunkStart;
                    if (sentenceCountInRun >= 3 && runLen >= 240) {
                        String piece = trimmed.substring(chunkStart, i + 1).trim();
                        if (!piece.isEmpty()) {
                            result.add(piece);
                            chunkStart = i + 1;
                            while (chunkStart < len && Character.isWhitespace(trimmed.charAt(chunkStart))) {
                                chunkStart++;
                            }
                            i = Math.max(i, chunkStart - 1);
                            sentenceCountInRun = 0;
                        }
                    }
                }
            }
        }

        if (chunkStart < len) {
            String tail = trimmed.substring(chunkStart).trim();
            if (!tail.isEmpty()) {
                result.add(tail);
            }
        }
        return result;
    }

    private static char previousNonWhitespaceChar(String s, int idx) {
        for (int k = idx; k >= 0; k--) {
            char c = s.charAt(k);
            if (!Character.isWhitespace(c)) return c;
        }
        return '\0';
    }

    private static boolean isSentencePunct(char c) {
        return c == '.' || c == '!' || c == '?' || c == '…';
    }

    private static String resolveParagraphType(
            Element el,
            String cleanText,
            boolean insideBlockquote,
            boolean preserveWhitespace
    ) {
        if (preserveWhitespace) return "pre";
        if (isHeadingElement(el, cleanText)) return "heading";
        if (insideBlockquote) return "blockquote";
        if (el != null) {
            String styleAttr = el.attr("style").toLowerCase(Locale.ROOT);
            if (styleAttr.contains("text-align: center")
                    || styleAttr.contains("text-align:center")
                    || "center".equalsIgnoreCase(el.attr("align"))) {
                return "center";
            }
        }
        return "body";
    }

    static boolean isHeadingElement(Element el, String text) {
        if (el != null) {
            String tag = el.tagName().toLowerCase(Locale.ROOT);
            if (tag.startsWith("h") && tag.length() == 2 && Character.isDigit(tag.charAt(1))) {
                return true;
            }

            String className = el.className().toLowerCase(Locale.ROOT);
            String id = el.id().toLowerCase(Locale.ROOT);

            boolean isTitleClass = className.contains("title") || className.contains("heading")
                    || className.contains("chaptitle") || className.contains("chap-title") || className.contains("chap_title")
                    || className.contains("chap-header") || className.contains("chap_header")
                    || className.contains("chapter-header") || className.contains("chapter_header")
                    || id.contains("title") || id.contains("heading") || id.contains("chaptitle")
                    || id.contains("chap-title") || id.contains("chap_title");
            if (isTitleClass) {
                return true;
            }
        }

        if (text != null) {
            String trimmed = text.trim();
            if (!trimmed.isEmpty() && trimmed.length() <= 80
                    && !trimmed.endsWith(",") && !trimmed.endsWith(";")) {
                return STRICT_CHAPTER_HEADING_PATTERN.matcher(trimmed).matches();
            }
        }
        return false;
    }

    private static boolean hasBlockChildOrImage(Element el) {
        if (el == null || el.childNodeSize() == 0) return false;
        for (Node child : el.childNodes()) {
            if (child instanceof Element) {
                Element cel = (Element) child;
                String tag = cel.normalName();
                if (ALL_BLOCK_TAGS.contains(tag) || hasBlockChildOrImage(cel)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isHiddenByStyle(Element el) {
        String style = el.attr("style").toLowerCase(Locale.ROOT).replace(" ", "");
        return style.contains("display:none") || el.hasAttr("hidden");
    }

    private static int findNextNonWhitespaceNode(List<Node> nodes, int startIdx) {
        for (int i = startIdx; i < nodes.size(); i++) {
            Node n = nodes.get(i);
            if (n instanceof TextNode) {
                if (!((TextNode) n).getWholeText().trim().isEmpty()) {
                    return i;
                }
            } else {
                return i;
            }
        }
        return -1;
    }

    private static void collectAnchorId(Element el, List<String> pendingAnchors) {
        if (el == null) return;
        String id = el.id();
        if (!id.trim().isEmpty()) {
            pendingAnchors.add(id.trim());
        }
        if ("a".equalsIgnoreCase(el.tagName())) {
            String name = el.attr("name");
            if (!name.trim().isEmpty()) {
                pendingAnchors.add(name.trim());
            }
        }
    }

    private static Set<String> consumeAnchors(List<String> pendingAnchors) {
        if (pendingAnchors.isEmpty()) return new LinkedHashSet<>();
        Set<String> copy = new LinkedHashSet<>(pendingAnchors);
        pendingAnchors.clear();
        return copy;
    }

    // === Inline Extraction ===

    static class ExtractedText {
        final String text;
        final List<InlineSpan> spans;

        ExtractedText(String text, List<InlineSpan> spans) {
            this.text = text;
            this.spans = spans;
        }
    }

    static ExtractedText extractInlineContent(List<Node> nodes, boolean preserveWhitespace) {
        StringBuilder sb = new StringBuilder();
        List<InlineSpan> spans = new ArrayList<>();
        boolean[] lastWasSpace = new boolean[]{!preserveWhitespace};

        for (Node n : nodes) {
            walkInlineNode(n, sb, spans, lastWasSpace, preserveWhitespace);
        }

        if (preserveWhitespace) {
            // Trim only completely blank leading/trailing newlines while preserving indentation
            String raw = sb.toString();
            int start = 0;
            while (start < raw.length() && (raw.charAt(start) == '\n' || raw.charAt(start) == '\r')) {
                start++;
            }
            int end = raw.length();
            while (end > start && (raw.charAt(end - 1) == '\n' || raw.charAt(end - 1) == '\r')) {
                end--;
            }
            String trimmed = raw.substring(start, end);
            if (trimmed.trim().isEmpty()) {
                return new ExtractedText("", new ArrayList<>());
            }
            List<InlineSpan> shifted = adjustSpansAfterTrim(spans, start, trimmed.length(), trimmed);
            return new ExtractedText(trimmed, shifted);
        }

        while (sb.length() > 0 && Character.isWhitespace(sb.charAt(sb.length() - 1))) {
            sb.setLength(sb.length() - 1);
        }

        String text = sb.toString();
        List<InlineSpan> validSpans = adjustSpansAfterTrim(spans, 0, text.length(), text);
        return new ExtractedText(text, validSpans);
    }

    private static List<InlineSpan> adjustSpansAfterTrim(
            List<InlineSpan> spans,
            int offsetShift,
            int maxLen,
            String text
    ) {
        List<InlineSpan> validSpans = new ArrayList<>();
        for (InlineSpan span : spans) {
            int start = Math.max(0, Math.min(span.getStart() - offsetShift, maxLen));
            int end = Math.max(0, Math.min(span.getEnd() - offsetShift, maxLen));
            while (start < end && Character.isWhitespace(text.charAt(start))) start++;
            while (end > start && Character.isWhitespace(text.charAt(end - 1))) end--;
            if (end > start) {
                validSpans.add(new InlineSpan(start, end, span.getType(), span.getTarget()));
            }
        }
        return validSpans;
    }

    private static void walkInlineNode(
            Node node,
            StringBuilder sb,
            List<InlineSpan> spans,
            boolean[] lastWasSpace,
            boolean preserveWhitespace
    ) {
        if (node instanceof TextNode) {
            String raw = ((TextNode) node).getWholeText();
            if (preserveWhitespace) {
                sb.append(raw.replace("\r\n", "\n").replace('\r', '\n'));
                return;
            }
            for (int i = 0; i < raw.length(); i++) {
                char c = raw.charAt(i);
                if (c == '\u00A0' || Character.isWhitespace(c)) {
                    if (!lastWasSpace[0]) {
                        sb.append(' ');
                        lastWasSpace[0] = true;
                    }
                } else {
                    sb.append(c);
                    lastWasSpace[0] = false;
                }
            }
        } else if (node instanceof Element) {
            Element el = (Element) node;
            String tag = el.normalName();
            if (NON_RENDERABLE_TAGS.contains(tag) || "svg".equals(tag) || isHiddenByStyle(el)) {
                return;
            }
            if ("br".equals(tag)) {
                if (!preserveWhitespace && sb.length() > 0 && sb.charAt(sb.length() - 1) == ' ') {
                    sb.setLength(sb.length() - 1);
                }
                if (preserveWhitespace) {
                    sb.append('\n');
                } else if (sb.length() > 0) {
                    int len = sb.length();
                    boolean alreadyDoubleBreak = len >= 2 && sb.charAt(len - 1) == '\n' && sb.charAt(len - 2) == '\n';
                    if (!alreadyDoubleBreak) {
                        sb.append('\n');
                    }
                }
                lastWasSpace[0] = true;
                return;
            }

            int start = sb.length();
            for (Node child : el.childNodes()) {
                walkInlineNode(child, sb, spans, lastWasSpace, preserveWhitespace);
            }
            int end = sb.length();

            if (end > start) {
                recordInlineSpansForElement(el, tag, start, end, spans);
            }
        }
    }

    private static void recordInlineSpansForElement(
            Element el,
            String tag,
            int start,
            int end,
            List<InlineSpan> spans
    ) {
        switch (tag) {
            case "strong":
            case "b":
                spans.add(new InlineSpan(start, end, InlineSpan.TYPE_BOLD));
                break;
            case "em":
            case "i":
            case "cite":
                spans.add(new InlineSpan(start, end, InlineSpan.TYPE_ITALIC));
                break;
            case "u":
            case "ins":
                spans.add(new InlineSpan(start, end, InlineSpan.TYPE_UNDERLINE));
                break;
            case "s":
            case "del":
            case "strike":
                spans.add(new InlineSpan(start, end, InlineSpan.TYPE_STRIKETHROUGH));
                break;
            case "code":
            case "tt":
            case "kbd":
                spans.add(new InlineSpan(start, end, InlineSpan.TYPE_CODE));
                break;
            case "sup":
                spans.add(new InlineSpan(start, end, InlineSpan.TYPE_SUPERSCRIPT));
                break;
            case "sub":
                spans.add(new InlineSpan(start, end, InlineSpan.TYPE_SUBSCRIPT));
                break;
            case "a":
                String href = el.attr("href");
                if (!href.isEmpty()) {
                    spans.add(new InlineSpan(start, end, InlineSpan.TYPE_LINK, href));
                }
                break;
            default:
                String style = el.attr("style").toLowerCase(Locale.ROOT);
                if (style.contains("font-weight:bold") || style.contains("font-weight: bold") || style.contains("font-weight: 700")) {
                    spans.add(new InlineSpan(start, end, InlineSpan.TYPE_BOLD));
                }
                if (style.contains("font-style:italic") || style.contains("font-style: italic")) {
                    spans.add(new InlineSpan(start, end, InlineSpan.TYPE_ITALIC));
                }
                if (style.contains("text-decoration:underline") || style.contains("text-decoration: underline")) {
                    spans.add(new InlineSpan(start, end, InlineSpan.TYPE_UNDERLINE));
                }
                if (style.contains("line-through")) {
                    spans.add(new InlineSpan(start, end, InlineSpan.TYPE_STRIKETHROUGH));
                }
                break;
        }
    }
}
