package com.example.group12.model;

import java.io.Serializable;

/**
 * Lightweight inline rich-text span aligned to character offsets within Paragraph.fullText.
 * Keeps plain text indices identical for TTS sentence highlighting while preserving EPUB HTML formatting.
 */
public class InlineSpan implements Serializable {

    public static final String TYPE_BOLD = "bold";
    public static final String TYPE_ITALIC = "italic";
    public static final String TYPE_UNDERLINE = "underline";
    public static final String TYPE_STRIKETHROUGH = "strikethrough";
    public static final String TYPE_CODE = "code";
    public static final String TYPE_SUPERSCRIPT = "sup";
    public static final String TYPE_SUBSCRIPT = "sub";
    public static final String TYPE_LINK = "link";

    private int start;
    private int end;
    private String type;
    private String target; // Optional href or footnote anchor target for TYPE_LINK

    public InlineSpan() {
    }

    public InlineSpan(int start, int end, String type) {
        this(start, end, type, null);
    }

    public InlineSpan(int start, int end, String type, String target) {
        this.start = start;
        this.end = end;
        this.type = type;
        this.target = target;
    }

    public int getStart() {
        return start;
    }

    public void setStart(int start) {
        this.start = start;
    }

    public int getEnd() {
        return end;
    }

    public void setEnd(int end) {
        this.end = end;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getTarget() {
        return target;
    }

    public void setTarget(String target) {
        this.target = target;
    }
}
