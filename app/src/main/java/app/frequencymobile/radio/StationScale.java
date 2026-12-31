package app.frequencymobile.radio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

final class StationScale extends View {
    private static final int TICKS = 28;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int marks;
    private final int accent;
    private float needle;

    StationScale(Context context, int marks, int accent) {
        super(context);
        this.marks = marks;
        this.accent = accent;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void position(float fraction) {
        needle = Math.max(0, Math.min(1, fraction));
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        float y = getHeight() / 2f;
        float start = getHeight() * .38f;
        float width = getWidth() - 2 * start;
        if (width <= 0) return;
        paint.setColor(marks);
        paint.setAlpha(170);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Math.max(1f, y * .07f));
        for (int i = 0; i <= TICKS; i++) {
            float x = start + width * i / TICKS;
            float tick = y * (i % 4 == 0 ? .39f : .23f);
            canvas.drawLine(x, y - tick, x, y + tick, paint);
        }
        float x = start + width * needle;
        paint.setColor(accent);
        paint.setAlpha(70);
        paint.setStrokeWidth(y * .49f);
        canvas.drawLine(x, y * .32f, x, y * 1.68f, paint);
        paint.setColor(accent);
        paint.setStrokeWidth(Math.max(2f, y * .21f));
        canvas.drawLine(x, y * .24f, x, y * 1.76f, paint);
    }
}
