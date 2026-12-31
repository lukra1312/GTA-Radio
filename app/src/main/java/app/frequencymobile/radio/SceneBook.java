package app.frequencymobile.radio;

import app.frequencymobile.radio.SceneArt.Look;
import app.frequencymobile.radio.SceneArt.Place;

/** The two invented scenes that take turns behind each game. They borrow its mood, not its places or pictures. */
final class SceneBook {
    /** How long a scene stays before the other one fades in. */
    static final float TURN_SECONDS = 24, FADE_SECONDS = 1.4f;

    private SceneBook() {}

    static Look[] of(CarDialTheme theme) {
        return switch (theme) {
            case GTA1 -> new Look[]{
                    new Look(Place.STREETS, 0xff2b6f8a, 0xff6f8f4a, 0xffffd36b, 0xffa8553a, 0xff2a1a2e, 0xffe8452c, false),
                    new Look(Place.DRIVE, 0xff3a1445, 0xfff0713a, 0xffffc94d, 0xff8a2f4a, 0xff1e0f28, 0xffffa21f, false)};
            case LONDON -> new Look[]{
                    new Look(Place.ROOFTOPS, 0xff16264d, 0xff6f86a8, 0xffffe2a0, 0xff4a6390, 0xff131c36, 0xffd6303f, false),
                    new Look(Place.HARBOUR, 0xff27406b, 0xffc7a88f, 0xfffff0c2, 0xff5d7396, 0xff14203a, 0xffd6303f, true)};
            case GTA2 -> new Look[]{
                    new Look(Place.FACTORY, 0xff0c3a3a, 0xffb4a04c, 0xfff6e27a, 0xff3c7a6c, 0xff0a1c20, 0xffd0383f, false),
                    new Look(Place.STREETS, 0xff14505a, 0xff2f7d6e, 0xffc8ff9a, 0xff5b4a78, 0xff0b1720, 0xffd0383f, false)};
            case GTA3 -> new Look[]{
                    new Look(Place.HARBOUR, 0xff1a2750, 0xff7488b8, 0xffe9edff, 0xff4b5f9c, 0xff0d1530, 0xffe28a3a, true),
                    new Look(Place.SKYLINE, 0xff141d45, 0xff5f77bd, 0xffffdf9c, 0xff42549a, 0xff0b1230, 0xffe28a3a, false)};
            case VICE_CITY -> new Look[]{
                    new Look(Place.COAST, 0xff3b1a7a, 0xffff6fa8, 0xffffe08a, 0xffb04aa8, 0xff241048, 0xff2ed3e0, false),
                    new Look(Place.DRIVE, 0xff1f0f55, 0xffe2489a, 0xff7ef0f5, 0xff7a2f9c, 0xff170a38, 0xffff5cb4, false)};
            case SAN_ANDREAS -> new Look[]{
                    new Look(Place.HILLS, 0xffd9782f, 0xffffd487, 0xfffff1c4, 0xffcf8a45, 0xff33260f, 0xff3f8a4a, false),
                    new Look(Place.DRIVE, 0xff8a3a1e, 0xfff6b04a, 0xffffe9a8, 0xffa8602c, 0xff2c1a0e, 0xff6fae4a, false)};
            case LIBERTY_STORIES -> new Look[]{
                    new Look(Place.SKYLINE, 0xff123a44, 0xffd9785a, 0xffffe0a6, 0xff2f7480, 0xff08212a, 0xffd83a28, false),
                    new Look(Place.ROOFTOPS, 0xff0d2f3a, 0xff4f97a0, 0xffffd58a, 0xff2f6b78, 0xff071c24, 0xffd83a28, true)};
            case VICE_STORIES -> new Look[]{
                    new Look(Place.LAGOON, 0xff4a2fa0, 0xffff9f7a, 0xffffe6b0, 0xff8a62c8, 0xff1c1250, 0xffff8a5c, false),
                    new Look(Place.COAST, 0xff5a4fc8, 0xffffb09a, 0xfffff0cf, 0xff9a78d8, 0xff221860, 0xffff8a5c, false)};
            case GTA4 -> new Look[]{
                    new Look(Place.SKYLINE, 0xff39444c, 0xffb7a68a, 0xfff7e6bd, 0xff74808a, 0xff171c21, 0xffc98a3e, false),
                    new Look(Place.HARBOUR, 0xff333d45, 0xff8b9299, 0xffefe2c2, 0xff68747d, 0xff14191d, 0xffb8783a, true)};
            case CHINATOWN -> new Look[]{
                    new Look(Place.MARKET, 0xff0c2f2a, 0xffb8452a, 0xffffd66b, 0xff2c6b52, 0xff0a1a18, 0xffe5401f, false),
                    new Look(Place.STREETS, 0xff1f6a58, 0xffc46a2a, 0xffffdc7a, 0xff3a7a5a, 0xff14181c, 0xffe5401f, false)};
            case GTA5 -> new Look[]{
                    new Look(Place.HILLS, 0xff2f7fb0, 0xfff7cf8f, 0xfffff4d0, 0xff6fa0a0, 0xff12302e, 0xffe8703a, false),
                    new Look(Place.COAST, 0xff1f6f9c, 0xffffc27a, 0xfffff0b8, 0xff4f98a0, 0xff0f2a33, 0xff74c365, false)};
            case GTA6 -> new Look[]{
                    new Look(Place.LAGOON, 0xff5a2fb0, 0xffff7fa8, 0xffffdf9a, 0xffb05ac0, 0xff231050, 0xffff9f6a, false),
                    new Look(Place.SKYLINE, 0xff3a1f90, 0xffff8a8f, 0xffffe3a0, 0xff9a50c0, 0xff1c0e48, 0xffff5fb8, false)};
            case FAVOURITES -> new Look[]{
                    new Look(Place.DRIVE, 0xff2a1040, 0xffff7a68, 0xffffd98a, 0xff8a3560, 0xff1c0b26, 0xffff5d6c, false),
                    new Look(Place.MARKET, 0xff2a1040, 0xffc04a5a, 0xffffc66a, 0xff7a3560, 0xff1c0b26, 0xffff5d6c, false)};
        };
    }

    /** @return which scene is on show; the fraction tells how far the following one has faded in */
    static float turn(float seconds) {
        float turns = seconds / TURN_SECONDS;
        int whole = (int) turns;
        float left = (whole + 1 - turns) * TURN_SECONDS;
        return whole % 2 + Math.max(0, 1 - left / FADE_SECONDS) * .999f;
    }
}
