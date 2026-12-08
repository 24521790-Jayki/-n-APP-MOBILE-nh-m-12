package com.example.group12.ui.reader;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.style.BackgroundColorSpan;
import android.text.style.CharacterStyle;
import android.text.style.ForegroundColorSpan;
import android.text.style.LeadingMarginSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.SubscriptSpan;
import android.text.style.SuperscriptSpan;
import android.text.style.TypefaceSpan;
import android.text.style.UnderlineSpan;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.example.group12.db.entity.HighlightEntity;
import com.example.group12.model.InlineSpan;
import com.example.group12.model.Paragraph;
import com.example.group12.repository.FontsRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java viewport paginator built on Android StaticLayout.
 * Splits chapter paragraphs into screen-sized PageItems honoring font size, custom typeface,
 * line spacing, margins, paragraph spacing, inline spans, images, and user highlights.
 */
public final class TextPaginator {

    public static final class LinkTargetSpan extends CharacterStyle {
        private final String target;

        public LinkTargetSpan(String target) {
            this.target = target != null ? target : "";
        }

        public String getTarget() {
            return target;
        }

        @Override
        public void updateDrawState(TextPaint tp) {
            // Color and underline are applied by ForegroundColorSpan and UnderlineSpan
        }
    }

    public static String findLinkTargetAtTouch(TextView widget, MotionEvent event) {
        if (widget == null || event == null) return null;
        return findLinkTargetAtLocalPoint(widget, event.getX(), event.getY());
    }

    public static String findLinkTargetAtLocalPoint(TextView widget, float rawLocalX, float rawLocalY) {
        if (widget == null) return null;
        CharSequence text = widget.getText();
        if (!(text instanceof Spanned)) return null;
        Layout layout = widget.getLayout();
        if (layout == null) return null;

        int x = (int) rawLocalX - widget.getTotalPaddingLeft() + widget.getScrollX();
        int y = (int) rawLocalY - widget.getTotalPaddingTop() + widget.getScrollY();
        if (y < 0 || y > layout.getHeight()) return null;

        int line = layout.getLineForVertical(y);
        if (x < layout.getLineLeft(line) || x > layout.getLineRight(line)) return null;

        int offset = layout.getOffsetForHorizontal(line, x);
        Spanned spanned = (Spanned) text;
        LinkTargetSpan[] links = spanned.getSpans(offset, offset, LinkTargetSpan.class);
        if (links != null && links.length > 0) {
            String target = links[0].getTarget();
            return target.isEmpty() ? null : target;
        }
        return null;
    }

    public static class PageSlice {
        public final int paragraphIndex;
        public final String paragraphType;
        public final CharSequence text;
        public final String imageUrl;
        public final String imageAltText;
        public final boolean isContinuation;
        public final int charStart;
        public final int charEnd;
        public final boolean isTranslatedOverride;

        public PageSlice(int paragraphIndex, String paragraphType, CharSequence text, boolean isContinuation) {
            this(paragraphIndex, paragraphType, text, isContinuation,
                    0, text != null ? text.length() : 0, false);
        }

        public PageSlice(
                int paragraphIndex,
                String paragraphType,
                CharSequence text,
                boolean isContinuation,
                int charStart,
                int charEnd,
                boolean isTranslatedOverride
        ) {
            this.paragraphIndex = paragraphIndex;
            this.paragraphType = paragraphType;
            this.text = text;
            this.imageUrl = null;
            this.imageAltText = null;
            this.isContinuation = isContinuation;
            this.charStart = charStart;
            this.charEnd = charEnd;
            this.isTranslatedOverride = isTranslatedOverride;
        }

        public static PageSlice forImage(int paragraphIndex, String imageUrl, String altText) {
            return new PageSlice(paragraphIndex, imageUrl, altText);
        }

        private PageSlice(int paragraphIndex, String imageUrl, String altText) {
            this.paragraphIndex = paragraphIndex;
            this.paragraphType = "image";
            this.text = "";
            this.imageUrl = imageUrl;
            this.imageAltText = altText;
            this.isContinuation = false;
            this.charStart = 0;
            this.charEnd = 0;
            this.isTranslatedOverride = false;
        }
    }

