package com.example.group12.util;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.QuoteSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.text.style.UnderlineSpan;

import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.BlockQuote;
import org.commonmark.node.BulletList;
import org.commonmark.node.Code;
import org.commonmark.node.Emphasis;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.Heading;
import org.commonmark.node.IndentedCodeBlock;
import org.commonmark.node.Link;
import org.commonmark.node.ListItem;
import org.commonmark.node.Node;
import org.commonmark.node.OrderedList;
import org.commonmark.node.Paragraph;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.StrongEmphasis;
import org.commonmark.node.Text;
import org.commonmark.node.ThematicBreak;
import org.commonmark.parser.Parser;

/**
 * Pure-Java Markdown-to-Spannable renderer built on org.commonmark:commonmark.
 * Renders AI summaries, chat replies, and formatted notes without raw Markdown markers.
 */
public final class MarkdownRenderer {

    private static final Parser PARSER = Parser.builder().build();

    private MarkdownRenderer() {
    }

    public static CharSequence render(String markdown) {
        return render(markdown, 0xFF2563EB, 0x2694A3B8);
    }

    public static CharSequence render(String markdown, int accentColor, int codeBgColor) {
        if (markdown == null || markdown.isEmpty()) {
            return "";
        }
        Node document = PARSER.parse(markdown);
        SpannableStringBuilder builder = new SpannableStringBuilder();
        SpannableVisitor visitor = new SpannableVisitor(builder, accentColor, codeBgColor);
        document.accept(visitor);
        // Trim trailing extra newlines
        while (builder.length() > 0 && builder.charAt(builder.length() - 1) == '\n') {
            builder.delete(builder.length() - 1, builder.length());
        }
        return builder;
    }

    private static class SpannableVisitor extends AbstractVisitor {
        private final SpannableStringBuilder sb;
        private final int accentColor;
        private final int codeBgColor;
        private int listDepth = 0;
        private boolean inOrderedList = false;
        private int orderedIndex = 1;

        SpannableVisitor(SpannableStringBuilder sb, int accentColor, int codeBgColor) {
            this.sb = sb;
            this.accentColor = accentColor;
            this.codeBgColor = codeBgColor;
        }

        private void ensureBlankLineBeforeBlock() {
            if (sb.length() == 0) return;
            char last = sb.charAt(sb.length() - 1);
            if (last != '\n') {
                sb.append("\n\n");
            } else if (sb.length() >= 2 && sb.charAt(sb.length() - 2) != '\n') {
                sb.append('\n');
            }
        }

        private void ensureNewLine() {
            if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n') {
                sb.append('\n');
            }
        }

        @Override
        public void visit(Heading heading) {
            ensureBlankLineBeforeBlock();
            int start = sb.length();
            visitChildren(heading);
            int end = sb.length();
            if (end > start) {
                float scale = heading.getLevel() == 1 ? 1.25f : (heading.getLevel() == 2 ? 1.15f : 1.07f);
                sb.setSpan(new RelativeSizeSpan(scale), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            sb.append('\n');
        }

        @Override
        public void visit(Paragraph paragraph) {
            boolean inListItem = paragraph.getParent() instanceof ListItem;
            if (!inListItem) {
                ensureBlankLineBeforeBlock();
            }
            visitChildren(paragraph);
            if (!inListItem) {
                sb.append('\n');
            }
        }

        @Override
        public void visit(Text text) {
            sb.append(text.getLiteral());
        }

        @Override
        public void visit(StrongEmphasis strongEmphasis) {
            int start = sb.length();
            visitChildren(strongEmphasis);
            int end = sb.length();
            if (end > start) {
                sb.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }

        @Override
        public void visit(Emphasis emphasis) {
            int start = sb.length();
            visitChildren(emphasis);
            int end = sb.length();
            if (end > start) {
                sb.setSpan(new StyleSpan(Typeface.ITALIC), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }

        @Override
        public void visit(Code code) {
            int start = sb.length();
            sb.append(' ').append(code.getLiteral()).append(' ');
            int end = sb.length();
            sb.setSpan(new TypefaceSpan("monospace"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new BackgroundColorSpan(codeBgColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }

        @Override
        public void visit(FencedCodeBlock fencedCodeBlock) {
            ensureBlankLineBeforeBlock();
            int start = sb.length();
            String literal = fencedCodeBlock.getLiteral();
            if (literal != null) {
                sb.append(literal.trim());
            }
            int end = sb.length();
            if (end > start) {
                sb.setSpan(new TypefaceSpan("monospace"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new BackgroundColorSpan(codeBgColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            sb.append('\n');
        }

        @Override
        public void visit(IndentedCodeBlock indentedCodeBlock) {
            ensureBlankLineBeforeBlock();
            int start = sb.length();
            String literal = indentedCodeBlock.getLiteral();
            if (literal != null) {
                sb.append(literal.trim());
            }
            int end = sb.length();
            if (end > start) {
                sb.setSpan(new TypefaceSpan("monospace"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new BackgroundColorSpan(codeBgColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            sb.append('\n');
        }

        @Override
        public void visit(BlockQuote blockQuote) {
            ensureBlankLineBeforeBlock();
            int start = sb.length();
            visitChildren(blockQuote);
            int end = sb.length();
            if (end > start) {
                sb.setSpan(new QuoteSpan(accentColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new StyleSpan(Typeface.ITALIC), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            ensureNewLine();
        }

        @Override
        public void visit(BulletList bulletList) {
            boolean prevOrdered = inOrderedList;
            inOrderedList = false;
            listDepth++;
            visitChildren(bulletList);
            listDepth--;
            inOrderedList = prevOrdered;
            ensureNewLine();
        }

        @Override
        public void visit(OrderedList orderedList) {
            boolean prevOrdered = inOrderedList;
            int prevIndex = orderedIndex;
            inOrderedList = true;
            orderedIndex = orderedList.getMarkerStartNumber();
            listDepth++;
            visitChildren(orderedList);
            listDepth--;
            inOrderedList = prevOrdered;
            orderedIndex = prevIndex;
            ensureNewLine();
        }

        @Override
        public void visit(ListItem listItem) {
            ensureNewLine();
            for (int i = 1; i < listDepth; i++) {
                sb.append("   ");
            }
            if (inOrderedList) {
                sb.append(String.valueOf(orderedIndex++)).append(". ");
            } else {
                sb.append("• ");
            }
            visitChildren(listItem);
            ensureNewLine();
        }

        @Override
        public void visit(Link link) {
            int start = sb.length();
            visitChildren(link);
            int end = sb.length();
            if (end > start) {
                sb.setSpan(new ForegroundColorSpan(accentColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new UnderlineSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }

        @Override
        public void visit(ThematicBreak thematicBreak) {
            ensureBlankLineBeforeBlock();
            sb.append("────────────\n");
        }

        @Override
        public void visit(SoftLineBreak softLineBreak) {
            sb.append(' ');
        }

        @Override
        public void visit(HardLineBreak hardLineBreak) {
            sb.append('\n');
        }
    }
}
