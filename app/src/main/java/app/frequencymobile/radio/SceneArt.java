package app.frequencymobile.radio;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Draws an invented, sharp-edged paper-cut landscape that moves with time. Everything is drawn as shapes,
 * so it is crisp at any size and needs no picture files. Lengths are in hundredths of the height.
 */
final class SceneArt {
    enum Place { STREETS, ROOFTOPS, FACTORY, HARBOUR, SKYLINE, COAST, DRIVE, HILLS, LAGOON, MARKET }

    /**
     * @param top,low sky from top to horizon
     * @param light sun, moon and windows
     * @param far,near most distant and closest layer; those between are mixed
     */
    record Look(Place place, int top, int low, int light, int far, int near, int accent, boolean rain) {}

    private static final float TAU = (float) (2 * Math.PI);

    private record Layer(Path shape, Path windows, Path blinking, int colour) {}
    private record Spot(float x, float y, float size, float phase) {}

    final float width, height;
    private final Look look;
    private final float u, across;
    private final int seed;
    private final Random random;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sky = new Paint(), veil = new Paint();
    private final Path path = new Path();
    private final RectF box = new RectF();
    private final List<Layer> layers = new ArrayList<>();
    private final List<Spot> spots = new ArrayList<>(), stars = new ArrayList<>();
    private Canvas canvas;
    private float time;

    SceneArt(Look look, int seed, float width, float height) {
        this.look = look;
        this.seed = seed;
        this.width = width;
        this.height = height;
        random = new Random(seed);
        u = height / 100;
        across = width / u;
        sky.setShader(new LinearGradient(0, 0, 0, 64 * u, look.top, look.low, Shader.TileMode.CLAMP));
        // Keeps white lettering and the buttons readable on bright scenes.
        veil.setShader(new LinearGradient(0, 0, 0, height, new int[]{0x66000000, 0x2e000000, 0x3a000000, 0x9c000000},
                new float[]{0, .3f, .62f, 1}, Shader.TileMode.CLAMP));
        for (int i = 0; i < 40; i++) stars.add(spot(0, 48, .12f, .3f));
        prepare();
    }

    void draw(Canvas target, float seconds) {
        canvas = target;
        time = seconds;
        if (look.place != Place.STREETS) canvas.drawRect(0, 0, width, height, sky);
        switch (look.place) {
            case STREETS -> streets();
            case ROOFTOPS -> rooftops();
            case FACTORY -> factory();
            case HARBOUR -> harbour();
            case SKYLINE -> skyline();
            case COAST -> coast();
            case DRIVE -> drive();
            case HILLS -> hills();
            case LAGOON -> lagoon();
            case MARKET -> market();
        }
        if (look.rain) rain();
        canvas.drawRect(0, 0, width, height, veil);
    }

    private void prepare() {
        switch (look.place) {
            case SKYLINE -> {
                town(70, 14, 34, 4, 8, depth(.15f), 0);
                town(74, 10, 27, 5, 9, depth(.5f), .5f);
            }
            case ROOFTOPS -> {
                terraces(68, 7, depth(.3f));
                terraces(80, 10, depth(.6f));
                terraces(94, 14, depth(1));
            }
            case FACTORY -> {
                town(74, 5, 15, 6, 12, depth(.25f), .25f);
                for (float x = 4; x < across + 6; x += 13 + random.nextFloat() * 6) {
                    spots.add(new Spot(x, 40 + random.nextFloat() * 14, 2.2f + random.nextFloat(), random.nextFloat()));
                }
                town(92, 6, 13, 8, 16, depth(.85f), .3f);
            }
            case MARKET -> town(66, 12, 26, 5, 8, depth(.2f), .5f);
            case DRIVE -> town(57, 1.5f, 8, 2, 4, depth(.35f), .4f);
            case HILLS -> {
                for (int i = 0; i < 4; i++) layers.add(new Layer(ridge(54 + 11 * i, 7 - i, .5f + .2f * i), null, null, depth(i / 3f)));
                for (float x = 3; x < across; x += 3 + random.nextFloat() * 8) spots.add(new Spot(x, 0, 3 + random.nextFloat() * 4, 0));
            }
            case LAGOON -> {
                for (int i = 0; i < 26 + across / 2; i++) spots.add(spot(66, 98, .15f, .3f));
            }
            default -> { }
        }
    }

    // ---- Scenes ----

    private void skyline() {
        stars();
        disc(across * .72f, 22, 5);
        clouds(30, .35f);
        layer(0, 1);
        // Trains cross on a viaduct between the two rows of houses.
        int rail = depth(.35f);
        rect(-1, 71, across + 1, 72, rail);
        for (float x = 2; x < across; x += 9) rect(x, 72, x + 1, 80, rail);
        train(71, 11, 23);
        layer(1, 2.5f);
        water(76, 100);
        for (int i = 0; i < 12; i++) {
            float x = (i + .5f) * across / 12, sway = .6f * wave(.9f, i);
            for (int k = 0; k < 6; k++) {
                float half = (.9f - .1f * k) * (1 + .3f * wave(1.3f, i * 2 + k));
                rect(x - half + sway * k * .3f, 78 + 3 * k, x + half + sway * k * .3f, 78.7f + 3 * k, fade(i % 3 == 0 ? look.accent : look.light, .42f - .05f * k));
            }
        }
    }

