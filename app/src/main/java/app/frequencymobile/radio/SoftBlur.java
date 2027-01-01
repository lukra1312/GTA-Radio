package app.frequencymobile.radio;

final class SoftBlur {
    private SoftBlur() {}

    /** Two box blurs in each direction, which come close to a soft lens. The result is opaque. */
    static void blur(int[] pixels, int width, int height, int radius) {
        int[] line = new int[Math.max(width, height)];
        for (int pass = 0; pass < 2; pass++) {
            for (int y = 0; y < height; y++) blurLine(pixels, y * width, 1, width, radius, line);
            for (int x = 0; x < width; x++) blurLine(pixels, x, width, height, radius, line);
        }
    }

    private static void blurLine(int[] pixels, int start, int step, int length, int radius, int[] line) {
        int red = 0, green = 0, blue = 0, count = radius * 2 + 1;
        for (int i = 0; i < length; i++) line[i] = pixels[start + i * step];
        for (int i = -radius; i <= radius; i++) {
            int colour = line[Math.max(0, Math.min(length - 1, i))];
            red += colour >> 16 & 255;
            green += colour >> 8 & 255;
            blue += colour & 255;
        }
        for (int i = 0; i < length; i++) {
            pixels[start + i * step] = 0xff000000 | red / count << 16 | green / count << 8 | blue / count;
            int in = line[Math.min(length - 1, i + radius + 1)], out = line[Math.max(0, i - radius)];
            red += (in >> 16 & 255) - (out >> 16 & 255);
            green += (in >> 8 & 255) - (out >> 8 & 255);
            blue += (in & 255) - (out & 255);
        }
    }
}
