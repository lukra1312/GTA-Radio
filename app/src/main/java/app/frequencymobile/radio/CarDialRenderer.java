package app.frequencymobile.radio;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import java.util.ArrayList;
import java.util.List;

/**
 * Draws one game's station dial: bare logos on a still backdrop. Only the logos move.
 * Used on the phone and for square media artwork.
 */
final class CarDialRenderer {
    /** @param detail extra line under the name, or null */
    record Item(String name, String detail, Bitmap logo) {}

    private record Slot(int index, float distance, float x, float y, float size, float opacity) {}

    /** Transparent margin around the prepared logos, see tools/dial_logos.py. */
    private static final int LOGO_PAD = 22;
    private static final float HALF = .5f;
    private static final float LOGO_HEIGHT = .82f;
    /** Between artist and song. */
    private static final String SONG_SEPARATOR = " – ";

    final CarDialTheme theme;
    final List<Item> items;
    private final Bitmap badge, backdrop;
    private final RectF surface = new RectF(), area = new RectF(), badgeArea = new RectF();
    private final boolean square, portrait;
    private final Paint image = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final List<Slot> slots = new ArrayList<>();
    /** Base length for text, and the outer diameter of the wheel. */
    private final float unit, ringSize;
    private final float centreX, centreY, logoSize;
    private final float[] ringX, ringY;

    /**
     * @param backdrop blurred picture that is stretched over the whole surface, or null if a view behind shows it
     * @param badge game logo, or null for the favourites
     * @param stable part of the surface that nothing covers, or null
     * @param square draws a compact dial without text, for media artwork
     */
    CarDialRenderer(CarDialTheme theme, List<Item> items, Bitmap backdrop, Bitmap badge, Typeface pixelFont,
                    int width, int height, Rect stable, boolean square) {
        this.theme = theme;
        this.items = items;
        this.backdrop = backdrop;
        this.badge = badge;
        this.square = square;
        surface.set(0, 0, width, height);
        if (stable == null || stable.isEmpty()) area.set(0, 0, width, height);
        else area.set(stable.left, stable.top, stable.right, stable.bottom);
        text.setTypeface(typeface(pixelFont));
        text.setTextAlign(Paint.Align.CENTER);
        boolean wheel = theme.wheel();
        portrait = !square && area.height() > area.width() * 1.1f;
        unit = portrait ? Math.min(area.width() * .8f, area.height() * .6f) : area.height();
        ringSize = Math.min(area.width(), area.height() * (portrait ? .72f : 1));
        centreX = (area.left + area.right) / 2;
        centreY = area.top + area.height() * (portrait ? wheel ? .58f : .49f : square || wheel ? .5f : .45f);
        logoSize = wheel ? ringSize * (square ? .42f : .46f)
                : square ? area.width() * .5f
                : portrait ? Math.min(area.width() * .66f, area.height() * .46f)
                : Math.min(area.height() * .62f, area.width() * .38f);
        ringX = wheel ? new float[Math.max(1, items.size())] : null;
        ringY = wheel ? new float[ringX.length] : null;
        if (wheel) placeRing();
    }

    /** Horizontal finger travel that moves the dial by one station. */
    float spacing() { return logoSize * .8f; }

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

    /** @return whether this point is on the game logo or the heart at the top */
    boolean onBadge(float x, float y) {
        float slack = unit * .05f;
        return x >= badgeArea.left - slack && x <= badgeArea.right + slack
                && y >= badgeArea.top - slack && y <= badgeArea.bottom + slack;
    }

    private void drawBackground(Canvas canvas) {
        image.setAlpha(255);
        if (backdrop != null) canvas.drawBitmap(backdrop, null, surface, image);
    }

