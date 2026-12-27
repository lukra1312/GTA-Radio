package app.frequencymobile.radio;

import java.util.Arrays;

/**
 * Blurred backdrop made from a game's colours and its logo. Works on plain pixel arrays at a low
 * resolution: the result is soft, so it can be stretched to any size.
 */
final class GameBackdrop {
    enum Style {
        /** The logo stays recognisable. For the phone. */
        LOGO(.022f, 1.12f, .62f, .42f),
        /** The logo dissolves into colour. For covers and tiles, which are small. */
        MIST(.07f, 1.45f, .8f, .5f);

        final float blur, logoWidth, opacity, centre;

        Style(float blur, float logoWidth, float opacity, float centre) {
            this.blur = blur;
            this.logoWidth = logoWidth;
            this.opacity = opacity;
            this.centre = centre;
        }
    }

    private GameBackdrop() {}

    /**
     * @param colours two highlights and a dark base
     * @param logo ARGB pixels of the logo, already placed on a canvas of this size, or null
     * @return opaque ARGB pixels
     */
    static int[] paint(int[] colours, int[] logo, int width, int height, Style style) {
        float aspect = (float) width / height;
        float[][] image = new float[3][width * height];
        for (int c = 0; c < 3; c++) Arrays.fill(image[c], channel(colours[2], c));
        blob(image, colours[0], .12f, .12f, .62f, .95f, width, height, aspect);
        blob(image, colours[1], .95f, .62f, .62f, .9f, width, height, aspect);
        blob(image, colours[0], .25f, .98f, .5f, .55f, width, height, aspect);
        blob(image, colours[1], .75f, .02f, .4f, .5f, width, height, aspect);
        if (logo != null) addLogo(image, colours, logo, width, height, style);
        return finish(image, width, height);
    }

    private static void blob(float[][] image, int colour, float x, float y, float radius, float opacity,
                             int width, int height, float aspect) {
        float stretchX = Math.max(aspect, 1), stretchY = Math.max(1 / aspect, 1);
        for (int row = 0, i = 0; row < height; row++) {
            float dy = ((float) row / height - y) * stretchY;
            for (int column = 0; column < width; column++, i++) {
                float dx = ((float) column / width - x) * stretchX;
                float amount = (float) Math.exp(-(dx * dx + dy * dy) / (radius * radius)) * opacity;
                for (int c = 0; c < 3; c++) image[c][i] += (channel(colour, c) - image[c][i]) * amount;
            }
        }
    }

    /** Tints the logo with the game's colours, so that it cannot be mistaken for the station's. */
    private static void addLogo(float[][] image, int[] colours, int[] logo, int width, int height, Style style) {
        int top = height, bottom = 0;
        for (int i = 0; i < logo.length; i++) {
            if (logo[i] >>> 24 < 16) continue;
            top = Math.min(top, i / width);
            bottom = Math.max(bottom, i / width);
        }
        float[][] layer = new float[4][logo.length];
        for (int i = 0; i < logo.length; i++) {
            float alpha = (logo[i] >>> 24) / 255f;
            if (alpha == 0) continue;
            float light = luminance(channel(logo[i], 0), channel(logo[i], 1), channel(logo[i], 2)) / 255;
            float down = Math.max(0, Math.min(1, (i / width - top) / (float) Math.max(1, bottom - top)));
            for (int c = 0; c < 3; c++) {
                float ink = (channel(colours[0], c) * (1 - down) + channel(colours[1], c) * down) * .75f + 64;
                layer[c][i] = (channel(logo[i], c) * .25f + ink * light * .75f) * alpha;
            }
            layer[3][i] = alpha;
        }
        float sigma = Math.min(width, height) * style.blur;
        for (float[] plane : layer) blur(plane, width, height, sigma);
        for (int i = 0; i < logo.length; i++) {
            for (int c = 0; c < 3; c++) {
                image[c][i] = image[c][i] * (1 - layer[3][i] * style.opacity) + layer[c][i] * style.opacity;
            }
        }
    }

    private static int[] finish(float[][] image, int width, int height) {
        int[] pixels = new int[width * height];
        for (int row = 0, i = 0; row < height; row++) {
            float y = (float) row / height;
            float fade = height > width ? Math.max(.5f, Math.min(1, 1.25f - .62f * Math.max(0, (y - .55f) / .45f))) : 1;
            for (int column = 0; column < width; column++, i++) {
                float dx = ((float) column / width - .5f) / .62f, dy = (y - .46f) / .6f;
                float shade = Math.max(.42f, .8f - .18f * (dx * dx + dy * dy)) * fade * 1.12f;
                float grey = luminance(image[0][i], image[1][i], image[2][i]);
                int pixel = 0xff;
                for (int c = 0; c < 3; c++) {
                    float vivid = Math.max(0, Math.min(255, grey + (image[c][i] - grey) * 1.3f));
                    pixel = pixel << 8 | Math.max(0, Math.min(255, Math.round(vivid * shade)));
                }
                pixels[i] = pixel;
            }
        }
        return pixels;
    }

    /** Three box blurs come close to a Gaussian one. */
    static void blur(float[] plane, int width, int height, float sigma) {
        int radius = Math.round((float) Math.sqrt(4 * sigma * sigma + 1) / 2 - .5f);
        if (radius < 1) return;
        float[] buffer = new float[Math.max(width, height)];
        for (int pass = 0; pass < 3; pass++) {
            for (int row = 0; row < height; row++) boxLine(plane, buffer, row * width, 1, width, radius);
            for (int column = 0; column < width; column++) boxLine(plane, buffer, column, width, height, radius);
        }
    }

    private static void boxLine(float[] plane, float[] buffer, int start, int stride, int length, int radius) {
        float sum = 0;
        for (int i = -radius; i <= radius; i++) sum += plane[start + clamp(i, length) * stride];
        for (int i = 0; i < length; i++) {
            buffer[i] = sum / (2 * radius + 1);
            sum += plane[start + clamp(i + radius + 1, length) * stride] - plane[start + clamp(i - radius, length) * stride];
        }
        for (int i = 0; i < length; i++) plane[start + i * stride] = buffer[i];
    }

    private static int clamp(int index, int length) { return Math.max(0, Math.min(length - 1, index)); }

    private static float channel(int colour, int index) { return colour >> 16 - 8 * index & 255; }

    private static float luminance(float red, float green, float blue) {
        return .21f * red + .72f * green + .07f * blue;
    }
}
