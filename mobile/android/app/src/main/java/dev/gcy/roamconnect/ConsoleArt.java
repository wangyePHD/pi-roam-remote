package dev.gcy.roamconnect;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;

/** A small, resolution-independent illustration for the device console. */
final class ConsoleArt extends View {
    enum Kind { NETWORK, MONITOR, SCAN, LINK, GOOGLE }
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Kind kind;
    private final int tint;

    ConsoleArt(Context context, Kind kind, int tint) {
        super(context);
        this.kind = kind;
        this.tint = tint;
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override protected void onDraw(Canvas c) {
        float width = kind == Kind.NETWORK ? 272 : 32;
        float height = kind == Kind.NETWORK ? 164 : 32;
        float scale = Math.min(getWidth() / width, getHeight() / height);
        c.translate((getWidth() - scale * width) / 2, (getHeight() - scale * height) / 2);
        c.scale(scale, scale);
        p.setColor(tint);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2);
        switch (kind) {
            case MONITOR:
                c.drawRoundRect(3, 5, 29, 23, 4, 4, p);
                c.drawLine(16, 23, 16, 27, p);
                c.drawLine(10, 28, 22, 28, p);
                c.drawLine(7, 18, 25, 18, p);
                break;
            case NETWORK: network(c); break;
            case SCAN:
                for (int i=0;i<4;i++) {
                    c.drawLine(5, 11, 5, 5, p);
                    c.drawLine(5, 5, 11, 5, p);
                    c.rotate(90, 16, 16);
                }
                c.drawLine(4, 16, 28, 16, p);
                break;
            case LINK:
                c.rotate(-45, 16, 16);
                c.drawRoundRect(1, 10, 15, 22, 6, 6, p);
                c.drawRoundRect(17, 10, 31, 22, 6, 6, p);
                c.drawLine(11, 16, 21, 16, p);
                break;
            case GOOGLE:
                p.setStrokeWidth(5.5f);
                p.setStrokeCap(Paint.Cap.BUTT);
                p.setColor(0xff4285f4); c.drawArc(4, 4, 28, 28, -7, 57, false, p);
                p.setColor(0xff34a853); c.drawArc(4, 4, 28, 28, 49, 107, false, p);
                p.setColor(0xfffbbc05); c.drawArc(4, 4, 28, 28, 155, 51, false, p);
                p.setColor(0xffea4335); c.drawArc(4, 4, 28, 28, 205, 110, false, p);
                p.setColor(0xff4285f4); c.drawLine(16, 16, 30, 16, p);
                break;
        }
    }

    private void network(Canvas c) {
        p.setStrokeWidth(1);
        p.setColor(0x293ddec5);
        for (int r = 52; r <= 116; r += 32) c.drawOval(136-r, 82-r*.64f, 136+r, 82+r*.64f, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x6653e4c0);
        c.drawCircle(49, 33, 3, p);
        c.drawCircle(247, 104, 3, p);
        p.setColor(0xff77acff);
        c.drawCircle(222, 32, 3, p);
        c.drawCircle(27, 107, 3, p);
        p.setShader(new LinearGradient(70, 32, 206, 132, 0xff74f1d5, 0xff4082bc, Shader.TileMode.CLAMP));
        c.drawRoundRect(73, 33, 199, 115, 11, 11, p);
        c.drawRoundRect(128, 113, 144, 128, 2, 2, p);
        c.drawRoundRect(108, 126, 164, 131, 2, 2, p);
        p.setShader(new LinearGradient(78, 42, 170, 123, 0xff0a243b, 0xff123c50, Shader.TileMode.CLAMP));
        c.drawRoundRect(77, 37, 195, 106, 8, 8, p);
        p.setShader(null);
        p.setColor(0xff53e4c0);
        c.drawRoundRect(169, 79, 205, 137, 8, 8, p);
        p.setColor(0xff0c2036);
        c.drawRoundRect(172, 82, 202, 134, 5, 5, p);
        p.setColor(0xff53e4c0);
        c.drawRoundRect(182, 129, 192, 131, 1, 1, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3.2f);
        c.drawLine(105, 61, 115, 71, p);
        c.drawLine(115, 71, 105, 81, p);
        c.drawLine(124, 81, 146, 81, p);
        c.drawLine(180, 107, 185, 112, p);
        c.drawLine(185, 112, 195, 102, p);
    }
}