    /** @param shift vertical entrance offset in the range -1 to 1 while the game changes */
    void draw(Canvas canvas, float position, float shift, String status) {
        drawBackground(canvas);
        slots.clear();
        if (!square) drawBadge(canvas);
        if (items.isEmpty()) {
            if (!square) label(canvas, status, area.top + area.height() * .55f, unit * .07f, .9f);
            return;
        }
        int save = canvas.save();
        canvas.translate(0, shift * area.height() * .35f);
        if (theme.wheel()) placeWheel(position);
        else placeRow(position);
        for (Slot slot : slots) {
            drawLogo(canvas, items.get(slot.index).logo, slot.x, slot.y, slot.size, slot.size * LOGO_HEIGHT, slot.opacity);
        }
        canvas.restoreToCount(save);
        if (square) return;
        Item current = items.get(Math.floorMod(Math.round(position), items.size()));
        boolean wheel = theme.wheel();
        float base = wheel ? centreY + logoSize * .4f + unit * .03f
                : portrait ? centreY + logoSize * .41f + unit * .19f : area.top + area.height() * .895f;
        label(canvas, current.name, base, unit * (wheel ? .066f : .092f), 1);
        String line = current.detail == null ? status
                : status == null || status.isEmpty() ? current.detail : current.detail + " · " + status;
        float below = base + unit * (wheel ? .058f : .075f), size = unit * .048f;
        int split = line == null ? -1 : line.indexOf(SONG_SEPARATOR);
        if (split > 0 && tooWide(line, below, size)) {
            label(canvas, line.substring(0, split), below, size, .9f);
            label(canvas, line.substring(split + SONG_SEPARATOR.length()), below + size * 1.2f, size, .9f);
        } else {
            label(canvas, line, below, size, .9f);
        }
    }

