package dev.gcy.roamconnect;

/** Window width in dp, never screen diagonal, orientation or a manufacturer model name. */
final class PadLayout {
    static final int DUAL = 760;
    static boolean wide(int width) { return width >= DUAL; }
    static int rail(int width) { return wide(width) ? Math.min(348, Math.max(272, width / 4)) : 0; }
    static int zoom(int value) { return Math.max(80, Math.min(150, value)); }
    static boolean scanSide(int width, int height) { return width >= 680 && width > height; }
    private PadLayout() {}
}
