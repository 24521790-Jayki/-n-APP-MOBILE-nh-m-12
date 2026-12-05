package com.example.group12.util;

import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;

import java.io.File;

/**
 * Chuẩn hóa đường dẫn bìa sách (URL tuyệt đối, đường dẫn tương đối trên server, hoặc file cục bộ)
 * và hiển thị lên ImageView kèm fallback chữ tiêu đề khi không có ảnh.
 */
public final class BookCoverHelper {

    public static final String SERVER_ORIGIN = "http://103.195.239.204/";

    private BookCoverHelper() {
    }

    public static Object resolveGlideModel(String coverPath) {
        if (coverPath == null) return null;
        String trimmed = coverPath.trim();
        if (trimmed.isEmpty() || "null".equalsIgnoreCase(trimmed)) {
            return null;
        }
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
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

        Object model = resolveGlideModel(coverPath);
        if (imageView == null || model == null) {
            if (imageView != null) {
                Glide.with(imageView).clear(imageView);
                imageView.setImageDrawable(null);
                imageView.setVisibility(View.GONE);
            }
            if (fallbackTitleView != null) {
                fallbackTitleView.setVisibility(View.VISIBLE);
            }
            return;
        }

        imageView.setVisibility(View.VISIBLE);
        if (fallbackTitleView != null) {
            fallbackTitleView.setVisibility(View.GONE);
        }

        Glide.with(imageView)
                .load(model)
                .centerCrop()
                .listener(new RequestListener<>() {
                    @Override
                    public boolean onLoadFailed(
                            @Nullable GlideException e,
                            Object m,
                            @androidx.annotation.NonNull Target<Drawable> target,
                            boolean isFirstResource
                    ) {
                        imageView.post(() -> {
                            imageView.setVisibility(View.GONE);
                            if (fallbackTitleView != null) {
                                fallbackTitleView.setVisibility(View.VISIBLE);
                            }
                        });
                        return false;
                    }

                    @Override
                    public boolean onResourceReady(
                            @androidx.annotation.NonNull Drawable resource,
                            @androidx.annotation.NonNull Object m,
                            Target<Drawable> target,
                            @androidx.annotation.NonNull DataSource dataSource,
                            boolean isFirstResource
                    ) {
                        imageView.post(() -> {
                            imageView.setVisibility(View.VISIBLE);
                            if (fallbackTitleView != null) {
                                fallbackTitleView.setVisibility(View.GONE);
                            }
                        });
                        return false;
                    }
                })
                .into(imageView);
    }
}
