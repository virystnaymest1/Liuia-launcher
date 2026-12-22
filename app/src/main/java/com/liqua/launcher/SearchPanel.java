package com.liqua.launcher; // замените на пакет проекта

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.graphics.Color;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;

/** Поиск по установленным приложениям. Нужен блок <queries> в манифесте. */
public class SearchPanel extends LinearLayout {
    private final List<ResolveInfo> all = new ArrayList<>(), found = new ArrayList<>();
    private final ArrayAdapter<String> names;
    private final EditText input;
    private final Button contactsButton;

    public static void show(Activity a) {
        ViewGroup root = a.findViewById(android.R.id.content);
        if (root.findViewWithTag("search") != null) return;
        SearchPanel p = new SearchPanel(a);
        p.setTag("search");
        root.addView(p, new ViewGroup.LayoutParams(-1, -1));
        p.input.requestFocus();
        p.input.post(() -> ((InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE))
            .showSoftInput(p.input, 0));
    }

    private SearchPanel(Activity a) {
        super(a);
        setOrientation(VERTICAL);
        setBackgroundColor(0xEE101018);
        setClickable(true);
        setFitsSystemWindows(true);

        Button close = new Button(a);
        close.setText("Закрыть");
        close.setOnClickListener(v -> close());
        input = new EditText(a);
        input.setHint("Поиск приложений");
        input.setSingleLine();
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.GRAY);
        ListView list = new ListView(a);
        names = new ArrayAdapter<String>(a, android.R.layout.simple_list_item_1) {
            @Override public View getView(int i, View old, ViewGroup parent) {
                TextView t = (TextView) super.getView(i, old, parent);
                t.setTextColor(Color.WHITE);
                return t;
            }
        };
        list.setAdapter(names);
        addView(close);
        addView(input);
        SharedPreferences prefs = a.getSharedPreferences("liqua", Context.MODE_PRIVATE);
        Button history = new Button(a);
        history.setText("История поиска");
        history.setOnClickListener(v -> {
            String[] items = prefs.getString("history", "").split("\n");
            new android.app.AlertDialog.Builder(a).setItems(items, (d, i) -> input.setText(items[i]))
                .setNegativeButton("Очистить", (d, w) -> prefs.edit().remove("history").apply()).show();
        });
        addView(history);
        contactsButton = new Button(a);
        contactsButton.setText("Искать в контактах");
        contactsButton.setOnClickListener(v -> contacts(a));
        addView(contactsButton);
        addView(list, new LayoutParams(-1, 0, 1));

        PackageManager pm = a.getPackageManager();
        list.setOnItemClickListener((l, v, i, id) -> {
            ActivityInfo info = found.get(i).activityInfo;
            try {
                a.startActivity(new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(info.packageName, info.name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                String q = input.getText().toString().trim();
                if (!q.isEmpty()) {
                    List<String> h = new ArrayList<>(Arrays.asList(prefs.getString("history", "").split("\n")));
                    h.remove(q);
                    h.remove("");
                    h.add(0, q);
                    prefs.edit().putString("history", String.join("\n", h.subList(0, Math.min(10, h.size())))).apply();
                }
                close();
            } catch (Exception e) {
                Toast.makeText(a, "Не удалось открыть", Toast.LENGTH_SHORT).show();
            }
        });
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int x, int y, int z) {}
            public void onTextChanged(CharSequence s, int x, int y, int z) { filter(pm); }
            public void afterTextChanged(Editable e) {}
        });
        // Список грузим не в главном потоке
        new Thread(() -> {
            List<ResolveInfo> r = pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
            Collections.sort(r, new ResolveInfo.DisplayNameComparator(pm));
            post(() -> { all.addAll(r); filter(pm); });
        }).start();
    }

    private void contacts(Activity a) {
        String permission = android.Manifest.permission.READ_CONTACTS;
        if (a.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(new String[]{permission}, 4);
            return;
        }
        final String query = input.getText().toString().trim();
        contactsButton.setEnabled(false);
        contactsButton.setText("Ищу контакты…");
        new Thread(() -> {
            List<String> shown = new ArrayList<>();
            List<android.net.Uri> links = new ArrayList<>();
            android.net.Uri uri = android.net.Uri.withAppendedPath(
                android.provider.ContactsContract.Contacts.CONTENT_FILTER_URI,
                android.net.Uri.encode(query));
            if (query.isEmpty()) uri = android.provider.ContactsContract.Contacts.CONTENT_URI;
            try (android.database.Cursor c = a.getContentResolver().query(uri,
                    new String[]{"_id", "display_name"}, null, null, "display_name")) {
                while (c != null && c.moveToNext() && shown.size() < 30) {
                    shown.add(String.valueOf(c.getString(1)));
                    links.add(android.content.ContentUris.withAppendedId(
                        android.provider.ContactsContract.Contacts.CONTENT_URI, c.getLong(0)));
                }
            } catch (Exception ignored) {}
            final List<String> results = shown;
            final List<android.net.Uri> contactUris = links;
            post(() -> {
                contactsButton.setEnabled(true);
                contactsButton.setText("Искать в контактах");
                new android.app.AlertDialog.Builder(a).setTitle(results.isEmpty() ? "Ничего не найдено" : "Контакты")
                    .setItems(results.toArray(new String[0]), (d, i) ->
                        a.startActivity(new Intent(Intent.ACTION_VIEW, contactUris.get(i)))).show();
            });
        }, "Liqua-Contacts").start();
    }

    private void filter(PackageManager pm) {
        String q = input.getText().toString().trim().toLowerCase();
        found.clear();
        names.clear();
        String hidden = getContext().getSharedPreferences("liqua", Context.MODE_PRIVATE).getString("hidden", "");
        for (ResolveInfo r : all) {
            String id = new ComponentName(r.activityInfo.packageName, r.activityInfo.name).flattenToString();
            if (Arrays.asList(hidden.split(",")).contains(id)) continue;
            String label = r.loadLabel(pm).toString();
            if (label.toLowerCase().contains(q)) { found.add(r); names.add(label); }
        }
    }

    private void close() {
        ((InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE))
            .hideSoftInputFromWindow(getWindowToken(), 0);
        ViewGroup p = (ViewGroup) getParent();
        if (p != null) p.removeView(this);
    }
}
