package com.liqua.launcher; // замените на пакет проекта

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.view.*;
import android.widget.*;

/** Обучение в два этапа: основы лаунчера, затем жесты в духе iPhone. */
public class OnboardingView extends FrameLayout {
    private enum G { TAP, LONG, DOUBLE, UP, DOWN, LEFT }

    private static final class Step {
        final String title, text; final G gesture;
        Step(String t, String x, G g) { title = t; text = x; gesture = g; }
    }

    // Оставьте только шаги для функций, которые уже работают в лаунчере
    private final Step[] steps = {
        new Step("Основы · приложения", "Нажмите, чтобы открыть приложение.", G.TAP),
        new Step("Основы · меню", "Удерживайте иконку: на экран, в Dock, удалить.", G.LONG),
        new Step("Как на iPhone · библиотека", "Проведите вверх: все приложения.", G.UP),
        new Step("Как на iPhone · поиск", "Проведите вниз: поиск.", G.DOWN),
        new Step("Страницы и папки", "Проведите влево. Папка: перетащите иконку на иконку.", G.LEFT),
        new Step("Меню Liqua", "Коснитесь дважды: настройки и обучение.", G.DOUBLE),
    };

    private final float dp = getResources().getDisplayMetrics().density;
    private final TextView title, body;
    private final GlassView card;
    private int index;

    public static void show(Activity a, View wallpaper, boolean force) {
        SharedPreferences p = a.getSharedPreferences("liqua", Context.MODE_PRIVATE);
        if (!force && p.getBoolean("onboarded", false)) return;
        ViewGroup root = a.findViewById(android.R.id.content);
        root.addView(new OnboardingView(a, wallpaper), new ViewGroup.LayoutParams(-1, -1));
    }

    private OnboardingView(Activity a, View wallpaper) {
        super(a);
        setBackgroundColor(0x99000000);
        setClickable(true);

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(24), px(24), px(24), px(20));
        title = text(22);
        body = text(17);
        body.setPadding(0, px(12), 0, px(20));
        box.addView(title);
        box.addView(body);
        LinearLayout row = new LinearLayout(a);
        row.addView(button("Пропустить", wallpaper, this::finish), cell());
        row.addView(button("Далее", wallpaper, this::next), cell());
        box.addView(row);

        card = new GlassView(a);
        card.setBackdrop(wallpaper);
        card.addView(box);
        LayoutParams lp = new LayoutParams(-1, -2, Gravity.BOTTOM);
        lp.setMargins(px(20), 0, px(20), px(64));
        addView(card, lp);

        GestureDetector d = new GestureDetector(a, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onSingleTapConfirmed(MotionEvent e) { done(G.TAP); return true; }
            @Override public boolean onDoubleTap(MotionEvent e) { done(G.DOUBLE); return true; }
            @Override public void onLongPress(MotionEvent e) { done(G.LONG); }
            @Override public boolean onFling(MotionEvent a1, MotionEvent b, float vx, float vy) {
                if (Math.abs(vy) > Math.abs(vx)) done(vy < 0 ? G.UP : G.DOWN);
                else if (vx < 0) done(G.LEFT);
                return true;
            }
        });
        setOnTouchListener((v, e) -> d.onTouchEvent(e));
        render();
    }

    private void done(G g) {
        if (index < steps.length && steps[index].gesture == g) {
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            next();
        }
    }

    private void next() {
        if (++index >= steps.length) { finish(); return; }
        render();
    }

    private void render() {
        title.setText(steps[index].title);
        body.setText(steps[index].text + "\n" + (index + 1) + " из " + steps.length);
        card.setAlpha(0f);
        card.setTranslationY(px(32));
        card.animate().alpha(1f).translationY(0).setDuration(320).start();
    }

    private void finish() {
        index = steps.length;
        getContext().getSharedPreferences("liqua", Context.MODE_PRIVATE)
            .edit().putBoolean("onboarded", true).apply();
        ViewGroup parent = (ViewGroup) getParent();
        if (parent != null) parent.removeView(this);
    }

    private GlassView button(String label, View wallpaper, Runnable action) {
        GlassView g = new GlassView(getContext());
        g.setBackdrop(wallpaper);
        TextView t = text(16);
        t.setText(label);
        t.setGravity(Gravity.CENTER);
        g.addView(t, new LayoutParams(-1, px(48)));
        g.setContentDescription(label);
        g.setOnClickListener(v -> action.run());
        return g;
    }

    private TextView text(int sp) {
        TextView t = new TextView(getContext());
        t.setTextSize(sp);
        t.setTextColor(Color.WHITE);
        t.setShadowLayer(4, 0, 1, 0x88000000);
        return t;
    }

    private LinearLayout.LayoutParams cell() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(px(4), 0, px(4), 0);
        return p;
    }

    private int px(int v) { return Math.round(v * dp); }
}
