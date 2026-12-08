package com.example.group12.ui.reader;

import android.annotation.SuppressLint;
import android.graphics.Typeface;
import android.graphics.text.LineBreaker;
import android.os.Build;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.LeadingMarginSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.group12.R;
import com.example.group12.repository.FontsRepository;

import java.util.ArrayList;
import java.util.List;

/**
 * ViewPager2 adapter rendering pre-paginated EPUB pages with tap-zone navigation
 * (left 25% = previous page, right 25% = next page, center 50% = toggle reader chrome).
 */
public class ReaderPageAdapter extends RecyclerView.Adapter<ReaderPageAdapter.PageViewHolder> {

    public interface OnPageTapListener {
        void onTapPrevious();
        void onTapNext();
        void onTapCenter();
    }

    public interface OnLinkClickListener {
        void onLinkClick(String target);
    }

    private List<TextPaginator.PageItem> pages = new ArrayList<>();
    private ReaderStyleConfig styleConfig = new ReaderStyleConfig();
    private OnPageTapListener tapListener;
    private OnLinkClickListener linkClickListener;
    private int topInsetPaddingPx = 0;
    private int bottomInsetPaddingPx = 0;
    private int highlightParaIdx = -1;
    private int highlightCharStart = -1;
    private int highlightCharEnd = -1;

    public void setOnPageTapListener(OnPageTapListener listener) {
        this.tapListener = listener;
    }

    public void setOnLinkClickListener(OnLinkClickListener listener) {
        this.linkClickListener = listener;
    }

    public void setInsetPadding(int topPx, int bottomPx) {
        this.topInsetPaddingPx = topPx;
        this.bottomInsetPaddingPx = bottomPx;
        notifyDataSetChanged();
    }

    public void setData(List<TextPaginator.PageItem> pages, ReaderStyleConfig config) {
        this.pages = pages != null ? pages : new ArrayList<>();
        if (config != null) {
            this.styleConfig = config.copy();
        }
        notifyDataSetChanged();
    }

    public TextPaginator.PageItem getPage(int position) {
        if (position < 0 || position >= pages.size()) return null;
        return pages.get(position);
    }

    public int findPageIndexForParagraph(int paragraphIndex) {
        return TextPaginator.findPageIndexForPosition(pages, paragraphIndex, -1);
    }

    public int findPageIndexForPosition(int paragraphIndex, int sentenceCharStart) {
        return TextPaginator.findPageIndexForPosition(pages, paragraphIndex, sentenceCharStart);
    }

    public void setTtsHighlight(int paraIdx, int charStart, int charEnd) {
        if (this.highlightParaIdx == paraIdx
                && this.highlightCharStart == charStart
                && this.highlightCharEnd == charEnd) {
            return;
        }
        int oldPara = this.highlightParaIdx;
        int oldStart = this.highlightCharStart;
        int oldEnd = this.highlightCharEnd;

        this.highlightParaIdx = paraIdx;
        this.highlightCharStart = charStart;
        this.highlightCharEnd = charEnd;

        if (pages.isEmpty()) return;

        int oldPage = oldPara >= 0 ? findPageIndexForPosition(oldPara, Math.max(0, oldStart)) : -1;
        int newPage = paraIdx >= 0 ? findPageIndexForPosition(paraIdx, Math.max(0, charStart)) : -1;

        if (oldPage >= 0 && oldPage < pages.size()) {
            notifyItemChanged(oldPage);
        }
        if (newPage >= 0 && newPage < pages.size() && newPage != oldPage) {
            notifyItemChanged(newPage);
        }
        if (oldPara >= 0 && oldEnd > oldStart) {
            int oldEndPage = findPageIndexForPosition(oldPara, Math.max(0, oldEnd - 1));
            if (oldEndPage >= 0 && oldEndPage < pages.size() && oldEndPage != oldPage && oldEndPage != newPage) {
                notifyItemChanged(oldEndPage);
            }
        }
        if (paraIdx >= 0 && charEnd > charStart) {
            int newEndPage = findPageIndexForPosition(paraIdx, Math.max(0, charEnd - 1));
            if (newEndPage >= 0 && newEndPage < pages.size() && newEndPage != oldPage && newEndPage != newPage) {
                notifyItemChanged(newEndPage);
            }
        }
    }

