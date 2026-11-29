package tv.zen.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Petites icônes vectorielles dessinées au trait (aucune ressource image). */
class Icon extends View {
    static final int NETWORK = 0, BLUETOOTH = 1, INPUT = 2, PICTURE = 3, SOUND = 4, HOME = 5, LIGHT = 6, SETTINGS = 7;

    private final int type;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int color = 0xFFFFFFFF;

    Icon(Context c, int type) {
        super(c);
        this.type = type;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
    }

    void setColor(int c) { color = c; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight()), cx = getWidth() / 2f, cy = getHeight() / 2f, u = s / 24f;
        p.setColor(color);
        p.setStrokeWidth(2f * u);
        p.setStyle(Paint.Style.STROKE);
        switch (type) {
            case NETWORK: {   // ondes Wi-Fi
                for (int i = 1; i <= 3; i++) {
                    float r = i * 5.2f * u;
                    c.drawArc(new RectF(cx - r, cy + 6 * u - r, cx + r, cy + 6 * u + r), 225, 90, false, p);
                }
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy + 6 * u, 1.6f * u, p);
                break;
            }
            case BLUETOOTH: { // rune Bluetooth
                Path b = new Path();
                b.moveTo(cx - 5 * u, cy - 5 * u);
                b.lineTo(cx + 5 * u, cy + 5 * u);
                b.lineTo(cx, cy + 10 * u);
                b.lineTo(cx, cy - 10 * u);
                b.lineTo(cx + 5 * u, cy - 5 * u);
                b.lineTo(cx - 5 * u, cy + 5 * u);
                c.drawPath(b, p);
                break;
            }
            case INPUT: {     // écran + flèche entrante
                c.drawRoundRect(new RectF(cx - 9 * u, cy - 7 * u, cx + 9 * u, cy + 6 * u), 2 * u, 2 * u, p);
                c.drawLine(cx - 4 * u, cy + 9.5f * u, cx + 4 * u, cy + 9.5f * u, p);
                c.drawLine(cx - 4 * u, cy - 0.5f * u, cx + 3 * u, cy - 0.5f * u, p);
                c.drawLine(cx + 0.5f * u, cy - 3 * u, cx + 3 * u, cy - 0.5f * u, p);
                c.drawLine(cx + 0.5f * u, cy + 2 * u, cx + 3 * u, cy - 0.5f * u, p);
                break;
            }
            case PICTURE: {   // soleil (image / luminosité)
                c.drawCircle(cx, cy, 4.5f * u, p);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI / 4 * i;
                    c.drawLine(cx + (float) Math.cos(a) * 7.5f * u, cy + (float) Math.sin(a) * 7.5f * u,
                            cx + (float) Math.cos(a) * 10 * u, cy + (float) Math.sin(a) * 10 * u, p);
                }
                break;
            }
            case SOUND: {     // haut-parleur + ondes
                Path sp = new Path();
                sp.moveTo(cx - 9 * u, cy - 3 * u);
                sp.lineTo(cx - 5 * u, cy - 3 * u);
                sp.lineTo(cx, cy - 8 * u);
                sp.lineTo(cx, cy + 8 * u);
                sp.lineTo(cx - 5 * u, cy + 3 * u);
                sp.lineTo(cx - 9 * u, cy + 3 * u);
                sp.close();
                c.drawPath(sp, p);
                c.drawArc(new RectF(cx - 1 * u, cy - 5 * u, cx + 7 * u, cy + 5 * u), -50, 100, false, p);
                c.drawArc(new RectF(cx - 2 * u, cy - 9 * u, cx + 11 * u, cy + 9 * u), -50, 100, false, p);
                break;
            }
            case HOME: {      // maison Google Home aux couleurs Google
                float L = cx - 8 * u, R = cx + 8 * u, T = cy - 9 * u, B = cy + 8 * u, E = cy - 1 * u;
                p.setStrokeWidth(2.4f * u);
                p.setColor(0xFFEA4335); c.drawLine(L, E, cx, T, p);
                p.setColor(0xFFFBBC05); c.drawLine(cx, T, R, E, p);
                p.setColor(0xFF34A853); c.drawLine(R, E, R, B, p); c.drawLine(R, B, cx + 1.5f * u, B, p);
                p.setColor(0xFF4285F4); c.drawLine(L, E, L, B, p); c.drawLine(L, B, cx - 1.5f * u, B, p);
                break;
            }
            case LIGHT: {     // écran avec halo (Ambilight)
                c.drawRoundRect(new RectF(cx - 6 * u, cy - 4 * u, cx + 6 * u, cy + 4 * u), 1.5f * u, 1.5f * u, p);
                p.setAlpha(150);
                c.drawRoundRect(new RectF(cx - 10 * u, cy - 8 * u, cx + 10 * u, cy + 8 * u), 4 * u, 4 * u, p);
                p.setAlpha(255);
                break;
            }
            default: {        // engrenage
                p.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 8; i++) {
                    c.save();
                    c.rotate(i * 45f, cx, cy);
                    c.drawRoundRect(new RectF(cx - 1.8f * u, cy - 10 * u, cx + 1.8f * u, cy - 5 * u), 0.8f * u, 0.8f * u, p);
                    c.restore();
                }
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.6f * u);
                c.drawCircle(cx, cy, 5.5f * u, p);
                break;
            }
        }
    }
}
