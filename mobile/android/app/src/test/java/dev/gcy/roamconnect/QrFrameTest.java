package dev.gcy.roamconnect;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import java.util.Arrays;

public final class QrFrameTest {
    public static void main(String[] args) throws Exception {
        String relay = "https://radius.earendil.com/pi/link/demo/sample?q=one%20two";
        String raw = relay + "#roam-entry=/pi/example/server";
        int width = 1280, height = 720, size = 440;
        byte[] frame = new byte[width * height * 3 / 2];
        Arrays.fill(frame, (byte) 128);
        if (QrFrame.decode(frame, width, height) != null) throw new AssertionError("Empty frame");
        BitMatrix code = new QRCodeWriter().encode(raw, BarcodeFormat.QR_CODE, size, size);
        for (int angle = 0; angle < 360; angle += 90) {
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    int offset = (y + (height - size) / 2) * width + x + (width - size) / 2;
                    frame[offset] = (byte) (code.get(x, y) ? 16 : 235);
                }
            }
            String result = QrFrame.decode(frame, width, height);
            if (!raw.equals(result)) throw new AssertionError("Rotation " + angle);
            PiLink parsed = PiLink.parse(result);
            if (!relay.equals(parsed.url) || !"https://radius.earendil.com/pi/example/server".equals(parsed.entry)) {
                throw new AssertionError("Navigation or saved address changed");
            }
            code.rotate90();
        }
        String quick = "pi-remote:open:Mac%20Studio\nhttps://lab.example.test/start?grant=" + "a".repeat(800);
        QrFrame sequence = new QrFrame();
        if (sequence.accept("pi-remote:part:older:0:5:old") != null) throw new AssertionError("early");
        String completed = null;
        for (int i : new int[]{3, 3, 1, 0, 4, 2}) {
            String payload = "pi-remote:part:test:" + i + ":5:" + quick.substring(i*180, Math.min(quick.length(),(i+1)*180));
            BitMatrix qr = new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 290, 290);
            Arrays.fill(frame, (byte) 220);
            for (int y = 0; y < 290; y++) for (int x = 0; x < 290; x++) {
                frame[(y+215)*width + x+495] = (byte)(qr.get(x,y) ? 27 : 220);
            }
            String decoded = QrFrame.decode(frame,width,height);
            if (!payload.equals(decoded)) throw new AssertionError("part " + i);
            completed = sequence.accept(decoded);
            if (i != 2 && completed != null) throw new AssertionError("incomplete");
        }
        if (!quick.equals(completed) || !raw.equals(sequence.accept(raw))) throw new AssertionError("reassembly");
        int[] photo = new int[1080 * 1920];
        Arrays.fill(photo, 0xff233449);
        if (QrFrame.photo(photo, 1080, 1920) != null) throw new AssertionError("Empty photo");
        BitMatrix still = new QRCodeWriter().encode(quick, BarcodeFormat.QR_CODE, 680, 680);
        for (int y = 0; y < 680; y++) for (int x = 0; x < 680; x++) {
            photo[(y+70)*1080+x+160] = still.get(x,y) ? 0xff000000 : 0xffffffff;
        }
        if (!quick.equals(QrFrame.photo(photo, 1080, 1920))) throw new AssertionError("Photo outside center crop");
        System.out.println("Camera rotations, animated frames, blank photo and off-center static QR passed");
    }
}
