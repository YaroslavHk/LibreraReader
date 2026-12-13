package com.foobnix.pdf.info.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Paint.Style;
import android.util.AttributeSet;
import android.view.View;
import android.widget.Toast;

import androidx.core.graphics.ColorUtils;

import com.foobnix.android.utils.Dips;
import com.foobnix.android.utils.LOG;
import com.foobnix.ext.Fb2Extractor;
import com.foobnix.model.AppState;
import com.foobnix.pdf.info.R;
import com.foobnix.pdf.info.model.OutlineLinkWrapper;
import com.foobnix.pdf.info.wrapper.MagicHelper;

import java.util.ArrayList;
import java.util.List;

public class ProgressDraw extends View {

    Paint paint = new Paint();

    {
        paint.setColor(Color.YELLOW);
        paint.setStyle(Style.FILL);
        paint.setStrokeWidth(Dips.dpToPx(1));
        paint.setAntiAlias(true);
        paint.setDither(true);
    }


    List<OutlineLinkWrapper> dividers = new ArrayList<OutlineLinkWrapper>();
    int pageCount;
    int progress;
    int color = Color.BLACK;
    int color1 = Color.BLACK;
    //int bgColor = Color.BLACK;

    boolean bottomBar;
    int padV;
    Runnable onToggle;
    final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG);

    public ProgressDraw(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
    }

    public void asBottomBar(Runnable onToggle) {
        this.bottomBar = true;
        this.onToggle = onToggle;
        this.padV = Dips.dpToPx(5);
        setOnLongClickListener(v -> {
            AppState.get().isShowReadingProgress = !AppState.get().isShowReadingProgress;
            if (!AppState.get().isShowReadingProgress) {
                Toast.makeText(getContext(), R.string.progress_bar_hidden_hint, Toast.LENGTH_SHORT).show();
            }
            invalidate();
            if (this.onToggle != null) {
                this.onToggle.run();
            }
            return true;
        });
    }

    public boolean isBarShown() {
        return !bottomBar || AppState.get().isShowReadingProgress;
    }

    public int barHeight() {
        return Dips.dpToPx(AppState.get().progressLineHeight) + 2 * padV;
    }

    public static int barColor() {
        final AppState s = AppState.get();
        if (!s.isProgressColorAuto) {
            return s.isDayNotInvert ? s.progressColorDay : s.progressColorNight;
        }
        return ColorUtils.calculateLuminance(MagicHelper.getBgColor()) < 0.5 ? Color.parseColor("#E6E6E6") : Color.BLACK;
    }

    public void updateDivs(List<OutlineLinkWrapper> dividers) {
        this.dividers = dividers;
        if (dividers == null || dividers.isEmpty()) {
            return;
        }

        invalidate();
    }

    public void updateProgress(int progress) {
        LOG.d("updateProgress", progress);
        this.progress = progress;
        invalidate();
    }

    public void updatePageCount(int pageCount) {
        LOG.d("updatePageCount", pageCount);
        this.pageCount = pageCount - 1;
        invalidate();
    }

    public void updateColor(int color) {
        // As see-through as the panels, chapter marks and all
        this.color = ColorUtils.setAlphaComponent(color, AppState.get().transparencyUI);
        this.color1 = MagicHelper.alpha(40, MagicHelper.getForegroundColor());

        paint.setColor(color);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bottomBar) {
            drawBottomBar(canvas);
            return;
        }

        canvas.save();
        try {
            paint.setColor(color);


            float k = (float) getWidth() / pageCount;
            int h = getHeight();
            int currentChapter = 0;

            int prevX = -1;
            if (AppState.get().isShowChaptersOnProgress && dividers != null && !dividers.isEmpty()) {
                int first = dividers.get(0).level;
                for (OutlineLinkWrapper item : dividers) {
                    int pos = item.targetPage - 1;
                    if (pos < 0 || item.level >= (AppState.get().isShowSubChaptersOnProgress ? 3 : 1) + first || item.getTitleRaw()
                                                                                                                     .endsWith(Fb2Extractor.FOOTER_AFTRER_BOODY)) {
                        continue;
                    }

                    if (pos <= progress) {
                        currentChapter = pos;
                    } else {
                        int posX = (int) (pos * k);
                        if (posX != prevX) {
                            canvas.drawLine(posX, 0, posX, h, paint);
                            LOG.d("Skip-line", posX);
                            prevX = posX;
                        }
                    }
                }
            }

            float progressLine = progress * k;
            // The ends of the line are round, the gap at the chapter's start included
            final float r = h / 2f;
            if (currentChapter != 0) {
                float chapterLine = currentChapter * k;
                canvas.drawRoundRect(0, 0, chapterLine - Dips.dpToPx(1), h, r, r, paint);
                canvas.drawRoundRect(chapterLine, 0, progressLine, h, r, r, paint);
            } else {
                canvas.drawRoundRect(0, 0, progressLine, h, r, r, paint);
            }

        } catch (Exception e) {
            LOG.e(e);
        }
        canvas.restore();
    }

    private void drawBottomBar(Canvas canvas) {
        if (!AppState.get().isShowReadingProgress) {
            return;
        }
        final float w = getWidth();
        final float top = padV;
        final float bottom = getHeight() - padV;
        final float barH = bottom - top;
        if (barH <= 0 || w <= 0) {
            return;
        }
        final float r = barH / 2f;
        final int c = barColor();

        track.setColor(ColorUtils.setAlphaComponent(c, 0x40));
        canvas.drawRoundRect(0, top, w, bottom, r, r, track);

        final float k = pageCount > 0 ? w / pageCount : 0;
        final float progressX = Math.min(w, Math.max(0, progress * k));

        paint.setColor(c);
        canvas.drawRoundRect(0, top, Math.max(progressX, barH), bottom, r, r, paint);

        if (!AppState.get().isShowChaptersOnProgress || dividers == null || dividers.isEmpty() || k == 0) {
            return;
        }
        final float tw = Math.max(Dips.dpToPx(2), barH / 3f);
        final float ext = padV * 0.6f;
        final int first = dividers.get(0).level;
        final int depth = (AppState.get().isShowSubChaptersOnProgress ? 3 : 1) + first;
        float prevX = -tw * 2;
        for (OutlineLinkWrapper item : dividers) {
            final int pos = item.targetPage - 1;
            if (pos <= 0 || item.level >= depth || item.getTitleRaw().endsWith(Fb2Extractor.FOOTER_AFTRER_BOODY)) {
                continue;
            }
            final float x = pos * k;
            if (x < r || x > w - r || x - prevX < tw * 2) {
                continue;
            }
            prevX = x;
            if (x <= progressX) {
                tick.setColor(MagicHelper.getBgColor());
                canvas.drawRect(x - tw / 2, top, x + tw / 2, bottom, tick);
            } else {
                tick.setColor(ColorUtils.setAlphaComponent(c, 0xC0));
                canvas.drawRoundRect(x - tw / 2, top - ext, x + tw / 2, bottom + ext, tw / 2, tw / 2, tick);
            }
        }
    }

}
