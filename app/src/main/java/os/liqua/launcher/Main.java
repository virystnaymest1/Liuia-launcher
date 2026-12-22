package os.liqua.launcher;

import android.app.*;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.view.animation.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class Main extends Activity {
    private final List<ResolveInfo> all = new ArrayList<>(), shown = new ArrayList<>();
    private SharedPreferences p;
    private GridView grid;
    private TextView settings, count;
    private EditText search;
    private BaseAdapter adapter;
    private float k;
    private FrameLayout root;
    private LinearLayout content;
    private Bitmap frost;

    private int dp(float v) { return (int)(v * k + .5f); }
    private int pref(String key, int fallback) { return p.getInt(key, fallback); }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        p = getSharedPreferences("p", 0);
        k = getResources().getDisplayMetrics().density;
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR * 0);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
        loadApps();
        build();
    }

    @Override protected void onResume() {
        super.onResume();
        if (root != null) {
            filter();
            animateEntrance();
        }
    }

    private void loadApps() {
        all.clear();
        all.addAll(getPackageManager().queryIntentActivities(
            new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0));
        Collections.sort(all, new ResolveInfo.DisplayNameComparator(getPackageManager()));
    }

    private void build() {
        root = new FrameLayout(this);
        int wall = Math.min(2, Math.max(0, pref("wall", 0)));
        android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(dm);
        Bitmap wallpaper = Glass.wallpaper(dm.widthPixels, dm.heightPixels, wall);
        ImageView background = new ImageView(this);
        background.setScaleType(ImageView.ScaleType.CENTER_CROP);
        background.setImageBitmap(wallpaper);
        root.addView(background, new FrameLayout.LayoutParams(-1, -1));
        int blur = Math.max(1, pref("blur", 4));
        frost = Bitmap.createScaledBitmap(
            Bitmap.createScaledBitmap(wallpaper, Math.max(1, dm.widthPixels / blur),
                Math.max(1, dm.heightPixels / blur), true), dm.widthPixels, dm.heightPixels, true);

        View shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x44020a18, 0x11020a18, 0x66020a18}));
        root.addView(shade, new FrameLayout.LayoutParams(-1, -1));

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(48), dp(18), dp(12));
        content.setClipChildren(false);
        content.setClipToPadding(false);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(22), dp(17), dp(22), dp(18));
        header.setBackground(glass(header, dp(30), .10f));
        TextView greeting = label("LIQUA  /  YOUR SPACE", 10, 0xffe6f4ff);
        greeting.setLetterSpacing(.18f);
        greeting.setGravity(Gravity.START);
        header.addView(greeting);
        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("h:mm");
        clock.setFormat24Hour("HH:mm");
        clock.setTextSize(54);
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        clock.setTextColor(Color.WHITE);
        clock.setShadowLayer(dp(12), 0, dp(2), 0x55000000);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.topMargin = dp(1);
        header.addView(clock, cp);
        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEEE, d MMMM");
        date.setFormat24Hour("EEEE, d MMMM");
        date.setTextSize(13);
        date.setTextColor(0xffe1efff);
        header.addView(date);
        content.addView(header, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout searchWrap = new LinearLayout(this);
        searchWrap.setGravity(Gravity.CENTER_VERTICAL);
        searchWrap.setPadding(dp(16), 0, dp(14), 0);
        searchWrap.setBackground(glass(searchWrap, dp(23), .12f));
        TextView mag = label("⌕", 25, 0xfff4f9ff);
        searchWrap.addView(mag);
        search = new EditText(this);
        search.setSingleLine(true);
        search.setTextSize(15);
        search.setTextColor(Color.WHITE);
        search.setHintTextColor(0xbbeaf2ff);
        search.setHint("Найти приложение");
        search.setSelectAllOnFocus(false);
        search.setPadding(dp(10), dp(14), dp(4), dp(14));
        search.setBackgroundColor(Color.TRANSPARENT);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int st,int c,int a) {}
            public void onTextChanged(CharSequence s,int st,int before,int count) { filter(); }
            public void afterTextChanged(Editable e) {}
        });
        searchWrap.addView(search, new LinearLayout.LayoutParams(0, -2, 1));
        TextView clear = label("×", 23, 0xffdcecff);
        clear.setPadding(dp(8), dp(5), dp(2), dp(5));
        clear.setOnClickListener(v -> search.setText(""));
        searchWrap.addView(clear);
        LinearLayout.LayoutParams swp = new LinearLayout.LayoutParams(-1, -2);
        swp.topMargin = dp(15);
        content.addView(searchWrap, swp);

        LinearLayout section = new LinearLayout(this);
        section.setGravity(Gravity.CENTER_VERTICAL);
        section.setPadding(dp(5), dp(17), dp(5), dp(8));
        TextView title = label("ПРИЛОЖЕНИЯ", 11, 0xffe7f2ff);
        title.setLetterSpacing(.16f);
        section.addView(title);
        View spacer = new View(this);
        section.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1));
        count = label("", 11, 0xffc9ddf2);
        section.addView(count);
        content.addView(section);

        grid = new GridView(this);
        grid.setNumColumns(Math.max(3, Math.min(6, pref("cols", 4))));
        grid.setVerticalSpacing(dp(17));
        grid.setHorizontalSpacing(dp(5));
        grid.setSelector(android.R.color.transparent);
        grid.setClipToPadding(false);
        grid.setPadding(dp(1), dp(5), dp(1), dp(8));
        adapter = new Apps();
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((g, v, pos, id) -> open((ViewGroup)v, shown.get(pos)));
        content.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout dock = new LinearLayout(this);
        dock.setGravity(Gravity.CENTER);
        dock.setPadding(dp(8), dp(7), dp(8), dp(7));
        dock.setBackground(glass(dock, dp(27), .16f));
        TextView hint = label("Долгое нажатие — настройки", 12, 0xffedf5ff);
        hint.setGravity(Gravity.CENTER);
        dock.addView(hint, new LinearLayout.LayoutParams(0, dp(44), 1));
        TextView gear = label("⚙", 22, Color.WHITE);
        gear.setGravity(Gravity.CENTER);
        gear.setBackground(pill());
        dock.addView(gear, new LinearLayout.LayoutParams(dp(48), dp(44)));
        gear.setOnClickListener(v -> openSettings());
        dock.setOnLongClickListener(v -> { openSettings(); return true; });
        LinearLayout.LayoutParams dpock = new LinearLayout.LayoutParams(-1, -2);
        dpock.bottomMargin = dp(5);
        content.addView(dock, dpock);
        root.addView(content, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        content.setOnLongClickListener(v -> { openSettings(); return true; });
        grid.setOnItemLongClickListener((parent, view, position, id) -> { openSettings(); return true; });
        filter();
        animateEntrance();
    }

    private GradientDrawable pill() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x33ffffff);
        d.setCornerRadius(dp(18));
        d.setStroke(dp(1), 0x55ffffff);
        return d;
    }

    private android.graphics.drawable.Drawable glass(View v, int radius, float alpha) {
        return new Glass(v, frost, radius, alpha + pref("a", 22) / 500f);
    }

    private TextView label(String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setShadowLayer(dp(5), 0, dp(1), 0x44000000);
        return t;
    }

    private void animateEntrance() {
        if (content == null) return;
        boolean reduce = android.provider.Settings.Global.getFloat(
            getContentResolver(), "animator_duration_scale", 1f) == 0f;
        content.animate().cancel();
        if (reduce) { content.setAlpha(1f); content.setScaleX(1f); content.setScaleY(1f); return; }
        content.setAlpha(0f);
        content.setTranslationY(dp(22));
        content.setScaleX(.975f);
        content.setScaleY(.975f);
        content.animate().alpha(1f).translationY(0).scaleX(1f).scaleY(1f)
            .setDuration(pref("ms", 280) + 120L)
            .setInterpolator(new DecelerateInterpolator(1.7f)).start();
        grid.post(() -> {
            for (int i = 0; i < grid.getChildCount(); i++) {
                View child = grid.getChildAt(i);
                child.setAlpha(0f);
                child.setTranslationY(dp(12));
                child.animate().alpha(1f).translationY(0)
                    .setStartDelay(Math.min(240, i * 18L)).setDuration(260)
                    .setInterpolator(new DecelerateInterpolator()).start();
            }
        });
    }

    private void filter() {
        if (search == null || adapter == null) return;
        String q = search.getText().toString().toLowerCase(Locale.ROOT).trim();
        shown.clear();
        for (ResolveInfo r : all)
            if (r.loadLabel(getPackageManager()).toString().toLowerCase(Locale.ROOT).contains(q)) shown.add(r);
        adapter.notifyDataSetChanged();
        if (count != null) count.setText(shown.size() + " / " + all.size());
    }

    private void openSettings() {
        startActivity(new Intent(this, Prefs.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private void open(ViewGroup cell, ResolveInfo r) {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(r.activityInfo.packageName, r.activityInfo.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        View icon = cell.getChildAt(0);
        int mode = pref("anim", 0);
        int w = Math.max(1, icon.getWidth()), h = Math.max(1, icon.getHeight());
        ActivityOptions options = mode == 0 ? ActivityOptions.makeScaleUpAnimation(icon, 0, 0, w, h)
            : mode == 1 ? ActivityOptions.makeClipRevealAnimation(icon, 0, 0, w, h)
            : mode == 2 ? ActivityOptions.makeCustomAnimation(this, android.R.anim.slide_in_left, android.R.anim.slide_out_right)
            : ActivityOptions.makeCustomAnimation(this, android.R.anim.fade_in, android.R.anim.fade_out);
        if (mode == 4) {
            icon.animate().scaleX(1.28f).scaleY(1.28f).alpha(0f)
                .setDuration(pref("ms", 280)).setInterpolator(new AccelerateInterpolator())
                .withEndAction(() -> { start(i, options); icon.setScaleX(1f); icon.setScaleY(1f); icon.setAlpha(1f); });
        } else {
            icon.animate().scaleX(.92f).scaleY(.92f).setDuration(90)
                .withEndAction(() -> { start(i, options); icon.setScaleX(1f); icon.setScaleY(1f); });
        }
    }

    private void start(Intent i, ActivityOptions options) {
        try { startActivity(i, options.toBundle()); }
        catch (Exception e) { Toast.makeText(this, "Не удалось открыть приложение", Toast.LENGTH_SHORT).show(); }
    }

    @Override public void onBackPressed() {
        if (search != null && search.length() > 0) { search.setText(""); return; }
        super.onBackPressed();
    }

    private class Apps extends BaseAdapter {
        public int getCount() { return shown.size(); }
        public Object getItem(int i) { return shown.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int i, View old, ViewGroup parent) {
            LinearLayout cell = (LinearLayout)old;
            if (cell == null) {
                cell = new LinearLayout(Main.this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setPadding(dp(2), dp(3), dp(2), dp(3));
                int s = dp(pref("size", 56));
                FrameLayout tile = new FrameLayout(Main.this);
                GradientDrawable shape = new GradientDrawable();
                shape.setColor(0x2affffff);
                shape.setCornerRadius(dp(21));
                shape.setStroke(dp(1), 0x66ffffff);
                tile.setBackground(shape);
                tile.setElevation(dp(5));
                ImageView icon = new ImageView(Main.this);
                icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
                int inset = dp(10);
                FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(-1, -1);
                ip.setMargins(inset, inset, inset, inset);
                tile.addView(icon, ip);
                cell.addView(tile, new LinearLayout.LayoutParams(s + dp(10), s + dp(10)));
                TextView name = label("", 11, 0xfff5f8ff);
                name.setGravity(Gravity.CENTER);
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                name.setPadding(0, dp(5), 0, 0);
                cell.addView(name);
            }
            ResolveInfo r = shown.get(i);
            ((ImageView)((ViewGroup)cell.getChildAt(0)).getChildAt(0)).setImageDrawable(r.loadIcon(getPackageManager()));
            TextView name = (TextView)cell.getChildAt(1);
            name.setText(r.loadLabel(getPackageManager()));
            name.setVisibility(pref("names", 1) == 1 ? View.VISIBLE : View.GONE);
            return cell;
        }
    }
}
