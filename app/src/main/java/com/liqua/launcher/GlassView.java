package com.liqua.launcher; // замените на пакет проекта

import android.content.Context;
import android.graphics.*;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;

/** Жидкое стекло: размытие + преломление у края (Android 13+), ниже — полупрозрачная панель. */
public class GlassView extends FrameLayout {
    private static final String LENS =
        "uniform shader content; uniform float2 size; uniform float radius;"
      + "uniform float bezel; uniform float depth;"
      + "float sd(float2 p){float2 q=abs(p)-(size*0.5-float2(radius));"
      + " return length(max(q,0.0))+min(max(q.x,q.y),0.0)-radius;}"
      + "half4 main(float2 xy){float2 p=xy-size*0.5; float d=-sd(p);"
      + " float2 n=normalize(float2(sd(p+float2(1,0))-sd(p-float2(1,0)),"
      + "  sd(p+float2(0,1))-sd(p-float2(0,1)))+float2(0.0001));"
      + " float k=1.0-clamp(d/bezel,0.0,1.0);"
      + " half4 c=content.eval(xy-n*depth*k*k*k);"
      + " float rim=1.0-smoothstep(0.0,3.0,d);"
      + " c.rgb+=half3(rim*abs(dot(n,normalize(float2(-0.5,-1.0))))*0.45);"
      + " return c;}";

    static int profile;
    private static final int[] BLUR = {3, 10, 18, 6, 8, 1}, DEPTH = {24, 14, 30, 28, 20, 36};
    private static final int[] TINT = {0x33FFFFFF, 0x55FFFFFF, 0x44FFFFFF, 0x3344DDCC, 0x66000010, 0x1AFFFFFF};

    private final float dp = getResources().getDisplayMetrics().density;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final int[] me = new int[2], src = new int[2], last = new int[2];
    private View backdrop;
    private Object node, shader;

    // Перерисовка только когда панель сдвинулась
    private final ViewTreeObserver.OnPreDrawListener moved = () -> {
        getLocationInWindow(me);
        if (me[0] != last[0] || me[1] != last[1]) {
            last[0] = me[0]; last[1] = me[1];
            invalidate();
        }
        return true;
    };

    public GlassView(Context c) {
        super(c);
        setWillNotDraw(false);
    }

    /** Вью с обоями. Она не должна содержать это стекло внутри себя. */
    public void setBackdrop(View v) { backdrop = v; invalidate(); }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnPreDrawListener(moved);
    }

    @Override protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnPreDrawListener(moved);
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float r = Math.min(28 * dp, Math.min(w, h) / 2f);
        clip.reset();
        clip.addRoundRect(0, 0, w, h, r, r, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        if (Build.VERSION.SDK_INT >= 33 && backdrop != null && canvas.isHardwareAccelerated()) {
            drawLens(canvas, w, h, r);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(TINT[profile]);
        canvas.drawRect(0, 0, w, h, paint);
        canvas.restore();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp);
        paint.setColor(0x66FFFFFF);
        canvas.drawRoundRect(0, 0, w, h, r, r, paint);
    }

    @android.annotation.TargetApi(33)
    private void drawLens(Canvas canvas, int w, int h, float r) {
        if (node == null) {
            node = new RenderNode("glass");
            shader = new RuntimeShader(LENS);
        }
        RenderNode n = (RenderNode) node;
        RuntimeShader s = (RuntimeShader) shader;
        n.setPosition(0, 0, w, h);
        getLocationInWindow(me);
        backdrop.getLocationInWindow(src);
        RecordingCanvas c = n.beginRecording();
        c.translate(src[0] - me[0], src[1] - me[1]);
        backdrop.draw(c);
        n.endRecording();
        s.setFloatUniform("size", w, h);
        s.setFloatUniform("radius", r);
        s.setFloatUniform("bezel", 22 * dp);
        s.setFloatUniform("depth", DEPTH[profile] * dp);
        n.setRenderEffect(RenderEffect.createChainEffect(
            RenderEffect.createRuntimeShaderEffect(s, "content"),
            RenderEffect.createBlurEffect(BLUR[profile] * dp, BLUR[profile] * dp, Shader.TileMode.CLAMP)));
        canvas.drawRenderNode(n);
    }

    // Кнопка «проседает» под пальцем
    @Override protected void drawableStateChanged() {
        super.drawableStateChanged();
        if (isClickable()) {
            float to = isPressed() ? 0.94f : 1f;
            animate().scaleX(to).scaleY(to).setDuration(120).start();
        }
    }

    @Override public boolean performClick() {
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        return super.performClick();
    }
}
