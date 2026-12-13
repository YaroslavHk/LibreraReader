package com.foobnix.words;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.util.Pair;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.foobnix.android.utils.Dips;
import com.foobnix.model.AppBookmark;
import com.foobnix.model.AppSP;
import com.foobnix.model.AppState;
import com.foobnix.pdf.info.ExtUtils;
import com.foobnix.pdf.info.R;
import com.foobnix.pdf.info.wrapper.DocumentController;
import com.foobnix.ui2.fragment.UIFragment;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class WordsFragment extends UIFragment<UnknownWords.Entry> {

    public static final Pair<Integer, Integer> PAIR =
            new Pair<Integer, Integer>(R.string.my_words, R.drawable.glyphicons_695_text_background);

    private static final int SCOPE_CHAPTER = 0;
    private static final int SCOPE_BOOK = 1;
    private static final int SCOPE_ALL = 2;

    private final List<UnknownWords.Entry> shown = new ArrayList<UnknownWords.Entry>();
    private final TextView[] chips = new TextView[3];
    private TextView where;
    private TextView empty;
    private Adapter adapter;

    private String bookPath = "";
    private String bookTitle = "";
    private int chapter = -1;
    private String chapterTitle = "";

    @Override
    public Pair<Integer, Integer> getNameAndIconRes() {
        return PAIR;
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        final Context c = inflater.getContext();
        final int pad = Dips.dpToPx(8);
        final int onHeader = isInk() ? Color.BLACK : Color.WHITE;

        final LinearLayout root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);

        final LinearLayout header = new LinearLayout(c);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(pad, pad / 2, pad / 2, pad / 2);

        final LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        final String[] names = {"Глава", "Книга", "Все"};
        for (int i = 0; i < chips.length; i++) {
            final int scope = i;
            final TextView chip = new TextView(c);
            chip.setTextColor(onHeader);
            chip.setTextSize(14);
            chip.setGravity(Gravity.CENTER);
            chip.setSingleLine(true);
            chip.setPadding(pad, pad / 2, pad, pad / 2);
            chip.setTag(names[i]);
            chip.setOnClickListener(v -> {
                UnknownWords.get().setScope(scope);
                refresh();
            });
            final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Dips.dpToPx(34), 1f);
            lp.rightMargin = pad / 2;
            row.addView(chip, lp);
            chips[i] = chip;
        }
        final ImageView more = new ImageView(c);
        more.setImageResource(R.drawable.glyphicons_498_more_vertical);
        more.setColorFilter(onHeader);
        more.setPadding(pad, pad, pad, pad);
        more.setContentDescription("Настройки");
        more.setBackgroundResource(android.R.drawable.list_selector_background);
        more.setOnClickListener(this::showSettings);
        row.addView(more, new LinearLayout.LayoutParams(Dips.dpToPx(40), Dips.dpToPx(40)));
        header.addView(row);

        where = new TextView(c);
        where.setTextColor(onHeader);
        where.setAlpha(0.85f);
        where.setTextSize(12);
        where.setSingleLine(true);
        where.setEllipsize(TextUtils.TruncateAt.END);
        where.setPadding(pad / 2, pad / 2, pad, 0);
        header.addView(where);

        root.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        empty = new TextView(c);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(pad * 3, pad * 4, pad * 3, pad);
        root.addView(empty, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        recyclerView = new RecyclerView(c);
        recyclerView.setLayoutManager(new LinearLayoutManager(c));
        recyclerView.setClipToPadding(false);
        adapter = new Adapter();
        recyclerView.setAdapter(adapter);
        root.addView(recyclerView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    public void notifyFragment() {
        refresh();
    }

    @Override
    public void resetFragment() {
        refresh();
    }

    @Override
    public void onTintChanged() {
        refresh();
    }

    private static boolean isInk() {
        return AppState.get().appTheme == AppState.THEME_INK;
    }

    private void readContext() {
        final DocumentController reader = Reader.get();
        chapter = -1;
        chapterTitle = "";
        if (reader != null && reader.getCurrentBook() != null) {
            bookPath = reader.getCurrentBook().getPath();
            bookTitle = reader.getTitle() == null ? "" : reader.getTitle();
            chapter = WordsMenu.chapter(reader);
            if (chapter >= 0) {
                final String title = reader.getCurrentOutline().get(chapter).getTitleAsString();
                chapterTitle = title == null ? "" : title.trim();
            }
            return;
        }
        bookPath = AppSP.get().lastBookPath == null ? "" : AppSP.get().lastBookPath;
        bookTitle = "";
        for (UnknownWords.Entry e : UnknownWords.get().list()) {
            final UnknownWords.Place p = e.in(bookPath, null);
            if (p != null && !p.title.isEmpty()) {
                bookTitle = p.title;
                break;
            }
        }
        if (bookTitle.isEmpty() && !bookPath.isEmpty()) {
            bookTitle = new File(bookPath).getName();
        }
    }

    private List<UnknownWords.Entry> filter(final List<UnknownWords.Entry> all, final int scope) {
        if (scope == SCOPE_ALL) {
            return all;
        }
        final List<UnknownWords.Entry> out = new ArrayList<UnknownWords.Entry>();
        for (UnknownWords.Entry e : all) {
            if (scope == SCOPE_CHAPTER ? e.inChapter(bookPath, bookTitle, chapter) : e.in(bookPath, bookTitle) != null) {
                out.add(e);
            }
        }
        return out;
    }

    private int effectiveScope() {
        int scope = UnknownWords.get().getScope();
        if (scope == SCOPE_CHAPTER && chapter < 0) {
            scope = SCOPE_BOOK;
        }
        if (scope == SCOPE_BOOK && bookPath.isEmpty() && bookTitle.isEmpty()) {
            scope = SCOPE_ALL;
        }
        return scope;
    }

    private void refresh() {
        if (adapter == null || getContext() == null) {
            return;
        }
        readContext();
        final List<UnknownWords.Entry> all = UnknownWords.get().list();
        final int scope = effectiveScope();
        final int onHeader = isInk() ? Color.BLACK : Color.WHITE;
        for (int i = 0; i < chips.length; i++) {
            final boolean available = i == SCOPE_ALL
                    || (i == SCOPE_BOOK && !(bookPath.isEmpty() && bookTitle.isEmpty()))
                    || (i == SCOPE_CHAPTER && chapter >= 0);
            chips[i].setText(chips[i].getTag() + " " + (available ? filter(all, i).size() : 0));
            chips[i].setEnabled(available);
            chips[i].setAlpha(available ? 1f : 0.4f);
            chips[i].setTypeface(null, i == scope ? Typeface.BOLD : Typeface.NORMAL);
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(Dips.dpToPx(17));
            if (i == scope) {
                bg.setColor((onHeader & 0x00FFFFFF) | 0x33000000);
                bg.setStroke(Dips.dpToPx(1), onHeader);
            }
            chips[i].setBackground(bg);
        }
        if (scope == SCOPE_CHAPTER) {
            where.setText(chapterTitle.isEmpty() ? bookTitle : chapterTitle + " · " + bookTitle);
        } else if (scope == SCOPE_BOOK) {
            where.setText(bookTitle);
        } else {
            where.setText("Все книги · " + all.size() + " " + plural(all.size()));
        }

        final List<UnknownWords.Entry> list = new ArrayList<UnknownWords.Entry>(filter(all, scope));
        sort(list, UnknownWords.get().getSort(), scope == SCOPE_ALL ? null : bookPath, bookTitle);
        shown.clear();
        shown.addAll(list);
        adapter.notifyDataSetChanged();
        empty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
        empty.setText(scope == SCOPE_ALL
                ? "Пока пусто. Выделите слово в книге и нажмите кнопку отметки или перевода."
                : scope == SCOPE_CHAPTER ? "В этой главе вы ещё не отмечали слова." : "В этой книге вы ещё не отмечали слова.");
    }

    private static void sort(final List<UnknownWords.Entry> list, final int sort, final String path, final String title) {
        if (sort == UnknownWords.SORT_PLACE) {
            Collections.sort(list, (a, b) -> {
                final UnknownWords.Place pa = path == null ? a.first() : a.in(path, title);
                final UnknownWords.Place pb = path == null ? b.first() : b.in(path, title);
                if (pa == null || pb == null) {
                    return pa == null ? (pb == null ? 0 : 1) : -1;
                }
                if (path == null) {
                    final int byBook = bookName(pa).compareToIgnoreCase(bookName(pb));
                    if (byBook != 0) {
                        return byBook;
                    }
                }
                return Float.compare(pa.percent, pb.percent);
            });
        } else if (sort == UnknownWords.SORT_ABC) {
            Collections.sort(list, (a, b) -> a.text.compareToIgnoreCase(b.text));
        } else if (sort == UnknownWords.SORT_OLDEST) {
            Collections.sort(list, (a, b) -> Long.compare(a.time, b.time));
        } else {
            Collections.sort(list, (a, b) -> Long.compare(b.time, a.time));
        }
    }

    private static String bookName(final UnknownWords.Place p) {
        return p.title.isEmpty() ? new File(p.path).getName() : p.title;
    }

    static String plural(final int n) {
        final int mod100 = n % 100;
        final int mod10 = n % 10;
        if (mod100 >= 11 && mod100 <= 14) {
            return "слов";
        }
        if (mod10 == 1) {
            return "слово";
        }
        if (mod10 >= 2 && mod10 <= 4) {
            return "слова";
        }
        return "слов";
    }

    private void showSettings(final View anchor) {
        final UnknownWords words = UnknownWords.get();
        final PopupMenu menu = new PopupMenu(anchor.getContext(), anchor);
        final Menu m = menu.getMenu();
        final int highlight = words.getHighlight();
        final int sort = words.getSort();
        m.add(0, 1, 0, check(highlight == UnknownWords.HIGHLIGHT_ALL) + "Подсвечивать слова из всех книг");
        m.add(0, 2, 1, check(highlight == UnknownWords.HIGHLIGHT_BOOK) + "Подсвечивать только слова этой книги");
        m.add(0, 3, 2, check(highlight == UnknownWords.HIGHLIGHT_OFF) + "Не подсвечивать");
        m.add(1, 4, 3, check(sort == UnknownWords.SORT_NEWEST) + "Сначала новые");
        m.add(1, 5, 4, check(sort == UnknownWords.SORT_OLDEST) + "Сначала старые");
        m.add(1, 6, 5, check(sort == UnknownWords.SORT_ABC) + "По алфавиту");
        m.add(1, 9, 5, check(sort == UnknownWords.SORT_PLACE) + "По книгам и главам, по ходу чтения");
        m.add(2, 7, 6, "Поделиться списком");
        m.add(2, 8, 7, "Удалить слова из списка…");
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1:
                    words.setHighlight(UnknownWords.HIGHLIGHT_ALL);
                    redrawBook();
                    break;
                case 2:
                    words.setHighlight(UnknownWords.HIGHLIGHT_BOOK);
                    redrawBook();
                    break;
                case 3:
                    words.setHighlight(UnknownWords.HIGHLIGHT_OFF);
                    redrawBook();
                    break;
                case 4:
                    words.setSort(UnknownWords.SORT_NEWEST);
                    break;
                case 5:
                    words.setSort(UnknownWords.SORT_OLDEST);
                    break;
                case 6:
                    words.setSort(UnknownWords.SORT_ABC);
                    break;
                case 9:
                    words.setSort(UnknownWords.SORT_PLACE);
                    break;
                case 7:
                    share();
                    break;
                case 8:
                    confirmClear();
                    break;
            }
            refresh();
            return true;
        });
        menu.show();
    }

    private static String check(final boolean on) {
        return on ? "✓ " : "    ";
    }

    private void share() {
        if (shown.isEmpty()) {
            return;
        }
        final Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT, UnknownWords.exportText(new ArrayList<UnknownWords.Entry>(shown)));
        startActivity(Intent.createChooser(intent, getString(R.string.my_words)));
    }

    private void confirmClear() {
        if (shown.isEmpty()) {
            return;
        }
        final List<UnknownWords.Entry> gone = new ArrayList<UnknownWords.Entry>(shown);
        final String where = effectiveScope() == SCOPE_ALL ? "все" : "показанные";
        new AlertDialog.Builder(getActivity())
                .setMessage("Удалить " + where + " " + gone.size() + " " + plural(gone.size()) + " из списка?")
                .setPositiveButton("Удалить", (d, w) -> {
                    UnknownWords.get().removeAll(gone);
                    redrawBook();
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void redrawBook() {
        final DocumentController reader = Reader.get();
        if (reader != null) {
            try {
                reader.redrawPage();
            } catch (Throwable ignored) {
            }
        }
    }

    private void open(final UnknownWords.Entry entry) {
        final Activity activity = getActivity();
        if (activity == null) {
            return;
        }
        final DocumentController reader = Reader.get();
        if (reader != null && reader.getCurrentBook() != null) {
            final UnknownWords.Place here = entry.in(reader.getCurrentBook().getPath(), reader.getTitle());
            if (here != null && !here.path.isEmpty()) {
                final AppBookmark mark = new AppBookmark(here.path, entry.text, here.percent);
                reader.goToBookmark(mark, () -> {
                    reader.closeDialogs();
                    redrawBook();
                });
                return;
            }
        }
        final UnknownWords.Place place = entry.first();
        if (place == null || place.path.isEmpty() || !new File(place.path).exists()) {
            Toast.makeText(activity, "Книга, где отмечено слово, не найдена", Toast.LENGTH_SHORT).show();
            return;
        }
        ExtUtils.showDocumentWithoutDialog2(activity, Uri.fromFile(new File(place.path)), place.percent, null,
                entry.text, null);
    }

    private void actions(final View anchor, final UnknownWords.Entry entry) {
        final PopupMenu menu = new PopupMenu(anchor.getContext(), anchor, Gravity.END);
        menu.getMenu().add(0, 1, 0, "Открыть в книге");
        menu.getMenu().add(0, 2, 1, "Копировать");
        menu.getMenu().add(0, 3, 2, "Удалить из списка");
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                open(entry);
            } else if (item.getItemId() == 2) {
                final Context c = anchor.getContext();
                final ClipboardManager clipboard = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(ClipData.newPlainText(entry.text, entry.text));
                Toast.makeText(c, c.getString(R.string.copied_text), Toast.LENGTH_SHORT).show();
            } else if (item.getItemId() == 3) {
                UnknownWords.get().remove(entry.text);
                redrawBook();
                refresh();
            }
            return true;
        });
        menu.show();
    }

    private CharSequence format(final UnknownWords.Entry e, final boolean showBook) {
        final SpannableStringBuilder s = new SpannableStringBuilder();
        s.append(e.text);
        s.setSpan(new StyleSpan(Typeface.BOLD), 0, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (!e.translation.isEmpty()) {
            s.append(" — ").append(e.translation);
        }
        if (!e.sentence.isEmpty()) {
            final int start = s.length();
            s.append("\n").append(e.sentence);
            s.setSpan(new StyleSpan(Typeface.ITALIC), start, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (showBook && !e.places.isEmpty()) {
            final StringBuilder where = new StringBuilder();
            for (UnknownWords.Place p : e.places) {
                if (where.length() > 0) {
                    where.append(", ");
                }
                where.append(bookName(p));
                if (!p.chapterTitle.isEmpty()) {
                    where.append(" · ").append(p.chapterTitle.trim());
                }
            }
            final int start = s.length();
            s.append("\n").append(where);
            s.setSpan(new RelativeSizeSpan(0.85f), start, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            s.setSpan(new ForegroundColorSpan(0xFF888888), start, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return s;
    }

    private class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            final TextView view = new TextView(parent.getContext());
            final int pad = Dips.dpToPx(12);
            view.setPadding(pad, pad * 2 / 3, pad, pad * 2 / 3);
            view.setTextSize(16);
            view.setBackgroundResource(android.R.drawable.list_selector_background);
            view.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            return new RecyclerView.ViewHolder(view) {
            };
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            final UnknownWords.Entry entry = shown.get(position);
            final TextView view = (TextView) holder.itemView;
            view.setText(format(entry, effectiveScope() == SCOPE_ALL));
            view.setOnClickListener(v -> open(entry));
            view.setOnLongClickListener(v -> {
                actions(v, entry);
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return shown.size();
        }
    }
}
