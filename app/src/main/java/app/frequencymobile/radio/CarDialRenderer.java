package app.frequencymobile.radio;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Draws one game's station dial. Used on the car display and for square media artwork. */
final class CarDialRenderer {
    /** @param detail extra line under the name, or null */
    record Item(String name, String detail, Bitmap logo, boolean darkLogo) {}

    private record Slot(int index, float offset, float x, float y, float size) {}

    private static final float HALF = .5f;

    final CarDialTheme theme;
    final List<Item> items;
    private final Bitmap badge;
    private final Bitmap background;
    private final RectF area = new RectF();
    private final boolean square;
    private final Typeface typeface;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint image = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Path path = new Path();
    private final List<Slot> slots = new ArrayList<>();
    private final ColorMatrixColorFilter[] greys = new ColorMatrixColorFilter[11];
    private final boolean portrait;
    /** Base length for text and badge, and the height available to the wheel. */
    private final float unit, ringHeight;
    private final float centreX, centreY, cardSize;
    private final float[] ringX, ringY;

    /**
     * @param stable part of the surface that the host never covers
     * @param pixelFont bundled LCD font
     * @param square draws a compact dial without text, for media artwork
     * @param tile share of the picture filled by a single station, or 0 for a dial
     */
    CarDialRenderer(CarDialTheme theme, List<Item> items, Bitmap scene, Bitmap badge, Typeface pixelFont,
                    int width, int height, Rect stable, boolean square, float tile) {
        this.theme = theme;
        this.items = items;
        this.badge = badge;
        this.square = square;
        if (stable == null || stable.isEmpty()) area.set(0, 0, width, height);
        else area.set(stable.left, stable.top, stable.right, stable.bottom);
        typeface = typeface(pixelFont);
        line.setStyle(Paint.Style.STROKE);
        text.setTypeface(typeface);
        text.setTextAlign(Paint.Align.CENTER);
        centreX = (area.left + area.right) / 2;
        boolean wheel = theme.layout == CarDialTheme.Layout.WHEEL;
        portrait = !square && area.height() > area.width() * 1.1f;
        unit = portrait ? Math.min(area.width() * .8f, area.height() * .6f) : area.height();
        ringHeight = portrait ? Math.min(area.height() * .74f, area.width() * 1.4f) : area.height();
        centreY = area.top + area.height() * (portrait ? wheel ? .57f : .49f : square || wheel ? .5f : .45f);
        cardSize = tile > 0 ? area.width() * tile : square ? area.width() * (wheel ? .42f : .47f)
                : portrait ? Math.min(area.width() * (wheel ? .4f : .56f), area.height() * .42f)
                : Math.min(area.height() * (wheel ? .36f : .56f), area.width() * (wheel ? .3f : .36f));
        ringX = wheel ? new float[Math.max(1, items.size())] : null;
        ringY = wheel ? new float[ringX.length] : null;
        if (wheel) placeRing();
        background = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        paintBackground(new Canvas(background), scene, width, height);
    }

    /** Horizontal finger travel that moves the dial by one station. */
    float spacing() { return cardSize * .8f; }

    float gameThreshold() { return area.height() * .16f; }

    /** @return the station drawn at this point, or -1 */
    int stationAt(float x, float y) {
        // Slots are stored back to front.
        for (int i = slots.size() - 1; i >= 0; i--) {
            Slot slot = slots.get(i);
            float reach = slot.size * .55f;
            if (Math.abs(x - slot.x) <= reach && Math.abs(y - slot.y) <= reach) return slot.index;
        }
        return -1;
    }

    void drawBackground(Canvas canvas) { canvas.drawBitmap(background, 0f, 0f, null); }

