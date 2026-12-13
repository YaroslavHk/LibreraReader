package com.foobnix.words;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.RectF;

import com.foobnix.LibreraApp;
import com.foobnix.android.utils.LOG;
import com.foobnix.model.AppAnnotation;
import com.foobnix.pdf.info.model.AnnotationType;

import org.ebookdroid.droids.mupdf.codec.TextWord;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class UnknownWords {

    public static final String COLOR = "#4FC3F7";

    public static final AppAnnotation MARK = new AppAnnotation();

    static {
        MARK.color = COLOR;
        MARK.setType(AnnotationType.HIGHLIGHT);
    }

    public static final int HIGHLIGHT_ALL = 0;
    public static final int HIGHLIGHT_BOOK = 1;
    public static final int HIGHLIGHT_OFF = 2;

    public static final int SORT_NEWEST = 0;
    public static final int SORT_OLDEST = 1;
    public static final int SORT_ABC = 2;
    public static final int SORT_PLACE = 3;

    public static class Place {
        public String path = "";
        public String title = "";
        public int chapter = -1;
        public String chapterTitle = "";
        public float percent;
        public long time;

        boolean sameBook(final String otherPath, final String otherTitle) {
            if (!path.isEmpty() && otherPath != null && !otherPath.isEmpty()) {
                return path.equals(otherPath);
            }
            return path.isEmpty() && !title.isEmpty() && title.equals(otherTitle);
        }
    }

    public static class Entry {
        public String text = "";
        public String sentence = "";
        public String translation = "";
        public long time;
        public final List<Place> places = new ArrayList<Place>();

        public Place first() {
            return places.isEmpty() ? null : places.get(0);
        }

        public Place in(final String path, final String title) {
            for (Place p : places) {
                if (p.sameBook(path, title)) {
                    return p;
                }
            }
            return null;
        }

        public boolean inChapter(final String path, final String title, final int chapter) {
            if (chapter < 0) {
                return false;
            }
            for (Place p : places) {
                if (p.chapter == chapter && p.sameBook(path, title)) {
                    return true;
                }
            }
            return false;
        }

        public String key() {
            return normalize(text);
        }

        public boolean isWord() {
            return UnknownWords.isWord(text);
        }
    }

    private static UnknownWords instance;

    private final File file;
    private final SharedPreferences prefs;
    private final List<Entry> entries = new ArrayList<Entry>();
    private volatile Set<String> keys = Collections.emptySet();
    private volatile Set<String> bookKeys = Collections.emptySet();
    private String activePath = "";
    private String activeTitle = "";

    public static synchronized UnknownWords get() {
        if (instance == null) {
            instance = new UnknownWords(LibreraApp.context);
        }
        return instance;
    }

    private UnknownWords(final Context context) {
        file = new File(context.getFilesDir(), "unknown-words.json");
        prefs = context.getSharedPreferences("unknown-words", Context.MODE_PRIVATE);
        load();
    }

    public static String normalize(final String text) {
        if (text == null) {
            return "";
        }
        String s = text.replace('’', '\'').replace('­', ' ').trim().toLowerCase(Locale.ROOT);
        s = s.replaceAll("\\s+", " ");
        int start = 0;
        int end = s.length();
        while (start < end && !Character.isLetterOrDigit(s.charAt(start))) {
            start++;
        }
        while (end > start && !Character.isLetterOrDigit(s.charAt(end - 1))) {
            end--;
        }
        return s.substring(start, end);
    }

    public static boolean isWord(final String text) {
        final String n = normalize(text);
        return n.length() > 0 && n.indexOf(' ') < 0;
    }

    static List<String> baseForms(final String w) {
        final List<String> out = new ArrayList<String>();
        if (w.endsWith("'s")) {
            out.add(w.substring(0, w.length() - 2));
        }
        if (w.endsWith("ies") && w.length() > 4) {
            out.add(w.substring(0, w.length() - 3) + "y");
        }
        if (w.endsWith("ied") && w.length() > 4) {
            out.add(w.substring(0, w.length() - 3) + "y");
        }
        if (w.endsWith("es") && w.length() > 3) {
            out.add(w.substring(0, w.length() - 2));
        }
        if (w.endsWith("s") && !w.endsWith("ss") && w.length() > 3) {
            out.add(w.substring(0, w.length() - 1));
        }
        if (w.endsWith("ed") && w.length() > 4) {
            addStem(out, w.substring(0, w.length() - 2));
        }
        if (w.endsWith("ing") && w.length() > 5) {
            addStem(out, w.substring(0, w.length() - 3));
        }
        return out;
    }

    private static void addStem(final List<String> out, final String stem) {
        out.add(stem);
        out.add(stem + "e");
        final int n = stem.length();
        if (n > 2 && stem.charAt(n - 1) == stem.charAt(n - 2)) {
            out.add(stem.substring(0, n - 1));
        }
    }

    private String matchKey(final String normalized, final Set<String> set) {
        if (normalized.isEmpty() || set.isEmpty()) {
            return null;
        }
        if (set.contains(normalized)) {
            return normalized;
        }
        for (String form : baseForms(normalized)) {
            if (set.contains(form)) {
                return form;
            }
        }
        return null;
    }

    public boolean contains(final String text) {
        return matchKey(normalize(text), keys) != null;
    }

    public int getHighlight() {
        return prefs.getInt("highlight", HIGHLIGHT_ALL);
    }

    public void setHighlight(final int mode) {
        prefs.edit().putInt("highlight", mode).apply();
    }

    public int getSort() {
        return prefs.getInt("sort", SORT_NEWEST);
    }

    public void setSort(final int mode) {
        prefs.edit().putInt("sort", mode).apply();
    }

    public int getScope() {
        return prefs.getInt("scope", 1);
    }

    public void setScope(final int scope) {
        prefs.edit().putInt("scope", scope).apply();
    }

    public synchronized void setActiveBook(final String path, final String title) {
        activePath = path == null ? "" : path;
        activeTitle = title == null ? "" : title;
        rebuildKeys();
    }

    public synchronized String getActivePath() {
        return activePath;
    }

    public synchronized String getActiveTitle() {
        return activeTitle;
    }

    public synchronized void add(final String text, final String sentence, final String translation, final Place place) {
        final String key = normalize(text);
        if (key.isEmpty()) {
            return;
        }
        Entry found = null;
        for (Entry e : entries) {
            if (e.key().equals(key)) {
                found = e;
                break;
            }
        }
        if (found == null) {
            found = new Entry();
            found.text = isWord(text) ? key : text.trim();
            found.time = System.currentTimeMillis();
            entries.add(0, found);
        }
        if (sentence != null && !sentence.trim().isEmpty() && found.sentence.isEmpty()) {
            found.sentence = sentence.trim();
        }
        if (translation != null && !translation.trim().isEmpty()) {
            found.translation = translation.trim();
        }
        if (place != null && (!place.path.isEmpty() || !place.title.isEmpty())) {
            final Place known = found.in(place.path, place.title);
            if (known == null) {
                place.time = System.currentTimeMillis();
                found.places.add(place);
            } else if (known.path.isEmpty() && !place.path.isEmpty()) {
                known.path = place.path;
                known.chapter = place.chapter;
                known.chapterTitle = place.chapterTitle;
                known.percent = place.percent;
            }
        }
        changed();
    }

    public synchronized boolean remove(final String text) {
        final String key = matchKey(normalize(text), keys);
        final String wanted = key != null ? key : normalize(text);
        boolean removed = false;
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (entries.get(i).key().equals(wanted)) {
                entries.remove(i);
                removed = true;
            }
        }
        if (removed) {
            changed();
        }
        return removed;
    }

    public synchronized boolean removeAll(final List<Entry> gone) {
        final Set<String> wanted = new HashSet<String>();
        for (Entry e : gone) {
            wanted.add(e.key());
        }
        boolean removed = false;
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (wanted.contains(entries.get(i).key())) {
                entries.remove(i);
                removed = true;
            }
        }
        if (removed) {
            changed();
        }
        return removed;
    }

    public synchronized List<Entry> list() {
        return new ArrayList<Entry>(entries);
    }

    public List<RectF> rectsOn(final TextWord[][] lines) {
        final List<RectF> result = new ArrayList<RectF>();
        final int mode = getHighlight();
        if (mode == HIGHLIGHT_OFF) {
            return result;
        }
        final Set<String> set = mode == HIGHLIGHT_BOOK ? bookKeys : keys;
        if (lines == null || set.isEmpty()) {
            return result;
        }
        for (TextWord[] line : lines) {
            if (line == null) {
                continue;
            }
            for (TextWord word : line) {
                if (word == null || word.w == null) {
                    continue;
                }
                if (matchKey(normalize(word.w), set) != null) {
                    result.add(new RectF(word));
                }
            }
        }
        return result;
    }

    public static String exportText(final List<Entry> list) {
        final StringBuilder out = new StringBuilder();
        for (Entry e : list) {
            out.append(e.text);
            if (!e.translation.isEmpty()) {
                out.append(" — ").append(e.translation);
            }
            if (!e.sentence.isEmpty()) {
                out.append("\n    ").append(e.sentence);
            }
            out.append('\n');
        }
        return out.toString();
    }

    private void changed() {
        rebuildKeys();
        save();
    }

    private void rebuildKeys() {
        final Set<String> all = new HashSet<String>();
        final Set<String> book = new HashSet<String>();
        for (Entry e : entries) {
            if (e.isWord()) {
                all.add(e.key());
                if (e.in(activePath, activeTitle) != null) {
                    book.add(e.key());
                }
            }
        }
        keys = all;
        bookKeys = book;
    }

    private synchronized void load() {
        entries.clear();
        try {
            if (file.exists()) {
                final String json = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
                final JSONArray array = new JSONArray(json);
                for (int i = 0; i < array.length(); i++) {
                    final JSONObject o = array.getJSONObject(i);
                    final Entry e = new Entry();
                    e.text = o.optString("text");
                    e.sentence = o.optString("sentence");
                    e.translation = o.optString("translation");
                    e.time = o.optLong("time");
                    final JSONArray places = o.optJSONArray("places");
                    if (places != null) {
                        for (int j = 0; j < places.length(); j++) {
                            final JSONObject po = places.getJSONObject(j);
                            final Place p = new Place();
                            p.path = po.optString("path");
                            p.title = po.optString("title");
                            p.chapter = po.optInt("chapter", -1);
                            p.chapterTitle = po.optString("chapterTitle");
                            p.percent = (float) po.optDouble("percent", 0);
                            p.time = po.optLong("time");
                            e.places.add(p);
                        }
                    } else if (!o.optString("book").isEmpty()) {
                        final Place p = new Place();
                        p.title = o.optString("book");
                        p.time = e.time;
                        e.places.add(p);
                    }
                    if (!e.text.isEmpty()) {
                        entries.add(e);
                    }
                }
            }
        } catch (Throwable e) {
            LOG.e(e);
        }
        rebuildKeys();
    }

    private synchronized void save() {
        try {
            final JSONArray array = new JSONArray();
            for (Entry e : entries) {
                final JSONObject o = new JSONObject();
                o.put("text", e.text);
                o.put("sentence", e.sentence);
                o.put("translation", e.translation);
                o.put("time", e.time);
                final JSONArray places = new JSONArray();
                for (Place p : e.places) {
                    final JSONObject po = new JSONObject();
                    po.put("path", p.path);
                    po.put("title", p.title);
                    po.put("chapter", p.chapter);
                    po.put("chapterTitle", p.chapterTitle);
                    po.put("percent", (double) p.percent);
                    po.put("time", p.time);
                    places.put(po);
                }
                o.put("places", places);
                array.put(o);
            }
            final File tmp = new File(file.getPath() + ".tmp");
            try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
                writer.write(array.toString(1));
            }
            if (!tmp.renameTo(file)) {
                LOG.d("UnknownWords", "rename failed");
            }
        } catch (Throwable e) {
            LOG.e(e);
        }
    }
}
