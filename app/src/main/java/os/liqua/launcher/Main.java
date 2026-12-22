package os.liqua.launcher;

import android.app.*;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.*;
import android.util.DisplayMetrics;
import android.view.*;
import android.view.animation.*;
import android.widget.*;
import java.util.*;

public class Main extends Activity {
    private final List<ResolveInfo> all = new ArrayList<>(), shown = new ArrayList<>();
    private SharedPreferences p;
    private GridView grid;
    private TextView button;
    private EditText search;
    private BaseAdapter adapter;
    private float k;

    private int dp(int v) { return (int) (v * k); }

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = getSharedPreferences("p", 0);
        k = getResources().getDisplayMetrics().density;
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    protected void onResume() {
        super.onResume();
        build();
    }

    private void build() {
        int wall = p.getInt("wall", 0);
        float a = p.getInt("a", 22) / 100f;
        Bitmap frost = null;
        FrameLayout root = new FrameLayout(this);
        if (wall < 3) {
            DisplayMetrics m = new DisplayMetrics();
            getWindowManager().getDefaultDisplay().getRealMetrics(m);
            Bitmap bm = Glass.wallpaper(m.widthPixels, m.heightPixels, wall);
            ImageView back = new ImageView(this);
            back.setScaleType(ImageView.ScaleType.FIT_XY);
            back.setImageBitmap(bm);
            root.addView(back, -1, -1);
            int n = Math.max(1, p.getInt("blur", 4));
            frost = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(bm, m.widthPixels / n, m.heightPixels / n, true),
                m.widthPixels, m.heightPixels, true);
        }
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(44), dp(16), 0);
        col.setFocusableInTouchMode(true);

        LinearLayout clock = new LinearLayout(this);
        clock.setOrientation(LinearLayout.VERTICAL);
        clock.setPadding(dp(22), dp(10), dp(22), dp(14));
        clock.addView(time("HH:mm", 52));
        clock.addView(time("EEEE, d MMMM", 16));
        clock.setBackground(new Glass(clock, frost, dp(28), a));
        clock.setOnLongClickListener(v -> { showButton(); return true; });
        col.addView(clock, -1, -2);

        search = new EditText(this);
        search.setHint("Поиск");
        search.setSingleLine();
        search.setTextColor(Color.WHITE);
        search.setHintTextColor(0xccffffff);
        search.setPadding(dp(18), dp(12), dp(18), dp(12));
        search.setBackground(new Glass(search, frost, dp(22), a));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int x, int y, int z) { }
            public void onTextChanged(CharSequence s, int x, int y, int z) { filter(); }
            public void afterTextChanged(Editable e) { }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.setMargins(0, dp(12), 0, dp(12));
        col.addView(search, sp);

        grid = new GridView(this);
        grid.setNumColumns(p.getInt("cols", 4));
        grid.setVerticalSpacing(dp(18));
        grid.setSelector(android.R.color.transparent);
        grid.setClipToPadding(false);
        grid.setPadding(0, dp(4), 0, dp(130));
        adapter = new Apps();
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((g, v, pos, id) -> open(((ViewGroup) v).getChildAt(0), shown.get(pos)));
        GestureDetector gestures = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            public boolean onDown(MotionEvent e) { hideButton(); return false; }
            public void onLongPress(MotionEvent e) {
                if (grid.pointToPosition((int) e.getX(), (int) e.getY()) == AdapterView.INVALID_POSITION) showButton();
            }
        });
        grid.setOnTouchListener((v, e) -> { gestures.onTouchEvent(e); return false; });
        col.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(col, -1, -1);

        button = text("Настройки лаунчера", 16);
        button.setPadding(dp(30), dp(16), dp(30), dp(16));
        button.setBackground(new Glass(button, frost, dp(26), a + .1f));
        button.setVisibility(View.INVISIBLE);
        button.setOnClickListener(v -> startActivity(new Intent(this, Prefs.class)));
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        bp.bottomMargin = dp(48);
        root.addView(button, bp);
        setContentView(root);

        all.clear();
        all.addAll(getPackageManager().queryIntentActivities(
            new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0));
        Collections.sort(all, new ResolveInfo.DisplayNameComparator(getPackageManager()));
        filter();

        col.setAlpha(0f);
        col.setScaleX(.92f);
        col.setScaleY(.92f);
        col.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(p.getInt("ms", 250) + 150)
            .setInterpolator(new OvershootInterpolator())
            .withEndAction(() -> { clock.invalidate(); search.invalidate(); });
    }

    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setShadowLayer(4, 0, 1, 0x66000000);
        return t;
    }

    private TextClock time(String format, int size) {
        TextClock t = new TextClock(this);
        t.setFormat12Hour(format);
        t.setFormat24Hour(format);
        t.setTextSize(size);
        t.setTextColor(Color.WHITE);
        return t;
    }

    private void filter() {
        String q = search.getText().toString().toLowerCase();
        shown.clear();
        for (ResolveInfo r : all)
            if (r.loadLabel(getPackageManager()).toString().toLowerCase().contains(q)) shown.add(r);
        adapter.notifyDataSetChanged();
    }

    private void showButton() {
        if (button.getVisibility() == View.VISIBLE) return;
        button.setVisibility(View.VISIBLE);
        button.setTranslationY(dp(140));
        button.animate().translationY(0).setDuration(350).setInterpolator(new OvershootInterpolator())
            .withEndAction(button::invalidate);
        button.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
    }

    private void hideButton() { button.setVisibility(View.INVISIBLE); }

    private void reset() {
        hideButton();
        search.setText("");
        grid.smoothScrollToPosition(0);
    }

    protected void onNewIntent(Intent i) { super.onNewIntent(i); reset(); }

    public void onBackPressed() { reset(); }

    private void open(View icon, ResolveInfo r) {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(r.activityInfo.packageName, r.activityInfo.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        int mode = p.getInt("anim", 0), w = icon.getWidth(), h = icon.getHeight();
        ActivityOptions o = mode == 0 ? ActivityOptions.makeScaleUpAnimation(icon, 0, 0, w, h)
            : mode == 1 ? ActivityOptions.makeClipRevealAnimation(icon, 0, 0, w, h)
            : mode == 2 ? ActivityOptions.makeCustomAnimation(this, android.R.anim.slide_in_left, android.R.anim.slide_out_right)
            : ActivityOptions.makeCustomAnimation(this, android.R.anim.fade_in, android.R.anim.fade_out);
        if (mode == 4) {
            icon.animate().scaleX(1.8f).scaleY(1.8f).alpha(0f).setDuration(p.getInt("ms", 250))
                .setInterpolator(new AccelerateInterpolator())
                .withEndAction(() -> { start(i, o); icon.setScaleX(1f); icon.setScaleY(1f); icon.setAlpha(1f); });
        } else start(i, o);
    }

    private void start(Intent i, ActivityOptions o) {
        try {
            startActivity(i, o.toBundle());
        } catch (Exception e) {
            Toast.makeText(this, "Не удалось открыть", Toast.LENGTH_SHORT).show();
        }
    }

    private class Apps extends BaseAdapter {
        public int getCount() { return shown.size(); }
        public Object getItem(int i) { return shown.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int i, View old, ViewGroup parent) {
            LinearLayout cell = (LinearLayout) old;
            if (cell == null) {
                cell = new LinearLayout(Main.this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                int s = dp(p.getInt("size", 56));
                ImageView icon = new ImageView(Main.this);
                icon.setPadding(s / 10, s / 10, s / 10, s / 10);
                GradientDrawable tile = new GradientDrawable();
                tile.setColor(Color.argb(p.getInt("a", 22) * 255 / 100, 255, 255, 255));
                tile.setStroke(2, 0x66ffffff);
                tile.setCornerRadius(s * .3f);
                icon.setBackground(tile);
                cell.addView(icon, s, s);
                TextView name = text("", 12);
                name.setSingleLine();
                name.setEllipsize(TextUtils.TruncateAt.END);
                name.setVisibility(p.getInt("names", 1) == 1 ? View.VISIBLE : View.GONE);
                cell.addView(name);
            }
            ResolveInfo r = shown.get(i);
            ((ImageView) cell.getChildAt(0)).setImageDrawable(r.loadIcon(getPackageManager()));
            ((TextView) cell.getChildAt(1)).setText(r.loadLabel(getPackageManager()));
            return cell;
        }
    }
}