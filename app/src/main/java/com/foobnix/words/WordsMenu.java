package com.foobnix.words;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.PopupWindow;
import android.widget.Toast;

import com.foobnix.android.utils.Dips;
import com.foobnix.model.AppData;
import com.foobnix.model.AppState;
import com.foobnix.pdf.info.R;
import com.foobnix.pdf.info.view.DragingDialogs;
import com.foobnix.pdf.info.wrapper.DocumentController;

import java.util.Map;

public class WordsMenu {

    private static PopupWindow current;
    private static boolean replacing;
    private static float touchX = -1;
    private static float touchY = -1;

    public static void touch(final float rawX, final float rawY) {
        touchX = rawX;
        touchY = rawY;
    }

    public static void dismiss() {
        final PopupWindow window = current;
        current = null;
        if (window != null && window.isShowing()) {
            replacing = true;
            try {
                window.dismiss();
            } catch (Throwable ignored) {
            } finally {
                replacing = false;
            }
        }
    }

    public static void show(final FrameLayout anchor, final DocumentController controller) {
        dismiss();
        final String selected = AppState.get().selectedText == null ? "" : AppState.get().selectedText.trim();
        if (selected.isEmpty()) {
            return;
        }
        final Activity activity = controller.getActivity();
        if (activity == null || activity.isFinishing()) {
            return;
        }
        final String sentence = safeSentence(controller);
        final String book = safeTitle(controller);
        final Context c = activity;

        final int size = Dips.dpToPx(48);
        final int pad = Dips.dpToPx(11);
        final boolean dark = !AppState.get().isDayNotInvert;
        final int iconColor = dark ? Color.WHITE : Color.BLACK;

        final LinearLayout bar = new LinearLayout(c);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        final GradientDrawable bg = new GradientDrawable();
        bg.setColor(dark ? 0xF0303030 : 0xF8FFFFFF);
        bg.setCornerRadius(Dips.dpToPx(8));
        bg.setStroke(Dips.dpToPx(1), dark ? 0x40FFFFFF : 0x30000000);
        bar.setBackground(bg);

        final PopupWindow window = new PopupWindow(bar, LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, false);
        window.setOutsideTouchable(true);
        window.setElevation(Dips.dpToPx(6));
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));

        final boolean marked = UnknownWords.get().contains(selected);
        final ImageView mark = button(c, marked ? R.drawable.glyphicons_17_bin : R.drawable.glyphicons_695_text_background,
                marked ? "Снять пометку" : "Отметить", marked ? iconColor : Color.parseColor(UnknownWords.COLOR), size, pad);
        final ImageView translate = button(c, R.drawable.glyphicons_580_translate, "Перевести", iconColor, size, pad);
        final ImageView copy = button(c, R.drawable.glyphicons_614_copy, "Копировать", iconColor, size, pad);
        bar.addView(mark);
        bar.addView(translate);
        bar.addView(copy);

        window.setOnDismissListener(() -> {
            if (current == window) {
                current = null;
            }
            if (!replacing) {
                controller.clearSelectedText();
            }
        });

        mark.setOnClickListener(v -> {
            if (UnknownWords.get().contains(selected)) {
                UnknownWords.get().remove(selected);
            } else {
                UnknownWords.get().add(selected, sentence, null, book);
            }
            window.dismiss();
            refresh(controller);
        });

        translate.setOnClickListener(v -> {
            if (UnknownWords.isWord(selected)) {
                UnknownWords.get().add(selected, sentence, null, book);
            }
            anchor.removeAllViews();
            final PopupMenu popupMenu = new PopupMenu(c, v);
            final Map<String, String> providers = AppData.get().getWebDictionaries(selected);
            for (final String name : providers.keySet()) {
                popupMenu.getMenu().add(name).setOnMenuItemClickListener(item -> {
                    final String url = providers.get(name).trim();
                    window.dismiss();
                    DragingDialogs.dialogWebView(anchor, url);
                    return false;
                });
            }
            popupMenu.show();
        });

        copy.setOnClickListener(v -> {
            final ClipboardManager clipboard = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText(c.getString(R.string.copied_text), selected));
            Toast.makeText(c, c.getString(R.string.copied_text), Toast.LENGTH_SHORT).show();
            window.dismiss();
        });

        bar.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        final int w = bar.getMeasuredWidth();
        final int h = bar.getMeasuredHeight();
        final View root = activity.getWindow().getDecorView();
        final int screenW = root.getWidth();
        final int screenH = root.getHeight();
        final int gap = Dips.dpToPx(28);

        float px = touchX;
        float py = touchY;
        final View end = activity.findViewById(R.id.anchorY);
        if (end != null && end.getVisibility() == View.VISIBLE && end.getWidth() > 0) {
            final int[] loc = new int[2];
            end.getLocationOnScreen(loc);
            px = loc[0];
            py = loc[1];
        }
        if (px < 0 || py < 0) {
            px = screenW / 2f;
            py = screenH / 2f;
        }
        int x = (int) (px - w / 2f);
        int y = (int) (py + gap);
        if (y + h > screenH - Dips.dpToPx(8)) {
            y = (int) (py - gap - h);
        }
        x = Math.max(Dips.dpToPx(4), Math.min(x, screenW - w - Dips.dpToPx(4)));
        y = Math.max(Dips.dpToPx(4), y);

        current = window;
        try {
            window.showAtLocation(root, Gravity.NO_GRAVITY, x, y);
        } catch (Throwable e) {
            current = null;
        }
    }

    private static void refresh(final DocumentController controller) {
        try {
            controller.redrawPage();
        } catch (Throwable ignored) {
        }
    }

    private static String safeSentence(final DocumentController controller) {
        try {
            final String s = controller.getSelectionSentence();
            return s == null ? "" : s;
        } catch (Throwable e) {
            return "";
        }
    }

    private static String safeTitle(final DocumentController controller) {
        try {
            final String s = controller.getTitle();
            return s == null ? "" : s;
        } catch (Throwable e) {
            return "";
        }
    }

    private static ImageView button(final Context c, final int icon, final String label, final int color,
                                    final int size, final int pad) {
        final ImageView b = new ImageView(c);
        b.setImageResource(icon);
        b.setColorFilter(color);
        b.setPadding(pad, pad, pad, pad);
        b.setContentDescription(label);
        b.setBackgroundResource(android.R.drawable.list_selector_background);
        b.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        b.setOnLongClickListener(v -> {
            Toast.makeText(c, label, Toast.LENGTH_SHORT).show();
            return true;
        });
        return b;
    }
}
