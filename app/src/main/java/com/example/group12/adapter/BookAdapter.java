package com.example.group12.adapter;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.group12.LibrarySettingsActivity;
import com.example.group12.R;
import com.example.group12.api.Book;
import com.example.group12.db.entity.ReadingProgress;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class BookAdapter extends RecyclerView.Adapter<BookAdapter.BookViewHolder> {

    public static final int VIEW_TYPE_GRID = 0;
    public static final int VIEW_TYPE_LIST = 1;

    public static final int SORT_NEWEST = 0;
    public static final int SORT_OLDEST = 1;
    public static final int SORT_TITLE_AZ = 2;
    public static final int SORT_AUTHOR_AZ = 3;
    public static final int SORT_RECENT_READ = 4;

    public static final int FILTER_ALL = 0;
    public static final int FILTER_OFFLINE = 1;
    public static final int FILTER_COMMUNITY = 2;
    public static final int FILTER_FAVORITE = 3;

    // Danh sach sach goc
    private final List<Book> allBooks = new ArrayList<>();

    // Danh sach sach sau khi loc va sap xep
    private final List<Book> bookList = new ArrayList<>();

    // Che do gop nhom series
    private final List<BookGroup> allGroups = new ArrayList<>();
    private final List<BookGroup> groupList = new ArrayList<>();
    private boolean grouped = false;

    // Map luu tien do doc theo bookId
    private Map<Integer, ReadingProgress> progressMap = new HashMap<>();

    private int currentDisplayMode = VIEW_TYPE_GRID;
    private int currentSortType = SORT_NEWEST;
    private String currentKeyword = "";
    private int currentFilterType = FILTER_ALL;

    private Context context;

    // Callback khi nhan vao sach
    public interface OnBookClickListener {
        void onBookClick(Book book);
    }

    // Callback khi nhan nut tai sach
    public interface OnDownloadClickListener {
        void onDownloadClick(Book book);
    }

    private OnBookClickListener listener;
    private OnDownloadClickListener downloadListener;

    public void setOnBookClickListener(OnBookClickListener listener) {
        this.listener = listener;
    }

    public void setOnDownloadClickListener(OnDownloadClickListener listener) {
        this.downloadListener = listener;
    }

    public void setDisplayMode(int displayMode) {
        if (this.currentDisplayMode != displayMode) {
            this.currentDisplayMode = displayMode;
            notifyDataSetChanged();
        }
    }

    public int getDisplayMode() {
        return currentDisplayMode;
    }

    public void setProgressMap(Map<Integer, ReadingProgress> progressMap) {
        this.progressMap = progressMap != null ? progressMap : new HashMap<>();
        notifyDataSetChanged();
    }

    // Loc sach theo loai (Tat ca, Audio, Offline, Cong dong, Yeu thich)
    public void setFilterType(int filterType, Context context) {
        this.currentFilterType = filterType;
        this.context = context;
        applyFilterAndSort();
    }

    // Cap nhat danh sach sach
    public void setBooks(List<Book> books) {
        grouped = false;
        allBooks.clear();

        if (books != null) {
            allBooks.addAll(books);
        }

        applyFilterAndSort();
    }

    // Cap nhat danh sach nhom (series + sach don)
    public void setGroups(List<BookGroup> groups) {
        grouped = true;
        allGroups.clear();
        if (groups != null) allGroups.addAll(groups);
        applyFilterAndSort();
    }

    public interface OnGroupClickListener {
        void onGroupClick(BookGroup group);
    }

    private OnGroupClickListener groupListener;

    public void setOnGroupClickListener(OnGroupClickListener l) {
        this.groupListener = l;
    }

    // Tim kiem sach theo ten sach va tac gia
    public void filterBooks(String query) {
        this.currentKeyword = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        applyFilterAndSort();
    }

    // Sap xep sach
    public void sortBooks(int sortType) {
        this.currentSortType = sortType;
        applyFilterAndSort();
    }

    public int getCurrentSortType() {
        return currentSortType;
    }

    private void applyFilterAndSort() {
        if (grouped) {
            applyFilterAndSortGroups();
            return;
        }
        bookList.clear();

        for (Book book : allBooks) {
            String title = book.getTitle() == null ? "" : book.getTitle().toLowerCase(Locale.ROOT);
            String author = book.getAuthor() == null ? "" : book.getAuthor().toLowerCase(Locale.ROOT);
            String category = book.getCategoryName() == null ? "" : book.getCategoryName().toLowerCase(Locale.ROOT);

            boolean matchesKeyword = currentKeyword.isEmpty()
                    || title.contains(currentKeyword)
                    || author.contains(currentKeyword)
                    || category.contains(currentKeyword);

            if (!matchesKeyword) continue;

            boolean matchesFilter = true;
            switch (currentFilterType) {
                case FILTER_OFFLINE:
                    if (context != null) {
                        SharedPreferences prefs = context.getSharedPreferences("epub_prefs", Context.MODE_PRIVATE);
                        matchesFilter = prefs.getBoolean("epub_downloaded_" + book.getBookID(), false);
                    }
                    break;
                case FILTER_COMMUNITY:
                    String cat = book.getCategoryName();
                    matchesFilter = cat != null && ("community".equalsIgnoreCase(cat) || "Cộng đồng".equalsIgnoreCase(cat) || "cong dong".equalsIgnoreCase(cat));
                    break;
                case FILTER_FAVORITE:
                    if (context != null) {
                        SharedPreferences favPrefs = context.getSharedPreferences("favorite_books_prefs", Context.MODE_PRIVATE);
                        matchesFilter = favPrefs.getBoolean("fav_" + book.getBookID(), false);
                    }
                    break;
                case FILTER_ALL:
                default:
                    matchesFilter = true;
                    break;
            }

            if (matchesFilter) {
                bookList.add(book);
            }
        }

        Collator collator = Collator.getInstance(Locale.forLanguageTag("vi-VN"));
        collator.setStrength(Collator.PRIMARY);

        switch (currentSortType) {
            case SORT_OLDEST:
                Collections.sort(bookList, (b1, b2) -> Integer.compare(b1.getBookID(), b2.getBookID()));
                break;
            case SORT_TITLE_AZ:
                Collections.sort(bookList, (b1, b2) -> {
                    String t1 = b1.getTitle() == null ? "" : b1.getTitle();
                    String t2 = b2.getTitle() == null ? "" : b2.getTitle();
                    return collator.compare(t1, t2);
                });
                break;
            case SORT_AUTHOR_AZ:
                Collections.sort(bookList, (b1, b2) -> {
                    String a1 = b1.getAuthor() == null ? "" : b1.getAuthor();
                    String a2 = b2.getAuthor() == null ? "" : b2.getAuthor();
                    return collator.compare(a1, a2);
                });
                break;
            case SORT_RECENT_READ:
                if (context != null) {
                    SharedPreferences prefs = context.getSharedPreferences("reading_history_prefs", Context.MODE_PRIVATE);
                    Collections.sort(bookList, (b1, b2) -> {
                        long t1 = prefs.getLong("last_read_" + b1.getBookID(), 0);
                        long t2 = prefs.getLong("last_read_" + b2.getBookID(), 0);
                        return Long.compare(t2, t1);
                    });
                } else {
                    Collections.sort(bookList, (b1, b2) -> Integer.compare(b2.getBookID(), b1.getBookID()));
                }
                break;
            case SORT_NEWEST:
            default:
                Collections.sort(bookList, (b1, b2) -> Integer.compare(b2.getBookID(), b1.getBookID()));
                break;
        }

        notifyDataSetChanged();
    }

    private void applyFilterAndSortGroups() {
        groupList.clear();
        for (BookGroup g : allGroups) {
            StringBuilder hay = new StringBuilder();
            if (g.seriesName != null) hay.append(g.seriesName.toLowerCase(Locale.ROOT)).append(' ');
            if (g.representative != null) {
                if (g.representative.getTitle() != null) hay.append(g.representative.getTitle().toLowerCase(Locale.ROOT)).append(' ');
                if (g.representative.getAuthor() != null) hay.append(g.representative.getAuthor().toLowerCase(Locale.ROOT));
            }
            if (currentKeyword.isEmpty() || hay.toString().contains(currentKeyword)) {
                boolean matchesFilter = true;
                if (currentFilterType != FILTER_ALL && g.representative != null) {
                    Book rep = g.representative;
                    switch (currentFilterType) {
                        case FILTER_OFFLINE:
                            if (context != null) {
                                SharedPreferences prefs = context.getSharedPreferences("epub_prefs", Context.MODE_PRIVATE);
                                matchesFilter = prefs.getBoolean("epub_downloaded_" + rep.getBookID(), false);
                            }
                            break;
                        case FILTER_COMMUNITY:
                            String cat = rep.getCategoryName();
                            matchesFilter = cat != null && ("community".equalsIgnoreCase(cat) || "Cộng đồng".equalsIgnoreCase(cat) || "cong dong".equalsIgnoreCase(cat));
                            break;
                        case FILTER_FAVORITE:
                            if (context != null) {
                                SharedPreferences favPrefs = context.getSharedPreferences("favorite_books_prefs", Context.MODE_PRIVATE);
                                matchesFilter = favPrefs.getBoolean("fav_" + rep.getBookID(), false);
                            }
                            break;
                    }
                }
                if (matchesFilter) {
                    groupList.add(g);
                }
            }
        }
        Collator collator = Collator.getInstance(Locale.getDefault());
        collator.setStrength(Collator.PRIMARY);
        groupList.sort((g1, g2) -> {
            String t1 = (g1.representative != null && g1.representative.getTitle() != null) ? g1.representative.getTitle() : "";
            String t2 = (g2.representative != null && g2.representative.getTitle() != null) ? g2.representative.getTitle() : "";
            return collator.compare(t1, t2);
        });
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return currentDisplayMode;
    }

    @NonNull
    @Override
    public BookViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType
    ) {
        int layoutId = viewType == VIEW_TYPE_LIST ? R.layout.item_book_list : R.layout.item_book;
        View view = LayoutInflater.from(parent.getContext())
                .inflate(layoutId, parent, false);

        return new BookViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull BookViewHolder holder,
            int position
    ) {
        if (grouped) {
            bindGroup(holder, position);
            return;
        }
        Book book = bookList.get(position);

        holder.txtBookTitle.setText(book.getTitle());

        holder.txtBookAuthor.setText(
                book.getAuthor() == null || book.getAuthor().trim().isEmpty()
                        ? "Khuyết danh"
                        : book.getAuthor()
        );

        holder.txtBookCategory.setText(
                book.getCategoryName() == null || book.getCategoryName().trim().isEmpty()
                        ? "Chưa phân loại"
                        : book.getCategoryName()
        );

        bindBookCover(holder, book);

        if (holder.txtBookStatus != null) {
            holder.txtBookStatus.setText("Có sẵn");
        }

        // Hien thi tien do doc dua tren cai dat "pref_show_progress" trong LibrarySettingsActivity
        bindReadingProgress(holder, book.getBookID());

        // Download button logic
        if (holder.btnDownloadBook != null && context != null) {
            SharedPreferences prefs = context.getSharedPreferences("epub_prefs", Context.MODE_PRIVATE);
            boolean isDownloaded = prefs.getBoolean("epub_downloaded_" + book.getBookID(), false);
            
            if (isDownloaded) {
                holder.btnDownloadBook.setVisibility(View.GONE);
            } else {
                holder.btnDownloadBook.setVisibility(View.VISIBLE);
                holder.btnDownloadBook.setOnClickListener(v -> {
                    if (downloadListener != null) {
                        downloadListener.onDownloadClick(book);
                    }
                });
            }
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onBookClick(book);
            }
        });
    }

    // Bind mot nhom (series hoac sach don)
    private void bindGroup(BookViewHolder holder, int position) {
        BookGroup g = groupList.get(position);
        Book book = g.representative;
        holder.txtBookTitle.setText(g.isSeries ? g.seriesName : (book != null ? book.getTitle() : ""));
        holder.txtBookAuthor.setText(
                book != null && book.getAuthor() != null && !book.getAuthor().trim().isEmpty()
                        ? book.getAuthor() : "Khuyết danh");
        holder.txtBookCategory.setText(
                book != null && book.getCategoryName() != null && !book.getCategoryName().trim().isEmpty()
                        ? book.getCategoryName() : "Chưa phân loại");
        bindBookCover(holder, book);
        if (holder.txtBookStatus != null) {
            holder.txtBookStatus.setText(g.isSeries ? (g.volumes.size() + " tập") : "Có sẵn");
            holder.txtBookStatus.setVisibility(View.VISIBLE);
        }

        if (book != null) {
            bindReadingProgress(holder, book.getBookID());
        }

        if (!g.isSeries && holder.btnDownloadBook != null && book != null && context != null) {
            SharedPreferences prefs = context.getSharedPreferences("epub_prefs", Context.MODE_PRIVATE);
            boolean isDownloaded = prefs.getBoolean("epub_downloaded_" + book.getBookID(), false);
            
            if (isDownloaded) {
                holder.btnDownloadBook.setVisibility(View.GONE);
            } else {
                holder.btnDownloadBook.setVisibility(View.VISIBLE);
                holder.btnDownloadBook.setOnClickListener(v -> {
                    if (downloadListener != null) {
                        downloadListener.onDownloadClick(book);
                    }
                });
            }
        } else if (holder.btnDownloadBook != null) {
            holder.btnDownloadBook.setVisibility(View.GONE);
        }

        holder.itemView.setOnClickListener(v -> {
            if (g.isSeries) {
                if (groupListener != null) groupListener.onGroupClick(g);
            } else if (listener != null && book != null) {
                listener.onBookClick(book);
            }
        });
    }

    private void bindBookCover(BookViewHolder holder, Book book) {
        String title = book != null && book.getTitle() != null ? book.getTitle() : "";
        String coverPath = book != null ? book.getCoverImagePath() : null;
        boolean hasCover = false;

        if (holder.imgBookCover != null && coverPath != null && !coverPath.trim().isEmpty()) {
            if (coverPath.startsWith("http://") || coverPath.startsWith("https://")) {
                hasCover = true;
                holder.imgBookCover.setVisibility(View.VISIBLE);
                com.bumptech.glide.Glide.with(holder.imgBookCover)
                        .load(coverPath)
                        .centerCrop()
                        .into(holder.imgBookCover);
            } else {
                java.io.File coverFile = new java.io.File(coverPath);
                if (coverFile.exists() && coverFile.length() > 0) {
                    hasCover = true;
                    holder.imgBookCover.setVisibility(View.VISIBLE);
                    com.bumptech.glide.Glide.with(holder.imgBookCover)
                            .load(coverFile)
                            .centerCrop()
                            .into(holder.imgBookCover);
                }
            }
        }

        if (!hasCover && holder.imgBookCover != null) {
            com.bumptech.glide.Glide.with(holder.imgBookCover).clear(holder.imgBookCover);
            holder.imgBookCover.setImageDrawable(null);
            holder.imgBookCover.setVisibility(View.GONE);
        }

        if (holder.txtBookCoverTitle != null) {
            holder.txtBookCoverTitle.setText(title);
            holder.txtBookCoverTitle.setVisibility(hasCover ? View.GONE : View.VISIBLE);
        }
    }

    private void bindReadingProgress(BookViewHolder holder, int bookId) {
        if (holder.layoutProgressContainer == null) return;

        Context ctx = holder.itemView.getContext();
        SharedPreferences libPrefs = ctx.getSharedPreferences(LibrarySettingsActivity.PREF_NAME, Context.MODE_PRIVATE);
        boolean showProgress = libPrefs.getBoolean(LibrarySettingsActivity.KEY_SHOW_PROGRESS, true);

        if (!showProgress) {
            holder.layoutProgressContainer.setVisibility(View.GONE);
            return;
        }

        holder.layoutProgressContainer.setVisibility(View.VISIBLE);
        ReadingProgress progress = progressMap.get(bookId);

        if (progress != null && (progress.getChapterIndex() > 0 || progress.getParagraphIndex() > 0)) {
            int chapNum = progress.getChapterIndex() + 1;
            int estPercent = Math.min(100, Math.max(10, chapNum * 15));
            if (holder.txtReadingProgress != null) {
                holder.txtReadingProgress.setText("Đã đọc: Chương " + chapNum + " (" + estPercent + "%)");
            }
            if (holder.progressBarReading != null) {
                holder.progressBarReading.setProgress(estPercent);
            }
        } else {
            if (holder.txtReadingProgress != null) {
                holder.txtReadingProgress.setText("Chưa đọc");
            }
            if (holder.progressBarReading != null) {
                holder.progressBarReading.setProgress(0);
            }
        }
    }

    @Override
    public int getItemCount() {
        return grouped ? groupList.size() : bookList.size();
    }

    static class BookViewHolder extends RecyclerView.ViewHolder {

        android.widget.ImageView imgBookCover;
        TextView txtBookTitle;
        TextView txtBookAuthor;
        TextView txtBookCategory;
        TextView txtBookCoverTitle;
        TextView txtBookStatus;
        ImageButton btnDownloadBook;
        View layoutProgressContainer;
        TextView txtReadingProgress;
        ProgressBar progressBarReading;

        public BookViewHolder(@NonNull View itemView) {
            super(itemView);

            imgBookCover = itemView.findViewById(R.id.imgBookCover);
            txtBookTitle = itemView.findViewById(R.id.txtBookTitle);
            txtBookAuthor = itemView.findViewById(R.id.txtBookAuthor);
            txtBookCategory = itemView.findViewById(R.id.txtBookCategory);
            txtBookCoverTitle = itemView.findViewById(R.id.txtBookCoverTitle);
            txtBookStatus = itemView.findViewById(R.id.txtBookStatus);
            btnDownloadBook = itemView.findViewById(R.id.btnDownloadBook);
            layoutProgressContainer = itemView.findViewById(R.id.layoutProgressContainer);
            txtReadingProgress = itemView.findViewById(R.id.txtReadingProgress);
            progressBarReading = itemView.findViewById(R.id.progressBarReading);
        }
    }
}
