package com.example.group12.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

// Mo hinh du lieu cho mot doan van trong chuong sach
public class Paragraph implements Serializable {
    private String paragraphId; // VD: "chap_1_para_3"
    private int paragraphIndex;
    private String fullText;
    private String paragraphType = "body"; // "heading", "center", "body", "blockquote", "image", "divider"
    private List<Sentence> sentences;
    private List<InlineSpan> inlineSpans;
    private String imageUrl; // For image paragraphs (disk file path, HTTP URL, or legacy base64)
    private String imageAltText; // Alt text for accessibility
    private List<String> anchorIds = new ArrayList<>();

    public Paragraph() {
        this.sentences = new ArrayList<>();
        this.inlineSpans = new ArrayList<>();
    }

    public Paragraph(String paragraphId, int paragraphIndex, String fullText, List<Sentence> sentences) {
        this.paragraphId = paragraphId;
        this.paragraphIndex = paragraphIndex;
        this.fullText = fullText;
        this.sentences = sentences != null ? sentences : new ArrayList<>();
        this.inlineSpans = new ArrayList<>();
    }

    public Paragraph(String paragraphId, int paragraphIndex, String fullText, String paragraphType, List<Sentence> sentences) {
        this.paragraphId = paragraphId;
        this.paragraphIndex = paragraphIndex;
        this.fullText = fullText;
        this.paragraphType = paragraphType != null ? paragraphType : "body";
        this.sentences = sentences != null ? sentences : new ArrayList<>();
        this.inlineSpans = new ArrayList<>();
    }

    public Paragraph(String paragraphId, int paragraphIndex, String fullText, String paragraphType,
                     List<Sentence> sentences, List<InlineSpan> inlineSpans) {
        this.paragraphId = paragraphId;
        this.paragraphIndex = paragraphIndex;
        this.fullText = fullText;
        this.paragraphType = paragraphType != null ? paragraphType : "body";
        this.sentences = sentences != null ? sentences : new ArrayList<>();
        this.inlineSpans = inlineSpans != null ? inlineSpans : new ArrayList<>();
    }

    // Constructor for image paragraphs
    public Paragraph(String paragraphId, int paragraphIndex, String imageUrl, String imageAltText) {
        this.paragraphId = paragraphId;
        this.paragraphIndex = paragraphIndex;
        this.fullText = "";
        this.paragraphType = "image";
        this.sentences = new ArrayList<>();
        this.inlineSpans = new ArrayList<>();
        this.imageUrl = imageUrl;
        this.imageAltText = imageAltText;
    }

    public String getParagraphId() { return paragraphId; }
    public void setParagraphId(String paragraphId) { this.paragraphId = paragraphId; }

    public int getParagraphIndex() { return paragraphIndex; }
    public void setParagraphIndex(int paragraphIndex) { this.paragraphIndex = paragraphIndex; }

    public String getFullText() { return fullText; }
    public void setFullText(String fullText) { this.fullText = fullText; }

    public String getParagraphType() { return paragraphType; }
    public void setParagraphType(String paragraphType) { this.paragraphType = paragraphType; }

    public List<Sentence> getSentences() { return sentences; }
    public void setSentences(List<Sentence> sentences) { this.sentences = sentences; }

    public List<InlineSpan> getInlineSpans() {
        return inlineSpans != null ? inlineSpans : new ArrayList<>();
    }
    public void setInlineSpans(List<InlineSpan> inlineSpans) {
        this.inlineSpans = inlineSpans != null ? inlineSpans : new ArrayList<>();
    }

    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }

    public String getImageAltText() { return imageAltText; }
    public void setImageAltText(String imageAltText) { this.imageAltText = imageAltText; }

    public List<String> getAnchorIds() {
        return anchorIds != null ? anchorIds : new ArrayList<>();
    }
    public void setAnchorIds(List<String> anchorIds) {
        this.anchorIds = anchorIds != null ? anchorIds : new ArrayList<>();
    }
}
