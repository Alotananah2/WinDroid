package com.winlator.windroid;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/** WinDroid's own wallpaper: layered dunes under a low sun, drawn at any size. */
public final class Wallpaper {
    public static final String ID = "wallpaper-windroid";
    private static final int[][] DUNES = {
        {0xff6a3b8f, 0xff3a2368}, {0xff44318a, 0xff231a55}, {0xff2a2a78, 0xff141640}, {0xff171c52, 0xff0a0d28}
    };

    private Wallpaper() {}

    public static void draw(Canvas canvas, int width, int height) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        paint.setShader(new LinearGradient(0, 0, 0, height * 0.75f,
            new int[]{0xff0b1033, 0xff3b2673, 0xffc2557f, 0xffffa766}, new float[]{0f, 0.42f, 0.78f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height, paint);

        float sunX = width * 0.66f, sunY = height * 0.50f, radius = height * 0.13f;
        paint.setShader(new RadialGradient(sunX, sunY, radius * 4f, 0x88ffd9a0, 0x00ffd9a0, Shader.TileMode.CLAMP));
        canvas.drawCircle(sunX, sunY, radius * 4f, paint);
        paint.setShader(new LinearGradient(0, sunY - radius, 0, sunY + radius, 0xfffff1cf, 0xffffb37a, Shader.TileMode.CLAMP));
        canvas.drawCircle(sunX, sunY, radius, paint);

        for (int i = 0; i < DUNES.length; i++) {
            float top = height * (0.56f + i * 0.10f);
            float swell = height * (0.09f - i * 0.012f);
            float shift = width * (i % 2 == 0 ? 0.12f : -0.10f);
            Path dune = new Path();
            dune.moveTo(0, top + swell * 0.4f);
            dune.cubicTo(width * 0.22f + shift, top - swell, width * 0.40f + shift, top + swell * 1.3f, width * 0.62f, top);
            dune.cubicTo(width * 0.78f, top - swell * 0.9f, width * 0.90f, top + swell * 0.5f, width, top - swell * 0.3f);
            dune.lineTo(width, height);
            dune.lineTo(0, height);
            dune.close();
            paint.setShader(new LinearGradient(0, top - swell, 0, top + height * 0.30f, DUNES[i][0], DUNES[i][1], Shader.TileMode.CLAMP));
            canvas.drawPath(dune, paint);
        }
    }
}