    /** @param shift vertical entrance offset in the range -1 to 1 while the game changes */
    void draw(Canvas canvas, float position, float shift, String status) {
        drawBackground(canvas);
        slots.clear();
        if (items.isEmpty()) {
            if (!square) label(canvas, status, area.top + area.height() * .55f, unit * .07f, 0xffffffff);
            drawBadge(canvas);
            return;
        }
        int save = canvas.save();
        canvas.translate(0, shift * area.height() * .35f);
        if (theme.layout == CarDialTheme.Layout.WHEEL) drawWheel(canvas, position);
        else drawRow(canvas, position);
        canvas.restoreToCount(save);
        if (!square) {
            drawBadge(canvas);
            Item current = items.get(Math.floorMod(Math.round(position), items.size()));
            boolean wheel = theme.layout == CarDialTheme.Layout.WHEEL;
            float height = unit;
            float size = height * (wheel ? .062f : .088f);
            float base = wheel ? centreY + cardSize * .5f + height * .02f
                    : portrait ? centreY + cardSize * .5f + height * .2f : area.top + height * .895f;
            label(canvas, current.name, base, size, 0xffffffff);
            String line = current.detail == null ? status
                    : status == null || status.isEmpty() ? current.detail : current.detail + " · " + status;
            label(canvas, line, base + height * (wheel ? .055f : .07f), height * .044f,
                    theme == CarDialTheme.LONDON ? theme.second : theme.accent);
        }
    }

    // ---- Station arrangements ----

