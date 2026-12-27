package app.frequencymobile.radio;

/** Look of the car dial for each game. Artwork comes from the bundled game and station assets. */
enum CarDialTheme {
    GTA1("gta1", Layout.ROW, Pattern.PIXELS, Type.PIXEL, 0xffffc21a, 0xffe2451c, 0xff1a0f1f, 0xff2a1a2c, 0xffffe9b0),
    LONDON("london", Layout.DISCS, Pattern.TARGET, Type.SERIF, 0xffe0253c, 0xfff3ead6, 0xff0c1c40, 0xff13295a, 0xfff3ead6),
    GTA2("gta2", Layout.ROW, Pattern.SCANLINES, Type.PIXEL, 0xff7df0c4, 0xffc22f38, 0xff050b0c, 0xff0e1c1d, 0xffb9d8cd),
    GTA3("gta3", Layout.PANELS, Pattern.RAIN, Type.CONDENSED, 0xffafbdfa, 0xff40539c, 0xff050a18, 0xff131d38, 0xffc5cddb),
    VICE_CITY("vc", Layout.COVERS, Pattern.SUNSET, Type.SCRIPT, 0xffff62b4, 0xff36e0e8, 0xff260a37, 0xff35124a, 0xfff7cfe4),
    SAN_ANDREAS("sa", Layout.FAN, Pattern.DUST, Type.SERIF, 0xffe5ad45, 0xff70401a, 0xff1d1108, 0xff2c1c10, 0xffecd9ae),
    LIBERTY_STORIES("lcs", Layout.PANELS, Pattern.HALFTONE, Type.CONDENSED, 0xffe0452f, 0xff2b7b86, 0xff0a1719, 0xff13282b, 0xffd9d3bd),
    VICE_STORIES("vcs", Layout.COVERS, Pattern.GRID, Type.SCRIPT, 0xffc99bff, 0xffff9a6b, 0xff160c36, 0xff261a50, 0xffe5d2f4),
    GTA4("iv", Layout.STRIP, Pattern.NONE, Type.THIN, 0xfff2f2f2, 0xff8d9498, 0xff0c0e10, 0xff1a1d20, 0xffc9cdd0),
    CHINATOWN("ctw", Layout.FAN, Pattern.HALFTONE, Type.CONDENSED, 0xffff6a21, 0xff000000, 0xff0c2a1d, 0xff17442f, 0xfff1e2b8),
    GTA5("v", Layout.WHEEL, Pattern.NONE, Type.CONDENSED, 0xff9bdc9f, 0xffffffff, 0xff0b0d10, 0xff20262b, 0xffd2dad6),
    GTA6("vi", Layout.COVERS, Pattern.GLOW, Type.HEAVY, 0xffff7cc8, 0xffffb35c, 0xff1b0d33, 0xff33204f, 0xfff5d8e8),
    /** Stations saved from any game. */
    FAVOURITES(DialSelection.FAVOURITES, Layout.COVERS, Pattern.GLOW, Type.HEAVY, 0xffff5d6c, 0xffffb547, 0xff17100f, 0xff33211f, 0xfff6e3d2);

    /** Arrangement of the neighbouring stations around the current one. */
    enum Layout { ROW, DISCS, PANELS, COVERS, FAN, STRIP, WHEEL }
    enum Pattern { NONE, PIXELS, TARGET, SCANLINES, RAIN, SUNSET, DUST, HALFTONE, GRID, GLOW }
    enum Type { PIXEL, SERIF, CONDENSED, SCRIPT, THIN, HEAVY }

    final String gameId;
    final Layout layout;
    final Pattern pattern;
    final Type type;
    /** Highlight, secondary colour, page shade, plate behind light logos, plate behind dark logos. */
    final int accent, second, shade, plate, lightPlate;

    CarDialTheme(String gameId, Layout layout, Pattern pattern, Type type,
                 int accent, int second, int shade, int plate, int lightPlate) {
        this.gameId = gameId;
        this.layout = layout;
        this.pattern = pattern;
        this.type = type;
        this.accent = accent;
        this.second = second;
        this.shade = shade;
        this.plate = plate;
        this.lightPlate = lightPlate;
    }

    static CarDialTheme of(String gameId) {
        for (CarDialTheme theme : values()) if (theme.gameId.equals(gameId)) return theme;
        return GTA4;
    }
}
