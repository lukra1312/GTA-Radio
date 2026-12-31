package app.frequencymobile.radio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Metal and glass surfaces of the card that searches for radios. */
final class RadioFaceplate {
    static final int DISPLAY_TEXT = 0xfff2f8ff;
    static final int DETAIL_TEXT = 0xffbbcedc;
    static final int ACCENT = 0xffbdeaff;
    private static final int GRAIN_OPACITY = 44;

    private static Bitmap grain;
    private final float density;

    RadioFaceplate(Context context) {
        density = context.getResources().getDisplayMetrics().density;
        if (grain == null) {
            grain = BitmapFactory.decodeResource(context.getResources(), R.drawable.radio_brushed_metal);
        }
    }

    Drawable fascia() { return new Surface(Part.FASCIA); }
    Drawable lcd() { return new Surface(Part.DISPLAY); }

    private Shader brushedMetal(float left, float top, float width, float height) {
        BitmapShader shader = new BitmapShader(grain, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix matrix = new Matrix();
        matrix.setScale(width / grain.getWidth(), height / grain.getHeight());
        matrix.postTranslate(left, top);
        shader.setLocalMatrix(matrix);
        return shader;
    }

    private enum Part { FASCIA, DISPLAY }

    private final class Surface extends Drawable {
        private final Part part;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF frame = new RectF();
        private Shader edge, fill, detail;
        private int opacity = 255;

        Surface(Part part) {
            this.part = part;
        }

        @Override protected void onBoundsChange(Rect bounds) {
            frame.set(bounds);
            if (bounds.isEmpty()) return;
            switch (part) {
                case FASCIA -> {
                    edge = shade(new int[]{0xffafbac5, 0xff50565f, 0xff191c21, 0xff737b86});
                    fill = shade(new int[]{0xff4b4e53, 0xff2c2f34, 0xff202227});
                    detail = brushedMetal(frame.left, frame.top, frame.width(), frame.height());
                }
                case DISPLAY -> {
                    edge = shade(new int[]{0xff0f1215, 0xff0c0e11, 0xff737274});
                    fill = shade(new int[]{0xff1b222a, 0xff101419, 0xff090b0e});
                }
            }
        }

        private Shader shade(int[] stops) {
            return new LinearGradient(0, frame.top, 0, frame.bottom, stops, null, Shader.TileMode.CLAMP);
        }

        @Override public void draw(Canvas canvas) {
            if (frame.isEmpty()) return;
            float radius = part == Part.FASCIA ? 17 : 11;
            float depth = part == Part.FASCIA ? 1.6f : 3;
            rounded(canvas, 0, 0, radius, edge, opacity);
            rounded(canvas, depth, depth + .5f, radius - depth, fill, opacity);
            if (part != Part.FASCIA) return;
            rounded(canvas, depth, depth + .5f, radius - depth, detail, opacity * GRAIN_OPACITY / 255);
            paint.setColor(ACCENT);
            paint.setAlpha(opacity * 92 / 255);
            paint.setStrokeWidth(Math.max(1, density * .6f));
            float y = frame.top + density * (depth + 1);
            float padding = radius * density;
            canvas.drawLine(frame.left + padding, y, frame.right - padding, y, paint);
        }

        private void rounded(Canvas canvas, float inset, float bottom, float radius,
                Shader shader, int alpha) {
            paint.setShader(shader);
            paint.setColor(0xff000000);
            paint.setAlpha(alpha);
            float x = inset * density;
            float r = radius * density;
            canvas.drawRoundRect(frame.left + x, frame.top + x, frame.right - x,
                    frame.bottom - bottom * density, r, r, paint);
            paint.setShader(null);
        }

        @Override public void setColorFilter(ColorFilter filter) {
            paint.setColorFilter(filter);
            invalidateSelf();
        }

        @Override public void setAlpha(int alpha) {
            opacity = alpha;
            invalidateSelf();
        }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
