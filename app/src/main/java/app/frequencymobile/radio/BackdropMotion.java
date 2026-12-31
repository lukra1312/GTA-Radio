package app.frequencymobile.radio;

/** Lets a blurred backdrop flow like slow liquid by bending the grid it is drawn on. */
final class BackdropMotion {
    static final int COLUMNS = 10, ROWS = 16;
    /** Part of the picture kept outside the screen, so that its edges never come into view. */
    private static final float MARGIN = .09f;
    private static final float ACROSS = .035f, DOWN = .024f;

    private BackdropMotion() {}

    static float[] grid() { return new float[(COLUMNS + 1) * (ROWS + 1) * 2]; }

    /** @param grid receives x and y of each point, row by row */
    static void bend(float[] grid, float seconds, float width, float height) {
        for (int row = 0, i = 0; row <= ROWS; row++) {
            float v = (float) row / ROWS;
            for (int column = 0; column <= COLUMNS; column++) {
                float u = (float) column / COLUMNS;
                double sway = Math.sin(v * 4.2 + seconds * .52) + .6 * Math.sin(u * 3.1 + v * 2 - seconds * .37);
                double swell = Math.sin(u * 4.6 + seconds * .44) + .6 * Math.cos(v * 3.4 - u * 1.7 + seconds * .31);
                grid[i++] = width * (-MARGIN + u * (1 + 2 * MARGIN) + ACROSS * (float) sway);
                grid[i++] = height * (-MARGIN + v * (1 + 2 * MARGIN) + DOWN * (float) swell);
            }
        }
    }
}
