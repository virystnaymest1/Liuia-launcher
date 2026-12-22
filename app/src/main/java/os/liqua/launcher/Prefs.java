package os.liqua.launcher;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

public class Prefs extends Activity {
    private SharedPreferences p;
    private LinearLayout box;
    private float density;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = getSharedPreferences("p", 0);
        density = getResources().getDisplayMetrics().density;
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        FrameLayout root = new FrameLayout(this);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xff102b48, 0xff286b83, 0xff302e61}));
        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setPadding(dp(18), dp(48), dp(18), dp(28));
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(20), dp(20), dp(20));
        box.setBackground(panel());
        scroll.addView(box);
        root.addView(scroll);
        setContentView(root);

        TextView eyebrow = text("LIQUA  /  PERSONALIZE", 10, 0xffc9e8ff);
        eyebrow.setLetterSpacing(.18f);
        box.addView(eyebrow);
        TextView title = text("Настройки", 31, Color.WHITE);
        title.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
        tp.topMargin = dp(4);
        box.addView(title, tp);
        TextView sub = text("Настрой внешний вид и ощущения лаунчера", 13, 0xffd9eaff);
        LinearLayout.LayoutParams subp = new LinearLayout.LayoutParams(-1, -2);
        subp.topMargin = dp(4);
        subp.bottomMargin = dp(20);
        box.addView(sub, subp);

        heading("АНИМАЦИИ");
        choice("Открытие приложений", "anim", 0,
            "Из значка", "Раскрытие", "Сдвиг", "Растворение", "Пружина");
        slider("Длительность переходов", "ms", 100, 600, 280, " мс");

        heading("ЖИДКОЕ СТЕКЛО");
        slider("Прозрачность", "a", 0, 60, 22, "%");
        slider("Матовость", "blur", 1, 16, 4, " px");

        heading("СЕТКА ПРИЛОЖЕНИЙ");
        slider("Размер значков", "size", 44, 72, 56, " dp");
        slider("Значков в ряду", "cols", 3, 6, 4, "");

        heading("ФОН И ПОДПИСИ");
        choice("Обои", "wall", 0, "Океан", "Закат", "Лес", "Аврора");
        choice("Названия приложений", "names", 1, "Скрыты", "Показаны");

        Button home = new Button(this);
        home.setText("Сделать Liqua лаунчером по умолчанию");
        home.setAllCaps(false);
        home.setTextColor(Color.WHITE);
        home.setBackground(buttonBackground());
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, dp(54));
        hp.topMargin = dp(22);
        box.addView(home, hp);
        home.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)));

        TextView back = text("←  Назад к Liqua", 14, Color.WHITE);
        back.setGravity(Gravity.CENTER);
        back.setPadding(0, dp(22), 0, dp(8));
        back.setOnClickListener(v -> finish());
        box.addView(back);
        box.setAlpha(0f);
        box.setTranslationY(dp(16));
        box.animate().alpha(1f).translationY(0).setDuration(320).start();
    }

    private int dp(float v) { return (int)(v * density + .5f); }

    private GradientDrawable panel() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x2bffffff);
        d.setCornerRadius(dp(30));
        d.setStroke(dp(1), 0x66ffffff);
        return d;
    }

    private GradientDrawable buttonBackground() {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{0x668adfff, 0x5548b8c8});
        d.setCornerRadius(dp(18));
        d.setStroke(dp(1), 0x88ffffff);
        return d;
    }

    private TextView text(String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setShadowLayer(dp(4), 0, dp(1), 0x33000000);
        return t;
    }

    private void heading(String name) {
        TextView h = text(name, 10, 0xffbde3ff);
        h.setLetterSpacing(.16f);
        h.setPadding(0, dp(16), 0, dp(7));
        box.addView(h);
        View line = new View(this);
        line.setBackgroundColor(0x33ffffff);
        box.addView(line, new LinearLayout.LayoutParams(-1, dp(1)));
    }

    private void slider(String name, String key, int min, int max, int def, String unit) {
        int value = Math.max(min, Math.min(max, p.getInt(key, def)));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(11), 0, dp(7));
        TextView label = text(name + "   " + value + unit, 14, Color.WHITE);
        row.addView(label);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        bar.setProgress(value - min);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffb6e5ff));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int progress, boolean user) {
                int next = progress + min;
                p.edit().putInt(key, next).apply();
                label.setText(name + "   " + next + unit);
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        row.addView(bar);
        box.addView(row);
    }

    private void choice(String name, String key, int def, String... items) {
        int selected = Math.max(0, Math.min(items.length - 1, p.getInt(key, def)));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));
        TextView label = text(name, 14, Color.WHITE);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        TextView value = text(items[selected] + "  ›", 13, 0xffd9efff);
        value.setGravity(Gravity.CENTER);
        value.setPadding(dp(12), dp(10), dp(12), dp(10));
        value.setBackground(buttonBackground());
        row.addView(value);
        value.setOnClickListener(v -> {
            int next = (p.getInt(key, def) + 1) % items.length;
            p.edit().putInt(key, next).apply();
            value.setText(items[next] + "  ›");
        });
        box.addView(row);
    }
}
