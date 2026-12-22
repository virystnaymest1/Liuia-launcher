package os.liqua.launcher;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.*;

public class Prefs extends Activity {
    private SharedPreferences p;
    private LinearLayout box;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = getSharedPreferences("p", 0);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(60, 120, 60, 80);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        setContentView(scroll);
        TextView title = new TextView(this);
        title.setText("Настройки Liqua");
        title.setTextSize(28);
        box.addView(title);
        choice("Анимация открытия", "anim", 0, "Из значка", "Раскрытие", "Сдвиг", "Растворение", "Прыжок значка");
        slider("Длительность своих анимаций, мс", "ms", 100, 600, 250);
        slider("Прозрачность стекла", "a", 0, 60, 22);
        slider("Матовость", "blur", 1, 16, 4);
        slider("Размер значков", "size", 44, 72, 56);
        slider("Значков в ряду", "cols", 3, 6, 4);
        choice("Обои", "wall", 0, "Океан", "Закат", "Лес", "Системные");
        choice("Подписи", "names", 1, "Скрыты", "Показаны");
        Button home = new Button(this);
        home.setText("Сделать лаунчером по умолчанию");
        home.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)));
        box.addView(home);
    }

    private void slider(String name, String key, int min, int max, int def) {
        TextView label = new TextView(this);
        label.setText(name + ": " + p.getInt(key, def));
        label.setPadding(0, 40, 0, 10);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        bar.setProgress(p.getInt(key, def) - min);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int value, boolean user) {
                p.edit().putInt(key, value + min).apply();
                label.setText(name + ": " + (value + min));
            }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { }
        });
        box.addView(label);
        box.addView(bar);
    }

    private void choice(String name, String key, int def, String... items) {
        Button button = new Button(this);
        button.setText(name + ": " + items[p.getInt(key, def)]);
        button.setOnClickListener(v -> {
            int next = (p.getInt(key, def) + 1) % items.length;
            p.edit().putInt(key, next).apply();
            button.setText(name + ": " + items[next]);
        });
        box.addView(button);
    }
}