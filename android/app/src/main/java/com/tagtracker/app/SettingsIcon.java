package com.tagtracker.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import androidx.core.graphics.PathParser;

/** 24-unit line icons. Their parent rows provide the accessible names. */
final class SettingsIcon extends View {
    enum Symbol {
        BACK("M20 12H4M11 5L4 12L11 19"),
        NEXT("M9 6L15 12L9 18"),
        CHECK("M4 12L9.5 17.5L20 6.5"),
        USER("M16 8A4 4 0 1 1 8 8A4 4 0 1 1 16 8 M4 20C4 12 20 12 20 20"),
        MAP("M3 5L9 3L15 5L21 3V19L15 21L9 19L3 21Z M9 3V19M15 5V21"),
        TAG("M3 4H13L22 13L13 22L3 12Z M9 8.5A1 1 0 1 1 7 8.5A1 1 0 1 1 9 8.5"),
        CLOCK("M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12 M12 6V12L16 14.5"),
        CLOUD("M7 19C0 19 0 9 6 9C8 1 18 3 18.5 10C24 11 23 19 18 19Z"),
        SHIELD("M12 2L20 5V11Q20 18 12 22Q4 18 4 11V5Z M8.5 11.5L11 14L15.5 9.5"),
        LOCK("M7 10V7A5 5 0 0 1 17 7V10 M5 10H19Q20 10 20 11V20Q20 21 19 21H5Q4 21 4 20V11Q4 10 5 10 M12 14V17"),
        KEY("M13 9A5 5 0 1 1 16 12L13 15H10V18H7V21H3V17Z M18 6L18 6.1"),
        REFRESH("M20 5V10H15 M4 19V14H9 M20 10A8.25 8.25 0 0 0 4.5 8 M4 14A8.25 8.25 0 0 0 19.5 16"),
        DOWNLOAD("M12 3V15 M7 10L12 15L17 10 M4 16V20H20V16"),
        HELP("M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12 M9 9A3 3 0 1 1 13.4 11.6Q12 12.3 12 14 M12 17V17.2"),
        INFO("M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12 M12 11V16 M12 7.5V7.7"),
        FILE("M5 2H14L20 8V22H5Z M14 2V8H20 M9 13H16 M9 17H14"),
        BATTERY("M4 6H19V18H4Z M22 10V14 M8 10V14 M11 10V14"),
        BELL("M5 12V10C5 1 19 1 19 10V12Q19 15 21 17H3Q5 15 5 12 M10 20Q12 23 14 20"),
        LOCATION("M12 22Q4.5 15 4.5 10A7.5 7.5 0 1 1 19.5 10Q19.5 15 12 22Z M15 10A3 3 0 1 1 9 10A3 3 0 1 1 15 10"),
        FOLDER("M3 5H10L12 7H21V20H3Z M3 10H21");

        final String outline;

        Symbol(String outline) {
            this.outline = outline;
        }
    }

    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path;
    private final int size;

    SettingsIcon(Context context, Symbol symbol, int tint, int sizeDp) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        size = Math.round(sizeDp * getResources().getDisplayMetrics().density);
        path = PathParser.createPathFromPathData(symbol.outline);
        stroke.setColor(tint);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(1.8f);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.save();
        float side = Math.min(size, Math.min(getWidth(), getHeight()));
        canvas.translate((getWidth() - side) / 2f, (getHeight() - side) / 2f);
        canvas.scale(side / 24f, side / 24f);
        canvas.drawPath(path, stroke);
        canvas.restore();
    }
}
