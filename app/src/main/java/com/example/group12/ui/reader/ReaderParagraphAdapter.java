package com.example.group12.ui.reader;

import android.graphics.Color;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.LeadingMarginSpan;
import android.util.TypedValue;
import android.view.ActionMode;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.group12.R;
import com.example.group12.model.Paragraph;
import com.example.group12.model.Sentence;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;

// Adapter hien thi danh sach cac doan van (Paragraph) trong RecyclerView
// Ho tro highlight cau dang duoc TTS doc va tu dong thay doi Mau chu theo Theme (Light, Dark, Sepia)
public class ReaderParagraphAdapter
        extends RecyclerView.Adapter<ReaderParagraphAdapter.ParagraphViewHolder> {

    private List<Paragraph> paragraphs = new ArrayList<>();
    private int highlightParaIdx = -1;
    private int highlightSentIdx = -1;

    private int textColor = Color.parseColor("#1F2937");
    private int highlightBgColor = Color.parseColor("#FDE68A");
    private float fontScale = 1.0f;
    private String font = "serif"; // "serif" | "sans-serif" | "monospace" | "cursive"

    // Listener khi nguoi dung nhan vao doan van
    private OnParagraphClickListener clickListener;

    public interface OnParagraphClickListener {
        void onParagraphClick(int paragraphIndex);
    }

    public interface OnParagraphActionListener {
        void onTranslate(String text, int paragraphIndex);
        void onStartTts(int paragraphIndex);
    }

    public interface OnParagraphLongClickListener {
        void onParagraphLongClick(int paragraphIndex, View view);
    }

    public void setOnParagraphClickListener(OnParagraphClickListener listener) {
        this.clickListener = listener;
    }

    private OnParagraphActionListener actionListener;

    public void setOnParagraphActionListener(OnParagraphActionListener listener) {
        this.actionListener = listener;
    }

    private OnParagraphLongClickListener longClickListener;

    public void setOnParagraphLongClickListener(OnParagraphLongClickListener listener) {
        this.longClickListener = listener;
    }

    // Cap nhat theme mau chu & mau highlight
    public void setTheme(int textColor, int highlightBgColor) {
        this.textColor = textColor;
        this.highlightBgColor = highlightBgColor;
        notifyDataSetChanged();
    }

    // Cap nhat font scale
    public void setFontScale(float fontScale) {
        this.fontScale = fontScale;
        notifyDataSetChanged();
    }

    // Cap nhat font chu
    public void setFont(String font) {
        this.font = font != null ? font : "serif";
        notifyDataSetChanged();
    }

    private Typeface getBaseTypeface() {
        switch (font) {
            case "sans-serif":
                return Typeface.SANS_SERIF;
            case "monospace":
                return Typeface.MONOSPACE;
            case "cursive":
                return Typeface.create("cursive", Typeface.NORMAL);
            case "serif":
            default:
                return Typeface.SERIF;
        }
    }

    // Cap nhat danh sach doan van
    public void setParagraphs(List<Paragraph> paragraphs) {
        this.paragraphs = paragraphs != null ? paragraphs : new ArrayList<>();
        notifyDataSetChanged();
    }

    // Cap nhat vi tri highlight (khi TTS dang doc)
    public void setHighlight(int paraIdx, int sentIdx) {
        int oldParaIdx = this.highlightParaIdx;
        this.highlightParaIdx = paraIdx;
        this.highlightSentIdx = sentIdx;

        // Chi cap nhat cac item thay doi
        if (oldParaIdx >= 0 && oldParaIdx < paragraphs.size()) {
            notifyItemChanged(oldParaIdx);
        }
        if (paraIdx >= 0 && paraIdx < paragraphs.size()) {
            notifyItemChanged(paraIdx);
        }
    }

    private int dpToPx(View view, int dp) {
        return (int) (dp * view.getContext().getResources().getDisplayMetrics().density);
    }

    @NonNull
    @Override
    public ParagraphViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_paragraph, parent, false);
        return new ParagraphViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ParagraphViewHolder holder, int position) {
        Paragraph para = paragraphs.get(position);

        String type = para.getParagraphType();
        boolean isImage = "image".equals(type);

        if (isImage) {
            // Handle image paragraph
            holder.txtParagraph.setVisibility(View.GONE);
            holder.imgParagraph.setVisibility(View.VISIBLE);
            
            String imageUrl = para.getImageUrl();
            if (imageUrl != null && imageUrl.startsWith("data:")) {
                // Parse base64 data URI
                try {
                    String base64Data = imageUrl.substring(imageUrl.indexOf(",") + 1);
                    byte[] decodedBytes = Base64.decode(base64Data, Base64.DEFAULT);
                    Bitmap bitmap = BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.length);
                    if (bitmap != null) {
                        holder.imgParagraph.setImageBitmap(bitmap);
                    }
                } catch (Exception e) {
                    android.util.Log.e("ReaderParagraphAdapter", "Error decoding image: " + e.getMessage());
                }
            }
            
            // Set content description for accessibility
            String altText = para.getImageAltText();
            if (altText != null) {
                holder.imgParagraph.setContentDescription(altText);
            }
        } else {
            // Handle text paragraph (existing logic)
            holder.txtParagraph.setVisibility(View.VISIBLE);
            holder.imgParagraph.setVisibility(View.GONE);
            holder.txtParagraph.setTextColor(textColor);

            boolean isBody = false;
            if ("heading".equals(type)) {
                holder.txtParagraph.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22 * fontScale);
                holder.txtParagraph.setTypeface(getBaseTypeface(), Typeface.BOLD);
                holder.txtParagraph.setGravity(Gravity.CENTER);
                holder.txtParagraph.setPadding(dpToPx(holder.itemView, 16), dpToPx(holder.itemView, 16), dpToPx(holder.itemView, 16), dpToPx(holder.itemView, 16));
            } else if ("center".equals(type)) {
                holder.txtParagraph.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16 * fontScale);
                holder.txtParagraph.setTypeface(getBaseTypeface(), Typeface.ITALIC);
                holder.txtParagraph.setGravity(Gravity.CENTER);
                holder.txtParagraph.setPadding(dpToPx(holder.itemView, 20), dpToPx(holder.itemView, 8), dpToPx(holder.itemView, 20), dpToPx(holder.itemView, 8));
            } else {
                isBody = true;
                holder.txtParagraph.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18 * fontScale);
                holder.txtParagraph.setTypeface(getBaseTypeface(), Typeface.NORMAL);
                holder.txtParagraph.setGravity(Gravity.START | Gravity.TOP);
                holder.txtParagraph.setPadding(dpToPx(holder.itemView, 20), dpToPx(holder.itemView, 6), dpToPx(holder.itemView, 20), dpToPx(holder.itemView, 10));
            }

            // Thut dau dong o cap doan van (khong chen ky tu vao noi dung) - chi ap dung cho doan body.
            SpannableString spannable = new SpannableString(para.getFullText());
            if (isBody && spannable.length() > 0) {
                // Calculate first line indent based on font size: 1.5em = 1.5 * fontSizeInPx
                float fontSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 18 * fontScale, holder.itemView.getResources().getDisplayMetrics());
                int firstLineIndent = (int) (fontSizePx * 1.5f);
                spannable.setSpan(
                        new LeadingMarginSpan.Standard(firstLineIndent, 0),
                        0, spannable.length(),
                        Spanned.SPAN_INCLUSIVE_INCLUSIVE);
            }

            if (position == highlightParaIdx && highlightSentIdx >= 0) {
                // Highlight cau dang doc
                List<Sentence> sentences = para.getSentences();

                if (highlightSentIdx < sentences.size()) {
                    Sentence sent = sentences.get(highlightSentIdx);
                    int start = Math.max(0, sent.getCharStart());
                    int end = Math.min(para.getFullText().length(), sent.getCharEnd());

                    spannable.setSpan(
                            new BackgroundColorSpan(highlightBgColor),
                            start, end,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                holder.txtParagraph.setText(spannable);
            } else {
                holder.txtParagraph.setText(spannable);
            }
        }

        // Chon van ban: nhan giu -> tu dong chon nguyen doan, hien ActionMode Dich/Bat TTS
        holder.txtParagraph.setCustomSelectionActionModeCallback(new ActionMode.Callback() {
            @Override
            public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                menu.add(Menu.NONE, 1, 0, "Dịch");
                menu.add(Menu.NONE, 2, 1, "Bật TTS");
                // Tu dong chon toan bo doan van, khong can keo tay
                CharSequence selCs = holder.txtParagraph.getText();
                if (selCs instanceof android.text.Spannable) {
                    android.text.Selection.setSelection((android.text.Spannable) selCs, 0, selCs.length());
                }
                return true;
            }

            @Override
            public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
                return false;
            }

            @Override
            public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
                int pos = holder.getAdapterPosition();
                if (pos == RecyclerView.NO_POSITION) return false;
                CharSequence cs = holder.txtParagraph.getText();
                String text = cs != null ? cs.toString() : "";
                int s = holder.txtParagraph.getSelectionStart();
                int e = holder.txtParagraph.getSelectionEnd();
                if (s < 0 || e <= s) {
                    s = 0;
                    e = text.length();
                }
                String selected = text.substring(Math.min(s, e), Math.max(s, e));
                int id = item.getItemId();
                if (id == 1) {
                    if (actionListener != null) actionListener.onTranslate(selected, pos);
                } else if (id == 2) {
                    if (actionListener != null) actionListener.onStartTts(pos);
                }
                mode.finish();
                return true;
            }

            @Override
            public void onDestroyActionMode(ActionMode mode) {
            }
        });
    }

    @Override
    public int getItemCount() {
        return paragraphs.size();
    }

    static class ParagraphViewHolder extends RecyclerView.ViewHolder {
        TextView txtParagraph;
        ImageView imgParagraph;

        ParagraphViewHolder(@NonNull View itemView) {
            super(itemView);
            txtParagraph = itemView.findViewById(R.id.txtParagraph);
            imgParagraph = itemView.findViewById(R.id.imgParagraph);
        }
    }
}