    private void coast() {
        stars();
        disc(across * .5f, 52, 11);
        clouds(24, .5f);
        birds(34);
        water(60, 84);
        glitter(across * .5f, 61, 83, 9);
        sailboat(wrap(time * .9f + seed % 40, 14), 63.5f, 1);
        sailboat(across - wrap(time * .5f, 10), 61.5f, .55f);
        // Waves run up the beach.
        path.reset();
        float shore = 84 + .8f * wave(.5f, 0);
        path.moveTo(0, 101 * u);
        for (float x = 0; x <= across + 2; x += 2) path.lineTo(x * u, (shore + .7f * sin(x * .32f + time * .35f)) * u);
        path.lineTo(width + 2 * u, 101 * u);
        shape(mix(look.light, 0xffffffff, .5f));
        canvas.save();
        canvas.translate(0, 1.1f * u);
        shape(mix(look.light, look.near, .42f));
        canvas.restore();
        palm(4, 101, 46, 4, 0);
        palm(across - 3, 103, 37, -5, 2);
        if (across > 70) palm(across * .27f, 101, 28, -3, 4);
    }

    private void drive() {
        stars();
        disc(across * .5f, 50, 9);
        clouds(26, .6f);
        layer(0, 1);
        rect(0, 56.5f, across, 101, depth(.75f));
        float middle = across / 2 + 2.5f * wave(.12f, 0);
        // The ground is striped, which shows the speed.
        float run = time * 1.6f;
        for (int i = 14; i >= 0; i--) {
            float z = i + 1 - run % 1;
            boolean even = (i + (int) Math.floor(run)) % 2 == 0;
            if (even) rect(0, road(z + 1), across, road(z), depth(.62f));
        }
        quad(middle - .4f, 56.5f, middle + .4f, 56.5f, across / 2 + 40, 101, across / 2 - 40, 101, look.near);
        for (int i = 14; i >= 0; i--) {
            float z = i + 1 - run % 1, end = z + .45f;
            for (int side = -1; side <= 1; side++) {
                float half = side == 0 ? .5f : .35f, place = side * 33;
                float y1 = road(end), y2 = road(z), s1 = (y1 - 56.5f) / 44, s2 = (y2 - 56.5f) / 44;
                quad(roadX(middle, place - half, s1), y1, roadX(middle, place + half, s1), y1,
                        roadX(middle, place + half, s2), y2, roadX(middle, place - half, s2), y2,
                        fade(side == 0 ? look.light : look.accent, .9f));
            }
        }
        for (int i = 9; i >= 0; i--) {
            float z = i * 1.5f + 1.5f - run % 1.5f, y = road(z), s = (y - 56.5f) / 44;
            if (s > 1.3f) continue;
            for (int side = -1; side <= 1; side += 2) {
                float foot = roadX(middle, side * 46, s), tall = 52 * s, thick = .9f * s;
                rect(foot - thick, y - tall, foot + thick, y, look.near);
                rect(Math.min(foot, foot - side * 11 * s), y - tall, Math.max(foot, foot - side * 11 * s), y - tall + 1.3f * s, look.near);
                circle(foot - side * 11 * s, y - tall + 2.2f * s, 5 * s, fade(look.light, .22f));
                circle(foot - side * 11 * s, y - tall + 2.2f * s, 2 * s, look.light);
            }
        }
    }

    private static float road(float z) { return 56.5f + 44 / Math.max(.45f, z * .8f); }

    private float roadX(float middle, float offset, float scale) {
        return middle + (across / 2 - middle) * Math.min(1, scale) + offset * scale;
    }

    private void hills() {
        stars();
        disc(across * .3f, 34, 7);
        clouds(20, .8f);
        balloon(across * .72f + 3 * wave(.07f, 1), 30 + 1.5f * wave(.3f, 0), 1);
        balloon(across * .16f + 2 * wave(.09f, 3), 20 + wave(.25f, 2), .55f);
        layer(0, .6f);
        layer(1, 1.2f);
        for (int i = 0; i < 3; i++) windmill(across * (.2f + .3f * i), 64 + 2 * (i % 2), 13 - 2 * (i % 2), i);
        layer(2, 1.8f);
        for (Spot tree : spots) pine(tree.x, 80 + 2 * sin(tree.x * .3f), tree.size * 1.6f, depth(.82f));
        layer(3, 2.4f);
        for (Spot tree : spots) pine(wrapped(tree.x * 1.7f), 97 + 2 * sin(tree.x), tree.size * 2.4f, look.near);
        birds(40);
    }

    private void harbour() {
        disc(across * .24f, 24, 5);
        clouds(22, .7f);
        // The lamp of the lighthouse turns, so its beam grows and shrinks.
        float tower = across * .84f, turn = time * .5f, reach = 70 * (float) Math.cos(turn);
        if (Math.abs(reach) > 4) {
            quad(tower, 43.6f, tower, 44.4f, tower + reach, 52, tower + reach, 34, fade(look.light, .2f));
        }
        quad(tower - 1.3f, 46, tower + 1.3f, 46, tower + 2.4f, 68, tower - 2.4f, 68, depth(.3f));
        rect(tower - 2.1f, 52, tower + 2.1f, 55, fade(look.accent, .8f));
        rect(tower - 1.2f, 42, tower + 1.2f, 46, look.light);
        quad(tower - 1.8f, 42, tower, 39.8f, tower, 39.8f, tower + 1.8f, 42, depth(.5f));
        rect(tower - 7, 67, tower + 9, 71, depth(.4f));
        water(69, 101);
        glitter(across * .24f, 70, 84, 5);
        ship(wrap(time * .8f + seed % 30, 26), 74 + .3f * wave(.6f, 0));
        for (int i = 0; i * 26 < across; i++) crane(9 + 26 * i, i);
        rect(0, 90, across, 101, look.near);
        Random pick = new Random(seed);
        for (float x = -2; x < across; x += 7.4f) {
            int stack = 1 + pick.nextInt(3);
            for (int k = 0; k < stack; k++) {
                int colour = new int[]{look.accent, look.light, look.far}[pick.nextInt(3)];
                float top = 87 - 3.2f * k;
                rect(x, top, x + 7, top + 3, mix(colour, look.near, .45f));
                for (int rib = 1; rib < 7; rib++) rect(x + rib, top + .4f, x + rib + .2f, top + 2.6f, fade(look.near, .5f));
            }
        }
    }

