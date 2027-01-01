package app.frequencymobile.radio;

import static org.junit.Assert.*;
import java.util.Arrays;
import org.junit.Test;

public final class BackdropPicturesTest {
    @Test public void keepsAPlainColour() {
        int[] pixels = new int[20 * 12];
        Arrays.fill(pixels, 0xff204060);
        BackdropPictures.blur(pixels, 20, 12, 3);
        for (int pixel : pixels) assertEquals(0xff204060, pixel);
    }

    @Test public void softensAnEdgeWithoutMovingIt() {
        int width = 40;
        int[] pixels = new int[width * 9];
        for (int i = 0; i < pixels.length; i++) pixels[i] = i % width < 20 ? 0xff000000 : 0xffffffff;
        BackdropPictures.blur(pixels, width, 9, 3);
        int row = 4 * width;
        assertEquals(0xff000000, pixels[row]);
        assertEquals(0xffffffff, pixels[row + width - 1]);
        for (int x = 1; x < width; x++) assertTrue((pixels[row + x] & 255) >= (pixels[row + x - 1] & 255));
        assertEquals(255, (pixels[row + 19] & 255) + (pixels[row + 20] & 255), 6);
    }

    @Test public void copesWithPicturesSmallerThanTheBlur() {
        int[] pixels = {0xff112233, 0x00112233};
        BackdropPictures.blur(pixels, 2, 1, 3);
        assertArrayEquals(new int[] {0xff112233, 0xff112233}, pixels);
    }
}
