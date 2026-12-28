package com.example.mp3;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;

/** Экран настроек. */
public class SettingsActivity extends ComponentActivity {
    private Settings settings;

    // Системный выбор картинки, разрешения на галерею не нужны
    private final ActivityResultLauncher<PickVisualMediaRequest> picker =
        registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
            if (uri == null) return;
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException e) {
                Toast.makeText(this, "Обои могут пропасть после перезапуска", Toast.LENGTH_LONG).show();
            }
            releaseWallpaper();
            settings.prefs.edit().putString("wallpaper", uri.toString()).apply();
        });

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        settings = new Settings(this);
        build();
    }

    private void build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 32, 32, 32);

        button(root, "Тема", () -> new AlertDialog.Builder(this)
            .setItems(Settings.THEME_NAMES, (d, i) -> {
                // новая тема заменяет свои цвета
                settings.prefs.edit().putInt("theme", i)
                    .remove("color1").remove("color2").remove("color3").apply();
                build();
            }).show());
        colorButton(root, "Цвет шрифта", 1);
        colorButton(root, "Акцентный цвет", 2);
        colorButton(root, "Фон элементов", 3);
        button(root, "Выбрать обои", () -> picker.launch(new PickVisualMediaRequest.Builder()
            .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build()));
        button(root, "Убрать обои", () -> {
            releaseWallpaper();
            settings.prefs.edit().remove("wallpaper").apply();
        });

        TextView label = new TextView(this);
        label.setText("Затемнение обоев");
        root.addView(label);
        SeekBar dim = new SeekBar(this);
        dim.setMax(90);
        dim.setProgress(settings.dim());
        dim.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean user) {
                if (user) settings.prefs.edit().putInt("dim", v).apply();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        root.addView(dim);

        button(root, "Сбросить настройки", () -> {
            releaseWallpaper();
            settings.prefs.edit().clear().apply();
            build();
        });
        button(root, "Готово", this::finish);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
    }

    private Button button(LinearLayout root, String text, Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(v -> action.run());
        root.addView(b);
        return b;
    }

    /** Кнопка, окрашенная в текущий цвет. */
    private void colorButton(LinearLayout root, String text, int slot) {
        Button b = button(root, text, () -> pickColor(slot));
        b.getBackground().setTint(settings.color(slot));
        b.setTextColor(Settings.contrast(settings.color(slot)));
    }

    /** Палитра плюс ввод любого цвета кодом #RRGGBB. */
    private void pickColor(int slot) {
        String[] names = {"Белый", "Чёрный", "Красный", "Оранжевый", "Жёлтый", "Зелёный",
            "Голубой", "Синий", "Фиолетовый", "Розовый", "Свой код…"};
        int[] colors = {0xFFFFFFFF, 0xFF101010, 0xFFE53935, 0xFFFB8C00, 0xFFFDD835, 0xFF43A047,
            0xFF00ACC1, 0xFF1E88E5, 0xFF8E24AA, 0xFFEC407A};
        new AlertDialog.Builder(this).setItems(names, (d, i) -> {
            if (i < colors.length) { save(slot, colors[i]); return; }
            EditText input = new EditText(this);
            input.setHint("#FF8800");
            new AlertDialog.Builder(this).setView(input).setPositiveButton("OK", (d2, w) -> {
                try {
                    save(slot, Color.parseColor(input.getText().toString().trim()));
                } catch (RuntimeException e) {
                    Toast.makeText(this, "Нужен код вида #FF8800", Toast.LENGTH_SHORT).show();
                }
            }).show();
        }).show();
    }

    private void save(int slot, int color) {
        settings.prefs.edit().putInt("color" + slot, color).apply();
        build();
    }

    private void releaseWallpaper() {
        String old = settings.wallpaper();
        if (old == null) return;
        try {
            getContentResolver().releasePersistableUriPermission(Uri.parse(old), Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException ignored) {}
    }
}
