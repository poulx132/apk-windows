package com.poulx.windows;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.net.Uri;
import android.graphics.drawable.*;
import android.webkit.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
    private FrameLayout desk, wins;
    private LinearLayout tabs;
    private View pad, home;
    private TextView cursor;
    private SharedPreferences pref;
    private PackageManager pm;

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        pm = getPackageManager();
        pref = getSharedPreferences("desk", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF1687D9, 0xFF064A93, 0xFF021F4D}));
        desk = new FrameLayout(this);
        FrameLayout area = new FrameLayout(this);
        area.addView(desk, -1, -1);
        wins = new FrameLayout(this);
        area.addView(wins, -1, -1);
        root.addView(area, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(0xFF10243F);
        Button add = new Button(this);
        add.setText("⊞");
        add.setTextSize(20);
        add.setOnClickListener(this::startMenu);
        bar.addView(add);
        tabs = new LinearLayout(this);
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.addView(tabs);
        bar.addView(scroll, new LinearLayout.LayoutParams(0, -1, 1));
        TextClock clock = new TextClock(this);
        clock.setTextColor(Color.WHITE);
        clock.setFormat12Hour("HH:mm\ndd/MM/yyyy");
        clock.setFormat24Hour("HH:mm\ndd/MM/yyyy");
        clock.setTextSize(11);
        clock.setGravity(Gravity.RIGHT);
        clock.setPadding(0, 0, dp(12), 0);
        bar.addView(clock);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(bar, -1, dp(48));
        FrameLayout screen = new FrameLayout(this);
        screen.addView(root, -1, -1);
        addCursor(screen, root);
        setContentView(screen);
        home = root;
        desk.setOnLongClickListener(v -> { startMenu(v); return true; });
        wallpaper();
        desk.post(this::draw);
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override public void onBackPressed() { }

    private void startMenu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        String[] items = {"Tambah aplikasi", "Jendela web", "Kursor hidup/mati",
                "Rapikan ikon", "Ganti wallpaper", "Aktifkan mengambang (Shizuku)"};
        for (int i = 0; i < items.length; i++) m.getMenu().add(0, i, i, items[i]);
        m.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 0: pickApp(); break;
                case 1: askUrl(); break;
                case 2: toggleCursor(); break;
                case 3:
                    SharedPreferences.Editor ed = pref.edit();
                    for (String pkg : saved()) ed.remove(pkg + ".x").remove(pkg + ".y");
                    ed.apply();
                    draw();
                    break;
                case 5: enableFreeform(); break;
                default:
                    startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), 1);
            }
            return true;
        });
        m.show();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (request != 1 || result != RESULT_OK || data == null) return;
        getContentResolver().takePersistableUriPermission(data.getData(),
                Intent.FLAG_GRANT_READ_URI_PERMISSION);
        pref.edit().putString("wall", data.getData().toString()).apply();
        wallpaper();
    }

    private void wallpaper() {
        String u = pref.getString("wall", null);
        if (u == null) return;
        try (java.io.InputStream in = getContentResolver().openInputStream(Uri.parse(u))) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 2;
            Bitmap b = BitmapFactory.decodeStream(in, null, o);
            if (b != null) home.setBackground(new BitmapDrawable(getResources(), b));
        } catch (Exception ignored) { }
    }

    private boolean shizukuReady() {
        try {
            return Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Exception e) { return false; }
    }

    private void enableFreeform() {
        if (!Shizuku.pingBinder()) {
            toast("Shizuku belum berjalan. Buka aplikasi Shizuku lalu tekan Start.");
        } else if (!shizukuReady()) {
            Shizuku.requestPermission(2);
            toast("Izinkan akses, lalu pilih menu ini sekali lagi.");
        } else {
            shell("settings put global enable_freeform_support 1 && "
                    + "settings put global force_resizable_activities 1 && "
                    + "echo Selesai. Restart HP, lalu jalankan Shizuku lagi.");
        }
    }

    private void shell(String command) {
        new Thread(() -> {
            String result;
            try {
                java.lang.reflect.Method m = Shizuku.class.getDeclaredMethod(
                        "newProcess", String[].class, String[].class, String.class);
                m.setAccessible(true);
                java.lang.Process p = (java.lang.Process) m.invoke(null,
                        new String[]{"sh", "-c", "(" + command + ") 2>&1"}, null, null);
                Scanner out = new Scanner(p.getInputStream()).useDelimiter("\\A");
                result = out.hasNext() ? out.next().trim() : "";
                p.waitFor();
            } catch (Exception e) { result = "Error: " + e; }
            String text = result;
            if (text.contains("Error") || text.startsWith("Selesai")) runOnUiThread(() -> toast(text));
        }).start();
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    private Button button(String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(0, 0, 0, 0);
        b.setOnClickListener(click);
        return b;
    }

    private void askUrl() {
        EditText in = new EditText(this);
        in.setSingleLine();
        in.setText("https://www.google.com");
        new AlertDialog.Builder(this).setTitle("Buka situs di jendela").setView(in)
                .setPositiveButton("Buka", (d, w) -> {
                    String u = in.getText().toString().trim();
                    openWindow(u.startsWith("http") ? u : "https://" + u);
                }).show();
    }

    private void openWindow(String url) {
        LinearLayout win = new LinearLayout(this);
        win.setOrientation(LinearLayout.VERTICAL);
        win.setBackgroundColor(Color.WHITE);
        win.setElevation(dp(8));
        LinearLayout title = new LinearLayout(this);
        TextView name = new TextView(this);
        name.setText(Uri.parse(url).getHost());
        name.setTextColor(Color.BLACK);
        name.setSingleLine();
        name.setGravity(Gravity.CENTER_VERTICAL);
        name.setPadding(dp(8), 0, 0, 0);
        title.addView(name, new LinearLayout.LayoutParams(0, -1, 1));
        WebView web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient());
        web.loadUrl(url);
        Button tab = button(name.getText().toString(), v -> {
            win.setVisibility(View.VISIBLE);
            win.bringToFront();
        });
        float[] old = new float[4];
        boolean[] big = new boolean[1];
        title.addView(button("─", v -> win.setVisibility(View.GONE)), dp(40), -1);
        title.addView(button("☐", v -> {
            ViewGroup.LayoutParams p = win.getLayoutParams();
            if (!big[0]) {
                old[0] = win.getX(); old[1] = win.getY(); old[2] = p.width; old[3] = p.height;
                win.setX(0); win.setY(0);
                p.width = wins.getWidth(); p.height = wins.getHeight();
            } else {
                win.setX(old[0]); win.setY(old[1]);
                p.width = (int) old[2]; p.height = (int) old[3];
            }
            big[0] = !big[0];
            win.setLayoutParams(p);
            win.bringToFront();
        }), dp(40), -1);
        title.addView(button("✕", v -> {
            wins.removeView(win);
            tabs.removeView(tab);
            web.destroy();
        }), dp(40), -1);
        win.addView(title, -1, dp(36));
        win.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView grip = new TextView(this);
        grip.setText("◢ ");
        grip.setTextColor(Color.BLACK);
        grip.setGravity(Gravity.RIGHT);
        win.addView(grip, -1, dp(24));
        wins.addView(win, new FrameLayout.LayoutParams(
                Math.min(dp(320), wins.getWidth()), Math.min(dp(280), wins.getHeight())));
        win.setX(dp(16));
        win.setY(dp(16));
        tabs.addView(tab, dp(96), -1);
        float[] s = new float[4];
        name.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                win.bringToFront();
                s[0] = e.getRawX() - win.getX();
                s[1] = e.getRawY() - win.getY();
            } else if (e.getAction() == MotionEvent.ACTION_MOVE && !big[0]) {
                win.setX(Math.max(0, Math.min(wins.getWidth() - dp(60), e.getRawX() - s[0])));
                win.setY(Math.max(0, Math.min(wins.getHeight() - dp(36), e.getRawY() - s[1])));
            }
            return true;
        });
        grip.setOnTouchListener((v, e) -> {
            ViewGroup.LayoutParams p = win.getLayoutParams();
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                s[2] = p.width - e.getRawX();
                s[3] = p.height - e.getRawY();
            } else if (e.getAction() == MotionEvent.ACTION_MOVE && !big[0]) {
                p.width = (int) Math.max(dp(200), s[2] + e.getRawX());
                p.height = (int) Math.max(dp(140), s[3] + e.getRawY());
                win.setLayoutParams(p);
            }
            return true;
        });
    }

    private void addCursor(FrameLayout screen, View target) {
        TextView touch = new TextView(this);
        touch.setText("Touchpad\nketuk = klik\ntahan lalu geser = seret");
        touch.setGravity(Gravity.CENTER);
        touch.setTextColor(Color.WHITE);
        touch.setBackgroundColor(0x99000000);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(dp(180), dp(130), Gravity.RIGHT | Gravity.BOTTOM);
        p.setMargins(0, 0, dp(8), dp(56));
        screen.addView(touch, p);
        cursor = new TextView(this);
        cursor.setText("➤");
        cursor.setRotation(-135);
        cursor.setTextSize(22);
        cursor.setTextColor(Color.WHITE);
        cursor.setShadowLayer(4, 0, 0, Color.BLACK);
        cursor.setIncludeFontPadding(false);
        screen.addView(cursor, -2, -2);
        cursor.setX(dp(100));
        cursor.setY(dp(100));
        pad = touch;
        pad.setVisibility(View.GONE);
        cursor.setVisibility(View.GONE);
        float[] s = new float[4];
        boolean[] f = new boolean[2]; // bergerak, menyeret
        long[] t = new long[1];
        touch.setOnTouchListener((v, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                s[0] = s[2] = e.getX(); s[1] = s[3] = e.getY();
                f[0] = f[1] = false;
            } else if (a == MotionEvent.ACTION_MOVE) {
                if (!f[0] && Math.hypot(e.getX() - s[2], e.getY() - s[3]) > dp(6)) {
                    f[0] = true;
                    if (e.getEventTime() - e.getDownTime() > 400) {
                        f[1] = true;
                        t[0] = SystemClock.uptimeMillis();
                        send(target, t[0], MotionEvent.ACTION_DOWN);
                    }
                }
                cursor.setX(Math.max(0, Math.min(screen.getWidth() - 1, cursor.getX() + (e.getX() - s[0]) * 2)));
                cursor.setY(Math.max(0, Math.min(screen.getHeight() - 1, cursor.getY() + (e.getY() - s[1]) * 2)));
                s[0] = e.getX(); s[1] = e.getY();
                if (f[1]) send(target, t[0], MotionEvent.ACTION_MOVE);
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                if (f[1]) send(target, t[0], MotionEvent.ACTION_UP);
                else if (!f[0] && a == MotionEvent.ACTION_UP) {
                    t[0] = SystemClock.uptimeMillis();
                    send(target, t[0], MotionEvent.ACTION_DOWN);
                    send(target, t[0], MotionEvent.ACTION_UP);
                }
            }
            return true;
        });
    }

    private void send(View target, long down, int action) {
        MotionEvent e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action,
                cursor.getX(), cursor.getY(), 0);
        target.dispatchTouchEvent(e);
        e.recycle();
    }

    private void toggleCursor() {
        int v = pad.getVisibility() == View.GONE ? View.VISIBLE : View.GONE;
        pad.setVisibility(v);
        cursor.setVisibility(v);
    }

    private Set<String> saved() {
        return new LinkedHashSet<>(pref.getStringSet("apps", new HashSet<>()));
    }

    private void draw() {
        desk.removeAllViews();
        int i = 0, rows = Math.max(1, desk.getHeight() / dp(80));
        for (String pkg : saved()) {
            try {
                ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
                TextView icon = new TextView(this);
                Drawable d = pm.getApplicationIcon(info);
                d.setBounds(0, 0, dp(40), dp(40));
                icon.setCompoundDrawables(null, d, null, null);
                icon.setText(pm.getApplicationLabel(info));
                icon.setTextColor(Color.WHITE);
                icon.setTextSize(10);
                icon.setMaxLines(2);
                icon.setGravity(Gravity.CENTER_HORIZONTAL);
                desk.addView(icon, new FrameLayout.LayoutParams(dp(68), dp(76)));
                icon.setX(pref.getFloat(pkg + ".x", dp(4) + (i / rows) * dp(72)));
                icon.setY(pref.getFloat(pkg + ".y", dp(4) + (i % rows) * dp(80)));
                drag(icon, pkg);
                i++;
            } catch (PackageManager.NameNotFoundException ignored) { }
        }
    }

    private void drag(View v, String pkg) {
        float[] s = new float[4];
        boolean[] moved = new boolean[1];
        v.setOnTouchListener((view, e) -> {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    s[0] = e.getRawX(); s[1] = e.getRawY();
                    s[2] = view.getX(); s[3] = view.getY();
                    moved[0] = false;
                    break;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - s[0], dy = e.getRawY() - s[1];
                    if (Math.hypot(dx, dy) > dp(8)) moved[0] = true;
                    if (moved[0]) {
                        view.setX(Math.max(0, Math.min(desk.getWidth() - view.getWidth(), s[2] + dx)));
                        view.setY(Math.max(0, Math.min(desk.getHeight() - view.getHeight(), s[3] + dy)));
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if (moved[0]) pref.edit().putFloat(pkg + ".x", view.getX())
                            .putFloat(pkg + ".y", view.getY()).apply();
                    else if (e.getEventTime() - e.getDownTime() > 500) menu(pkg);
                    else open(pkg, true);
                    break;
            }
            return true;
        });
    }

    private void menu(String pkg) {
        String[] items = {"Buka mengambang", "Buka layar penuh", "Hapus dari desktop"};
        new AlertDialog.Builder(this).setItems(items, (d, w) -> {
            if (w < 2) { open(pkg, w == 0); return; }
            Set<String> set = saved();
            set.remove(pkg);
            pref.edit().putStringSet("apps", set).remove(pkg + ".x").remove(pkg + ".y").apply();
            draw();
        }).show();
    }

    private void open(String pkg, boolean floating) {
        Intent in = pm.getLaunchIntentForPackage(pkg);
        if (in == null) return;
        if (floating && shizukuReady() && in.getComponent() != null) {
            shell("am start --windowingMode 5 -n '" + in.getComponent().flattenToString() + "'");
            return;
        }
        in.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ActivityOptions o = ActivityOptions.makeBasic();
        if (floating) {
            int w = desk.getWidth(), h = desk.getHeight();
            o.setLaunchBounds(new Rect(w / 8, h / 8, w * 7 / 8, h * 7 / 8));
            try { // 5 = mode freeform
                ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class).invoke(o, 5);
            } catch (Exception ignored) { }
        }
        try { startActivity(in, o.toBundle()); }
        catch (Exception e) { Toast.makeText(this, "Aplikasi tidak bisa dibuka", Toast.LENGTH_SHORT).show(); }
    }

    private void pickApp() {
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(q, 0);
        list.sort(new ResolveInfo.DisplayNameComparator(pm));
        ArrayAdapter<ResolveInfo> a = new ArrayAdapter<ResolveInfo>(this, android.R.layout.simple_list_item_1, list) {
            @Override public View getView(int p, View c, ViewGroup parent) {
                TextView t = (TextView) super.getView(p, c, parent);
                Drawable d = getItem(p).loadIcon(pm);
                d.setBounds(0, 0, dp(32), dp(32));
                t.setCompoundDrawables(d, null, null, null);
                t.setCompoundDrawablePadding(dp(12));
                t.setText(getItem(p).loadLabel(pm));
                return t;
            }
        };
        new AlertDialog.Builder(this).setTitle("Tambah aplikasi").setAdapter(a, (d, w) -> {
            Set<String> set = saved();
            set.add(list.get(w).activityInfo.packageName);
            pref.edit().putStringSet("apps", set).apply();
            draw();
        }).show();
    }
}
