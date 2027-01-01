package org.swiftlauncher.host;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;

final class Meter extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arc = new RectF();
    private final int accent, ink;
    private int speed = -1;
    private float sweep;
    private ValueAnimator animation;

    Meter(Context context, int accent, int ink) {
        super(context);
        this.accent = accent;
        this.ink = ink;
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
    }

    void set(int value, boolean smooth) {
        if (speed == value) return;
        speed = value;
        if (animation != null) animation.cancel();
        float target = Math.min(200, Math.max(0, value));
        if (smooth && speed >= 0) {
            animation = ValueAnimator.ofFloat(sweep, target);
            animation.setDuration(320);
            animation.addUpdateListener(a -> { sweep = (float) a.getAnimatedValue(); invalidate(); });
            animation.start();
        } else {
            sweep = target;
            invalidate();
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        float r = Math.min(getWidth() * .45f, getHeight() * .60f);
        float x = getWidth() / 2f, y = getHeight() * .65f;
        arc.set(x-r, y-r, x+r, y+r);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(.072f*r);
        paint.setColor(0xff198bff);
        canvas.drawArc(arc, 150, 240, false, paint);
        paint.setColor(0xffff414d);
        if (sweep > 0) canvas.drawArc(arc, 150, 1.2f*sweep, false, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setStrokeWidth(.012f*r);
        paint.setColor(ink);
        paint.setTextSize(.104f*r);
        for (int i=0; i<=200; i+=5) {
            double angle = Math.toRadians(150 + 1.2*i);
            float dx = r*(float)Math.cos(angle), dy = r*(float)Math.sin(angle);
            float inner = i%20 == 0 ? .82f : .89f;
            canvas.drawLine(x+.94f*dx, y+.94f*dy, x+inner*dx, y+inner*dy, paint);
            if (i%20 == 0) canvas.drawText(String.valueOf(i), x+.70f*dx, y+.70f*dy+.035f*r, paint);
        }
        paint.setTextSize(.46f*r);
        canvas.drawText(speed < 0 ? "—" : String.valueOf(speed), x, y+.08f*r, paint);
        paint.setColor(accent);
        paint.setTextSize(.13f*r);
        canvas.drawText("km/h", x, y+.29f*r, paint);
    }
}