    @NonNull
    @Override
    public PageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_reader_page, parent, false);
        return new PageViewHolder(view);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public void onBindViewHolder(@NonNull PageViewHolder holder, int position) {
        TextPaginator.PageItem page = pages.get(position);
        LinearLayout container = holder.pageContentContainer;
        container.removeAllViews();

        int horizMargin = dpToPx(container, styleConfig.horizontalMarginDp);
        int vertMargin = dpToPx(container, styleConfig.verticalMarginDp);
        int paraSpacing = dpToPx(container, styleConfig.paragraphSpacingDp);
        container.setPadding(horizMargin, topInsetPaddingPx + vertMargin,
                horizMargin, bottomInsetPaddingPx + vertMargin);

        Typeface baseTypeface = FontsRepository.resolveTypeface(styleConfig.fontKey);

        for (TextPaginator.PageSlice slice : page.slices) {
            if ("divider".equals(slice.paragraphType)) {
                View div = new View(container.getContext());
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dpToPx(container, 96), dpToPx(container, 2));
                lp.gravity = Gravity.CENTER_HORIZONTAL;
                lp.topMargin = dpToPx(container, 12);
                lp.bottomMargin = dpToPx(container, 12);
                div.setLayoutParams(lp);
                div.setBackgroundColor(styleConfig.textColor);
                div.setAlpha(0.4f);
                container.addView(div);
                continue;
            }

            if ("image".equals(slice.paragraphType)) {
                ImageView iv = new ImageView(container.getContext());
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );
                lp.topMargin = dpToPx(container, 8);
                lp.bottomMargin = paraSpacing;
                iv.setLayoutParams(lp);
                iv.setAdjustViewBounds(true);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                iv.setMaxHeight(dpToPx(container, 320));
                iv.setContentDescription(slice.imageAltText != null
                        ? slice.imageAltText
                        : container.getContext().getString(R.string.reader_image_desc));
                ReaderParagraphAdapter.loadImageAsync(iv, slice.imageUrl);
                container.addView(iv);
                continue;
            }

            TextView tv = new TextView(container.getContext());
            tv.setTextColor(styleConfig.textColor);
            tv.setLineSpacing(0f, styleConfig.lineSpacingMultiplier);

            LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            tvLp.bottomMargin = paraSpacing;

            boolean isBody = false;
            if ("heading".equals(slice.paragraphType)) {
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f * styleConfig.fontScale);
                tv.setTypeface(baseTypeface, Typeface.BOLD);
                tv.setGravity(Gravity.CENTER_HORIZONTAL);
                tvLp.topMargin = dpToPx(container, 10);
                tvLp.bottomMargin = dpToPx(container, 14);
            } else if ("blockquote".equals(slice.paragraphType)) {
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f * styleConfig.fontScale);
                tv.setTypeface(baseTypeface, Typeface.ITALIC);
                tv.setPadding(dpToPx(container, 14), 0, 0, 0);
                applyJustification(tv, styleConfig.justified);
            } else if ("center".equals(slice.paragraphType)) {
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f * styleConfig.fontScale);
                tv.setTypeface(baseTypeface, Typeface.ITALIC);
                tv.setGravity(Gravity.CENTER_HORIZONTAL);
            } else if ("pre".equals(slice.paragraphType)) {
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * styleConfig.fontScale);
                tv.setTypeface(Typeface.MONOSPACE, Typeface.NORMAL);
                tv.setPadding(dpToPx(container, 10), 0, dpToPx(container, 10), 0);
            } else {
                isBody = true;
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f * styleConfig.fontScale);
                tv.setTypeface(baseTypeface, Typeface.NORMAL);
                applyJustification(tv, styleConfig.justified);
            }

            CharSequence content = slice.text;
            SpannableStringBuilder ssb = null;
            if (slice.paragraphIndex == highlightParaIdx
                    && !slice.isTranslatedOverride
                    && highlightCharEnd > highlightCharStart
                    && highlightCharEnd > slice.charStart
                    && highlightCharStart < slice.charEnd
                    && content.length() > 0) {
                int localStart = Math.max(0, highlightCharStart - slice.charStart);
                int localEnd = Math.min(content.length(), highlightCharEnd - slice.charStart);
                if (localEnd > localStart) {
                    ssb = new SpannableStringBuilder(content);
                    ssb.setSpan(
                            new BackgroundColorSpan(styleConfig.highlightBgColor),
                            localStart,
                            localEnd,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    );
                    content = ssb;
                }
            }
            if (isBody && styleConfig.firstLineIndent && !slice.isContinuation && content.length() > 0) {
                if (ssb == null) {
                    ssb = new SpannableStringBuilder(content);
                }
                float fontSizePx = TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_SP,
                        18f * styleConfig.fontScale,
                        container.getResources().getDisplayMetrics()
                );
                ssb.setSpan(
                        new LeadingMarginSpan.Standard((int) (fontSizePx * 1.5f), 0),
                        0, ssb.length(),
                        Spanned.SPAN_INCLUSIVE_INCLUSIVE
                );
                content = ssb;
            }
            tv.setText(content);
            tv.setLayoutParams(tvLp);
            container.addView(tv);
        }

        // Tap-zone detection (ignores drags/swipes so ViewPager2 horizontal swipe works seamlessly)
        final float[] downPos = new float[2];
        final long[] downTime = new long[1];
        holder.pageRoot.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                downPos[0] = event.getX();
                downPos[1] = event.getY();
                downTime[0] = System.currentTimeMillis();
            } else if (event.getAction() == MotionEvent.ACTION_UP) {
                float dx = Math.abs(event.getX() - downPos[0]);
                float dy = Math.abs(event.getY() - downPos[1]);
                long dt = System.currentTimeMillis() - downTime[0];
                int touchSlop = dpToPx(v, 14);
                if (dx < touchSlop && dy < touchSlop && dt < 300) {
                    if (linkClickListener != null) {
                        float containerX = event.getX() - container.getLeft();
                        float containerY = event.getY() - container.getTop();
                        for (int i = 0; i < container.getChildCount(); i++) {
                            View child = container.getChildAt(i);
                            if (child instanceof TextView
                                    && containerX >= child.getLeft()
                                    && containerX <= child.getRight()
                                    && containerY >= child.getTop()
                                    && containerY <= child.getBottom()) {
                                String target = TextPaginator.findLinkTargetAtLocalPoint(
                                        (TextView) child,
                                        containerX - child.getLeft(),
                                        containerY - child.getTop()
                                );
                                if (target != null) {
                                    linkClickListener.onLinkClick(target);
                                    return true;
                                }
                            }
                        }
                    }
                    if (tapListener != null) {
                        int width = v.getWidth();
                        float x = event.getX();
                        if (styleConfig.tapToTurnPage) {
                            if (x < width * 0.25f) {
                                tapListener.onTapPrevious();
                            } else if (x > width * 0.75f) {
                                tapListener.onTapNext();
                            } else {
                                tapListener.onTapCenter();
                            }
                        } else {
                            tapListener.onTapCenter();
                        }
                        return true;
                    }
                }
            }
            return false;
        });
    }

    @SuppressLint("WrongConstant")
    private void applyJustification(TextView textView, boolean justify) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            textView.setJustificationMode(justify
                    ? LineBreaker.JUSTIFICATION_MODE_INTER_WORD
                    : LineBreaker.JUSTIFICATION_MODE_NONE);
        } else {
            textView.setJustificationMode(justify
                    ? Layout.JUSTIFICATION_MODE_INTER_WORD
                    : Layout.JUSTIFICATION_MODE_NONE);
        }
    }

    private int dpToPx(View view, int dp) {
        return Math.round(dp * view.getContext().getResources().getDisplayMetrics().density);
    }

    @Override
    public int getItemCount() {
        return pages.size();
    }

    static class PageViewHolder extends RecyclerView.ViewHolder {
        View pageRoot;
        LinearLayout pageContentContainer;

        PageViewHolder(@NonNull View itemView) {
            super(itemView);
            pageRoot = itemView.findViewById(R.id.pageRoot);
            pageContentContainer = itemView.findViewById(R.id.pageContentContainer);
        }
    }
}
