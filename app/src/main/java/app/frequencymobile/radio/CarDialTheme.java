package app.frequencymobile.radio;

/** Colours and lettering of the dial for each game. Artwork comes from the bundled game and station assets. */
enum CarDialTheme {
    GTA1("gta1", Type.PIXEL, 0xffffb000, 0xffe2451c, 0xff4a1230),
    LONDON("london", Type.SERIF, 0xff2a5fc0, 0xffe0253c, 0xff0c1c40),
    GTA2("gta2", Type.PIXEL, 0xff1fa585, 0xffc22f38, 0xff06201f),
    GTA3("gta3", Type.CONDENSED, 0xff6a8ae0, 0xff33479a, 0xff0a1230),
    VICE_CITY("vc", Type.SCRIPT, 0xffff4fae, 0xff25cfe0, 0xff4a1378),
    SAN_ANDREAS("sa", Type.SERIF, 0xfff0a030, 0xff3f7a34, 0xff3a1f0c),
    LIBERTY_STORIES("lcs", Type.CONDENSED, 0xffd83a28, 0xff2f8a96, 0xff0a2329),
    VICE_STORIES("vcs", Type.SCRIPT, 0xffb27cff, 0xffff8a5c, 0xff2a1670),
    GTA4("iv", Type.THIN, 0xffb9a27c, 0xff6f8291, 0xff15191d),
    CHINATOWN("ctw", Type.CONDENSED, 0xffff6a21, 0xffc41c1c, 0xff0f4a30),
    GTA5("v", Type.CONDENSED, 0xff74c365, 0xff2f7fa0, 0xff12202a),
    GTA6("vi", Type.HEAVY, 0xffff5fb8, 0xffff9f4a, 0xff4a2bb0),
    /** Stations saved from any game. */
    FAVOURITES(DialSelection.FAVOURITES, Type.HEAVY, 0xffff5d6c, 0xffffb547, 0xff3a1030);

    enum Type { PIXEL, SERIF, CONDENSED, SCRIPT, THIN, HEAVY }

    final String gameId;
    final Type type;
    /** Two highlights and the dark base of the backdrop. */
    final int accent, second, base;

    CarDialTheme(String gameId, Type type, int accent, int second, int base) {
        this.gameId = gameId;
        this.type = type;
        this.accent = accent;
        this.second = second;
        this.base = base;
    }

    int[] colours() { return new int[]{accent, second, base}; }

    /** GTA V shows all stations on a ring, like the radio wheel in the game. */
    boolean wheel() { return this == GTA5; }

    static CarDialTheme of(String gameId) {
        for (CarDialTheme theme : values()) if (theme.gameId.equals(gameId)) return theme;
        return GTA4;
    }
}
