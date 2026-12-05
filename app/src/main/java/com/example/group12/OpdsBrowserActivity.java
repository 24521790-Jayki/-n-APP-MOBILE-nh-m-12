package com.example.group12;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.group12.opds.OpdsFeed;
import com.example.group12.opds.OpdsParser;
import com.example.group12.repository.BookRepository;
import com.example.group12.util.AppExecutors;
import com.example.group12.util.BaseActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Clean-room OPDS 1.x / 2.0 Catalog Browser Activity.
 * Allows browsing public-domain or custom OPDS feeds (Calibre, Kavita, Standard Ebooks, Gutenberg)
 * and downloading EPUBs directly into the local library with SHA-256 deduplication and cover extraction.
 */
public class OpdsBrowserActivity extends BaseActivity {

    private static final String PRESET_STANDARD_EBOOKS = "https://standardebooks.org/feeds/opds";
    private static final String PRESET_GUTENBERG = "https://m.gutenberg.org/ebooks/search.opds/";
    private static final String PRESET_OPDS2_SAMPLE = "https://catalog.feedbooks.com/publicdomain/browse/top.atom";

    private EditText edtUrl;
    private TextView txtTitle;
    private TextView txtStatus;
    private ProgressBar progressBar;
    private MaterialButton btnNextPage;
    private OpdsAdapter adapter;