    private void drawRow(Canvas canvas, float position) {
        int count = items.size();
        int reach = square ? 1 : 4;
        if (theme.layout == CarDialTheme.Layout.STRIP) drawStrip(canvas);
        // The furthest station goes first so that the current one ends up in front.
        List<Slot> order = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            float offset = CarDialMotion.offset(i, position, count);
            if (Math.abs(offset) <= reach + HALF) order.add(place(i, offset));
        }
        order.sort((a, b) -> Float.compare(Math.abs(b.offset), Math.abs(a.offset)));
        for (Slot slot : order) {
            drawCard(canvas, slot, reach);
            slots.add(slot);
        }
    }

    private Slot place(int index, float offset) {
        float distance = Math.abs(offset), side = Math.signum(offset);
        float near = Math.min(1, distance), far = Math.max(0, distance - 1);
        float scale, x, y = centreY;
        if (square) {
            // Covers are small on the car display: show both neighbours whole instead of cropping them.
            float drop = theme.layout == CarDialTheme.Layout.FAN ? .04f * near : 0;
            return new Slot(index, offset, centreX + side * near * .76f * cardSize, y + drop * cardSize,
                    cardSize * (1 - .42f * near));
        }
        switch (theme.layout) {
            case ROW -> {
                scale = (1 - .36f * near) * (1 - .08f * far);
                x = side * (near * .92f + far * .68f);
            }
            case DISCS -> {
                scale = (1 - .28f * near) * (float) Math.pow(.84f, far);
                x = side * (near * .74f + far * .5f);
            }
            case PANELS -> {
                scale = (1 - .22f * near) * (float) Math.pow(.88f, far);
                x = side * (near * .8f + far * .56f);
            }
            case FAN -> {
                scale = (1 - .2f * near) * (float) Math.pow(.9f, far);
                x = side * (near * .7f + far * .5f);
                y += cardSize * (.05f * near + .085f * far * (1 + far * .45f));
            }
            case STRIP -> {
                scale = (1 - .42f * near) * (1 - .05f * far);
                x = side * (near * .94f + far * .7f);
            }
            default -> {
                scale = (1 - .2f * near) * (float) Math.pow(.92f, far);
                x = side * (near * .78f + far * .4f);
            }
        }
        return new Slot(index, offset, centreX + x * cardSize, y, cardSize * scale);
    }

    private void drawCard(Canvas canvas, Slot slot, int reach) {
        float distance = Math.abs(slot.offset), near = Math.min(1, distance);
        float opacity = square ? 1 : Math.max(0, Math.min(1, reach + HALF - distance));
        float dim = 1 - (square ? .1f : .5f) * near;
        Item item = items.get(slot.index);
        int save = canvas.save();
        canvas.translate(slot.x, slot.y);
        float half = slot.size / 2;
        int plate = item.darkLogo ? theme.lightPlate : theme.plate;
        float stroke = Math.max(2, cardSize * .018f);
        switch (theme.layout) {
            case ROW -> {
                // Stepped pixel corners; the current station gets a second frame.
                steppedBox(half, slot.size * .06f);
                fillPath(canvas, plate, opacity);
                strokePath(canvas, 0xff000000, stroke * 3.2f, opacity);
                strokePath(canvas, mix(theme.accent, theme.shade, near * .65f), stroke * 1.4f, opacity);
                if (near < 1) {
                    steppedBox(half + stroke * 3, slot.size * .06f);
                    strokePath(canvas, theme.second, stroke * 1.4f, opacity * (1 - near));
                }
                drawLogo(canvas, item, slot.size * .78f, opacity * dim, 0);
            }
            case DISCS -> {
                disc(canvas, half * 1.04f, theme.second, opacity);
                disc(canvas, half * .98f, mix(theme.accent, theme.shade, near * .55f), opacity);
                disc(canvas, half * .87f, theme.second, opacity);
                disc(canvas, half * .84f, plate, opacity);
                drawLogo(canvas, item, slot.size * .76f, opacity * dim, 0);
            }
            case PANELS -> {
                // Slanted comic panel with a hard drop shadow.
                float slant = slot.size * .07f;
                panel(half + stroke * .5f, slant, stroke * 3, stroke * 3);
                fillPath(canvas, 0xff000000, opacity * .7f);
                panel(half, slant, 0, 0);
                fillPath(canvas, plate, opacity);
                strokePath(canvas, 0xff000000, stroke * 3.4f, opacity);
                strokePath(canvas, mix(theme.accent, theme.second, near), stroke * 1.5f, opacity);
                drawLogo(canvas, item, slot.size * .76f, opacity * dim, 0);
            }
            case FAN -> {
                canvas.rotate(Math.max(-3.5f, Math.min(3.5f, slot.offset)) * 7);
                boolean comic = theme == CarDialTheme.CHINATOWN;
                float radius = slot.size * (comic ? .03f : .07f);
                roundBox(canvas, half + stroke * 2, radius, stroke * 2, 0xff000000, opacity * .55f);
                roundBox(canvas, half, radius, 0, plate, opacity);
                box.set(-half, -half, half, half);
                line.setColor(withAlpha(comic ? 0xff000000 : theme.second, opacity));
                line.setStrokeWidth(stroke * (comic ? 3.4f : 2.6f));
                canvas.drawRoundRect(box, radius, radius, line);
                float inset = stroke * (comic ? 2.4f : 2.2f);
                box.inset(inset, inset);
                line.setColor(withAlpha(mix(theme.accent, theme.shade, near * .6f), opacity));
                line.setStrokeWidth(stroke * 1.1f);
                canvas.drawRoundRect(box, radius * .7f, radius * .7f, line);
                drawLogo(canvas, item, slot.size * .74f, opacity * dim, 0);
            }
            case STRIP -> {
                if (item.darkLogo) {
                    fill.setShader(new RadialGradient(0, 0, half, new int[]{withAlpha(theme.lightPlate, opacity * .9f),
                            withAlpha(theme.lightPlate, 0)}, new float[]{.35f, 1}, Shader.TileMode.CLAMP));
                    canvas.drawCircle(0, 0, half, fill);
                    fill.setShader(null);
                }
                drawLogo(canvas, item, slot.size * .86f, opacity * (1 - (square ? .2f : .45f) * near), near);
            }
            default -> {
                // Cover flow: neighbours turn towards the centre.
                float turn = Math.max(-1, Math.min(1, slot.offset));
                canvas.skew(0, -turn * .1f);
                canvas.scale(1 - .3f * Math.abs(turn), 1);
                float radius = slot.size * (theme == CarDialTheme.GTA6 ? .15f : .05f);
                if (near < 1) glow(canvas, half, theme.accent, opacity * (1 - near) * .75f);
                roundBox(canvas, half, radius, 0, plate, opacity);
                box.set(-half, -half, half, half);
                line.setShader(new LinearGradient(-half, -half, half, half, withAlpha(theme.accent, opacity),
                        withAlpha(theme.second, opacity), Shader.TileMode.CLAMP));
                line.setStrokeWidth(stroke * (1.8f - near * .7f));
                canvas.drawRoundRect(box, radius, radius, line);
                line.setShader(null);
                if (!square) reflection(canvas, half, radius, plate, opacity);
                drawLogo(canvas, item, slot.size * .8f, opacity * dim, 0);
            }
        }
        canvas.restoreToCount(save);
    }

    private void drawStrip(Canvas canvas) {
        float half = cardSize * .56f;
        fill.setShader(new LinearGradient(area.left, 0, area.right, 0,
                new int[]{0x00000000, 0xb8000000, 0xb8000000, 0x00000000},
                new float[]{0, .22f, .78f, 1}, Shader.TileMode.CLAMP));
        canvas.drawRect(area.left, centreY - half, area.right, centreY + half, fill);
        fill.setShader(new LinearGradient(area.left, 0, area.right, 0,
                new int[]{0x00ffffff, 0x99ffffff, 0x00ffffff}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(area.left, centreY - half - 1, area.right, centreY - half + 1, fill);
        canvas.drawRect(area.left, centreY + half - 1, area.right, centreY + half + 1, fill);
        fill.setShader(null);
    }

    // ---- Radio wheel ----

    /** Spreads the stations evenly along an ellipse, starting at the top. */
    private void placeRing() {
        float icon = ringIcon();
        float radiusX = Math.min(area.width() / 2 - icon * .62f, square || portrait ? area.width() : area.height() * .95f);
        float radiusY = ringHeight / 2 - icon * .62f;
        int steps = 720, count = ringX.length;
        float[] length = new float[steps + 1];
        for (int i = 1; i <= steps; i++) {
            double a = 2 * Math.PI * (i - 1) / steps, b = 2 * Math.PI * i / steps;
            length[i] = length[i - 1] + (float) Math.hypot(radiusX * (Math.sin(b) - Math.sin(a)),
                    radiusY * (Math.cos(b) - Math.cos(a)));
        }
        int sample = 0;
        for (int i = 0; i < count; i++) {
            while (length[sample] < length[steps] * i / count) sample++;
            double angle = 2 * Math.PI * sample / steps;
            ringX[i] = centreX + radiusX * (float) Math.sin(angle);
            ringY[i] = centreY - radiusY * (float) Math.cos(angle);
        }
    }

    private float ringIcon() {
        float height = ringHeight, width = Math.min(area.width(), height * 2.1f);
        float around = (float) Math.PI * (width + height) / 2 * .8f;
        return Math.min(Math.min(height, width) * .17f, around / Math.max(1, items.size()) * .88f);
    }

    private void drawWheel(Canvas canvas, float position) {
        float icon = ringIcon();
        int count = items.size();
        // A tile for a single station needs no ring.
        for (int i = 0; i < count && !(square && count == 1); i++) {
            float distance = Math.abs(CarDialMotion.offset(i, position, count));
            float focus = Math.max(0, 1 - distance);
            float size = icon * (1 + .22f * focus);
            wheelStation(canvas, items.get(i), ringX[i], ringY[i], size, focus);
            slots.add(new Slot(i, distance, ringX[i], ringY[i], size));
        }
        int index = Math.floorMod(Math.round(position), count);
        float pulse = 1 - Math.min(.5f, Math.abs(position - Math.round(position))) * .3f;
        float lift = square ? 0 : cardSize * .1f;
        Item item = items.get(index);
        int save = canvas.save();
        canvas.translate(centreX, centreY - lift);
        if (item.darkLogo) disc(canvas, cardSize * .56f * pulse, theme.lightPlate, .92f);
        drawLogo(canvas, item, cardSize * (item.darkLogo ? .8f : 1) * pulse, 1, 0);
        canvas.restoreToCount(save);
        slots.add(new Slot(index, 0, centreX, centreY - lift, cardSize));
    }

    private void wheelStation(Canvas canvas, Item item, float x, float y, float size, float focus) {
        int save = canvas.save();
        canvas.translate(x, y);
        disc(canvas, size / 2, item.darkLogo ? theme.lightPlate : theme.plate, .62f + .38f * focus);
        if (focus > 0) {
            line.setColor(withAlpha(theme.accent, focus));
            line.setStrokeWidth(Math.max(2, size * .07f));
            canvas.drawCircle(0, 0, size * .54f, line);
        }
        drawLogo(canvas, item, size * .74f, .6f + .4f * focus, 1 - focus);
        canvas.restoreToCount(save);
    }

    // ---- Drawing helpers ----

    private void drawLogo(Canvas canvas, Item item, float size, float opacity, float grey) {
        Bitmap logo = item.logo;
        if (logo == null) return;
        float scale = size / Math.max(logo.getWidth(), logo.getHeight());
        float halfWidth = logo.getWidth() * scale / 2, halfHeight = logo.getHeight() * scale / 2;
        box.set(-halfWidth, -halfHeight, halfWidth, halfHeight);
        image.setAlpha(Math.round(255 * opacity));
        image.setColorFilter(grey(grey));
        canvas.drawBitmap(logo, null, box, image);
        image.setColorFilter(null);
    }

    private ColorMatrixColorFilter grey(float amount) {
        int step = Math.round(Math.max(0, Math.min(1, amount)) * 10);
        if (step == 0) return null;
        if (greys[step] == null) {
            ColorMatrix matrix = new ColorMatrix();
            matrix.setSaturation(1 - step * .1f);
            greys[step] = new ColorMatrixColorFilter(matrix);
        }
        return greys[step];
    }

    private void drawBadge(Canvas canvas) {
        if (square) return;
        if (theme == CarDialTheme.FAVOURITES) {
            drawHeart(canvas);
            return;
        }
        if (badge == null) return;
        if (portrait) {
            float top = area.height() * .02f;
            float fit = Math.min(area.height() * .13f / badge.getHeight(), area.width() * .42f / badge.getWidth());
            float half = badge.getWidth() * fit / 2;
            box.set(centreX - half, area.top + top, centreX + half, area.top + top + badge.getHeight() * fit);
            image.setAlpha(255);
            canvas.drawBitmap(badge, null, box, image);
            return;
        }
        float scale = Math.min(area.height() * .17f / badge.getHeight(), area.width() * .17f / badge.getWidth());
        float pad = area.height() * .025f;
        box.set(area.left + pad, area.top + pad, area.left + pad + badge.getWidth() * scale,
                area.top + pad + badge.getHeight() * scale);
        image.setAlpha(255);
        canvas.drawBitmap(badge, null, box, image);
    }

    private void drawHeart(Canvas canvas) {
        float side = Math.min(area.width() * .13f, area.height() * (portrait ? .06f : .09f));
        float pad = area.height() * .025f;
        int save = canvas.save();
        canvas.translate(portrait ? centreX : area.left + pad + side * 1.1f,
                area.top + pad + side * (portrait ? 1.4f : 1.1f));
        // A square standing on its corner with a circle on each upper edge.
        canvas.rotate(45);
        float half = side / 2;
        fill.setColor(theme.accent);
        canvas.drawRect(-half, -half, half, half, fill);
        canvas.drawCircle(-half, 0, half, fill);
        canvas.drawCircle(0, -half, half, fill);
        canvas.restoreToCount(save);
    }

    private void label(Canvas canvas, String value, float baseline, float size, int color) {
        if (value == null || value.isEmpty()) return;
        String shown = theme.type == CarDialTheme.Type.CONDENSED ? value.toUpperCase(java.util.Locale.ROOT) : value;
        text.setTextSize(size);
        float limit = theme.layout == CarDialTheme.Layout.WHEEL ? Math.min(area.width(), ringHeight * 2) * (portrait ? .68f : .6f)
                : area.width() * .9f;
        float width = text.measureText(shown);
        if (width > limit) text.setTextSize(size * limit / width);
        text.setStyle(Paint.Style.STROKE);
        text.setStrokeWidth(size * .16f);
        text.setColor(0xd0000000);
        canvas.drawText(shown, centreX, baseline, text);
        text.setStyle(Paint.Style.FILL);
        text.setColor(color);
        canvas.drawText(shown, centreX, baseline, text);
    }

    private Typeface typeface(Typeface pixelFont) {
        return switch (theme.type) {
            case PIXEL -> pixelFont != null ? pixelFont : Typeface.MONOSPACE;
            case SERIF -> Typeface.create(Typeface.SERIF, Typeface.BOLD);
            case CONDENSED -> Typeface.create("sans-serif-condensed", Typeface.BOLD);
            case SCRIPT -> Typeface.create("cursive", Typeface.BOLD);
            case THIN -> Typeface.create("sans-serif-light", Typeface.NORMAL);
            case HEAVY -> Typeface.create("sans-serif-black", Typeface.NORMAL);
        };
    }

    private void disc(Canvas canvas, float radius, int color, float opacity) {
        fill.setColor(withAlpha(color, opacity));
        canvas.drawCircle(0, 0, radius, fill);
    }

    private void glow(Canvas canvas, float half, int color, float opacity) {
        float radius = half * 1.75f;
        fill.setShader(new RadialGradient(0, 0, radius, new int[]{withAlpha(color, opacity), withAlpha(color, 0)},
                new float[]{.5f, 1}, Shader.TileMode.CLAMP));
        canvas.drawCircle(0, 0, radius, fill);
        fill.setShader(null);
    }

    private void roundBox(Canvas canvas, float half, float radius, float shift, int color, float opacity) {
        box.set(shift - half, shift - half, shift + half, shift + half);
        fill.setColor(withAlpha(color, opacity));
        canvas.drawRoundRect(box, radius, radius, fill);
    }

    private void reflection(Canvas canvas, float half, float radius, int plate, float opacity) {
        float gap = half * .06f, depth = half * .3f;
        box.set(-half, half + gap, half, half + gap + depth);
        fill.setShader(new LinearGradient(0, half + gap, 0, half + gap + depth,
                withAlpha(plate, opacity * .6f), withAlpha(plate, 0), Shader.TileMode.CLAMP));
        canvas.drawRoundRect(box, radius, radius, fill);
        fill.setShader(null);
    }

    private void steppedBox(float half, float step) {
        path.reset();
        path.moveTo(-half + step, -half);
        path.lineTo(half - step, -half);
        path.lineTo(half - step, -half + step);
        path.lineTo(half, -half + step);
        path.lineTo(half, half - step);
        path.lineTo(half - step, half - step);
        path.lineTo(half - step, half);
        path.lineTo(-half + step, half);
        path.lineTo(-half + step, half - step);
        path.lineTo(-half, half - step);
        path.lineTo(-half, -half + step);
        path.lineTo(-half + step, -half + step);
        path.close();
    }

    private void panel(float half, float slant, float shiftX, float shiftY) {
        path.reset();
        path.moveTo(-half + slant + shiftX, -half + shiftY);
        path.lineTo(half + slant + shiftX, -half + shiftY);
        path.lineTo(half - slant + shiftX, half + shiftY);
        path.lineTo(-half - slant + shiftX, half + shiftY);
        path.close();
    }

    private void fillPath(Canvas canvas, int color, float opacity) {
        fill.setColor(withAlpha(color, opacity));
        canvas.drawPath(path, fill);
    }

    private void strokePath(Canvas canvas, int color, float width, float opacity) {
        line.setColor(withAlpha(color, opacity));
        line.setStrokeWidth(width);
        canvas.drawPath(path, line);
    }

    // ---- Background, painted once per game ----

    private void paintBackground(Canvas canvas, Bitmap scene, int width, int height) {
        canvas.drawColor(theme.shade);
        if (scene != null) {
            float scale = Math.max((float) width / scene.getWidth(), (float) height / scene.getHeight());
            float halfWidth = scene.getWidth() * scale / 2, halfHeight = scene.getHeight() * scale / 2;
            box.set(width * HALF - halfWidth, height * HALF - halfHeight, width * HALF + halfWidth,
                    height * HALF + halfHeight);
            if (theme == CarDialTheme.GTA4) image.setColorFilter(grey(.8f));
            image.setAlpha(255);
            canvas.drawBitmap(scene, null, box, image);
            image.setColorFilter(null);
        }
        float shade = theme.layout == CarDialTheme.Layout.WHEEL ? .7f : .55f;
        fill.setShader(new LinearGradient(0, 0, 0, height, new int[]{withAlpha(theme.shade, shade),
                withAlpha(theme.shade, shade + .05f), withAlpha(theme.shade, .94f)}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height, fill);
        fill.setShader(null);
        pattern(canvas, width, height);
    }

    private void pattern(Canvas canvas, int width, int height) {
        float unit = Math.min(width, height) / 100f;
        Random random = new Random(7);
        switch (theme.pattern) {
            case PIXELS -> {
                fill.setColor(withAlpha(0xff000000, .16f));
                float cell = unit * 2;
                for (float y = 0; y < height; y += cell) canvas.drawRect(0, y, width, y + unit * .3f, fill);
                for (float x = 0; x < width; x += cell) canvas.drawRect(x, 0, x + unit * .3f, height, fill);
            }
            case SCANLINES -> {
                fill.setColor(withAlpha(0xff000000, .34f));
                for (float y = 0; y < height; y += unit) canvas.drawRect(0, y, width, y + unit * .45f, fill);
                fill.setColor(withAlpha(theme.accent, .07f));
                canvas.drawRect(0, 0, width, height, fill);
            }
            case TARGET -> {
                for (int ring = 5; ring > 0; ring--) {
                    fill.setColor(withAlpha(ring % 2 == 0 ? theme.second : theme.accent, .11f));
                    canvas.drawCircle(centreX, centreY, cardSize * (.35f + ring * .3f), fill);
                }
            }
            case RAIN -> {
                line.setStrokeWidth(Math.max(1, unit * .22f));
                for (int i = 0; i < 150; i++) {
                    float x = random.nextFloat() * width * 1.1f, y = random.nextFloat() * height;
                    float length = unit * (4 + random.nextFloat() * 8);
                    line.setColor(withAlpha(theme.accent, .06f + random.nextFloat() * .16f));
                    canvas.drawLine(x, y, x - length * .3f, y + length, line);
                }
            }
            case SUNSET -> {
                float radius = cardSize * .95f, top = centreY - radius;
                canvas.save();
                path.reset();
                path.addCircle(centreX, centreY, radius, Path.Direction.CW);
                canvas.clipPath(path);
                fill.setShader(new LinearGradient(0, top, 0, centreY + radius, withAlpha(0xffffc65c, .85f),
                        withAlpha(theme.accent, .7f), Shader.TileMode.CLAMP));
                float gap = 0;
                for (float y = top; y < centreY + radius; ) {
                    float band = radius * .13f;
                    canvas.drawRect(0, y, width, y + band, fill);
                    if (y > centreY - radius * .2f) gap += radius * .012f;
                    y += band + gap;
                }
                fill.setShader(null);
                canvas.restore();
            }
            case GRID -> {
                float horizon = height * .62f;
                line.setStrokeWidth(Math.max(1, unit * .25f));
                line.setColor(withAlpha(theme.second, .4f));
                for (int i = -14; i <= 14; i++) {
                    canvas.drawLine(centreX + i * unit * 7, horizon, centreX + i * unit * 26, height, line);
                }
                for (int i = 0; i < 9; i++) {
                    float y = horizon + (height - horizon) * i * i / 64f;
                    canvas.drawLine(0, y, width, y, line);
                }
            }
            case HALFTONE -> {
                fill.setColor(withAlpha(theme == CarDialTheme.CHINATOWN ? theme.accent : theme.second, .3f));
                float cell = unit * 2.6f;
                int row = 0;
                for (float y = height * .38f; y < height + cell; y += cell, row++) {
                    float radius = cell * .46f * (y - height * .38f) / (height * .62f);
                    for (float x = row % 2 * cell / 2; x < width + cell; x += cell) canvas.drawCircle(x, y, radius, fill);
                }
            }
            case DUST -> {
                for (int i = 0; i < 260; i++) {
                    fill.setColor(withAlpha(theme.accent, .04f + random.nextFloat() * .14f));
                    canvas.drawCircle(random.nextFloat() * width, random.nextFloat() * height,
                            unit * (.15f + random.nextFloat() * .5f), fill);
                }
            }
            case GLOW -> {
                float radius = Math.max(width, height) * .5f;
                fill.setShader(new RadialGradient(width * .2f, height * .1f, radius,
                        withAlpha(theme.accent, .42f), withAlpha(theme.accent, 0), Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, width, height, fill);
                fill.setShader(new RadialGradient(width * .85f, height * .9f, radius,
                        withAlpha(theme.second, .4f), withAlpha(theme.second, 0), Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, width, height, fill);
                fill.setShader(null);
            }
            default -> { }
        }
    }

    private static int withAlpha(int color, float opacity) {
        return Math.round(255 * Math.max(0, Math.min(1, opacity))) << 24 | color & 0xffffff;
    }

    private static int mix(int from, int to, float amount) {
        int result = 0xff;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int a = from >> shift & 255, b = to >> shift & 255;
            result = result << 8 | Math.round(a + (b - a) * amount);
        }
        return result;
    }
}
