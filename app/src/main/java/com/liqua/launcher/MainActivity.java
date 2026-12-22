package com.liqua.launcher;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;
import android.animation.*;
import android.appwidget.*;
import android.graphics.drawable.GradientDrawable;
import org.xmlpull.v1.XmlPullParser;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final class App {
        String id, label, pkg; Drawable icon; ComponentName cn; int category; long installed;
    }
    private final Map<String, App> apps = new LinkedHashMap<>();
    private SharedPreferences prefs;
    private View wallpaper;
    private GridView home, library;
    private LinearLayout dockRow;
    private GlassView dock;
    private TextView hint;
    private GestureDetector gestures;
    private TextView dots;
    private List<String> shown = new ArrayList<>();
    private int page;
    private AlertDialog folder;
    private static final int[][] THEMES = {
        {0xFF101A4A, 0xFF4B1D6B, 0xFF19B5C8, 0xFFFF6A88},
        {0xFF02243D, 0xFF046A8C, 0xFF22D3C5, 0xFF3B82F6},
        {0xFF05050C, 0xFF151530, 0xFF2C2C6C, 0xFF4A2458},
        {0xFF7A92B8, 0xFFB7A9D6, 0xFF9EE7F0, 0xFFF4C6DA}};
    private static final String[] NAMES = {"Aurora", "Ocean", "Midnight", "Crystal"};

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("liqua", MODE_PRIVATE);
        host = new AppWidgetHost(this, 1);
        GlassView.profile = prefs.getInt("glass", 0) % 6;
        FrameLayout root = new FrameLayout(this);
        wallpaper = new View(this) {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                float w = getWidth(), h = getHeight();
                if (wallBitmap != null) {
                    float k = Math.max(w / wallBitmap.getWidth(), h / wallBitmap.getHeight());
                    float bw = wallBitmap.getWidth() * k, bh = wallBitmap.getHeight() * k;
                    c.drawBitmap(wallBitmap, null, new RectF((w - bw) / 2, (h - bh) / 2, (w + bw) / 2, (h + bh) / 2), p);
                    return;
                }
                int[] t = THEMES[prefs.getInt("theme", 0) & 3];
                p.setShader(new LinearGradient(0, 0, w, h, t[0], t[1], Shader.TileMode.CLAMP));
                c.drawRect(0, 0, w, h, p);
                p.setShader(null);
                p.setColor(t[2]); c.drawCircle(w * .15f, h * .88f, w * .35f, p);
                p.setColor(t[3]); c.drawCircle(w * .9f, h * .25f, w * .3f, p);
            }
        };
        loadWall();
        root.addView(wallpaper);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setFitsSystemWindows(true);
        filterButton = new Button(this);
        filterButton.setVisibility(View.GONE);
        filterButton.setOnClickListener(v -> new AlertDialog.Builder(this).setItems(FILTERS, (d, i) -> {
            filter = i;
            filterLibrary();
        }).show());
        column.addView(filterButton);
        widgetBox = new LinearLayout(this);
        widgetBox.setOrientation(LinearLayout.VERTICAL);
        column.addView(widgetBox);
        FrameLayout pages = new FrameLayout(this);
        home = grid();
        library = grid();
        library.setBackgroundColor(0xCC101018);
        library.setVisibility(View.GONE);
        hint = label("Проведите вверх, затем удерживайте приложение, чтобы добавить его сюда", 16);
        pages.addView(home);
        pages.addView(hint, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        pages.addView(library);
        column.addView(pages, new LinearLayout.LayoutParams(-1, 0, 1));
        dots = label("", 14);
        column.addView(dots);
        home.setOnDragListener((v, e) -> {
            if (e.getAction() == DragEvent.ACTION_DROP) drop(e);
            return true;
        });
        dock = new GlassView(this);
        dock.setBackdrop(wallpaper);
        dockRow = new LinearLayout(this);
        dockRow.setPadding(0, px(8), 0, px(8));
        dock.addView(dockRow, new FrameLayout.LayoutParams(-1, px(104)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(px(12), 0, px(12), px(12));
        column.addView(dock, lp);
        root.addView(column);
        setContentView(root);

        gestures = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onFling(MotionEvent a, MotionEvent e, float vx, float vy) {
                if (a == null) return false;
                if (Math.abs(vx) > Math.abs(vy)) {
                    if (Math.abs(e.getX() - a.getX()) < px(60)) return false;
                    turn(vx < 0 ? 1 : -1);
                    return true;
                }
                if (Math.abs(e.getY() - a.getY()) < px(80)) return false;
                act(vy < 0 ? prefs.getInt("g_up", 0) : prefs.getInt("g_down", 1));
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e) { launcherMenu(); return true; }
        });
        OnboardingView.show(this, wallpaper, false);
    }

    // Жесты работают только на чистом главном экране
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        ViewGroup content = findViewById(android.R.id.content);
        boolean clean = content.getChildCount() == 1 && library.getVisibility() != View.VISIBLE && !editing;
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) multi = false;
        if (clean && e.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN && e.getPointerCount() == 2) {
            twoY = e.getY(0);
            multi = true;
            MotionEvent cancel = MotionEvent.obtain(e);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            gestures.onTouchEvent(cancel);
            super.dispatchTouchEvent(cancel);
            cancel.recycle();
        }
        if (multi) {
            if (e.getActionMasked() == MotionEvent.ACTION_POINTER_UP && e.getPointerCount() == 2
                    && Math.abs(e.getY(0) - twoY) > px(80)) act(prefs.getInt("g_two", 2));
            return true;
        }
        if (content.getChildCount() == 1 && library.getVisibility() != View.VISIBLE
                && gestures.onTouchEvent(e) && e.getAction() == MotionEvent.ACTION_UP)
            e.setAction(MotionEvent.ACTION_CANCEL);
        return super.dispatchTouchEvent(e);
    }

    @Override protected void onResume() {
        super.onResume();
        load();
        if (launched && prefs.getBoolean("anim", true)) zoom(false, null);
        launched = false;
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        closeSearch();
        editing = false;
        showLibrary(false);
    }

    @Override public void onBackPressed() {
        if (!closeSearch()) {
            editing = false;
            showLibrary(false);
        }
    }

    private boolean closeSearch() {
        ViewGroup content = findViewById(android.R.id.content);
        View s = content.findViewWithTag("search");
        if (s != null) content.removeView(s);
        return s != null;
    }

    private void showLibrary(boolean show) {
        if (!show) {
            library.setVisibility(View.GONE);
            filterButton.setVisibility(View.GONE);
            render();
            return;
        }
        editing = false;
        filterButton.setVisibility(View.VISIBLE);
        filterLibrary();
        home.setVisibility(View.INVISIBLE);
        hint.setVisibility(View.GONE);
        dock.setVisibility(View.GONE);
        dots.setText("");
        widgetBox.setVisibility(View.GONE);
        library.setVisibility(View.VISIBLE);
        library.setTranslationY(px(200));
        library.setAlpha(0);
        library.animate().translationY(0).alpha(1).setDuration(prefs.getBoolean("anim", true) ? 280 : 0).start();
    }

    private void load() {
        new Thread(() -> {
            PackageManager pm = getPackageManager();
            List<ResolveInfo> found = pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
            Collections.sort(found, new ResolveInfo.DisplayNameComparator(pm));
            List<App> list = new ArrayList<>();
            Map<String, Drawable> custom = packIcons(found);
            List<String> hidden = ids("hidden");
            for (ResolveInfo r : found) {
                if (r.activityInfo.packageName.equals(getPackageName())) continue;
                App a = new App();
                a.pkg = r.activityInfo.packageName;
                a.cn = new ComponentName(a.pkg, r.activityInfo.name);
                a.id = a.cn.flattenToString();
                a.label = r.loadLabel(pm).toString();
                a.category = r.activityInfo.applicationInfo.category;
                try {
                    a.installed = pm.getPackageInfo(a.pkg, 0).firstInstallTime;
                } catch (PackageManager.NameNotFoundException e) {
                    a.installed = 0;
                }
                if (hidden.contains(a.id)) continue;
                a.icon = custom.containsKey(a.id) ? custom.get(a.id) : r.loadIcon(pm);
                list.add(a);
            }
            runOnUiThread(() -> {
                apps.clear();
                for (App a : list) apps.put(a.id, a);
                if (!prefs.contains("dock")) {
                    List<String> first = new ArrayList<>(apps.keySet());
                    save("dock", first.subList(0, Math.min(4, first.size())));
                }
                filterLibrary();
                if (library.getVisibility() != View.VISIBLE) render();
            });
        }).start();
    }

    private LinearLayout widgetBox;
    private Button filterButton;
    private boolean editing;
    private int filter;
    private static final String[] ACTIONS = {"Библиотека", "Поиск", "Настройки Android", "Ничего"};
    private static final String[] FILTERS = {"Все", "Избранное", "Недавно установленные", "Игры", "Музыка",
        "Видео", "Фото", "Общение", "Новости", "Карты", "Работа", "Другое"};
    private AppWidgetHost host;
    private View zoomCard;
    private Rect lastRect;
    private Drawable lastIcon;
    private boolean launched;
    private static final String[] GLASS = {"Clear", "Frosted", "Ultra", "Aurora", "Dark", "Crystal"};

    private void open(View v, App a) {
        Intent in = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(a.cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        View image = ((ViewGroup) v).getChildAt(0);
        int[] at = new int[2];
        image.getLocationInWindow(at);
        lastRect = new Rect(at[0], at[1], at[0] + image.getWidth(), at[1] + image.getHeight());
        lastIcon = a.icon;
        Runnable start = () -> {
            try {
                launched = true;
                startActivity(in, ActivityOptions.makeCustomAnimation(this, android.R.anim.fade_in, 0).toBundle());
            } catch (Exception e) {
                launched = false;
                clearZoom();
                Toast.makeText(this, "Не удалось открыть", Toast.LENGTH_SHORT).show();
            }
        };
        if (prefs.getBoolean("anim", true)) zoom(true, start); else start.run();
    }

    // Карточка растёт из иконки в окно и сжимается обратно
    private void zoom(boolean opening, Runnable end) {
        clearZoom();
        ViewGroup decor = (ViewGroup) getWindow().getDecorView();
        FrameLayout card = new FrameLayout(this);
        card.setClickable(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF1C1C24);
        card.setBackground(bg);
        ImageView image = new ImageView(this);
        image.setImageDrawable(lastIcon);
        card.addView(image, new FrameLayout.LayoutParams(lastRect.width(), lastRect.height(), Gravity.CENTER));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(lastRect.width(), lastRect.height());
        decor.addView(card, lp);
        zoomCard = card;
        ValueAnimator anim = ValueAnimator.ofFloat(opening ? 0 : 1, opening ? 1 : 0);
        anim.addUpdateListener(x -> {
            float f = (float) x.getAnimatedValue();
            lp.leftMargin = Math.round(lastRect.left * (1 - f));
            lp.topMargin = Math.round(lastRect.top * (1 - f));
            lp.width = Math.round(lastRect.width() + (decor.getWidth() - lastRect.width()) * f);
            lp.height = Math.round(lastRect.height() + (decor.getHeight() - lastRect.height()) * f);
            bg.setCornerRadius(px(28) * (1 - f * .5f));
            image.setAlpha(1 - f * .7f);
            card.setAlpha(Math.min(1, f * 4));
            card.requestLayout();
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator x) {
                if (!opening) clearZoom();
                if (end != null) end.run();
            }
        });
        anim.setInterpolator(new android.view.animation.PathInterpolator(.2f, .8f, .2f, 1));
        anim.setDuration(opening ? 300 : 340).start();
    }

    private void clearZoom() {
        if (zoomCard != null) ((ViewGroup) zoomCard.getParent()).removeView(zoomCard);
        zoomCard = null;
    }

    private Map<String, Drawable> packIcons(List<ResolveInfo> found) {
        Map<String, Drawable> out = new HashMap<>();
        String pack = prefs.getString("pack", "");
        if (pack.isEmpty()) return out;
        try {
            android.content.res.Resources res = getPackageManager().getResourcesForApplication(pack);
            int xml = res.getIdentifier("appfilter", "xml", pack);
            XmlPullParser p;
            if (xml != 0) p = res.getXml(xml);
            else {
                p = android.util.Xml.newPullParser();
                p.setInput(res.getAssets().open("appfilter.xml"), "utf-8");
            }
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                if (p.getEventType() != XmlPullParser.START_TAG || !"item".equals(p.getName())) continue;
                String c = p.getAttributeValue(null, "component"), n = p.getAttributeValue(null, "drawable");
                if (c == null || n == null) continue;
                int id = res.getIdentifier(n, "drawable", pack);
                for (ResolveInfo r : found) {
                    ComponentName cn = new ComponentName(r.activityInfo.packageName, r.activityInfo.name);
                    if (id != 0 && c.equals("ComponentInfo{" + cn.flattenToString() + "}"))
                        out.put(cn.flattenToString(), res.getDrawable(id, null));
                }
            }
        } catch (Exception e) {
            android.util.Log.w("Liqua", "Пакет иконок не прочитан", e);
        }
        return out;
    }

    private void pickPack() {
        PackageManager pm = getPackageManager();
        List<String> names = new ArrayList<>(), pkgs = new ArrayList<>();
        names.add("Стандартные");
        pkgs.add("");
        for (ResolveInfo r : pm.queryIntentActivities(new Intent("org.adw.launcher.THEMES"), 0)) {
            names.add(r.loadLabel(pm).toString());
            pkgs.add(r.activityInfo.packageName);
        }
        new AlertDialog.Builder(this).setItems(names.toArray(new String[0]), (d, i) -> {
            prefs.edit().putString("pack", pkgs.get(i)).apply();
            load();
        }).show();
    }

    private void pickWidget() {
        if (ids("widgets").size() >= 2) {
            Toast.makeText(this, "Максимум два виджета", Toast.LENGTH_SHORT).show();
            return;
        }
        AppWidgetManager m = AppWidgetManager.getInstance(this);
        List<AppWidgetProviderInfo> all = m.getInstalledProviders();
        String[] names = new String[all.size()];
        for (int i = 0; i < names.length; i++) names[i] = all.get(i).loadLabel(getPackageManager());
        new AlertDialog.Builder(this).setTitle("Виджеты").setItems(names, (d, i) -> {
            int id = host.allocateAppWidgetId();
            prefs.edit().putInt("pending", id).apply();
            if (m.bindAppWidgetIdIfAllowed(id, all.get(i).provider)) configure(id);
            else startActivityForResult(new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, all.get(i).provider), 1);
        }).show();
    }

    private void configure(int id) {
        AppWidgetProviderInfo info = AppWidgetManager.getInstance(this).getAppWidgetInfo(id);
        if (info != null && info.configure != null)
            host.startAppWidgetConfigureActivityForResult(this, id, 0, 2, null);
        else addWidget(id);
    }

    private void addWidget(int id) {
        List<String> v = ids("widgets");
        v.add(String.valueOf(id));
        save("widgets", v);
        render();
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        int id = prefs.getInt("pending", 0);
        if (code == 3 && result == RESULT_OK && data != null && data.getData() != null) {
            getContentResolver().takePersistableUriPermission(data.getData(), Intent.FLAG_GRANT_READ_URI_PERMISSION);
            prefs.edit().putString("wall", data.getData().toString()).apply();
            loadWall();
            wallpaper.invalidate();
            dock.invalidate();
        }
        if (code != 1 && code != 2) return;
        if (result != RESULT_OK) host.deleteAppWidgetId(id);
        else if (code == 1) configure(id);
        else addWidget(id);
    }

    private Bitmap wallBitmap;
    private int wallLoadGeneration;
    private float twoY;
    private boolean multi;
    private static final int[] ACCENTS = {0xFFFFFFFF, 0xFF5AC8FA, 0xFFFF6482, 0xFF63E68C, 0xFFFFC857};

    private void loadWall() {
        final int request = ++wallLoadGeneration;
        final String uri = prefs.getString("wall", "");
        Bitmap previous = wallBitmap;
        wallBitmap = null;
        if (previous != null && !previous.isRecycled()) previous.recycle();
        wallpaper.invalidate();
        if (uri.isEmpty()) return;
        new Thread(() -> {
            Bitmap decoded = null;
            boolean failed = false;
            try (java.io.InputStream in = getContentResolver().openInputStream(Uri.parse(uri))) {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = 2;
                decoded = BitmapFactory.decodeStream(in, null, options);
                failed = decoded == null;
            } catch (Exception ex) {
                failed = true;
            }
            final Bitmap result = decoded;
            final boolean unavailable = failed;
            runOnUiThread(() -> {
                if (request != wallLoadGeneration || isFinishing()) {
                    if (result != null && !result.isRecycled()) result.recycle();
                    return;
                }
                wallBitmap = result;
                wallpaper.invalidate();
                dock.invalidate();
                if (unavailable) Toast.makeText(this, "Обои недоступны", Toast.LENGTH_SHORT).show();
            });
        }, "Liqua-Wallpaper").start();
    }

    private void more() {
        String[] items = {"Выбрать обои", "Стандартные обои", "Сменить акцент",
            "Высота виджетов: " + prefs.getInt("wh", 160), "Свайп двумя пальцами: " + ACTIONS[prefs.getInt("g_two", 2)],
            "Музыкальная карточка: " + (prefs.getBoolean("music", false) ? "вкл" : "выкл"), "Город для погоды",
            "Ближайшее событие календаря: " + (prefs.getBoolean("calendar", false) ? "вкл" : "выкл"),
            "Установить таймер", "Разрешить управление музыкой"};
        new AlertDialog.Builder(this).setItems(items, (d, i) -> {
            SharedPreferences.Editor e = prefs.edit();
            if (i == 0) startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), 3);
            if (i == 1) e.remove("wall");
            if (i == 2) e.putInt("accent", (prefs.getInt("accent", 0) + 1) % ACCENTS.length);
            if (i == 3) e.putInt("wh", prefs.getInt("wh", 160) >= 240 ? 100 : prefs.getInt("wh", 160) == 100 ? 160 : 240);
            if (i == 4) e.putInt("g_two", (prefs.getInt("g_two", 2) + 1) % 4);
            if (i == 5) e.putBoolean("music", !prefs.getBoolean("music", false));
            e.apply();
            if (i == 6) askCity();
            if (i == 7) {
                if (prefs.getBoolean("calendar", false)) e.putBoolean("calendar", false);
                else if (checkSelfPermission(android.Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED)
                    e.putBoolean("calendar", true);
                else {
                    requestPermissions(new String[]{android.Manifest.permission.READ_CALENDAR}, 55);
                    return;
                }
            }
            if (i == 8) { startTimerDialog(); return; }
            if (i == 9) {
                try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); }
                catch (Exception ex) { Toast.makeText(this, "Настройки уведомлений недоступны", Toast.LENGTH_SHORT).show(); }
                return;
            }
            loadWall();
            wallpaper.invalidate();
            dock.invalidate();
            render();
        }).show();
    }

    private void askCity() {
        EditText city = new EditText(this);
        city.setText(prefs.getString("city", ""));
        new AlertDialog.Builder(this).setTitle("Город (пусто: выключить)").setView(city)
            .setPositiveButton("OK", (d, w) -> {
                prefs.edit().putString("city", city.getText().toString().trim())
                    .remove("weather").remove("weatherAt").apply();
                render();
            }).show();
    }

    private JSONObject get(String url) throws Exception {
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        try (java.util.Scanner s = new java.util.Scanner(c.getInputStream(), "UTF-8")) {
            return new JSONObject(s.useDelimiter("\\A").next());
        } finally {
            c.disconnect();
        }
    }

    private void updateWeather() {
        String city = prefs.getString("city", "");
        if (city.isEmpty() || System.currentTimeMillis() - prefs.getLong("weatherAt", 0) < 1800000) return;
        prefs.edit().putLong("weatherAt", System.currentTimeMillis()).apply();
        new Thread(() -> {
            String text;
            try {
                JSONObject place = get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=ru&name="
                    + Uri.encode(city)).getJSONArray("results").getJSONObject(0);
                double t = get("https://api.open-meteo.com/v1/forecast?current=temperature_2m&latitude="
                    + place.getDouble("latitude") + "&longitude=" + place.getDouble("longitude"))
                    .getJSONObject("current").getDouble("temperature_2m");
                text = city + ": " + Math.round(t) + "°C · Open-Meteo";
            } catch (Exception e) {
                text = "Погода недоступна";
            }
            String result = text;
            runOnUiThread(() -> {
                prefs.edit().putString("weather", result).apply();
                if (library.getVisibility() != View.VISIBLE) render();
            });
        }).start();
    }

    private void addCard(View content) {
        GlassView card = new GlassView(this);
        card.setBackdrop(wallpaper);
        card.addView(content);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(px(12), px(8), px(12), 0);
        widgetBox.addView(card, p);
    }

    private void extraCards() {
        if (!prefs.getString("city", "").isEmpty()) {
            updateWeather();
            TextView t = label(prefs.getString("weather", "Загружаю погоду"), 16);
            t.setPadding(0, px(12), 0, px(12));
            addCard(t);
        }
        if (prefs.getBoolean("calendar", false)) loadCalendarCard();
        if (!prefs.getBoolean("music", false)) return;
        LinearLayout row = new LinearLayout(this);
        int[] keys = {KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_NEXT};
        String[] names = {"⏮", "⏯", "⏭"};
        for (int i = 0; i < 3; i++) {
            int key = keys[i];
            TextView b = label(names[i], 26);
            b.setPadding(0, px(8), 0, px(8));
            b.setOnClickListener(v -> {
                dispatchMusic(key);
            });
            row.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        }
        addCard(row);
    }

    private void dispatchMusic(int key) {
        try {
            android.media.session.MediaSessionManager manager =
                (android.media.session.MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
            List<android.media.session.MediaController> sessions =
                manager.getActiveSessions(new ComponentName(this, LiquaNotificationListener.class));
            if (!sessions.isEmpty()) {
                android.media.session.MediaController controller = sessions.get(0);
                android.media.session.MediaController.TransportControls controls = controller.getTransportControls();
                if (key == KeyEvent.KEYCODE_MEDIA_PREVIOUS) controls.skipToPrevious();
                else if (key == KeyEvent.KEYCODE_MEDIA_NEXT) controls.skipToNext();
                else {
                    android.media.session.PlaybackState state = controller.getPlaybackState();
                    if (state != null && state.getState() == android.media.session.PlaybackState.STATE_PLAYING)
                        controls.pause();
                    else controls.play();
                }
                return;
            }
        } catch (SecurityException ignored) {
            // Access not granted: use the system media-key fallback.
        } catch (Exception ignored) {}
        android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
    }

    private void loadCalendarCard() {
        if (checkSelfPermission(android.Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            prefs.edit().putBoolean("calendar", false).apply();
            return;
        }
        String title = "Нет ближайших событий";
        try (android.database.Cursor cursor = getContentResolver().query(
                android.provider.CalendarContract.Events.CONTENT_URI,
                new String[]{android.provider.CalendarContract.Events.TITLE,
                    android.provider.CalendarContract.Events.DTSTART},
                android.provider.CalendarContract.Events.DTSTART + " >= ?",
                new String[]{String.valueOf(System.currentTimeMillis())},
                android.provider.CalendarContract.Events.DTSTART + " ASC")) {
            if (cursor != null && cursor.moveToFirst()) {
                String event = cursor.getString(0);
                long start = cursor.getLong(1);
                String time = android.text.format.DateFormat.getTimeFormat(this).format(new Date(start));
                title = (event == null || event.trim().isEmpty() ? "Событие календаря" : event)
                    + " · " + time;
            }
        } catch (Exception ignored) {
            title = "Не удалось прочитать календарь";
        }
        TextView card = label(title, 16);
        card.setPadding(0, px(12), 0, px(12));
        addCard(card);
    }

    private void startTimerDialog() {
        EditText minutes = new EditText(this);
        minutes.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        minutes.setText("5");
        new AlertDialog.Builder(this).setTitle("Таймер · минут").setView(minutes)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Запустить", (dialog, which) -> {
                try {
                    int value = Integer.parseInt(minutes.getText().toString().trim());
                    if (value < 1 || value > 1440) throw new NumberFormatException();
                    Intent timer = new Intent(android.provider.AlarmClock.ACTION_SET_TIMER)
                        .putExtra(android.provider.AlarmClock.EXTRA_LENGTH, value * 60)
                        .putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, false);
                    if (timer.resolveActivity(getPackageManager()) != null) startActivity(timer);
                    else Toast.makeText(this, "На устройстве нет приложения часов", Toast.LENGTH_SHORT).show();
                } catch (NumberFormatException ex) {
                    Toast.makeText(this, "Введите число от 1 до 1440", Toast.LENGTH_SHORT).show();
                }
            }).show();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 55) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            prefs.edit().putBoolean("calendar", granted).apply();
            if (granted) renderWidgets();
            else Toast.makeText(this, "Доступ к календарю не предоставлен", Toast.LENGTH_SHORT).show();
        }
    }

    private void act(int action) {
        if (action == 0) showLibrary(true);
        else if (action == 1) SearchPanel.show(this);
        else if (action == 2) startActivity(new Intent(Settings.ACTION_SETTINGS));
    }

    private void wobble(View v, String key, String item) {
        if (prefs.getBoolean("anim", true)) {
            ObjectAnimator a = ObjectAnimator.ofFloat(v, View.ROTATION, -2.5f, 2.5f);
            a.setDuration(130);
            a.setRepeatCount(ValueAnimator.INFINITE);
            a.setRepeatMode(ValueAnimator.REVERSE);
            v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                public void onViewAttachedToWindow(View x) { a.start(); }
                public void onViewDetachedFromWindow(View x) { a.cancel(); }
            });
        }
        v.setOnClickListener(x -> {
            if (item.startsWith("F|")) { openFolder(item); return; }
            List<String> list = ids(key);
            list.remove(item);
            save(key, list);
            render();
        });
    }

    private void filterLibrary() {
        List<App> list = new ArrayList<>();
        List<String> fav = ids("fav");
        for (App a : apps.values()) {
            int c = a.category < 0 || a.category > 7 ? 11 : a.category + 3;
            if (filter == 0 || filter == 2 || (filter == 1 && fav.contains(a.id)) || filter == c) list.add(a);
        }
        if (filter == 2) {
            list.sort((x, y) -> Long.compare(y.installed, x.installed));
            list = new ArrayList<>(list.subList(0, Math.min(20, list.size())));
        }
        filterButton.setText("Категория: " + FILTERS[filter]);
        library.setAdapter(adapter(list));
    }

    private void renderWidgets() {
        widgetBox.removeAllViews();
        widgetBox.setVisibility(page == 0 ? View.VISIBLE : View.GONE);
        dots.setTextColor(ACCENTS[prefs.getInt("accent", 0)]);
        extraCards();
        if (prefs.getBoolean("card", false)) {
            GlassView card = new GlassView(this);
            card.setBackdrop(wallpaper);
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(0, px(10), 0, px(10));
            TextClock clock = new TextClock(this);
            clock.setTextSize(40);
            clock.setTextColor(ACCENTS[prefs.getInt("accent", 0)]);
            clock.setGravity(Gravity.CENTER);
            box.addView(clock);
            int charge = ((android.os.BatteryManager) getSystemService(BATTERY_SERVICE))
                .getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);
            box.addView(label("Батарея " + charge + "%", 14));
            card.addView(box);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
            cp.setMargins(px(12), px(8), px(12), 0);
            widgetBox.addView(card, cp);
        }
        for (String s : ids("widgets")) {
            int id = Integer.parseInt(s);
            AppWidgetProviderInfo info = AppWidgetManager.getInstance(this).getAppWidgetInfo(id);
            if (info == null) continue;
            widgetBox.addView(host.createView(this, id, info),
                new LinearLayout.LayoutParams(-1, px(prefs.getInt("wh", 160))));
        }
    }

    @Override protected void onStart() { super.onStart(); host.startListening(); }

    private void render() {
        List<String> all = new ArrayList<>();
        for (String x : ids("home")) if (x.startsWith("F|") || apps.containsKey(x)) all.add(x);
        int cols = prefs.getInt("cols", 4), per = cols * 5;
        int count = Math.max(1, (all.size() + per - 1) / per);
        page = Math.max(0, Math.min(page, count - 1));
        shown = all.subList(page * per, Math.min(all.size(), (page + 1) * per));
        home.setNumColumns(cols);
        library.setNumColumns(cols);
        home.setAdapter(new BaseAdapter() {
            public int getCount() { return shown.size(); }
            public Object getItem(int i) { return shown.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View old, ViewGroup parent) { return cell(shown.get(i)); }
        });
        StringBuilder mark = new StringBuilder();
        for (int i = 0; count > 1 && i < count; i++) mark.append(i == page ? "● " : "○ ");
        dots.setText(editing ? "Нажмите, чтобы убрать. «Назад»: готово" : mark);
        home.setVisibility(View.VISIBLE);
        hint.setVisibility(all.isEmpty() ? View.VISIBLE : View.GONE);
        dock.setVisibility(View.VISIBLE);
        renderWidgets();
        dockRow.removeAllViews();
        for (App a : saved("dock"))
            {
            View v = icon(a);
            if (editing) wobble(v, "dock", a.id);
            dockRow.addView(v, new LinearLayout.LayoutParams(0, -1, 1));
        }
    }

    private void turn(int step) {
        int before = page;
        page += step;
        render();
        if (page != before && prefs.getBoolean("anim", true)) {
            home.setTranslationX(step * home.getWidth());
            home.animate().translationX(0).setDuration(260).start();
        }
    }

    private View cell(String item) {
        View v;
        if (item.startsWith("F|")) {
            String[] f = item.split("\\|", 3);
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            box.setPadding(0, px(6), 0, px(6));
            GridLayout mini = new GridLayout(this);
            mini.setColumnCount(2);
            mini.setPadding(px(5), px(5), px(5), px(5));
            mini.setBackgroundColor(0x55FFFFFF);
            int n = 0;
            for (String id : f[2].split(";")) {
                if (!apps.containsKey(id) || n++ >= 4) continue;
                ImageView m = new ImageView(this);
                m.setImageDrawable(apps.get(id).icon);
                mini.addView(m, new ViewGroup.LayoutParams(px(22), px(22)));
            }
            box.addView(mini, new LinearLayout.LayoutParams(px(54), px(54)));
            box.addView(label(f[1], 12));
            box.setOnClickListener(x -> openFolder(item));
            v = box;
        } else v = icon(apps.get(item));
        v.setOnLongClickListener(x -> {
            x.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            x.startDragAndDrop(ClipData.newPlainText("", ""), new View.DragShadowBuilder(x), item, 0);
            return true;
        });
        if (editing) wobble(v, "home", item);
        return v;
    }

    private void drop(DragEvent e) {
        String from = (String) e.getLocalState();
        List<String> list = ids("home");
        int per = prefs.getInt("cols", 4) * 5;
        int pos = home.pointToPosition((int) e.getX(), (int) e.getY());
        String target = pos >= 0 && pos < shown.size() ? shown.get(pos) : null;
        boolean left = e.getX() < px(28) && page > 0, right = e.getX() > home.getWidth() - px(28);
        if (!left && !right && from.equals(target)) {
            if (from.startsWith("F|")) openFolder(from);
            else appMenu(home, apps.get(from));
            return;
        }
        float rel = 0;
        View child = target == null ? null : home.getChildAt(pos - home.getFirstVisiblePosition());
        if (child != null) rel = (e.getX() - child.getLeft()) / child.getWidth();
        if (!left && !right && child != null && rel > .25f && rel < .75f && !from.startsWith("F|")) {
            list.remove(from);
            String merged = target.startsWith("F|") ? target + ";" + from : "F|Папка|" + target + ";" + from;
            list.set(list.indexOf(target), merged);
        } else {
            list.remove(from);
            int at = left ? (page - 1) * per : (page + 1) * per;
            if (!left && !right && target != null) at = list.indexOf(target) + (rel > .5f ? 1 : 0);
            list.add(Math.max(0, Math.min(at, list.size())), from);
        }
        save("home", list);
        home.post(this::render);
    }

    private void replace(String old, String now, String extra) {
        List<String> list = ids("home");
        int i = list.indexOf(old);
        if (i < 0) return;
        list.set(i, now);
        if (extra != null) list.add(i + 1, extra);
        save("home", list);
        render();
    }

    private void openFolder(String item) {
        String[] f = item.split("\\|", 3);
        List<String> inside = new ArrayList<>(Arrays.asList(f[2].split(";")));
        GridView g = grid();
        g.setNumColumns(3);
        g.setBackgroundColor(0xFF202030);
        List<App> list = new ArrayList<>();
        for (String id : inside) if (apps.containsKey(id)) list.add(apps.get(id));
        g.setAdapter(new BaseAdapter() {
            public int getCount() { return list.size(); }
            public Object getItem(int i) { return list.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View old, ViewGroup parent) {
                App a = list.get(i);
                View v = icon(a);
                v.setOnLongClickListener(x -> {
                    inside.remove(a.id);
                    folder.dismiss();
                    String rest = inside.size() > 1 ? "F|" + f[1] + "|" + String.join(";", inside) : inside.get(0);
                    replace(item, rest, a.id);
                    return true;
                });
                return v;
            }
        });
        if (prefs.getBoolean("anim", true)) {
            g.setScaleX(.7f);
            g.setScaleY(.7f);
            g.setAlpha(0);
            g.animate().scaleX(1).scaleY(1).alpha(1).setDuration(320)
                .setInterpolator(new android.view.animation.OvershootInterpolator(1.2f)).start();
        }
        folder = new AlertDialog.Builder(this).setTitle(f[1]).setView(g)
            .setPositiveButton("Переименовать", (d, w) -> {
                EditText name = new EditText(this);
                name.setText(f[1]);
                new AlertDialog.Builder(this).setView(name).setPositiveButton("OK", (x, y) -> {
                    String t = name.getText().toString().replaceAll("[,|;]", "").trim();
                    if (!t.isEmpty()) replace(item, "F|" + t + "|" + f[2], null);
                }).show();
            }).show();
    }

    @Override protected void onStop() {
        super.onStop();
        host.stopListening();
        clearZoom();
        if (folder != null) folder.dismiss();
    }

    private void settings() {
        boolean anim = prefs.getBoolean("anim", true);
        int cols = prefs.getInt("cols", 4), size = prefs.getInt("size", 54), theme = prefs.getInt("theme", 0) & 3;
        String[] items = {"Тема: " + NAMES[theme], "Колонки: " + cols, "Размер иконок: " + size,
            "Анимации: " + (anim ? "вкл" : "выкл"), "Скопировать резервную копию", "Восстановить из буфера",
            "Стекло: " + GLASS[GlassView.profile], "Пакет иконок", "Добавить виджет", "Убрать виджеты", "Показать скрытые",
            "Свайп вверх: " + ACTIONS[prefs.getInt("g_up", 0)], "Свайп вниз: " + ACTIONS[prefs.getInt("g_down", 1)],
            "Часы и батарея: " + (prefs.getBoolean("card", false) ? "вкл" : "выкл"), "Ещё…"};
        new AlertDialog.Builder(this).setTitle("Настройки Liqua").setItems(items, (d, i) -> {
            ClipboardManager clip = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            SharedPreferences.Editor e = prefs.edit();
            if (i == 0) e.putInt("theme", (theme + 1) & 3);
            if (i == 1) e.putInt("cols", cols == 4 ? 5 : 4);
            if (i == 2) e.putInt("size", size >= 62 ? 46 : size + 8);
            if (i == 3) e.putBoolean("anim", !anim);
            if (i == 4) try {
                JSONObject backup = new JSONObject();
                backup.put("format", "liqua-settings-v1");
                backup.put("home", prefs.getString("home", ""));
                backup.put("dock", prefs.getString("dock", ""));
                backup.put("city", prefs.getString("city", ""));
                backup.put("theme", prefs.getInt("theme", 0));
                backup.put("cols", prefs.getInt("cols", 4));
                backup.put("size", prefs.getInt("size", 54));
                backup.put("anim", prefs.getBoolean("anim", true));
                backup.put("glass", prefs.getInt("glass", 0));
                backup.put("g_up", prefs.getInt("g_up", 0));
                backup.put("g_down", prefs.getInt("g_down", 1));
                backup.put("g_two", prefs.getInt("g_two", 2));
                backup.put("card", prefs.getBoolean("card", false));
                backup.put("accent", prefs.getInt("accent", 0));
                backup.put("wh", prefs.getInt("wh", 160));
                backup.put("music", prefs.getBoolean("music", false));
                clip.setPrimaryClip(ClipData.newPlainText("Liqua", backup.toString()));
                Toast.makeText(this, "Скопировано. Виджеты и выбранные обои не включены.", Toast.LENGTH_LONG).show();
            } catch (Exception x) {
                Toast.makeText(this, "Не удалось создать копию", Toast.LENGTH_SHORT).show();
            }
            if (i == 5) try {
                ClipData data = clip.getPrimaryClip();
                if (data == null || data.getItemCount() == 0) throw new IllegalArgumentException();
                JSONObject j = new JSONObject(data.getItemAt(0).coerceToText(this).toString());
                if (!"liqua-settings-v1".equals(j.optString("format"))) throw new IllegalArgumentException();
                e.putString("home", j.optString("home", ""))
                    .putString("dock", j.optString("dock", ""))
                    .putString("city", j.optString("city", ""))
                    .putInt("theme", j.optInt("theme", 0) & 3)
                    .putInt("cols", j.optInt("cols", 4) == 5 ? 5 : 4)
                    .putInt("size", Math.max(46, Math.min(62, j.optInt("size", 54))))
                    .putBoolean("anim", j.optBoolean("anim", true))
                    .putInt("glass", Math.max(0, Math.min(5, j.optInt("glass", 0))))
                    .putInt("g_up", Math.max(0, Math.min(3, j.optInt("g_up", 0))))
                    .putInt("g_down", Math.max(0, Math.min(3, j.optInt("g_down", 1))))
                    .putInt("g_two", Math.max(0, Math.min(3, j.optInt("g_two", 2))))
                    .putBoolean("card", j.optBoolean("card", false))
                    .putInt("accent", Math.max(0, Math.min(4, j.optInt("accent", 0))))
                    .putInt("wh", j.optInt("wh", 160) == 100 || j.optInt("wh", 160) == 240
                        ? j.optInt("wh", 160) : 160)
                    .putBoolean("music", j.optBoolean("music", false));
            } catch (Exception x) {
                Toast.makeText(this, "В буфере нет совместимой копии настроек Liqua", Toast.LENGTH_SHORT).show();
            }
            if (i == 6) {
                GlassView.profile = (GlassView.profile + 1) % 6;
                e.putInt("glass", GlassView.profile);
            }
            if (i == 9) {
                for (String w : ids("widgets")) host.deleteAppWidgetId(Integer.parseInt(w));
                e.remove("widgets");
            }
            if (i == 10) e.remove("hidden");
            if (i == 11) e.putInt("g_up", (prefs.getInt("g_up", 0) + 1) % 4);
            if (i == 12) e.putInt("g_down", (prefs.getInt("g_down", 1) + 1) % 4);
            if (i == 13) e.putBoolean("card", !prefs.getBoolean("card", false));
            e.apply();
            if (i == 14) more();
            if (i == 7) pickPack();
            if (i == 8) pickWidget();
            if (i == 10) load();
            wallpaper.invalidate();
            dock.invalidate();
            render();
            if (i < 4 || i == 6 || (i > 10 && i < 14)) settings();
        }).show();
    }

    private List<String> ids(String key) {
        List<String> out = new ArrayList<>(Arrays.asList(prefs.getString(key, "").split(",")));
        out.remove("");
        return out;
    }
    private void save(String key, List<String> v) {
        prefs.edit().putString(key, String.join(",", v)).apply();
    }
    private List<App> saved(String key) {
        List<App> out = new ArrayList<>();
        for (String id : ids(key)) if (apps.containsKey(id)) out.add(apps.get(id));
        return out;
    }

    private BaseAdapter adapter(List<App> list) {
        return new BaseAdapter() {
            public int getCount() { return list.size(); }
            public Object getItem(int i) { return list.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View old, ViewGroup parent) { return icon(list.get(i)); }
        };
    }

    private View icon(App a) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(px(2), px(6), px(2), px(6));
        ImageView image = new ImageView(this);
        image.setImageDrawable(a.icon);
        box.addView(image, new LinearLayout.LayoutParams(px(prefs.getInt("size", 54)), px(prefs.getInt("size", 54))));
        TextView name = label(a.label, 12);
        name.setSingleLine();
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        box.addView(name);
        box.setOnClickListener(v -> open(v, a));
        box.setOnLongClickListener(v -> { appMenu(v, a); return true; });
        return box;
    }

    private void appMenu(View v, App a) {
        v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        boolean onHome = ids("home").contains(a.id), inDock = ids("dock").contains(a.id);
        String[] items = {
            onHome ? "Убрать с экрана" : "На главный экран",
            inDock ? "Убрать из Dock" : "В Dock",
            "О приложении", "Удалить", "Скрыть",
            ids("fav").contains(a.id) ? "Убрать из избранного" : "В избранное"
        };
        new AlertDialog.Builder(this).setTitle(a.label).setItems(items, (d, i) -> {
            Uri uri = Uri.fromParts("package", a.pkg, null);
            if (i == 0) toggle("home", a.id, 500);
            else if (i == 1) toggle("dock", a.id, 4);
            else if (i == 2) startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri));
            else if (i == 3) startActivity(new Intent(Intent.ACTION_DELETE, uri));
            else if (i == 5) {
                toggle("fav", a.id, 500);
                if (library.getVisibility() == View.VISIBLE) filterLibrary();
            } else {
                List<String> h = ids("hidden");
                h.add(a.id);
                save("hidden", h);
                load();
            }
        }).show();
    }

    private void toggle(String key, String id, int max) {
        List<String> v = ids(key);
        v.removeIf(x -> !x.startsWith("F|") && !apps.containsKey(x));
        if (!v.remove(id)) {
            if (v.size() >= max) {
                Toast.makeText(this, "Нет свободного места", Toast.LENGTH_SHORT).show();
                return;
            }
            v.add(id);
        }
        save(key, v);
        if (library.getVisibility() != View.VISIBLE) render();
    }

    private void launcherMenu() {
        new AlertDialog.Builder(this).setItems(new String[]{"Настройки Android", "Повторить обучение", "Настройки Liqua",
            "Библиотека приложений", "Режим редактирования"}, (d, i) -> {
            if (i == 0) startActivity(new Intent(Settings.ACTION_SETTINGS));
            else if (i == 1) OnboardingView.show(this, wallpaper, true);
            else if (i == 2) settings();
            else if (i == 3) showLibrary(true);
            else {
                editing = true;
                render();
            }
        }).show();
    }

    private GridView grid() {
        GridView g = new GridView(this);
        g.setNumColumns(4);
        g.setVerticalSpacing(px(8));
        g.setPadding(px(8), px(16), px(8), px(16));
        return g;
    }
    private TextView label(String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        return t;
    }
    private int px(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