    private void factory() {
        disc(across * .7f, 28, 7);
        clouds(18, .7f);
        layer(0, .8f);
        for (Spot stack : spots) {
            for (int i = 0; i < 7; i++) {
                float age = (i + time * .22f + stack.phase) % 7;
                circle(stack.x + age * (1 + .5f * age) * .5f + .5f * wave(.5f, i + stack.x), stack.y - 1 - age * 3.6f,
                        stack.size * (.7f + age * .38f), fade(mix(look.far, look.low, .35f), .62f * (1 - age / 7)));
            }
            quad(stack.x - stack.size * .7f, stack.y, stack.x + stack.size * .7f, stack.y,
                    stack.x + stack.size, 92, stack.x - stack.size, 92, depth(.6f));
            rect(stack.x - stack.size * .74f, stack.y + 3, stack.x + stack.size * .76f, stack.y + 5, look.accent);
            boolean lit = (time * .7f + stack.phase) % 1 < .5f;
            circle(stack.x, stack.y - .4f, .6f, lit ? look.light : look.near);
        }
        layer(1, 2);
        // Crates travel on a belt.
        rect(0, 91, across, 92.2f, look.accent);
        rect(0, 92.2f, across, 101, look.near);
        for (float x = -9 + time * 2.2f % 9; x < across + 9; x += 9) rect(x, 87.4f, x + 4, 91, mix(look.light, look.near, .5f));
        for (float x = 2; x < across; x += 5) circle(x, 93.4f, .8f, depth(.6f));
    }

    private void rooftops() {
        stars();
        disc(across * .68f, 24, 7);
        clouds(30, .5f);
        for (int i = 0; i < layers.size(); i++) {
            layer(i, .6f + .6f * i);
            fog(66 + 11 * i, i);
        }
        // A cat strolls along the nearest ridge and stops now and then.
        float walk = time * .5f, x = wrap((walk + .8f * sin(walk)) * 1.5f, 6);
        cat(x, 83.3f);
    }

