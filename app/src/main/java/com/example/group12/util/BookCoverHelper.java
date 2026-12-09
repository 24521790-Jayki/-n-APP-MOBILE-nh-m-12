package com.example.group12.util;

import android.graphics.drawable.Drawable;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.bumptech.glide.signature.ObjectKey;
import com.example.group12.R;

import java.io.File;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Chuẩn hóa đường dẫn bìa sách (URL tuyệt đối, đường dẫn tương đối trên server, hoặc file cục bộ)
 * và hiển thị lên ImageView kèm fallback chữ tiêu đề khi không có ảnh.
 */
public final class BookCoverHelper {

    private static final String TAG = "BookCoverHelper";
    public static final String SERVER_ORIGIN = "http://103.195.239.204/";
    private static final AtomicLong COVER_REQUEST_SEQ = new AtomicLong(0L);

    private BookCoverHelper() {
    }

    @Nullable
    public static Object resolveGlideModel(@Nullable String coverPath) {
        if (coverPath == null) return null;
        String trimmed = coverPath.trim();
        if (trimmed.isEmpty() || "null".equalsIgnoreCase(trimmed)) {
            return null;
        }
        if (trimmed.startsWith("http://")
                || trimmed.startsWith("https://")
                || trimmed.startsWith("content://")) {
            return trimmed;
        }
        if (trimmed.startsWith("file:///")) {
            File uriFile = new File(trimmed.substring(7));
            return (uriFile.exists() && uriFile.length() > 0) ? uriFile : null;
        }
        File file = new File(trimmed);
        if (file.exists() && file.length() > 0) {
            return file;
        }
        if (trimmed.contains("://")
                || trimmed.startsWith("/data/")
                || trimmed.startsWith("/storage/")) {
            return null;
        }
        String relative = trimmed.startsWith("/") ? trimmed.substring(1) : trimmed;
        return relative.isEmpty() ? null : SERVER_ORIGIN + relative;
    }

    @Nullable
    public static String resolveGlideSignatureKey(@Nullable Object model) {
        if (model instanceof File) {
            File file = (File) model;
            return file.getAbsolutePath() + ":" + file.lastModified() + ":" + file.length();
        }
        return null;
    }

    public static boolean isRemoteHttpUrl(@Nullable String coverPath) {
        if (coverPath == null) return false;
        String trimmed = coverPath.trim();
        return trimmed.startsWith("http://") || trimmed.startsWith("https://");
    }

    public static void loadCoverInto(
            @Nullable ImageView imageView,
            @Nullable TextView fallbackTitleView,
            @Nullable String title,
            @Nullable String coverPath
    ) {
        String safeTitle = title != null ? title : "";
        if (fallbackTitleView != null) {
            fallbackTitleView.setText(safeTitle);
        }
        loadCoverWithPresetFallback(imageView, fallbackTitleView, coverPath);
    }

    public static void loadCoverWithPresetFallback(
            @Nullable ImageView imageView,
            @Nullable View fallbackView,
            @Nullable String coverPath
    ) {
        long requestId = COVER_REQUEST_SEQ.incrementAndGet();
        Object model = resolveGlideModel(coverPath);

        if (imageView == null || model == null) {
            if (imageView != null) {
                imageView.setTag(R.id.tag_book_cover_request, requestId);
                imageView.setTag(R.id.tag_book_cover_loaded_key, null);
                Glide.with(imageView).clear(imageView);
                imageView.setImageDrawable(null);
                imageView.setVisibility(View.GONE);
            }
            if (fallbackView != null) {
                fallbackView.setVisibility(View.VISIBLE);
            }
            return;
        }

        String sigKey = resolveGlideSignatureKey(model);
        String targetLoadedKey = model + "|" + (sigKey != null ? sigKey : "");
        Object prevLoadedKey = imageView.getTag(R.id.tag_book_cover_loaded_key);
        if (targetLoadedKey.equals(prevLoadedKey)
                && imageView.getVisibility() == View.VISIBLE
                && imageView.getDrawable() != null) {
            imageView.setTag(R.id.tag_book_cover_request, requestId);
            if (fallbackView != null) {
                fallbackView.setVisibility(View.GONE);
            }
            return;
        }

        imageView.setTag(R.id.tag_book_cover_request, requestId);
        imageView.setTag(R.id.tag_book_cover_loaded_key, null);
        // Xóa request cũ trước khi load mới để Glide không giữ SingleRequest cũ có requestId khác.
        Glide.with(imageView).clear(imageView);

        // Giữ fallback hiển thị trong khi Glide decode bất đồng bộ; dùng INVISIBLE để View vẫn có kích thước đo đạc.
        if (fallbackView != null) {
            fallbackView.setVisibility(View.VISIBLE);
        }
        imageView.setVisibility(View.INVISIBLE);

        RequestBuilder<Drawable> baseRequest = Glide.with(imageView)
                .load(model)
                .centerCrop();
        RequestBuilder<Drawable> finalRequest = sigKey != null
                ? baseRequest.signature(new ObjectKey(sigKey))
                : baseRequest;

        finalRequest.listener(new RequestListener<>() {
            @Override
            public boolean onLoadFailed(
                    @Nullable GlideException e,
                    Object m,
                    @NonNull Target<Drawable> target,
                    boolean isFirstResource
            ) {
                Log.w(TAG, "onLoadFailed#" + requestId + " model=" + m, e);
                imageView.post(() -> {
                    Object activeTag = imageView.getTag(R.id.tag_book_cover_request);
                    if (!(activeTag instanceof Long) || (Long) activeTag != requestId) {
                        return;
                    }
                    imageView.setTag(R.id.tag_book_cover_loaded_key, null);
                    imageView.setVisibility(View.GONE);
                    if (fallbackView != null) {
                        fallbackView.setVisibility(View.VISIBLE);
                    }
                });
                return false;
            }

            @Override
            public boolean onResourceReady(
                    @NonNull Drawable resource,
                    @NonNull Object m,
                    Target<Drawable> target,
                    @NonNull DataSource dataSource,
                    boolean isFirstResource
            ) {
                imageView.post(() -> {
                    Object activeTag = imageView.getTag(R.id.tag_book_cover_request);
                    if (!(activeTag instanceof Long) || (Long) activeTag != requestId) {
                        return;
                    }
                    imageView.setTag(R.id.tag_book_cover_loaded_key, targetLoadedKey);
                    imageView.setVisibility(View.VISIBLE);
                    if (fallbackView != null) {
                        fallbackView.setVisibility(View.GONE);
                    }
                });
                return false;
            }
        }).into(imageView);
    }
}