    /** One station on a backdrop, for grids in media apps. */
    static void drawTile(Canvas canvas, Bitmap logo, float size, float share, float opacity) {
        drawLogo(canvas, logo, size / 2, size / 2, size * .96f * share, size * .86f * share, opacity,
                new RectF(), new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
    }

    // ---- Station arrangements, stored back to front ----

    private void placeRow(float position) {
        int count = items.size();
        float reach = square ? 1 : 2;
        for (int i = 0; i < count; i++) {
            float offset = CarDialMotion.offset(i, position, count);
            float distance = Math.abs(offset), side = Math.signum(offset);
            if (distance > reach + HALF) continue;
            float near = Math.min(1, distance), far = Math.max(0, distance - 1);
            float x = centreX + side * logoSize * (near * (square ? .76f : .8f) + far * .6f);
            float size = logoSize * (1 - (square ? .56f : .48f) * near) * (1 - .15f * Math.min(1, far));
            slots.add(new Slot(i, distance, x, centreY, size,
                    (1 - .22f * near) * (square ? 1 : Math.max(0, Math.min(1, reach + HALF - distance)))));
        }
        slots.sort((a, b) -> Float.compare(b.distance, a.distance));
    }

    private void placeWheel(float position) {
        float icon = ringIcon();
        int count = items.size();
        for (int i = 0; i < count; i++) {
            float distance = Math.abs(CarDialMotion.offset(i, position, count));
            float focus = Math.max(0, 1 - distance);
            slots.add(new Slot(i, distance, ringX[i], ringY[i], icon * (1 + .35f * focus), .72f + .28f * focus));
        }
        int index = Math.floorMod(Math.round(position), count);
        float pulse = 1 - Math.min(.5f, Math.abs(position - Math.round(position))) * .3f;
        slots.add(new Slot(index, 0, centreX, centreY - (square ? 0 : logoSize * .1f), logoSize * pulse, 1));
    }

    /** Spreads the stations evenly around a circle, starting at the top. */
    private void placeRing() {
        float radius = ringRadius();
        int count = ringX.length;
        for (int i = 0; i < count; i++) {
            double angle = 2 * Math.PI * i / count;
            ringX[i] = centreX + radius * (float) Math.sin(angle);
            ringY[i] = centreY - radius * (float) Math.cos(angle);
        }
    }

    private float ringRadius() { return ringSize / 2 - ringIcon() * .7f; }

    private float ringIcon() {
        float around = (float) Math.PI * ringSize * .8f;
        return Math.min(ringSize * (square ? .17f : .12f), around / Math.max(1, items.size()) * .92f);
    }

    // ---- Drawing helpers ----

    private void drawLogo(Canvas canvas, Bitmap logo, float x, float y, float width, float height, float opacity) {
        drawLogo(canvas, logo, x, y, width, height, opacity, box, image);
    }

    /** Fits a logo into a box. Compact logos are held back so that they do not outweigh wide ones. */
    private static void drawLogo(Canvas canvas, Bitmap logo, float x, float y, float width, float height,
                                 float opacity, RectF box, Paint paint) {
        if (logo == null) return;
        float across = logo.getWidth() - 2 * LOGO_PAD, down = logo.getHeight() - 2 * LOGO_PAD;
        float scale = Math.min(width / across, height / down);
        if (across / down < 2.2f) {
            scale = Math.min(scale, (float) Math.sqrt(width * height * .74f / (across * down)));
        }
        float halfWidth = logo.getWidth() * scale / 2, halfHeight = logo.getHeight() * scale / 2;
        box.set(x - halfWidth, y - halfHeight, x + halfWidth, y + halfHeight);
        paint.setAlpha(Math.round(255 * opacity));
        canvas.drawBitmap(logo, null, box, paint);
    }

    private void drawBadge(Canvas canvas) {
        float boxWidth = area.width() * (portrait ? .47f : .17f);
        float boxHeight = area.height() * (portrait ? .125f : .17f);
        float top = area.top + area.height() * .025f;
        float middle = portrait ? centreX : area.left + area.height() * .025f + boxWidth / 2;
        if (badge == null) {
            drawHeart(canvas, middle, top + boxHeight / 2, boxHeight * .5f);
            badgeArea.set(middle - boxHeight / 2, top, middle + boxHeight / 2, top + boxHeight);
            return;
        }
        float scale = Math.min(boxHeight / badge.getHeight(), boxWidth / badge.getWidth());
        float half = badge.getWidth() * scale / 2;
        badgeArea.set(middle - half, top, middle + half, top + badge.getHeight() * scale);
        image.setAlpha(255);
        canvas.drawBitmap(badge, null, badgeArea, image);
    }

    private void drawHeart(Canvas canvas, float x, float y, float side) {
        int save = canvas.save();
        canvas.translate(x, y + side * .15f);
        // A square standing on its corner with a circle on each upper edge.
        canvas.rotate(45);
        float half = side / 2;
        text.setColor(0xffffffff);
        canvas.drawRect(-half, -half, half, half, text);
        canvas.drawCircle(-half, 0, half, text);
        canvas.drawCircle(0, -half, half, text);
        canvas.restoreToCount(save);
    }

    private boolean tooWide(String value, float baseline, float size) {
        text.setTextSize(size);
        return text.measureText(value) > labelLimit(baseline);
    }

    private float labelLimit(float baseline) {
        if (!theme.wheel()) return area.width() * .9f;
        // Ends before the enlarged logo of the current station.
        float inner = ringRadius() - ringIcon() * .7f, below = baseline - centreY;
        return 2 * (float) Math.sqrt(Math.max(0, inner * inner - below * below));
    }

    private void label(Canvas canvas, String value, float baseline, float size, float opacity) {
        if (value == null || value.isEmpty()) return;
        text.setTextSize(size);
        float limit = labelLimit(baseline);
        float width = text.measureText(value);
        if (width > limit) text.setTextSize(size * limit / width);
        text.setColor(Math.round(255 * opacity) << 24 | 0xffffff);
        text.setShadowLayer(size * .3f, 0, size * .06f, 0xb0000000);
        canvas.drawText(value, centreX, baseline, text);
        text.clearShadowLayer();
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
}
