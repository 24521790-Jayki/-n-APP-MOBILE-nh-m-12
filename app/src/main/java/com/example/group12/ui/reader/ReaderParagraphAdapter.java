package com.example.group12.ui.reader;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.LeadingMarginSpan;
import android.util.Base64;
import android.util.TypedValue;
import android.view.ActionMode;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.group12.R;
import com.example.group12.db.entity.HighlightEntity;
import com.example.group12.model.Paragraph;
import com.example.group12.model.Sentence;
import com.example.group12.repository.FontsRepository;
import com.example.group12.util.LanguageManager;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * RecyclerView adapter for EPUB paragraphs.
 * Supports Glide async disk image loading, inline HTML spans, saved highlights, TTS sentence highlighting,
 * custom TTF/OTF fonts, dynamic line spacing, margins, paragraph spacing, justification, blockquotes, and dividers.
 */
public class ReaderParagraphAdapter
        extends RecyclerView.Adapter<ReaderParagraphAdapter.ParagraphViewHolder> {

    private static final int MENU_TRANSLATE = 1;
    private static final int MENU_TTS = 2;
    private static final int MENU_HIGHLIGHT = 3;
    private static final int MENU_BOOKMARK = 4;
    private static final int MENU_VIEW_ORIGINAL = 5;
    private static final int MENU_RETRANSLATE_PARA = 6;

    private List<Paragraph> paragraphs = new ArrayList<>();
    private final Map<Integer, List<HighlightEntity>> highlightsByParagraph = new HashMap<>();

    private boolean overlayActive = false;
    private boolean overlayShowOriginal = false;
    private final Map<Integer, String> translatedParagraphs = new HashMap<>();

    private int highlightParaIdx = -1;
    private int highlightSentIdx = -1;

    private ReaderStyleConfig styleConfig = new ReaderStyleConfig();

    private OnParagraphClickListener clickListener;
    private OnParagraphActionListener actionListener;
    private OnParagraphLongClickListener longClickListener;
    private OnLinkClickListener linkClickListener;

    public interface OnParagraphClickListener {
        void onParagraphClick(int paragraphIndex);
    }

    public interface OnLinkClickListener {
        void onLinkClick(String target);
    }

    public interface OnParagraphActionListener {
        void onTranslate(String text, int paragraphIndex);
        void onStartTts(int paragraphIndex);
        void onHighlight(String selectedText, int paragraphIndex, int charStart, int charEnd);
        void onBookmark(int paragraphIndex, String snippet);
        default void onViewOriginalParagraph(int paragraphIndex) {}
        default void onRetranslateParagraph(int paragraphIndex) {}
    }

    public interface OnParagraphLongClickListener {
        void onParagraphLongClick(int paragraphIndex, View view);
    }

    public void setOnParagraphClickListener(OnParagraphClickListener listener) {
        this.clickListener = listener;
    }

    public void setOnLinkClickListener(OnLinkClickListener listener) {
        this.linkClickListener = listener;
    }

    public void setOnParagraphActionListener(OnParagraphActionListener listener) {
        this.actionListener = listener;
    }

    public void setOnParagraphLongClickListener(OnParagraphLongClickListener listener) {
        this.longClickListener = listener;
    }

    public void applyStyleConfig(ReaderStyleConfig config) {
        if (config == null) return;
        this.styleConfig = config.copy();
        notifyDataSetChanged();
    }

    public void setTheme(int textColor, int highlightBgColor) {
        this.styleConfig.textColor = textColor;
        this.styleConfig.highlightBgColor = highlightBgColor;
        notifyDataSetChanged();
    }

    public void setFontScale(float fontScale) {
        this.styleConfig.fontScale = fontScale;
        notifyDataSetChanged();
    }

    public void setFont(String font) {
        this.styleConfig.fontKey = font != null ? font : "serif";
        notifyDataSetChanged();
    }

    public void setHighlights(List<HighlightEntity> highlights) {
        highlightsByParagraph.clear();
        if (highlights != null) {
            for (HighlightEntity hl : highlights) {
                highlightsByParagraph
                        .computeIfAbsent(hl.getParagraphIndex(), k -> new ArrayList<>())
                        .add(hl);
            }
        }
        notifyDataSetChanged();
    }

    public void setParagraphs(List<Paragraph> paragraphs) {
        this.paragraphs = paragraphs != null ? paragraphs : new ArrayList<>();
        notifyDataSetChanged();
    }

    public void setOverlayState(boolean active, boolean showOriginal, @Nullable Map<Integer, String> translations) {
        boolean canDiffUpdate = this.overlayActive == active
                && this.overlayShowOriginal == showOriginal
                && active
                && !showOriginal
                && translations != null
                && !translations.isEmpty();

        if (!canDiffUpdate) {
            this.overlayActive = active;
            this.overlayShowOriginal = showOriginal;
            this.translatedParagraphs.clear();
            if (translations != null) {
                this.translatedParagraphs.putAll(translations);
            }
            notifyDataSetChanged();
            return;
        }

        Set<Integer> changedIndices = new HashSet<>();
        for (Map.Entry<Integer, String> entry : translations.entrySet()) {
            Integer idx = entry.getKey();
            if (idx == null || idx < 0 || idx >= paragraphs.size()) continue;
            if (!Objects.equals(this.translatedParagraphs.get(idx), entry.getValue())) {
                changedIndices.add(idx);
            }
        }
        for (Integer oldIdx : this.translatedParagraphs.keySet()) {
            if (oldIdx != null && oldIdx >= 0 && oldIdx < paragraphs.size()
                    && !translations.containsKey(oldIdx)) {
                changedIndices.add(oldIdx);
            }
        }

        this.translatedParagraphs.clear();
        this.translatedParagraphs.putAll(translations);

        if (changedIndices.size() >= Math.max(1, paragraphs.size() / 2)) {
            notifyDataSetChanged();
        } else {
            for (Integer idx : changedIndices) {
                notifyItemChanged(idx);
            }
        }
    }

    public void updateSingleOverlayTranslation(int paragraphIndex, String translatedText) {
        if (translatedText != null) {
            this.translatedParagraphs.put(paragraphIndex, translatedText);
        }
        if (overlayActive && !overlayShowOriginal && paragraphIndex >= 0 && paragraphIndex < paragraphs.size()) {
            notifyItemChanged(paragraphIndex);
        }
    }

    public void setHighlight(int paraIdx, int sentIdx) {
        int oldParaIdx = this.highlightParaIdx;
        this.highlightParaIdx = paraIdx;
        this.highlightSentIdx = sentIdx;

        if (oldParaIdx >= 0 && oldParaIdx < paragraphs.size()) {
            notifyItemChanged(oldParaIdx);
        }
        if (paraIdx >= 0 && paraIdx < paragraphs.size()) {
            notifyItemChanged(paraIdx);
        }
    }

    private int dpToPx(View view, int dp) {
        return Math.round(dp * view.getContext().getResources().getDisplayMetrics().density);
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
        String type = para.getParagraphType() != null ? para.getParagraphType() : "body";

        int horizPad = dpToPx(holder.itemView, styleConfig.horizontalMarginDp);
        int bottomPad = dpToPx(holder.itemView, styleConfig.paragraphSpacingDp);
        holder.paragraphContainer.setPadding(horizPad, dpToPx(holder.itemView, 2), horizPad, bottomPad);
        holder.paragraphContainer.setOnClickListener(v -> notifyParagraphTap(holder));

        // Reset visibilities
        holder.textWrapper.setVisibility(View.GONE);
        holder.quoteAccentBar.setVisibility(View.GONE);
        holder.dividerParagraph.setVisibility(View.GONE);
        holder.imgParagraph.setVisibility(View.GONE);

        if ("divider".equals(type)) {
            holder.dividerParagraph.setVisibility(View.VISIBLE);
            holder.dividerParagraph.setBackgroundColor(styleConfig.textColor);
            return;
        }

        if ("image".equals(type)) {
            holder.imgParagraph.setVisibility(View.VISIBLE);
            holder.imgParagraph.setOnClickListener(v -> notifyParagraphTap(holder));
            String imageUrl = para.getImageUrl();
            loadImageAsync(holder.imgParagraph, imageUrl);
            String altText = para.getImageAltText();
            holder.imgParagraph.setContentDescription(altText != null
                    ? altText
                    : LanguageManager.getLocalizedContext(holder.itemView.getContext()).getString(R.string.reader_image_desc));
            return;
        }

        // Text paragraph (heading, blockquote, center, or body)
        holder.textWrapper.setVisibility(View.VISIBLE);
        holder.txtParagraph.setTextColor(styleConfig.textColor);
        holder.txtParagraph.setHighlightColor(styleConfig.highlightBgColor);
        holder.txtParagraph.setLineSpacing(0f, styleConfig.lineSpacingMultiplier);

        Typeface baseTypeface = FontsRepository.resolveTypeface(styleConfig.fontKey);
        boolean isBody = false;

        if ("heading".equals(type)) {
            holder.txtParagraph.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f * styleConfig.fontScale);
            holder.txtParagraph.setTypeface(baseTypeface, Typeface.BOLD);
            holder.txtParagraph.setGravity(Gravity.CENTER_HORIZONTAL);
            holder.txtParagraph.setPadding(0, dpToPx(holder.itemView, 20), 0, dpToPx(holder.itemView, 16));
            applyJustification(holder.txtParagraph, false);
        } else if ("blockquote".equals(type)) {
            holder.quoteAccentBar.setVisibility(View.VISIBLE);
            holder.quoteAccentBar.setBackgroundColor(styleConfig.accentColor);
            holder.txtParagraph.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f * styleConfig.fontScale);
            holder.txtParagraph.setTypeface(baseTypeface, Typeface.ITALIC);
            holder.txtParagraph.setGravity(Gravity.START | Gravity.TOP);
            holder.txtParagraph.setPadding(0, dpToPx(holder.itemView, 6), 0, dpToPx(holder.itemView, 6));
            applyJustification(holder.txtParagraph, styleConfig.justified);
        } else if ("center".equals(type)) {
            holder.txtParagraph.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f * styleConfig.fontScale);
            holder.txtParagraph.setTypeface(baseTypeface, Typeface.ITALIC);
            holder.txtParagraph.setGravity(Gravity.CENTER_HORIZONTAL);
            holder.txtParagraph.setPadding(0, dpToPx(holder.itemView, 6), 0, dpToPx(holder.itemView, 6));
            applyJustification(holder.txtParagraph, false);
        } else if ("pre".equals(type)) {
            holder.txtParagraph.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * styleConfig.fontScale);
            holder.txtParagraph.setTypeface(Typeface.MONOSPACE, Typeface.NORMAL);
            holder.txtParagraph.setGravity(Gravity.START | Gravity.TOP);
            holder.txtParagraph.setPadding(dpToPx(holder.itemView, 10), dpToPx(holder.itemView, 6),
                    dpToPx(holder.itemView, 10), dpToPx(holder.itemView, 6));
            applyJustification(holder.txtParagraph, false);
        } else {
            isBody = true;
            holder.txtParagraph.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f * styleConfig.fontScale);
            holder.txtParagraph.setTypeface(baseTypeface, Typeface.NORMAL);
            holder.txtParagraph.setGravity(Gravity.START | Gravity.TOP);
            holder.txtParagraph.setPadding(0, 0, 0, 0);
            applyJustification(holder.txtParagraph, styleConfig.justified);
        }

        boolean showTranslated = overlayActive && !overlayShowOriginal;
        String translatedText = showTranslated ? translatedParagraphs.get(position) : null;
        boolean hasTranslated = translatedText != null && !translatedText.trim().isEmpty();

        SpannableStringBuilder spannable;
        if (showTranslated && hasTranslated) {
            // Strip original inline spans / highlights / TTS character offsets to prevent offset mismatches
            spannable = new SpannableStringBuilder(translatedText);
            holder.txtParagraph.setAlpha(1.0f);
        } else {
            // Build styled SpannableStringBuilder preserving inline EPUB HTML formatting + user highlights
            spannable = TextPaginator.buildStyledText(
                    para,
                    highlightsByParagraph.get(position),
                    styleConfig.accentColor
            );
            holder.txtParagraph.setAlpha(showTranslated ? 0.72f : 1.0f);
        }

        if (isBody && styleConfig.firstLineIndent && spannable.length() > 0) {
            float fontSizePx = TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_SP,
                    18f * styleConfig.fontScale,
                    holder.itemView.getResources().getDisplayMetrics()
            );
            int firstLineIndent = (int) (fontSizePx * 1.5f);
            spannable.setSpan(
                    new LeadingMarginSpan.Standard(firstLineIndent, 0),
                    0, spannable.length(),
                    Spanned.SPAN_INCLUSIVE_INCLUSIVE
            );
        }

        // Apply active TTS sentence highlight on top only when showing original text
        if (!(showTranslated && hasTranslated) && position == highlightParaIdx && highlightSentIdx >= 0) {
            List<Sentence> sentences = para.getSentences();
            if (sentences != null && highlightSentIdx < sentences.size()) {
                Sentence sent = sentences.get(highlightSentIdx);
                int start = Math.max(0, Math.min(sent.getCharStart(), spannable.length()));
                int end = Math.max(start, Math.min(sent.getCharEnd(), spannable.length()));
                if (end > start) {
                    spannable.setSpan(
                            new BackgroundColorSpan(styleConfig.highlightBgColor),
                            start, end,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    );
                }
            }
        }

        holder.txtParagraph.setText(spannable);
        holder.txtParagraph.setOnClickListener(null);
        attachSingleTapHandler(holder);

        // Selection ActionMode: Localized actions + View Original / Re-translate when overlay is active
        holder.txtParagraph.setCustomSelectionActionModeCallback(new ActionMode.Callback() {
            @Override
            public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                Context loc = LanguageManager.getLocalizedContext(holder.itemView.getContext());
                menu.add(Menu.NONE, MENU_HIGHLIGHT, 0, loc.getString(R.string.reader_action_highlight));
                menu.add(Menu.NONE, MENU_BOOKMARK, 1, loc.getString(R.string.reader_action_bookmark));
                menu.add(Menu.NONE, MENU_TRANSLATE, 2, loc.getString(R.string.reader_action_translate));
                menu.add(Menu.NONE, MENU_TTS, 3, loc.getString(R.string.reader_action_tts));
                if (overlayActive) {
                    menu.add(Menu.NONE, MENU_VIEW_ORIGINAL, 4, loc.getString(R.string.reader_overlay_action_view_original));
                    menu.add(Menu.NONE, MENU_RETRANSLATE_PARA, 5, loc.getString(R.string.reader_overlay_action_retranslate));
                }
                return true;
            }

            @Override
            public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
                return false;
            }

            @Override
            public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
                int pos = holder.getBindingAdapterPosition();
                if (pos == RecyclerView.NO_POSITION) return false;
                CharSequence cs = holder.txtParagraph.getText();
                String text = cs != null ? cs.toString() : "";
                int s = holder.txtParagraph.getSelectionStart();
                int e = holder.txtParagraph.getSelectionEnd();
                if (s < 0 || e <= s) {
                    s = 0;
                    e = text.length();
                }
                int start = Math.min(s, e);
                int end = Math.max(s, e);
                String selected = text.substring(start, end);

                int id = item.getItemId();
                if (actionListener != null) {
                    if (id == MENU_TRANSLATE) {
                        actionListener.onTranslate(selected, pos);
                    } else if (id == MENU_TTS) {
                        actionListener.onStartTts(pos);
                    } else if (id == MENU_HIGHLIGHT) {
                        actionListener.onHighlight(selected, pos, start, end);
                    } else if (id == MENU_BOOKMARK) {
                        actionListener.onBookmark(pos, selected);
                    } else if (id == MENU_VIEW_ORIGINAL) {
                        actionListener.onViewOriginalParagraph(pos);
                    } else if (id == MENU_RETRANSLATE_PARA) {
                        actionListener.onRetranslateParagraph(pos);
                    }
                }
                mode.finish();
                return true;
            }

            @Override
            public void onDestroyActionMode(ActionMode mode) {
            }
        });
    }

    @android.annotation.SuppressLint("WrongConstant")
    private void applyJustification(TextView textView, boolean justify) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            textView.setJustificationMode(justify
                    ? android.graphics.text.LineBreaker.JUSTIFICATION_MODE_INTER_WORD
                    : android.graphics.text.LineBreaker.JUSTIFICATION_MODE_NONE);
        } else {
            textView.setJustificationMode(justify
                    ? Layout.JUSTIFICATION_MODE_INTER_WORD
                    : Layout.JUSTIFICATION_MODE_NONE);
        }
    }

    static void loadImageAsync(ImageView imageView, String imageUrl) {
        if (imageUrl == null || imageUrl.isEmpty()) {
            Glide.with(imageView).clear(imageView);
            imageView.setImageDrawable(null);
            return;
        }
        if (imageUrl.startsWith("data:")) {
            try {
                int comma = imageUrl.indexOf(',');
                if (comma > 0) {
                    byte[] decoded = Base64.decode(imageUrl.substring(comma + 1), Base64.DEFAULT);
                    Glide.with(imageView)
                            .load(decoded)
                            .diskCacheStrategy(DiskCacheStrategy.NONE)
                            .fitCenter()
                            .into(imageView);
                }
            } catch (Exception ignored) {
            }
        } else if (imageUrl.startsWith("http://") || imageUrl.startsWith("https://")) {
            Glide.with(imageView)
                    .load(imageUrl)
                    .fitCenter()
                    .into(imageView);
        } else {
            File file = new File(imageUrl);
            if (file.exists()) {
                Glide.with(imageView)
                        .load(file)
                        .diskCacheStrategy(DiskCacheStrategy.RESOURCE)
                        .fitCenter()
                        .into(imageView);
            } else {
                Glide.with(imageView).clear(imageView);
            }
        }
    }

    private void notifyParagraphTap(@NonNull ParagraphViewHolder holder) {
        if (clickListener == null) return;
        int pos = holder.getBindingAdapterPosition();
        if (pos != RecyclerView.NO_POSITION) {
            clickListener.onParagraphClick(pos);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void attachSingleTapHandler(@NonNull ParagraphViewHolder holder) {
        if (holder.tapInitialized) return;
        holder.tapInitialized = true;
        final boolean[] hadSelectionOnDown = new boolean[]{false};
        final GestureDetector detector = new GestureDetector(
                holder.itemView.getContext(),
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onSingleTapConfirmed(@NonNull MotionEvent e) {
                        if (!hadSelectionOnDown[0] && !holder.txtParagraph.hasSelection()) {
                            String linkTarget = TextPaginator.findLinkTargetAtTouch(holder.txtParagraph, e);
                            if (linkTarget != null && linkClickListener != null) {
                                linkClickListener.onLinkClick(linkTarget);
                                return true;
                            }
                            holder.txtParagraph.clearFocus();
                            notifyParagraphTap(holder);
                        }
                        return false;
                    }
                }
        );
        holder.txtParagraph.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                hadSelectionOnDown[0] = holder.txtParagraph.hasSelection();
            }
            detector.onTouchEvent(event);
            return false;
        });
    }

    @Override
    public int getItemCount() {
        return paragraphs.size();
    }

    static class ParagraphViewHolder extends RecyclerView.ViewHolder {
        LinearLayout paragraphContainer;
        LinearLayout textWrapper;
        View quoteAccentBar;
        View dividerParagraph;
        TextView txtParagraph;
        ImageView imgParagraph;
        boolean tapInitialized = false;

        ParagraphViewHolder(@NonNull View itemView) {
            super(itemView);
            paragraphContainer = itemView.findViewById(R.id.paragraphContainer);
            textWrapper = itemView.findViewById(R.id.textWrapper);
            quoteAccentBar = itemView.findViewById(R.id.quoteAccentBar);
            dividerParagraph = itemView.findViewById(R.id.dividerParagraph);
            txtParagraph = itemView.findViewById(R.id.txtParagraph);
            imgParagraph = itemView.findViewById(R.id.imgParagraph);
        }
    }
}
