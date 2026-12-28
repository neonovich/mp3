package com.example.mp3;

import android.content.*;
import android.graphics.Color;

/** Настройки оформления (SharedPreferences). */
class Settings {
    static final String[] THEME_NAMES = {"Тёмная", "Светлая", "Океан", "Закат"};
    // фон, текст, акцент, фон элементов
    static final int[][] THEMES = {
        {0xFF121212, 0xFFEEEEEE, 0xFF1DB954, 0xFF1F1F1F}, {0xFFF4F5FA, 0xFF202020, 0xFF5B5FEF, 0xFFFFFFFF},
        {0xFF0B2233, 0xFFE0F7FA, 0xFF00ACC1, 0xFF12344D}, {0xFF2D142C, 0xFFFFE8D6, 0xFFEE4540, 0xFF4A1E3F}};

    final SharedPreferences prefs;

    Settings(Context c) { prefs = c.getSharedPreferences("ui", Context.MODE_PRIVATE); }

    /** 1 — текст, 2 — акцент, 3 — элементы. Свой цвет важнее цвета темы. */
    int color(int i) { return prefs.getInt("color" + i, THEMES[prefs.getInt("theme", 0)][i]); }

    /** Чёрный или белый — что лучше читается на данном фоне. */
    static int contrast(int c) {
        return Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114 > 150000 ? Color.BLACK : Color.WHITE;
    }

    String wallpaper() { return prefs.getString("wallpaper", null); }

    int dim() { return prefs.getInt("dim", 50); }
}
