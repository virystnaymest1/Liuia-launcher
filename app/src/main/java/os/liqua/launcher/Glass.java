package os.liqua.launcher;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;

/** Liquid glass: bends the wallpaper at the rim (Android 13+), frosted glass below that. */
class Glass extends Drawable {
    private static final String SHADER =
        "uniform shader bg; uniform float2 size; uniform float2 off; uniform float r; uniform float a;" +
        "half4 main(float2 p) {" +
        "  float2 c = p - size * 0.5;" +
        "  float2 q = abs(c) - (size * 0.5 - float2(r));" +
        "  float d = length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;" +
        "  float e = clamp(1.0 + d / r, 0.0, 1.0);" +
        "  float2 g = (q.x > 0.0 || q.y > 0.0) ? normalize(max(q, float2(0.0))) : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));" +
        "  float2 s = p + off - g * sign(c) * e * e * r * 0.8;" +
        "  float3 col = float3(bg.eval(s).rgb);" +
        "  col = mix(col, float3(1.0), a) + float3(pow(e, 8.0) * 0.3);" +
        "  return half4(half3(col), 1.0);" +
        "}";
    private final View view;
    private final float radius, alpha;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private BitmapShader frost;
    private RuntimeShader lens;

    Glass(View view, Bitmap bg, float radius, float alpha) {
        this.view = view;
        this.radius = radius;
        this.alpha = alpha;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(3);
        if (bg == null) return;
        frost = new BitmapShader(bg, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        if (Build.VERSION.SDK_INT >= 33) {
            lens = new RuntimeShader(SHADER);
            lens.setInputShader("bg", frost);
        }
    }

    public void draw(Canvas canvas) {
        RectF box = new RectF(getBounds());
        int[] at = new int[2];
        view.getLocationInWindow(at);
        if (Build.VERSION.SDK_INT >= 33 && lens != null) {
            lens.setFloatUniform("size", box.width(), box.height());
            lens.setFloatUniform("off", (float) at[0], (float) at[1]);
            lens.setFloatUniform("r", radius);
            lens.setFloatUniform("a", alpha);
            fill.setShader(lens);
            canvas.drawRoundRect(box, radius, radius, fill);
        } else {
            if (frost != null) {
                Matrix m = new Matrix();
                m.setTranslate(-at[0], -at[1]);
                frost.setLocalMatrix(m);
                fill.setShader(frost);
                canvas.drawRoundRect(box, radius, radius, fill);
            }
            Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
            tint.setColor(Color.argb((int) (alpha * 255), 255, 255, 255));
            canvas.drawRoundRect(box, radius, radius, tint);
        }
        line.setShader(new LinearGradient(0, 0, box.width(), box.height(),
            new int[]{0xccffffff, 0x22ffffff, 0x88ffffff}, null, Shader.TileMode.CLAMP));
        box.inset(1.5f, 1.5f);
        canvas.drawRoundRect(box, radius, radius, line);
    }

    public void setAlpha(int a) { }
    public void setColorFilter(ColorFilter f) { }
    public int getOpacity() { return PixelFormat.TRANSLUCENT; }

    static Bitmap wallpaper(int w, int h, int n) {
        int[][] c = {{0xff0d2240, 0xff1aa6a6, 0xffff7a68, 0xff6c5ce7},
                     {0xff2b0a3d, 0xffe0407b, 0xffff9f43, 0xff5f27cd},
                     {0xff04261f, 0xff2ecc71, 0xffc8f169, 0xff0abde3},
                     {0xff11152f, 0xff6c5ce7, 0xff25c6da, 0xffe056a0}};
        float[][] d = {{.1f, .18f, .3f}, {.95f, .45f, .35f}, {.2f, .82f, .38f},
                       {.18f, .28f, .42f}};
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(b);
        canvas.drawColor(c[n][0]);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int i = 0; i < 3; i++) {
            float x = d[i][0] * w, y = d[i][1] * h, r = d[i][2] * h;
            p.setShader(new LinearGradient(x - r, y - r, x + r, y + r, c[n][i + 1], c[n][(i + 1) % 3 + 1], Shader.TileMode.CLAMP));
            canvas.drawCircle(x, y, r, p);
        }
        return b;
    }
}