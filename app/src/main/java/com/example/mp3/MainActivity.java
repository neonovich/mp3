package com.example.mp3;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

public class MainActivity extends Activity {
    // фон, текст, акцент
    static final String[] THEME_NAMES = {"Тёмная", "Светлая", "Океан", "Закат"};
    static final int[][] THEMES = {
        {0xFF121212, 0xFFEEEEEE, 0xFF1DB954}, {0xFFFFFFFF, 0xFF202020, 0xFF3F51B5},
        {0xFF0D2B3E, 0xFFE0F7FA, 0xFF00BCD4}, {0xFF2D142C, 0xFFFFE8D6, 0xFFEE4540}};

    final List<File> songs = new ArrayList<>();
    final Handler handler = new Handler(Looper.getMainLooper());
    MediaPlayer player;
    File dir, current;
    int theme;
    TextView title;
    SeekBar seek;
    Button playButton;
    ArrayAdapter<File> adapter;

    final Runnable tick = new Runnable() {
        public void run() {
            if (player != null) seek.setProgress(player.getCurrentPosition());
            handler.postDelayed(this, 500);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        dir = new File(getFilesDir(), "music");
        dir.mkdirs();
        theme = getPreferences(MODE_PRIVATE).getInt("theme", 0);
        buildUi();
        reload();
        handler.post(tick);
    }

    Button button(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.getBackground().setTint(THEMES[theme][2]);
        b.setOnClickListener(l);
        return b;
    }

    LinearLayout row(Button... buttons) {
        LinearLayout r = new LinearLayout(this);
        for (Button b : buttons) r.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        return r;
    }

    void buildUi() {
        final int bg = THEMES[theme][0], fg = THEMES[theme][1];
        getWindow().setStatusBarColor(Color.BLACK);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg);
        root.setPadding(24, 24, 24, 24);

        root.addView(row(button("+ Добавить", v -> pick()), button("Тема", v -> chooseTheme())));

        adapter = new ArrayAdapter<File>(this, android.R.layout.simple_list_item_1, songs) {
            @Override public View getView(int i, View old, ViewGroup parent) {
                TextView t = (TextView) super.getView(i, old, parent);
                t.setText(name(songs.get(i)));
                t.setTextColor(songs.get(i).equals(current) ? THEMES[theme][2] : THEMES[theme][1]);
                return t;
            }
        };
        ListView list = new ListView(this);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, i, id) -> play(songs.get(i)));
        list.setOnItemLongClickListener((p, v, i, id) -> { menu(songs.get(i)); return true; });
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));

        title = new TextView(this);
        title.setTextColor(fg);
        title.setTextSize(18);
        title.setGravity(Gravity.CENTER);
        title.setText(current == null ? "Выберите песню" : name(current));
        root.addView(title);

        seek = new SeekBar(this);
        if (player != null) seek.setMax(player.getDuration());
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int pos, boolean user) {
                if (user && player != null) player.seekTo(pos);
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        root.addView(seek);

        playButton = button(player != null && player.isPlaying() ? "Пауза" : "Играть", v -> toggle());
        root.addView(row(button("Назад", v -> step(-1)), playButton, button("Дальше", v -> step(1))));
        setContentView(root);
    }

    static String name(File f) {
        return f.getName().replaceFirst("\\.[^.]+$", "");
    }

    void reload() {
        songs.clear();
        File[] files = dir.listFiles();
        if (files != null) songs.addAll(Arrays.asList(files));
        Collections.sort(songs);
        adapter.notifyDataSetChanged();
    }

    void play(File f) {
        stop();
        try {
            player = new MediaPlayer();
            player.setDataSource(f.getPath());
            player.prepare();
            player.setOnCompletionListener(p -> step(1));
            player.start();
            current = f;
            title.setText(name(f));
            seek.setMax(player.getDuration());
            playButton.setText("Пауза");
        } catch (IOException e) {
            stop();
            toast("Не удалось открыть файл");
        }
        adapter.notifyDataSetChanged();
    }

    void stop() {
        if (player != null) player.release();
        player = null;
        current = null;
        title.setText("Выберите песню");
        seek.setProgress(0);
        playButton.setText("Играть");
    }

    void toggle() {
        if (player == null) { step(1); return; }
        if (player.isPlaying()) player.pause(); else player.start();
        playButton.setText(player.isPlaying() ? "Пауза" : "Играть");
    }

    void step(int d) {
        if (songs.isEmpty()) return;
        int i = songs.indexOf(current);
        play(songs.get(i < 0 ? 0 : (i + d + songs.size()) % songs.size()));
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
                String text = input.getText().toString().trim().replace('/', '_');
                String ext = f.getName().substring(name(f).length());
                File target = new File(dir, text + ext);
                if (text.isEmpty() || target.exists() || !f.renameTo(target)) {
                    toast("Такое название не подходит");
                    return;
                }
                if (f.equals(current)) { current = target; title.setText(name(target)); }
                reload();
            }).setNegativeButton("Отмена", null).show();
    }

    void confirmDelete(File f) {
        new AlertDialog.Builder(this).setTitle("Удалить «" + name(f) + "»?")
            .setPositiveButton("Удалить", (d, w) -> {
                if (f.equals(current)) stop();
                f.delete();
                reload();
            }).setNegativeButton("Отмена", null).show();
    }

    void chooseTheme() {
        new AlertDialog.Builder(this).setTitle("Тема").setItems(THEME_NAMES, (d, which) -> {
            theme = which;
            getPreferences(MODE_PRIVATE).edit().putInt("theme", which).apply();
            buildUi();
        }).show();
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    @Override protected void onDestroy() {
        handler.removeCallbacks(tick);
        if (player != null) player.release();
        super.onDestroy();
    }
}