    private final Deque<String> urlHistory = new ArrayDeque<>();
    private String currentUrl;
    private String nextPageUrl;
    private OkHttpClient httpClient;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_opds_browser);

        View root = findViewById(R.id.opdsRoot);
        View topHeader = findViewById(R.id.topHeader);
        RecyclerView rv = findViewById(R.id.rvOpdsEntries);
        applyStandardInsets(
                root,
                topHeader,
                rv,
                null,
                true
        );

        httpClient = new OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .followRedirects(true)
                .build();

        edtUrl = findViewById(R.id.edtOpdsUrl);
        txtTitle = findViewById(R.id.txtOpdsTitle);
        txtStatus = findViewById(R.id.txtOpdsStatus);
        progressBar = findViewById(R.id.progressOpds);
        btnNextPage = findViewById(R.id.btnOpdsNextPage);
        ImageButton btnBack = findViewById(R.id.btnOpdsBack);
        MaterialButton btnClose = findViewById(R.id.btnOpdsClose);
        MaterialButton btnLoad = findViewById(R.id.btnOpdsLoad);

        adapter = new OpdsAdapter();
        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setAdapter(adapter);

        btnBack.setOnClickListener(v -> navigateBack());
        btnClose.setOnClickListener(v -> finish());

        Runnable loadFromInput = () -> {
            String url = edtUrl.getText() != null ? edtUrl.getText().toString().trim() : "";
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                url = "https://" + url;
            }
            loadFeed(url, true);
        };

        btnLoad.setOnClickListener(v -> loadFromInput.run());
        edtUrl.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO) {
                loadFromInput.run();
                return true;
            }
            return false;
        });

        findViewById(R.id.btnPresetStandardEbooks).setOnClickListener(v -> loadFeed(PRESET_STANDARD_EBOOKS, true));
        findViewById(R.id.btnPresetGutenberg).setOnClickListener(v -> loadFeed(PRESET_GUTENBERG, true));
        findViewById(R.id.btnPresetFeedbooks).setOnClickListener(v -> loadFeed(PRESET_OPDS2_SAMPLE, true));

        btnNextPage.setOnClickListener(v -> {
            if (nextPageUrl != null && !nextPageUrl.isEmpty()) {
                loadFeed(nextPageUrl, true);
            }
        });

        // Load default public-domain catalog
        loadFeed(PRESET_STANDARD_EBOOKS, false);
    }

    private void navigateBack() {
        if (!urlHistory.isEmpty()) {
            String previous = urlHistory.pop();
            loadFeed(previous, false);
        } else {
            finish();
        }
    }

    private void loadFeed(String url, boolean pushToHistory) {
        if (url == null || url.trim().isEmpty()) return;
        if (pushToHistory && currentUrl != null && !currentUrl.equals(url)) {
            urlHistory.push(currentUrl);
        }
        currentUrl = url;
        edtUrl.setText(url);
        progressBar.setVisibility(View.VISIBLE);
        txtStatus.setVisibility(View.VISIBLE);
        txtStatus.setText(getString(R.string.opds_loading));
        btnNextPage.setVisibility(View.GONE);

        AppExecutors.getInstance().io().execute(() -> {
            try {
                Request req = new Request.Builder()
                        .url(url)
                        .header("User-Agent", "TramDocReader/1.0 (Android OPDS Client)")
                        .header("Accept", "application/atom+xml, application/opds+json, application/xml, application/json, */*")
                        .build();

                try (Response resp = httpClient.newCall(req).execute()) {
                    if (!resp.isSuccessful() || resp.body() == null) {
                        int code = resp.code();
                        runOnUiThread(() -> showError(getString(R.string.opds_load_failed, code)));
                        return;
                    }
                    String body = resp.body().string();
                    String finalUrl = resp.request().url().toString();
                    OpdsFeed feed = OpdsParser.parse(OpdsBrowserActivity.this, body, finalUrl);

                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        progressBar.setVisibility(View.GONE);
                        if (feed.title != null && !feed.title.isEmpty()) {
                            txtTitle.setText(feed.title);
                        }
                        adapter.setEntries(feed.entries);
                        nextPageUrl = feed.nextPageUrl;
                        btnNextPage.setVisibility(
                                (nextPageUrl != null && !nextPageUrl.isEmpty()) ? View.VISIBLE : View.GONE
                        );
                        if (feed.entries.isEmpty()) {
                            txtStatus.setVisibility(View.VISIBLE);
                            txtStatus.setText(getString(R.string.opds_empty));
                        } else {
                            txtStatus.setVisibility(View.VISIBLE);
                            txtStatus.setText(getString(R.string.opds_found_count, feed.entries.size()));
                        }
                    });
                }
            } catch (Exception e) {
                runOnUiThread(() -> showError(getString(R.string.opds_connect_error, e.getMessage())));
            }
        });
    }

    private void showError(String message) {
        if (isFinishing() || isDestroyed()) return;
        progressBar.setVisibility(View.GONE);
        txtStatus.setVisibility(View.VISIBLE);
        txtStatus.setText(message);
    }

    private void downloadAndImportBook(OpdsFeed.OpdsEntry entry) {
        if (entry == null || entry.epubDownloadUrl == null) return;
        Toast.makeText(this, getString(R.string.opds_downloading_epub, entry.title), Toast.LENGTH_SHORT).show();
        progressBar.setVisibility(View.VISIBLE);

        AppExecutors.getInstance().io().execute(() -> {
            File tempFile = null;
            try {
                Request req = new Request.Builder()
                        .url(entry.epubDownloadUrl)
                        .header("User-Agent", "TramDocReader/1.0 (Android OPDS Client)")
                        .build();
                try (Response resp = httpClient.newCall(req).execute()) {
                    ResponseBody body = resp.body();
                    if (!resp.isSuccessful() || body == null) {
                        int code = resp.code();
                        runOnUiThread(() -> {
                            progressBar.setVisibility(View.GONE);
                            Toast.makeText(this, getString(R.string.opds_download_failed, code), Toast.LENGTH_LONG).show();
                        });
                        return;
                    }

                    tempFile = File.createTempFile("opds_", ".epub", getCacheDir());
                    try (InputStream is = body.byteStream();
                         FileOutputStream fos = new FileOutputStream(tempFile)) {
                        byte[] buf = new byte[8192];
                        int len;
                        while ((len = is.read(buf)) != -1) {
                            fos.write(buf, 0, len);
                        }
                    }

                    String safeFilename = (entry.title != null ? entry.title.replaceAll("[^a-zA-Z0-9._\\- ]", "_") : "opds_book") + ".epub";
                    File finalTemp = tempFile;
                    BookRepository.getInstance(this).importLocalEpubFile(finalTemp, safeFilename, result -> {
                        if (finalTemp.exists()) finalTemp.delete();
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            progressBar.setVisibility(View.GONE);
                            if (result.success) {
                                String msg = result.isDuplicate
                                        ? getString(R.string.opds_duplicate)
                                        : getString(R.string.opds_imported, result.bookEntity.getTitle());
                                Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                            } else {
                                Toast.makeText(this, getString(R.string.library_import_error, result.errorMessage), Toast.LENGTH_LONG).show();
                            }
                        });
                    });
                }
            } catch (Exception e) {
                if (tempFile != null && tempFile.exists()) tempFile.delete();
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(this, getString(R.string.opds_download_error, e.getMessage()), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private class OpdsAdapter extends RecyclerView.Adapter<OpdsAdapter.VH> {
        private List<OpdsFeed.OpdsEntry> items = new ArrayList<>();

        void setEntries(List<OpdsFeed.OpdsEntry> list) {
            this.items = list != null ? list : new ArrayList<>();
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            Context ctx = parent.getContext();
            int surfaceLow = MaterialColors.getColor(
                    ctx, com.google.android.material.R.attr.colorSurfaceContainerLow, 0xFFFFFFFF);
            int outlineVariant = MaterialColors.getColor(
                    ctx, com.google.android.material.R.attr.colorOutlineVariant, 0xFFE2E8F0);
            int surfaceHighest = MaterialColors.getColor(
                    ctx, com.google.android.material.R.attr.colorSurfaceContainerHighest, 0xFFE2E8F0);
            int onSurface = MaterialColors.getColor(
                    ctx, com.google.android.material.R.attr.colorOnSurface, 0xFF0F172A);
            int primary = MaterialColors.getColor(
                    ctx, androidx.appcompat.R.attr.colorPrimary, 0xFF2563EB);
            int onSurfaceVariant = MaterialColors.getColor(
                    ctx, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF64748B);

            MaterialCardView card = new MaterialCardView(ctx);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(4), 0, dp(6));
            card.setLayoutParams(lp);
            card.setRadius(dp(16));
            card.setCardElevation(0f);
            card.setCardBackgroundColor(surfaceLow);
            card.setStrokeColor(outlineVariant);
            card.setStrokeWidth(dp(1));

            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));

            ImageView imgCover = new ImageView(ctx);
            LinearLayout.LayoutParams imgLp = new LinearLayout.LayoutParams(dp(52), dp(72));
            imgLp.setMarginEnd(dp(12));
            imgCover.setLayoutParams(imgLp);
            imgCover.setScaleType(ImageView.ScaleType.CENTER_CROP);
            imgCover.setBackgroundColor(surfaceHighest);
            row.addView(imgCover);

            LinearLayout textCol = new LinearLayout(ctx);
            textCol.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            textCol.setLayoutParams(colLp);

            TextView tvTitle = new TextView(ctx);
            tvTitle.setTextSize(15f);
            tvTitle.setTextColor(onSurface);
            tvTitle.setMaxLines(2);
            tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
            textCol.addView(tvTitle);

            TextView tvAuthor = new TextView(ctx);
            tvAuthor.setTextSize(12f);
            tvAuthor.setTextColor(primary);
            tvAuthor.setMaxLines(1);
            textCol.addView(tvAuthor);

            TextView tvSummary = new TextView(ctx);
            tvSummary.setTextSize(12f);
            tvSummary.setTextColor(onSurfaceVariant);
            tvSummary.setMaxLines(2);
            textCol.addView(tvSummary);

            row.addView(textCol);

            TextView tvAction = new TextView(ctx);
            LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            actLp.setMarginStart(dp(8));
            tvAction.setLayoutParams(actLp);
            tvAction.setPadding(dp(12), dp(6), dp(12), dp(6));
            tvAction.setTextSize(12f);
            tvAction.setTypeface(null, android.graphics.Typeface.BOLD);
            row.addView(tvAction);

            card.addView(row);
            return new VH(card, imgCover, tvTitle, tvAuthor, tvSummary, tvAction);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            OpdsFeed.OpdsEntry entry = items.get(position);
            Context ctx = h.itemView.getContext();
            h.tvTitle.setText(entry.title != null ? entry.title : "");

            if (entry.author != null && !entry.author.isEmpty()) {
                h.tvAuthor.setVisibility(View.VISIBLE);
                h.tvAuthor.setText(entry.author);
            } else {
                h.tvAuthor.setVisibility(View.GONE);
            }

            if (entry.summary != null && !entry.summary.isEmpty()) {
                h.tvSummary.setVisibility(View.VISIBLE);
                h.tvSummary.setText(entry.summary);
            } else {
                h.tvSummary.setVisibility(View.GONE);
            }

            if (entry.coverUrl != null && !entry.coverUrl.isEmpty()) {
                h.imgCover.setVisibility(View.VISIBLE);
                Glide.with(ctx)
                        .load(entry.coverUrl)
                        .centerCrop()
                        .into(h.imgCover);
            } else {
                Glide.with(ctx).clear(h.imgCover);
                h.imgCover.setVisibility(entry.isBook() ? View.VISIBLE : View.GONE);
            }

            GradientDrawable pill = new GradientDrawable();
            pill.setCornerRadius(dp(12));
            if (entry.isBook()) {
                int primary = MaterialColors.getColor(
                        ctx, androidx.appcompat.R.attr.colorPrimary, 0xFF2563EB);
                int onPrimary = MaterialColors.getColor(
                        ctx, com.google.android.material.R.attr.colorOnPrimary, 0xFFFFFFFF);
                h.tvAction.setText(getString(R.string.opds_action_download));
                h.tvAction.setTextColor(onPrimary);
                pill.setColor(primary);
                h.tvAction.setBackground(pill);
                h.itemView.setOnClickListener(v -> downloadAndImportBook(entry));
            } else {
                int container = MaterialColors.getColor(
                        ctx, com.google.android.material.R.attr.colorSecondaryContainer, 0xFFEDE9FE);
                int onContainer = MaterialColors.getColor(
                        ctx, com.google.android.material.R.attr.colorOnSecondaryContainer, 0xFF2E1065);
                h.tvAction.setText(getString(R.string.opds_action_open));
                h.tvAction.setTextColor(onContainer);
                pill.setColor(container);
                h.tvAction.setBackground(pill);
                h.itemView.setOnClickListener(v -> loadFeed(entry.navigationUrl, true));
            }
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final ImageView imgCover;
            final TextView tvTitle, tvAuthor, tvSummary, tvAction;

            VH(View itemView, ImageView imgCover, TextView tvTitle, TextView tvAuthor, TextView tvSummary, TextView tvAction) {
                super(itemView);
                this.imgCover = imgCover;
                this.tvTitle = tvTitle;
                this.tvAuthor = tvAuthor;
                this.tvSummary = tvSummary;
                this.tvAction = tvAction;
            }
        }
    }
}