    public static class PageItem {
        public final int pageIndex;
        public final int startParagraphIndex;
        public final int endParagraphIndex;
        public final List<PageSlice> slices;

        public PageItem(int pageIndex, int startParagraphIndex, int endParagraphIndex, List<PageSlice> slices) {
            this.pageIndex = pageIndex;
            this.startParagraphIndex = startParagraphIndex;
            this.endParagraphIndex = endParagraphIndex;
            this.slices = slices;
        }
    }

    private TextPaginator() {
    }

    public static List<PageItem> paginate(
            Context context,
            List<Paragraph> paragraphs,
            int viewportWidthPx,
            int viewportHeightPx,
            ReaderStyleConfig config,
            Map<Integer, List<HighlightEntity>> highlightsByPara,
            @Nullable Map<Integer, String> translatedOverrides
    ) {
        List<PageItem> pages = new ArrayList<>();
        if (paragraphs == null || paragraphs.isEmpty() || viewportWidthPx <= 0 || viewportHeightPx <= 0) {
            return pages;
        }

        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        int marginPx = dpToPx(dm, config.horizontalMarginDp);
        int contentWidthPx = Math.max(120, viewportWidthPx - marginPx * 2);
        int usableHeightPx = Math.max(200, viewportHeightPx - dpToPx(dm, 24));
        int paraSpacingPx = dpToPx(dm, config.paragraphSpacingDp);

        Typeface baseTypeface = FontsRepository.resolveTypeface(config.fontKey);

        List<PageSlice> currentSlices = new ArrayList<>();
        int currentHeight = 0;
        int currentStartPara = -1;
        int currentEndPara = -1;

        for (int i = 0; i < paragraphs.size(); i++) {
            Paragraph para = paragraphs.get(i);
            String type = para.getParagraphType() != null ? para.getParagraphType() : "body";

            if ("image".equals(type)) {
                int estimatedImgHeight = Math.min((int) (usableHeightPx * 0.65f), dpToPx(dm, 320));
                if (!currentSlices.isEmpty() && currentHeight + estimatedImgHeight > usableHeightPx) {
                    pages.add(new PageItem(pages.size(), currentStartPara, currentEndPara, currentSlices));
                    currentSlices = new ArrayList<>();
                    currentHeight = 0;
                    currentStartPara = -1;
                }
                if (currentStartPara == -1) currentStartPara = i;
                currentEndPara = i;
                currentSlices.add(PageSlice.forImage(i, para.getImageUrl(), para.getImageAltText()));
                currentHeight += estimatedImgHeight + paraSpacingPx;
                continue;
            }

            if ("divider".equals(type)) {
                int divHeight = dpToPx(dm, 28);
                if (!currentSlices.isEmpty() && currentHeight + divHeight > usableHeightPx) {
                    pages.add(new PageItem(pages.size(), currentStartPara, currentEndPara, currentSlices));
                    currentSlices = new ArrayList<>();
                    currentHeight = 0;
                    currentStartPara = -1;
                }
                if (currentStartPara == -1) currentStartPara = i;
                currentEndPara = i;
                currentSlices.add(new PageSlice(i, "divider", "", false));
                currentHeight += divHeight;
                continue;
            }

            String overrideText = (translatedOverrides != null) ? translatedOverrides.get(i) : null;
            boolean hasOverride = overrideText != null && !overrideText.trim().isEmpty();
            String fullText = hasOverride ? overrideText : para.getFullText();
            if (fullText == null || fullText.isEmpty()) continue;

            SpannableStringBuilder styledText = hasOverride
                    ? new SpannableStringBuilder(overrideText)
                    : buildStyledText(
                            para,
                            highlightsByPara != null ? highlightsByPara.get(i) : null,
                            config.accentColor
                    );

            // Include first-line indent in StaticLayout measurement so page height matches rendered TextView
            if ("body".equals(type) && config.firstLineIndent && styledText.length() > 0) {
                float fontSizePx = TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_SP,
                        18f * config.fontScale,
                        dm
                );
                styledText.setSpan(
                        new LeadingMarginSpan.Standard((int) (fontSizePx * 1.5f), 0),
                        0, styledText.length(),
                        Spanned.SPAN_INCLUSIVE_INCLUSIVE
                );
            }

            TextPaint paint = createPaint(dm, type, config, baseTypeface);
            int extraVerticalPadding = "heading".equals(type) ? dpToPx(dm, 24) : paraSpacingPx;
            int measureWidth = "blockquote".equals(type) ? Math.max(100, contentWidthPx - dpToPx(dm, 24)) : contentWidthPx;

            StaticLayout layout = StaticLayout.Builder
                    .obtain(styledText, 0, styledText.length(), paint, measureWidth)
                    .setAlignment("heading".equals(type) || "center".equals(type)
                            ? Layout.Alignment.ALIGN_CENTER
                            : Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(0f, config.lineSpacingMultiplier)
                    .setIncludePad(true)
                    .build();

            int totalLines = layout.getLineCount();
            int startLine = 0;
            boolean continuation = false;

            while (startLine < totalLines) {
                int availableHeight = usableHeightPx - currentHeight - (continuation ? 0 : extraVerticalPadding);
                int firstLineHeight = layout.getLineBottom(startLine) - layout.getLineTop(startLine);

                if (!currentSlices.isEmpty() && firstLineHeight > availableHeight) {
                    pages.add(new PageItem(pages.size(), currentStartPara, currentEndPara, currentSlices));
                    currentSlices = new ArrayList<>();
                    currentHeight = 0;
                    currentStartPara = -1;
                    availableHeight = usableHeightPx - (continuation ? 0 : extraVerticalPadding);
                }

                int topY = layout.getLineTop(startLine);
                int endLine = startLine;
                while (endLine < totalLines) {
                    int blockHeight = layout.getLineBottom(endLine) - topY;
                    if (blockHeight > availableHeight && endLine > startLine) {
                        break;
                    }
                    endLine++;
                }
                if (endLine == startLine) {
                    endLine = startLine + 1; // Always make forward progress
                }

                int charStart = layout.getLineStart(startLine);
                int charEnd = layout.getLineEnd(endLine - 1);
                CharSequence sliceChars = styledText.subSequence(charStart, charEnd);
                // Trim trailing newline on split boundary
                while (sliceChars.length() > 0 && sliceChars.charAt(sliceChars.length() - 1) == '\n') {
                    sliceChars = sliceChars.subSequence(0, sliceChars.length() - 1);
                }

                int consumedHeight = layout.getLineBottom(endLine - 1) - topY + (endLine == totalLines ? extraVerticalPadding : 0);
                if (currentStartPara == -1) currentStartPara = i;
                currentEndPara = i;
                currentSlices.add(new PageSlice(i, type, sliceChars, continuation, charStart, charEnd, hasOverride));
                currentHeight += consumedHeight;

                startLine = endLine;
                continuation = true;

                if (startLine < totalLines) {
                    pages.add(new PageItem(pages.size(), currentStartPara, currentEndPara, currentSlices));
                    currentSlices = new ArrayList<>();
                    currentHeight = 0;
                    currentStartPara = -1;
                }
            }
        }

        if (!currentSlices.isEmpty()) {
            pages.add(new PageItem(pages.size(), currentStartPara, currentEndPara, currentSlices));
        }

        return pages;
    }

