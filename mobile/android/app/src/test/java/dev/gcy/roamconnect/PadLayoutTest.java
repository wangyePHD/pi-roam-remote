package dev.gcy.roamconnect;

public final class PadLayoutTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        for (int w=240; w<=3200; w++) {
            int rail = PadLayout.rail(w);
            if (w<760) check(rail==0,"compact " + w);
            else check(rail>=272 && rail<=348 && w-rail>=488, "wide " + w);
        }
        check(PadLayout.wide(866) && PadLayout.wide(1385),"TB375FC rotation");
        check(PadLayout.scanSide(1385,866) && !PadLayout.scanSide(866,1385),"scanner rotation");
        check(!PadLayout.scanSide(512,350), "split screen");
        check(PadLayout.zoom(40)==80 && PadLayout.zoom(180)==150 && PadLayout.zoom(110)==110, "zoom");
        System.out.println("PadLayout: 2961 window widths, TB375FC, split screen and zoom passed");
    }
}
