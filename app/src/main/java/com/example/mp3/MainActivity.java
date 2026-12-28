package com.example.mp3;

import android.animation.ObjectAnimator;
import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.text.*;
import android.view.*;
import android.view.animation.*;
import android.widget.*;
import java.io.*;
import java.util.*;

public class MainActivity extends androidx.activity.ComponentActivity {
    final List<File> songs = new ArrayList<>();
    final Handler handler = new Handler(Looper.getMainLooper());
    MediaPlayer player;
    File dir, current;
    Settings settings;
    Db db;
    boolean shuffle, repeat;
    String query = "";
    TextView title, time, disc, playButton;
    SeekBar seek;
    ListView list;
    ObjectAnimator spin;
    ArrayAdapter<File> adapter;

    final Runnable tick = new Runnable() {
        public void run() {
            updateTime();
            handler.postDelayed(this, 500);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        dir = new File(getFilesDir(), "music");
        dir.mkdirs();
        settings = new Settings(this);
        db = new Db(this);
        buildUi();
        handler.post(tick);
    }

    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    int color(int i) { return i == 0 ? Settings.THEMES[settings.prefs.getInt("theme", 0)][0] : settings.color(i); }
    // на обоях элементы делаем полупрозрачными
    int panel() { return settings.wallpaper() == null ? color(3) : (color(3) & 0x00FFFFFF) | 0xCC000000; }

    /** Кладёт под интерфейс обои с затемнением. */
    View withWallpaper(View content) {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(color(0));
        String uri = settings.wallpaper();
        if (uri != null) {
            try {
                android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                decode(uri, o);
                o.inSampleSize = Math.max(1, Math.max(o.outWidth, o.outHeight) / 1600);
                o.inJustDecodeBounds = false;
                ImageView image = new ImageView(this);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                image.setImageBitmap(decode(uri, o));
                frame.addView(image, -1, -1);
                View shade = new View(this);
                shade.setBackgroundColor(Color.argb(settings.dim() * 255 / 100, 0, 0, 0));
                frame.addView(shade, -1, -1);
            } catch (IOException | SecurityException e) {
                toast("Не удалось открыть обои");
            }
        }
        frame.addView(content, -1, -1);
        return frame;
    }

    android.graphics.Bitmap decode(String uri, android.graphics.BitmapFactory.Options o) throws IOException {
        try (InputStream in = getContentResolver().openInputStream(Uri.parse(uri))) {
            return android.graphics.BitmapFactory.decodeStream(in, null, o);
        }
    }

    // вернулись из настроек: перерисовать экран, музыка не прерывается
    @Override protected void onRestart() {
        super.onRestart();
        buildUi();
    }

    GradientDrawable shape(int fill, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radius));
        return g;
    }

    TextView text(String s, int size, int col) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(col);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    // круглая или овальная кнопка с волной и «пружинкой»
    TextView button(String s, int size, int fill, int col, Runnable action) {
        TextView b = text(s, size, col);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55888888), shape(fill, 40), null));
        b.setOnClickListener(v -> {
            v.animate().scaleX(0.85f).scaleY(0.85f).setDuration(80).withEndAction(() ->
                v.animate().scaleX(1).scaleY(1).setInterpolator(new OvershootInterpolator(4)).setDuration(250));
            action.run();
        });
        return b;
    }

    void put(LinearLayout parent, View v, int w, int h) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w < 0 ? w : dp(w), h < 0 ? h : dp(h));
        p.setMargins(dp(6), dp(5), dp(6), dp(5));
        parent.addView(v, p);
    }

    LinearLayout box(int orientation) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(orientation);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    void buildUi() {
        getWindow().setStatusBarColor(Color.BLACK);
        LinearLayout root = box(1);
        root.setPadding(dp(10), dp(10), dp(10), dp(10));

        LinearLayout top = box(0);
        TextView header = text("Моя музыка", 26, color(1));
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setGravity(Gravity.START);
        top.addView(header, new LinearLayout.LayoutParams(0, -2, 1));
        put(top, button("⚙\uFE0E", 22, panel(), color(1), () -> startActivity(new Intent(this, SettingsActivity.class))), 48, 48);
        put(top, button("+", 26, color(2), Settings.contrast(color(2)), this::pick), 48, 48);
        root.addView(top);

        EditText search = new EditText(this);
        search.setHint("Поиск");
        search.setText(query);
        search.setSingleLine();
        search.setTextColor(color(1));
        search.setHintTextColor(0x88888888);
        search.setBackground(shape(panel(), 24));
        search.setPadding(dp(18), 0, dp(18), 0);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { query = s.toString(); reload(); }
        });
        put(root, search, -1, 48);

        adapter = new ArrayAdapter<File>(this, 0, songs) {
            @Override public View getView(int i, View old, ViewGroup parent) {
                File f = songs.get(i);
                boolean active = f.equals(current);
                LinearLayout row = box(0);
                row.setPadding(dp(6), dp(4), dp(6), dp(4));
                TextView icon = text(active ? "♫" : "♪", 20, active ? Settings.contrast(color(2)) : color(1));
                icon.setBackground(shape(active ? color(2) : 0x66888888, 14));
                put(row, icon, 44, 44);
                TextView label = text(name(f), 16, active ? color(2) : color(1));
                label.setGravity(Gravity.START);
                label.setSingleLine();
                label.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
                TextView more = button("⋮", 22, 0, color(1), () -> menu(f));
                more.setFocusable(false);
                put(row, more, 40, 40);
                return row;
            }
        };
        list = new ListView(this);
        list.setDivider(null);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, i, id) -> play(songs.get(i)));
        list.setLayoutAnimation(new LayoutAnimationController(
            AnimationUtils.loadAnimation(this, android.R.anim.slide_in_left), 0.15f));
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout card = box(1);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(shape(panel(), 28));
        card.setPadding(dp(10), dp(8), dp(10), dp(8));

        disc = text("◉", 44, color(2));
        disc.setBackground(shape(color(0), 40));
        final float[] startX = {0};
        disc.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) startX[0] = e.getX();
            if (e.getAction() == MotionEvent.ACTION_UP) {
                float dx = e.getX() - startX[0];
                if (Math.abs(dx) > dp(20)) step(dx < 0 ? 1 : -1); else toggle();
            }
            return true;
        });
        put(card, disc, 76, 76);
        if (spin != null) spin.cancel();
        spin = ObjectAnimator.ofFloat(disc, "rotation", 0, 360);
        spin.setDuration(4000);
        spin.setRepeatCount(ObjectAnimator.INFINITE);
        spin.setInterpolator(new LinearInterpolator());

        title = text(current == null ? "Выберите песню" : name(current), 17, color(1));
        title.setSingleLine();
        card.addView(title);

        seek = new SeekBar(this);
        seek.setProgressTintList(ColorStateList.valueOf(color(2)));
        seek.setThumbTintList(ColorStateList.valueOf(color(2)));
        if (player != null) seek.setMax(player.getDuration());
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int pos, boolean user) {
                if (user && player != null) player.seekTo(pos);
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        put(card, seek, -1, 32);
        time = text("0:00 / 0:00", 12, color(1));
        card.addView(time);

        LinearLayout controls = box(0);
        controls.setGravity(Gravity.CENTER);
        TextView mix = button("🔀", 18, 0, color(1), () -> {});
        TextView loop = button("🔁", 18, 0, color(1), () -> {});
        mix.setAlpha(shuffle ? 1f : 0.3f);
        loop.setAlpha(repeat ? 1f : 0.3f);
        mix.setOnClickListener(v -> { shuffle = !shuffle; v.setAlpha(shuffle ? 1f : 0.3f); });
        loop.setOnClickListener(v -> { repeat = !repeat; v.setAlpha(repeat ? 1f : 0.3f); });
        put(controls, mix, 44, 44);
        put(controls, button("⏮\uFE0E", 24, 0, color(1), () -> step(-1)), 52, 52);
        playButton = button("▶\uFE0E", 28, color(2), Settings.contrast(color(2)), this::toggle);
        put(controls, playButton, 68, 68);
        put(controls, button("⏭\uFE0E", 24, 0, color(1), () -> step(1)), 52, 52);
        put(controls, loop, 44, 44);
        card.addView(controls);
        root.addView(card);

        setContentView(withWallpaper(root));
        reload();
        showState();
    }

    static String name(File f) { return f.getName().replaceFirst("\\.[^.]+$", ""); }

    void reload() {
        songs.clear();
        File[] files = dir.listFiles();
        if (files != null)
            for (File f : files)
                if (name(f).toLowerCase().contains(query.toLowerCase())) songs.add(f);
        Collections.sort(songs);
        adapter.notifyDataSetChanged();
    }

    void showState() {
        boolean playing = player != null && player.isPlaying();
        playButton.setText(playing ? "⏸\uFE0E" : "▶\uFE0E");
        if (!playing) spin.pause();
        else if (spin.isStarted()) spin.resume();
        else spin.start();
        adapter.notifyDataSetChanged();
        updateTime();
    }

    String clock(int ms) { return String.format(Locale.US, "%d:%02d", ms / 60000, ms / 1000 % 60); }

    void updateTime() {
        int pos = player == null ? 0 : player.getCurrentPosition();
        seek.setProgress(pos);
        time.setText(clock(pos) + " / " + clock(player == null ? 0 : player.getDuration()));
    }

    void play(File f) {
        release();
        try {
            player = new MediaPlayer();
            player.setDataSource(f.getPath());
            player.prepare();
            player.setOnCompletionListener(p -> { if (repeat) play(current); else step(1); });
            player.start();
            current = f;
            title.setText(name(f));
            seek.setMax(player.getDuration());
            title.setAlpha(0);
            title.setTranslationX(dp(60));
            title.animate().alpha(1).translationX(0).setDuration(350);
        } catch (IOException e) {
            release();
            toast("Не удалось открыть файл");
        }
        showState();
    }

    void release() {
        if (player != null) player.release();
        player = null;
        current = null;
    }

    void toggle() {
        if (player == null) { step(1); return; }
        if (player.isPlaying()) player.pause(); else player.start();
        showState();
    }

    void step(int d) {
        if (songs.isEmpty()) return;
        int i = songs.indexOf(current);
        int next = i < 0 ? 0 : (i + d + songs.size()) % songs.size();
        if (shuffle && songs.size() > 1)
            do next = new Random().nextInt(songs.size()); while (next == i);
        play(songs.get(next));
    }

    void pick() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, 1);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null) return;
        ClipData clip = data.getClipData();
        if (clip == null) copy(data.getData());
        else for (int i = 0; i < clip.getItemCount(); i++) copy(clip.getItemAt(i).getUri());
        reload();
        list.scheduleLayoutAnimation();
    }

    void copy(Uri uri) {
        String fileName = "song.mp3";
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst())
                fileName = c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)).replace('/', '_');
        }
        File target = new File(dir, fileName);
        for (int n = 2; target.exists(); n++) target = new File(dir, n + " " + fileName);
        try (InputStream in = getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(target)) {
            byte[] buf = new byte[65536];
            for (int len; (len = in.read(buf)) > 0; ) out.write(buf, 0, len);
        } catch (IOException e) {
            target.delete();
            toast("Не удалось добавить файл");
        }
    }

    void menu(File f) {
        new AlertDialog.Builder(this).setTitle(name(f))
            .setItems(new String[]{"Переименовать", "Удалить"}, (d, which) -> {
                if (which == 0) rename(f); else confirmDelete(f);
            }).show();
    }

    void rename(File f) {
        EditText input = new EditText(this);
        input.setText(name(f));
        new AlertDialog.Builder(this).setTitle("Новое название").setView(input)
            .setPositiveButton("Сохранить", (d, w) -> {
                String s = input.getText().toString().trim().replace('/', '_');
                File target = new File(dir, s + f.getName().substring(name(f).length()));
                if (s.isEmpty() || target.exists() || !f.renameTo(target)) {
                    toast("Такое название не подходит");
                    return;
                }
                db.rename(f.getName(), target.getName());
                if (f.equals(current)) { current = target; title.setText(s); }
                reload();
            }).setNegativeButton("Отмена", null).show();
    }

    void confirmDelete(File f) {
        new AlertDialog.Builder(this).setTitle("Удалить «" + name(f) + "»?")
            .setPositiveButton("Удалить", (d, w) -> {
                if (f.equals(current)) { release(); title.setText("Выберите песню"); }
                if (f.delete()) db.delete(f.getName());
                reload();
                showState();
            }).setNegativeButton("Отмена", null).show();
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    @Override protected void onDestroy() {
        handler.removeCallbacks(tick);
        release();
        super.onDestroy();
    }
}