    public static int findPageIndexForPosition(
            List<PageItem> pages,
            int paragraphIndex,
            int sentenceCharStart
    ) {
        if (pages == null || pages.isEmpty()) return 0;
        int safePara = Math.max(0, paragraphIndex);
        int firstMatchingPage = -1;
        int lastMatchingPage = -1;

        for (int i = 0; i < pages.size(); i++) {
            PageItem p = pages.get(i);
            if (safePara < p.startParagraphIndex || safePara > p.endParagraphIndex) {
                continue;
            }
            if (p.slices == null || p.slices.isEmpty()) {
                if (firstMatchingPage == -1) firstMatchingPage = i;
                lastMatchingPage = i;
                continue;
            }
            for (PageSlice slice : p.slices) {
                if (slice.paragraphIndex != safePara) continue;
                if (firstMatchingPage == -1) firstMatchingPage = i;
                lastMatchingPage = i;
                if (sentenceCharStart < 0 || slice.isTranslatedOverride) {
                    return firstMatchingPage;
                }
                if (sentenceCharStart >= slice.charStart && sentenceCharStart < slice.charEnd) {
                    return i;
                }
            }
        }

        if (lastMatchingPage != -1) {
            return lastMatchingPage;
        }

        for (int i = 0; i < pages.size(); i++) {
            if (pages.get(i).endParagraphIndex >= safePara) {
                return i;
            }
        }
        return pages.size() - 1;
    }

