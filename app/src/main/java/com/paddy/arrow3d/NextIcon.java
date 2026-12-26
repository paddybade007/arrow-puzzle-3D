package com.paddy.arrow3d;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** Draws a two-tone speed arrow centered at the current canvas origin. */
final class NextIcon {
    private NextIcon() {}
    private static final Paint INK = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path ARROW = new Path();
    static {
        Path p = ARROW;
        p.moveTo(451,238);
        p.lineTo(374,141);
        p.cubicTo(358,121,372,95,393,95);
        p.lineTo(454,95);
        p.quadTo(482,95,500,116);
        p.lineTo(641,283);
        p.cubicTo(662,306,662,338,641,361);
        p.lineTo(500,528);
        p.quadTo(481,549,454,549);
        p.lineTo(393,549);
        p.cubicTo(372,549,358,523,374,503);
        p.lineTo(451,406);
        p.lineTo(152,406);
        p.cubicTo(136,406,136,382,152,382);
        p.lineTo(301,382);
        p.cubicTo(317,382,317,358,301,358);
        p.lineTo(105,358);
        p.cubicTo(89,358,89,334,105,334);
        p.lineTo(207,334);
        p.cubicTo(223,334,223,310,207,310);
        p.lineTo(166,310);
        p.cubicTo(150,310,150,286,166,286);
        p.lineTo(317,286);
        p.cubicTo(333,286,333,262,317,262);
        p.lineTo(144,262);
        p.cubicTo(128,262,128,238,144,238);
        p.close();
    }

    static void draw(Canvas canvas, float width) {
        canvas.save();
        canvas.scale(width / 573f, width / 573f);
        canvas.translate(-370,-370);
        INK.setColor(0x30488198);
        canvas.drawOval(136,620,605,645,INK);
        INK.setColor(0xff149ee9);
        canvas.drawPath(ARROW,INK);
        canvas.drawRoundRect(84,382,122,406,12,12,INK);
        canvas.clipRect(80,90,660,322);
        INK.setColor(0xff12bdf4);
        canvas.drawPath(ARROW,INK);
        canvas.drawCircle(130,298,12,INK);
        canvas.restore();
    }
}