    private void lagoon() {
        stars();
        disc(across * .62f, 49, 9);
        clouds(24, .7f);
        birds(30);
        path.reset();
        path.moveTo(-u, 62 * u);
        for (float x = -1; x < across + 4; x += 3) path.quadTo((x + 1.5f) * u, (57 - 3 * hash((int) (x + 1))) * u, (x + 3) * u, 60 * u);
        path.lineTo(width + 3 * u, 62 * u);
        shape(depth(.2f));
        water(61, 101);
        glitter(across * .62f, 62, 88, 8);
        mangrove(across * .16f, 69, 1);
        mangrove(across * .9f, 73, 1.4f);
        for (int i = 0; i < 5; i++) {
            float age = (time * .18f + i * .37f) % 1;
            ring(across * hash(i + (int) (time * .18f + i * .37f) * 7), 70 + 5 * i, 1 + 6 * age, fade(look.light, .4f * (1 - age)));
        }
        heron(across * .42f, 82, 1, 0);
        heron(across * .56f, 78, .7f, 2);
        for (Spot fly : spots) {
            float glow = .5f + .5f * wave(1.1f, fly.phase * TAU);
            circle(fly.x + 1.6f * wave(.4f, fly.phase * 9), fly.y - 14 + 1.2f * wave(.6f, fly.phase * 5), fly.size, fade(look.light, glow * .8f));
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        for (float x = -1; x < across + 2; x += 1.15f) {
            float tall = 7 + 13 * hash((int) (x * 9)) * (.45f + Math.abs(x / across - .5f)), lean = 1.4f * wave(.7f, x * .25f);
            paint.setColor(look.near);
            paint.setStrokeWidth(.42f * u);
            path.reset();
            path.moveTo(x * u, 101 * u);
            path.quadTo(x * u, (101 - tall * .6f) * u, (x + lean) * u, (101 - tall) * u);
            canvas.drawPath(path, paint);
            if (hash((int) (x * 31)) > .6f) {
                paint.setStrokeWidth(1.1f * u);
                canvas.drawLine((x + lean) * u, (101 - tall) * u, (x + lean * 1.1f) * u, (98.5f - tall) * u, paint);
            }
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void market() {
        stars();
        disc(across * .5f, 20, 6);
        layer(0, .8f);
        rect(0, 66, across, 101, depth(.75f));
        // Two rows of stalls lead towards the middle.
        for (int row = 0; row < 3; row++) {
            float scale = .55f + .3f * row, ground = 72 + 11 * row, stall = 13 * scale;
            for (int side = -1; side <= 1; side += 2) {
                float edge = across / 2 + side * (5 + 6 * row);
                for (int i = 0; edge + side * i * stall * 1.08f > -stall && edge + side * i * stall * 1.08f < across + stall; i++) {
                    float near = edge + side * i * stall * 1.08f;
                    stall(Math.min(near, near + side * stall), ground, stall, scale, row * 5 + i + side);
                }
            }
        }
        rect(0, 98, across, 101, look.near);
        for (int i = 0; i < 6; i++) {
            float age = (time * .16f + i / 6f) % 1;
            circle(across * (.12f + .15f * i) + 1.5f * wave(.6f, i), 74 - 20 * age, 1 + 3 * age, fade(look.light, .13f * (1 - age)));
        }
        for (int row = 0; row < 4; row++) lanterns(14 + 11 * row, .6f + .25f * row, row);
    }

    /** A made-up town seen from above. It is worked out from block numbers, so it never ends. */
    private void streets() {
        canvas.drawColor(look.near);
        float size = 25, road = 6.5f, left = time * .7f + 3 * wave(.05f, 0), top = time * 1.1f;
        int column0 = (int) Math.floor(left / size), row0 = (int) Math.floor(top / size);
        int columns = (int) (across / size) + 2, rows = (int) (100 / size) + 2;
        for (int row = row0; row < row0 + rows; row++) {
            for (int column = column0; column < column0 + columns; column++) {
                block(column * size - left + road / 2, row * size - top + road / 2, size - road, column * 73 + row * 151 + seed);
            }
        }
        for (int row = row0; row <= row0 + rows; row++) {
            float y = row * size - top;
            for (float x = -(left % 5); x < across; x += 5) rect(x, y - .15f, x + 2.4f, y + .15f, fade(look.light, .5f));
            int lane = row % 2 == 0 ? 1 : -1;
            for (int i = 0; i < 3 + across / 45; i++) {
                float x = floorMod(lane * time * (5 + 3 * hash(row * 7 + i)) + i * 26 + 40 * hash(row) - left, across + 16) - 8;
                car(x, y + lane * 1.6f, lane, 0, row * 5 + i);
            }
        }
        for (int column = column0; column <= column0 + columns; column++) {
            float x = column * size - left;
            for (float y = -(top % 5); y < 100; y += 5) rect(x - .15f, y, x + .15f, y + 2.4f, fade(look.light, .5f));
            int lane = column % 2 == 0 ? 1 : -1;
            for (int i = 0; i < 4; i++) {
                float y = floorMod(lane * time * (5 + 3 * hash(column * 11 + i)) + i * 31 + 40 * hash(column) - top, 116) - 8;
                car(x - lane * 1.6f, y, 0, lane, column * 3 + i);
            }
        }
    }

    // ---- Parts ----

    private void block(float x, float y, float side, int number) {
        rect(x - .7f, y - .7f, x + side + .7f, y + side + .7f, depth(.7f));
        if (hash(number) < .2f) {
            rect(x, y, x + side, y + side, mix(look.low, look.far, .5f));
            circle(x + side * .55f, y + side * .5f, side * .2f, fade(look.top, .9f));
            for (int i = 0; i < 9; i++) {
                float tx = x + side * (.08f + .84f * hash(number + i * 3)), ty = y + side * (.08f + .84f * hash(number + i * 7));
                circle(tx + .4f, ty + .5f, 1.7f, fade(look.near, .4f));
                circle(tx, ty, 1.6f + .1f * wave(.8f, i), mix(look.accent, look.far, .55f));
            }
            return;
        }
        boolean split = hash(number + 5) < .6f;
        float cut = side * (.35f + .3f * hash(number + 9));
        house(x, y, split ? cut - .6f : side, side, number + 1);
        if (!split) return;
        float cross = side * (.35f + .3f * hash(number + 13));
        house(x + cut + .6f, y, side - cut - .6f, cross - .6f, number + 2);
        house(x + cut + .6f, y + cross + .6f, side - cut - .6f, side - cross - .6f, number + 3);
    }

    private void house(float x, float y, float w, float h, int number) {
        float tall = .8f + 1.6f * hash(number * 3);
        int roof = mix(hash(number) < .22f ? look.accent : hash(number) < .5f ? look.low : look.far, look.near, .25f + .3f * hash(number + 4));
        rect(x + tall, y + tall, x + w + tall, y + h + tall, fade(0xff000000, .3f));
        rect(x, y, x + w, y + h, roof);
        rect(x + .6f, y + .6f, x + w - .6f, y + h - .6f, mix(roof, look.light, .1f));
        for (int i = 0; i < 3; i++) {
            float bx = x + 1 + (w - 4) * hash(number + i * 5), by = y + 1 + (h - 4) * hash(number + i * 11);
            if (w > 5 && h > 5) rect(bx, by, bx + 1.8f, by + 1.5f, i == 0 ? fade(look.light, .75f) : mix(roof, look.near, .4f));
        }
    }

    private void car(float x, float y, int dx, int dy, int number) {
        float halfX = dx != 0 ? 1.5f : .8f, halfY = dx != 0 ? .8f : 1.5f;
        // Headlights light the road ahead.
        if (dx != 0) quad(x + dx * 1.5f, y - .5f, x + dx * 6.5f, y - 1.8f, x + dx * 6.5f, y + 1.8f, x + dx * 1.5f, y + .5f, fade(look.light, .25f));
        else quad(x - .5f, y + dy * 1.5f, x - 1.8f, y + dy * 6.5f, x + 1.8f, y + dy * 6.5f, x + .5f, y + dy * 1.5f, fade(look.light, .25f));
        round(x - halfX, y - halfY, x + halfX, y + halfY, .4f, number % 3 == 0 ? look.accent : number % 3 == 1 ? look.light : mix(look.low, 0xffffffff, .4f));
        round(x - halfX * .5f, y - halfY * .6f, x + halfX * .4f, y + halfY * .6f, .2f, look.near);
    }

    private void train(float rail, int cars, float pause) {
        float length = cars * 6.4f, lap = across + length + pause, x = floorMod(time * 9 + seed % 50, lap) - length;
        for (int i = 0; i < cars; i++) {
            float left = x + i * 6.4f;
            if (left < -7 || left > across) continue;
            round(left, rail - 3, left + 6, rail, .5f, look.accent);
            for (int k = 0; k < 4; k++) rect(left + .7f + 1.3f * k, rail - 2.4f, left + 1.6f + 1.3f * k, rail - 1.3f, look.light);
        }
    }

    private void stall(float x, float ground, float w, float scale, int number) {
        float top = ground - 8 * scale;
        rect(x, top, x + w, ground + 6 * scale, mix(look.light, look.near, .45f));
        for (int i = 0; i < 4; i++) circle(x + w * (.2f + .2f * i), ground - 2.6f * scale, .9f * scale, number % 2 == 0 ? look.accent : look.low);
        rect(x, ground - 2 * scale, x + w, ground + 6 * scale, mix(look.accent, look.near, .62f));
        rect(x, ground - 2 * scale, x + w, ground - 1.3f * scale, mix(look.light, look.near, .3f));
        for (int i = 0; i < 6; i++) {
            float left = x + w * i / 6, right = left + w / 6;
            path.reset();
            path.moveTo(left * u, (top - 2 * scale) * u);
            path.lineTo(right * u, (top - 2 * scale) * u);
            path.lineTo(right * u, (top + scale) * u);
            path.quadTo((left + right) / 2 * u, (top + (2.4f + .4f * wave(1.2f, i + number)) * scale) * u, left * u, (top + scale) * u);
            shape(i % 2 == 0 ? mix(number % 3 == 0 ? look.low : look.accent, look.near, .15f) : mix(look.light, look.near, .15f));
        }
    }

    private void lanterns(float y, float scale, int row) {
        float sag = 5 * scale;
        int count = Math.max(4, Math.round(across / (8.5f * scale)));
        path.reset();
        path.moveTo(-u, y * u);
        path.quadTo(width / 2, (y + 2 * sag) * u, width + u, y * u);
        stroke(.18f, look.near);
        for (int i = 0; i < count; i++) {
            float at = (i + .5f) / count, x = across * at, hang = y + 4 * sag * at * (1 - at);
            canvas.save();
            canvas.rotate(7 * wave(.9f, i * .7f + row), x * u, hang * u);
            float r = 1.9f * scale;
            circle(x, hang + 1.6f * r, 2 * r, fade(look.light, .13f));
            box.set((x - r) * u, (hang + .6f * r) * u, (x + r) * u, (hang + 2.4f * r) * u);
            paint.setColor((i + row) % 3 == 0 ? look.light : look.accent);
            canvas.drawOval(box, paint);
            rect(x - r * .4f, hang + .4f * r, x + r * .4f, hang + .75f * r, look.near);
            rect(x - r * .4f, hang + 2.25f * r, x + r * .4f, hang + 2.55f * r, look.near);
            rect(x - .1f, hang + 2.5f * r, x + .1f, hang + 3.4f * r, look.accent);
            canvas.restore();
        }
    }

    private void windmill(float x, float ground, float tall, int number) {
        int white = mix(look.light, 0xffffffff, .4f);
        quad(x - .2f, ground - tall, x + .2f, ground - tall, x + .5f, ground + 4, x - .5f, ground + 4, white);
        canvas.save();
        canvas.rotate(time * 28 + number * 40, x * u, (ground - tall) * u);
        for (int i = 0; i < 3; i++) {
            quad(x - .1f, ground - tall, x + .35f, ground - tall - 1.4f, x + .1f, ground - tall - 6.5f, x - .1f, ground - tall - 6.5f, white);
            canvas.rotate(120, x * u, (ground - tall) * u);
        }
        canvas.restore();
        circle(x, ground - tall, .45f, look.accent);
    }

    private void balloon(float x, float y, float scale) {
        float r = 5 * scale;
        quad(x - r * .72f, y + r * .68f, x + r * .72f, y + r * .68f, x + r * .2f, y + r * 1.7f, x - r * .2f, y + r * 1.7f, look.accent);
        circle(x, y, r, look.accent);
        box.set((x - r * .45f) * u, (y - r) * u, (x + r * .45f) * u, (y + r) * u);
        paint.setColor(look.light);
        canvas.drawOval(box, paint);
        round(x - r * .22f, y + r * 1.85f, x + r * .22f, y + r * 2.2f, .2f, look.near);
    }

    private void pine(float x, float ground, float tall, int colour) {
        float lean = .25f * wave(.6f, x);
        for (int i = 0; i < 3; i++) {
            float base = ground - tall * .24f * i, half = tall * (.24f - .055f * i);
            quad(x - half, base, x + lean * i / 2, base - tall * .5f, x + lean * i / 2, base - tall * .5f, x + half, base, colour);
        }
        rect(x - tall * .03f, ground, x + tall * .03f, ground + 3, colour);
    }

    private void palm(float x, float ground, float tall, float bend, int number) {
        float sway = 1.1f * wave(.55f, number), topX = x + bend + sway, topY = ground - tall;
        path.reset();
        path.moveTo((x - 1) * u, ground * u);
        path.quadTo((x - .7f) * u, (ground - tall * .5f) * u, (topX - .45f) * u, topY * u);
        path.lineTo((topX + .45f) * u, topY * u);
        path.quadTo((x + .7f) * u, (ground - tall * .5f) * u, (x + 1) * u, ground * u);
        shape(look.near);
        for (int i = 0; i < 9; i++) {
            float angle = (float) Math.toRadians(-205 + 28.75f * i + 3 * wave(.8f, i + number)), reach = tall * (.27f + .03f * (i % 2));
            float endX = topX + reach * (float) Math.cos(angle), endY = topY + reach * (float) Math.sin(angle) * .8f + reach * .34f;
            float midX = topX + reach * .55f * (float) Math.cos(angle), midY = topY + reach * .75f * (float) Math.sin(angle) - reach * .06f;
            path.reset();
            path.moveTo(topX * u, topY * u);
            path.quadTo(midX * u, (midY - reach * .1f) * u, endX * u, endY * u);
            path.quadTo(midX * u, (midY + reach * .17f) * u, topX * u, topY * u);
            shape(i % 2 == 0 ? look.near : mix(look.near, look.far, .22f));
        }
    }

    private void sailboat(float x, float y, float scale) {
        canvas.save();
        canvas.rotate(2.5f * wave(.8f, scale * 3), x * u, y * u);
        quad(x - 3 * scale, y, x + 3 * scale, y, x + 2 * scale, y + 1.1f * scale, x - 2 * scale, y + 1.1f * scale, look.near);
        quad(x - .1f, y - 8 * scale, x - .1f, y - .4f, x - 2.6f * scale, y - .4f, x - 2.6f * scale, y - .4f, mix(look.light, 0xffffffff, .6f));
        quad(x + .2f, y - 7 * scale, x + 2.2f * scale, y - .4f, x + 2.2f * scale, y - .4f, x + .2f, y - .4f, look.accent);
        canvas.restore();
    }

    private void ship(float x, float y) {
        quad(x - 13, y - 2, x + 14, y - 2, x + 11, y + 2.4f, x - 12, y + 2.4f, depth(.8f));
        rect(x - 12.4f, y - .6f, x + 13, y - .1f, look.accent);
        rect(x - 11, y - 7, x - 6, y - 2, mix(look.light, look.near, .25f));
        for (int i = 0; i < 3; i++) rect(x - 10.4f + 1.5f * i, y - 6.2f, x - 9.5f + 1.5f * i, y - 5.3f, look.near);
        for (int i = 0; i < 4; i++) rect(x - 4.5f + 4 * i, y - 4 - 2 * (i % 2), x - .9f + 4 * i, y - 2, mix(i % 2 == 0 ? look.accent : look.far, look.near, .3f));
    }

    private void crane(float x, int number) {
        int steel = depth(.88f);
        rect(x - 4, 56, x - 3.2f, 91, steel);
        rect(x + 3.2f, 56, x + 4, 91, steel);
        rect(x - 7, 55, x + 15, 56.4f, steel);
        rect(x - 4, 70, x + 4, 70.8f, steel);
        quad(x - 4, 55, x - 3, 55, x + .4f, 47, x - .4f, 47, steel);
        quad(x + 3, 55, x + 4, 55, x + .4f, 47, x - .4f, 47, steel);
        path.reset();
        path.moveTo((x - 7) * u, 55 * u);
        path.lineTo(x * u, 47.3f * u);
        path.lineTo((x + 15) * u, 55 * u);
        stroke(.25f, steel);
        float trolley = x + 4 + 7 * wave(.25f, number), rope = 66 + 5 * wave(.33f, number + 1);
        rect(trolley - .08f, 56, trolley + .08f, rope, steel);
        rect(trolley - 2.4f, rope, trolley + 2.4f, rope + 2.2f, mix(look.accent, look.near, .2f));
        circle(x, 47, .5f, (time * .6f + number * .3f) % 1 < .5f ? look.light : steel);
    }

    private void mangrove(float x, float y, float scale) {
        int colour = depth(.6f);
        for (int i = -3; i <= 3; i++) {
            path.reset();
            path.moveTo((x + i * .5f * scale) * u, (y - 6 * scale) * u);
            path.quadTo((x + i * 1.7f * scale) * u, (y - 4 * scale) * u, (x + i * 1.9f * scale) * u, (y + 1) * u);
            stroke(.5f * scale, colour);
        }
        for (int i = 0; i < 6; i++) circle(x + (i - 2.5f) * 2.3f * scale, y - (7.5f + 2.2f * sin(i * 1.3f) + .15f * wave(.7f, i)) * scale, 2.7f * scale, colour);
    }

    /** A wader that dips its head every few seconds. */
    private void heron(float x, float y, float scale, int number) {
        float dip = Math.max(0, wave(.45f, number) - .75f) * 4;
        int colour = mix(look.accent, 0xffffffff, .35f);
        rect(x - .5f * scale, y, x - .3f * scale, y + 6 * scale, colour);
        rect(x + .4f * scale, y, x + .6f * scale, y + 6 * scale, colour);
        box.set((x - 2.4f * scale) * u, (y - 2 * scale) * u, (x + 1.8f * scale) * u, (y + .7f * scale) * u);
        paint.setColor(colour);
        canvas.drawOval(box, paint);
        float headX = x + (2.6f + 1.2f * dip) * scale, headY = y - (6.4f - 9 * dip) * scale;
        path.reset();
        path.moveTo((x + 1.2f * scale) * u, (y - .8f * scale) * u);
        path.cubicTo((x + 3.6f * scale) * u, (y - 2.2f * scale) * u, (x + scale) * u, (y - 4.5f * scale) * u, headX * u, headY * u);
        stroke(.55f * scale, colour);
        circle(headX, headY, .6f * scale, colour);
        quad(headX, headY - .3f * scale, headX + 2 * scale, headY + (.4f + dip) * scale, headX + 2 * scale, headY + (.4f + dip) * scale, headX, headY + .3f * scale, look.near);
    }

    private void cat(float x, float y) {
        float step = .25f * wave(5, 0);
        int colour = 0xff000000 | mix(look.near, 0xff000000, .55f);
        box.set((x - 1.7f) * u, (y - 2.1f) * u, (x + 1.5f) * u, (y - .7f) * u);
        paint.setColor(colour);
        canvas.drawOval(box, paint);
        for (int i = 0; i < 4; i++) {
            float leg = x - 1.2f + .75f * i, move = i % 2 == 0 ? step : -step;
            quad(leg - .15f, y - 1.2f, leg + .15f, y - 1.2f, leg + .15f + move, y + .1f, leg - .15f + move, y + .1f, colour);
        }
        circle(x + 1.8f, y - 2.4f, .7f, colour);
        quad(x + 1.2f, y - 2.7f, x + 1.35f, y - 3.6f, x + 1.35f, y - 3.6f, x + 1.8f, y - 2.9f, colour);
        quad(x + 1.8f, y - 2.9f, x + 2.25f, y - 3.6f, x + 2.25f, y - 3.6f, x + 2.4f, y - 2.6f, colour);
        path.reset();
        path.moveTo((x - 1.5f) * u, (y - 1.5f) * u);
        path.quadTo((x - 2.8f) * u, (y - 1.6f) * u, (x - 2.7f + .5f * wave(1.6f, 1)) * u, (y - 3.8f) * u);
        stroke(.35f, colour);
    }

    private void birds(float y) {
        float lead = wrap(time * 1.8f + seed % 60, 40);
        for (int i = 0; i < 5; i++) {
            float x = lead - 3 * i, top = y + 1.4f * (i % 3) + .8f * wave(.4f, i), flap = .9f * wave(4.2f, i);
            path.reset();
            path.moveTo((x - 1.5f) * u, (top - flap) * u);
            path.quadTo((x - .5f) * u, (top - .6f) * u, x * u, top * u);
            path.quadTo((x + .5f) * u, (top - .6f) * u, (x + 1.5f) * u, (top - flap) * u);
            stroke(.32f, look.near);
        }
    }

    private void clouds(float y, float speed) {
        int colour = fade(mix(look.low, 0xffffffff, .3f), .5f);
        for (int i = 0; i < 4 + across / 40; i++) {
            float x = wrap(time * speed * (.5f + hash(i)) + 47 * i + seed % 31, 14), base = y - 12 + 7 * (i % 4), size = 1.4f + 1.4f * hash(i + 3);
            path.reset();
            path.addRoundRect((x - 5 * size) * u, (base - size) * u, (x + 5 * size) * u, base * u, size * u / 2, size * u / 2, Path.Direction.CW);
            path.addRoundRect((x - 2.6f * size) * u, (base - 1.9f * size) * u, (x + 1.6f * size) * u, (base - .5f * size) * u, size * u * .7f, size * u * .7f, Path.Direction.CW);
            shape(colour);
        }
    }

    private void stars() {
        if (luminance(look.top) > 90) return;
        for (Spot star : stars) circle(star.x, star.y, star.size, fade(0xffffffff, .35f + .3f * wave(1.4f, star.phase * TAU)));
    }

    /** Sun or moon with two flat rings of light. */
    private void disc(float x, float y, float r) {
        circle(x, y, r * (1.9f + .06f * wave(.6f, 0)), fade(look.light, .12f));
        circle(x, y, r * (1.42f + .04f * wave(.6f, 1)), fade(look.light, .2f));
        circle(x, y, r, look.light);
    }

    private void water(float from, float to) {
        int colour = mix(look.top, look.near, .35f);
        rect(0, from, across, to, colour);
        for (int i = 0; i < (to - from) / 2; i++) {
            float y = from + 1 + 2 * i, x = wrap((i % 2 == 0 ? 1 : -1) * time * (.5f + .1f * i) + 90 * hash(i + 2), 12);
            round(x - 3 - .3f * i, y, x + 3 + .3f * i, y + .3f + .02f * i, .15f, fade(mix(look.low, 0xffffffff, .3f), .4f));
        }
    }

    /** Light of the sun or moon on the water. */
    private void glitter(float x, float from, float to, float half) {
        for (float y = from; y < to; y += 1.5f) {
            float wide = half * (1 - .55f * (y - from) / (to - from)) * (.75f + .25f * wave(1.5f, y * 1.7f)), shift = .8f * wave(.8f, y);
            round(x - wide + shift, y, x + wide + shift, y + .6f, .3f, fade(look.light, .75f));
        }
    }

    private void fog(float y, int number) {
        for (int i = 0; i < 3; i++) {
            float x = wrap(time * (.6f + .2f * i) + 40 * i + 20 * number, 24);
            round(x - 18, y + 2 * i, x + 18, y + 1.2f + 2 * i, .6f, fade(look.low, .22f));
        }
    }

    private void rain() {
        paint.setColor(fade(mix(look.light, 0xffffffff, .5f), .3f));
        paint.setStrokeWidth(.14f * u);
        for (int i = 0; i < 70 + across / 2; i++) {
            float y = floorMod(time * (62 + 30 * hash(i)) + 110 * hash(i + 200), 110) - 5, x = floorMod((across + 20) * hash(i + 400) - y * .16f, across + 10) - 5;
            canvas.drawLine(x * u, y * u, (x - .6f) * u, (y + 3.6f) * u, paint);
        }
    }

    // ---- Layers that do not change, except for a few windows ----

    /** @param lit share of the windows with light */
    private void town(float ground, float low, float high, float narrow, float wide, int colour, float lit) {
        Path shape = new Path(), windows = new Path(), blinking = new Path();
        for (float x = -4; x < across + 4; ) {
            float w = narrow + random.nextFloat() * (wide - narrow), top = ground - low - random.nextFloat() * (high - low);
            shape.addRect(x * u, top * u, (x + w + .1f) * u, (ground + 8) * u, Path.Direction.CW);
            if (high > 12 && random.nextFloat() < .35f) shape.addRect((x + w * .25f) * u, (top - 2) * u, (x + w * .75f) * u, (top + .1f) * u, Path.Direction.CW);
            if (high > 12 && random.nextFloat() < .3f) shape.addRect((x + w * .48f) * u, (top - 6) * u, (x + w * .53f) * u, (top + .1f) * u, Path.Direction.CW);
            float step = high > 12 ? 1.7f : .9f, pane = step * .45f;
            for (float wy = top + step * .7f; wy < ground + 2; wy += step * 1.15f) {
                for (float wx = x + step * .5f; wx < x + w - pane; wx += step) {
                    float chance = random.nextFloat();
                    if (chance > lit) continue;
                    (chance < lit * .12f ? blinking : windows).addRect(wx * u, wy * u, (wx + pane) * u, (wy + pane * 1.3f) * u, Path.Direction.CW);
                }
            }
            x += w;
        }
        layers.add(new Layer(shape, windows, blinking, colour));
    }

    private void terraces(float ground, float size, int colour) {
        Path shape = new Path(), windows = new Path(), blinking = new Path();
        for (float x = -size * random.nextFloat(); x < across + size; x += size) {
            float eaves = ground - size * .55f, ridge = eaves - size * .4f;
            shape.addRect(x * u, eaves * u, (x + size + .1f) * u, 101 * u, Path.Direction.CW);
            shape.moveTo((x - .2f) * u, eaves * u);
            shape.lineTo((x + size * .28f) * u, ridge * u);
            shape.lineTo((x + size * .72f) * u, ridge * u);
            shape.lineTo((x + size + .2f) * u, eaves * u);
            shape.close();
            shape.addRect((x + size * .74f) * u, (ridge - size * .16f) * u, (x + size * .9f) * u, eaves * u, Path.Direction.CW);
            for (int pot = 0; pot < 2; pot++) {
                shape.addRect((x + size * (.755f + .08f * pot)) * u, (ridge - size * .25f) * u, (x + size * (.8f + .08f * pot)) * u, ridge * u, Path.Direction.CW);
            }
            for (int i = 0; i < 6; i++) {
                float wx = x + size * (.14f + .29f * (i % 3)), wy = eaves + size * (.14f + .42f * (i / 3));
                float chance = random.nextFloat();
                if (chance > .62f) continue;
                Path pane = chance < .1f ? blinking : windows;
                pane.addRect(wx * u, wy * u, (wx + size * .06f) * u, (wy + size * .19f) * u, Path.Direction.CW);
                pane.addRect((wx + size * .08f) * u, wy * u, (wx + size * .14f) * u, (wy + size * .19f) * u, Path.Direction.CW);
            }
        }
        layers.add(new Layer(shape, windows, blinking, colour));
    }

    private Path ridge(float y, float swing, float pace) {
        Path shape = new Path();
        float phase = random.nextFloat() * 20;
        shape.moveTo(-6 * u, 101 * u);
        for (float x = -6; x < across + 8; x += 1.5f) {
            shape.lineTo(x * u, (y + swing * (.6f * sin(x * .13f * pace + phase) + .4f * sin(x * .31f * pace + phase * 2))) * u);
        }
        shape.lineTo(width + 8 * u, 101 * u);
        shape.close();
        return shape;
    }

    /** @param sway how far the layer drifts sideways; closer ones drift further, which gives depth */
    private void layer(int index, float sway) {
        Layer layer = layers.get(index);
        canvas.save();
        canvas.translate(sway * wave(.11f, 0) * u, 0);
        paint.setColor(layer.colour);
        canvas.drawPath(layer.shape, paint);
        if (layer.windows != null) {
            paint.setColor(mix(look.light, layer.colour, .18f));
            canvas.drawPath(layer.windows, paint);
            if (time % 9 < 5.5f) canvas.drawPath(layer.blinking, paint);
        }
        canvas.restore();
    }

    // ---- Shapes ----

    private void rect(float left, float top, float right, float bottom, int colour) {
        paint.setColor(colour);
        canvas.drawRect(left * u, top * u, right * u, bottom * u, paint);
    }

    private void round(float left, float top, float right, float bottom, float corner, int colour) {
        paint.setColor(colour);
        canvas.drawRoundRect(left * u, top * u, right * u, bottom * u, corner * u, corner * u, paint);
    }

    private void circle(float x, float y, float r, int colour) {
        paint.setColor(colour);
        canvas.drawCircle(x * u, y * u, r * u, paint);
    }

    private void ring(float x, float y, float r, int colour) {
        box.set((x - r) * u, (y - r * .3f) * u, (x + r) * u, (y + r * .3f) * u);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(.2f * u);
        paint.setColor(colour);
        canvas.drawOval(box, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void quad(float x1, float y1, float x2, float y2, float x3, float y3, float x4, float y4, int colour) {
        path.reset();
        path.moveTo(x1 * u, y1 * u);
        path.lineTo(x2 * u, y2 * u);
        path.lineTo(x3 * u, y3 * u);
        path.lineTo(x4 * u, y4 * u);
        shape(colour);
    }

    private void shape(int colour) {
        path.close();
        paint.setColor(colour);
        canvas.drawPath(path, paint);
    }

    private void stroke(float thick, int colour) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(thick * u);
        paint.setColor(colour);
        canvas.drawPath(path, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    // ---- Numbers ----

    private Spot spot(float top, float bottom, float small, float large) {
        return new Spot(random.nextFloat() * across, top + random.nextFloat() * (bottom - top),
                small + random.nextFloat() * (large - small), random.nextFloat());
    }

    private float wave(float pace, float phase) { return sin(time * pace + phase); }

    /** Moves from edge to edge and starts over once it is out of sight. */
    private float wrap(float x, float margin) { return floorMod(x, across + 2 * margin) - margin; }

    private float wrapped(float x) { return floorMod(x, across); }

    private int depth(float amount) { return mix(look.far, look.near, amount); }

    private static float sin(float value) { return (float) Math.sin(value); }

    static float floorMod(float value, float length) { return value - length * (float) Math.floor(value / length); }

    /** @return always the same number from 0 to 1 for a whole number */
    static float hash(int value) {
        int mixed = value * 0x9e3779b1;
        mixed = (mixed ^ mixed >>> 15) * 0x85ebca6b;
        return ((mixed ^ mixed >>> 13) & 0xffff) / 65536f;
    }

    static int mix(int from, int to, float amount) {
        int result = 0xff;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int a = from >> shift & 255, b = to >> shift & 255;
            result = result << 8 | Math.round(a + (b - a) * amount);
        }
        return result;
    }

    static int fade(int colour, float opacity) {
        return Math.round(255 * Math.max(0, Math.min(1, opacity))) << 24 | colour & 0xffffff;
    }

    private static float luminance(int colour) {
        return .21f * (colour >> 16 & 255) + .72f * (colour >> 8 & 255) + .07f * (colour & 255);
    }
}