    public static SpannableStringBuilder buildStyledText(
            Paragraph para,
            List<HighlightEntity> highlights,
            int linkColor
    ) {
        String text = para.getFullText() != null ? para.getFullText() : "";
        SpannableStringBuilder ssb = new SpannableStringBuilder(text);
        int len = ssb.length();
        if (len == 0) return ssb;

        // Apply inline EPUB HTML spans
        List<InlineSpan> inlineSpans = para.getInlineSpans();
        for (InlineSpan span : inlineSpans) {
            int s = Math.max(0, Math.min(span.getStart(), len));
            int e = Math.max(0, Math.min(span.getEnd(), len));
            if (e <= s || span.getType() == null) continue;
            switch (span.getType()) {
                case InlineSpan.TYPE_BOLD:
                    ssb.setSpan(new StyleSpan(Typeface.BOLD), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                case InlineSpan.TYPE_ITALIC:
                    ssb.setSpan(new StyleSpan(Typeface.ITALIC), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                case InlineSpan.TYPE_UNDERLINE:
                    ssb.setSpan(new UnderlineSpan(), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                case InlineSpan.TYPE_STRIKETHROUGH:
                    ssb.setSpan(new StrikethroughSpan(), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                case InlineSpan.TYPE_CODE:
                    ssb.setSpan(new TypefaceSpan("monospace"), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    ssb.setSpan(new RelativeSizeSpan(0.92f), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                case InlineSpan.TYPE_SUPERSCRIPT:
                    ssb.setSpan(new SuperscriptSpan(), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    ssb.setSpan(new RelativeSizeSpan(0.75f), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                case InlineSpan.TYPE_SUBSCRIPT:
                    ssb.setSpan(new SubscriptSpan(), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    ssb.setSpan(new RelativeSizeSpan(0.75f), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                case InlineSpan.TYPE_LINK:
                    ssb.setSpan(new ForegroundColorSpan(linkColor), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    ssb.setSpan(new UnderlineSpan(), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    if (span.getTarget() != null && !span.getTarget().trim().isEmpty()) {
                        ssb.setSpan(new LinkTargetSpan(span.getTarget().trim()), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    break;
                default:
                    break;
            }
        }

        // Apply saved user highlights
        if (highlights != null) {
            for (HighlightEntity hl : highlights) {
                int s = Math.max(0, Math.min(hl.getCharStart(), len));
                int e = Math.max(0, Math.min(hl.getCharEnd(), len));
                if (e > s) {
                    int color;
                    try {
                        color = Color.parseColor(hl.getColorHex());
                    } catch (Exception ex) {
                        color = Color.parseColor(HighlightEntity.COLOR_YELLOW);
                    }
                    ssb.setSpan(new BackgroundColorSpan(color), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
        }

        return ssb;
    }

    private static TextPaint createPaint(DisplayMetrics dm, String type, ReaderStyleConfig config, Typeface baseTypeface) {
        TextPaint paint = new TextPaint();
        paint.setAntiAlias(true);
        float sp;
        int style = Typeface.NORMAL;
        if ("heading".equals(type)) {
            sp = 23f * config.fontScale;
            style = Typeface.BOLD;
        } else if ("center".equals(type) || "blockquote".equals(type)) {
            sp = 16.5f * config.fontScale;
            style = Typeface.ITALIC;
        } else if ("pre".equals(type)) {
            sp = 15f * config.fontScale;
            paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, dm));
            paint.setTypeface(Typeface.MONOSPACE);
            return paint;
        } else {
            sp = 18f * config.fontScale;
        }
        paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, dm));
        paint.setTypeface(Typeface.create(baseTypeface, style));
        return paint;
    }

    private static int dpToPx(DisplayMetrics dm, int dp) {
        return Math.round(dp * dm.density);
    }
}
