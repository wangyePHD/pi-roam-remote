package dev.gcy.roamconnect;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.LuminanceSource;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.ReaderException;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

import java.util.Collections;

final class QrFrame {
    // One scan session. A new code replaces any incomplete sequence.
    private String id;
    private String[] parts;
    private int received;

    String accept(String raw) {
        if (!raw.startsWith("pi-remote:part:")) return raw;
        String[] fields = raw.split(":", 6);
        if (fields.length != 6 || fields[2].isEmpty()) return null;
        int index, count;
        try {
            index = Integer.parseInt(fields[3]);
            count = Integer.parseInt(fields[4]);
        } catch (NumberFormatException invalid) { return null; }
        if (count < 2 || count > 64 || index < 0 || index >= count) return null;
        if (!fields[2].equals(id) || parts.length != count) {
            parts = new String[count];
            received = 0;
            id = fields[2];
        }
        if (parts[index] == null) {
            parts[index] = fields[5];
            received++;
        }
        if (received != count) return null;
        String code = String.join("", parts);
        return PiLink.quick(code) == null ? null : code;
    }

    String progress() {
        return parts == null ? "对准完整二维码，轻点画面对焦" : "已识别 " + received + " / " + parts.length + "，保持不动";
    }

    static String decode(byte[] nv21, int width, int height) {
        if (nv21 == null) return null;
        int side = Math.min(width, height);
        PlanarYUVLuminanceSource y = new PlanarYUVLuminanceSource(nv21, width, height,
                (width - side) / 2, (height - side) / 2, side, side, false);
        return read(y);
    }

    static String photo(int[] pixels, int width, int height) {
        return read(new RGBLuminanceSource(width, height, pixels));
    }

    private static String read(LuminanceSource y) {
        try {
            return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(y)),
                    Collections.singletonMap(DecodeHintType.TRY_HARDER, Boolean.TRUE)).getText();
        } catch (ReaderException e) {
            return null;
        }
    }
}
