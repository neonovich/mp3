package com.example.mp3;

import android.content.*;
import android.database.sqlite.*;

/** База: теги треков и плейлисты (пригодится на этапах 2 и 3). */
class Db extends SQLiteOpenHelper {
    Db(Context c) { super(c, "player.db", null, 1); }

    @Override public void onConfigure(SQLiteDatabase db) { db.setForeignKeyConstraintsEnabled(true); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE tracks(id INTEGER PRIMARY KEY, file TEXT UNIQUE NOT NULL,"
            + " title TEXT, artist TEXT, album TEXT, year TEXT, genre TEXT, cover TEXT)");
        db.execSQL("CREATE TABLE playlists(id INTEGER PRIMARY KEY, name TEXT NOT NULL)");
        db.execSQL("CREATE TABLE playlist_tracks("
            + "playlist_id INTEGER REFERENCES playlists(id) ON DELETE CASCADE,"
            + "track_id INTEGER REFERENCES tracks(id) ON DELETE CASCADE,"
            + "position INTEGER, PRIMARY KEY(playlist_id, track_id))");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int from, int to) {}

    /** При переименовании файла связи с плейлистами сохраняются. */
    void rename(String from, String to) {
        ContentValues v = new ContentValues();
        v.put("file", to);
        getWritableDatabase().update("tracks", v, "file=?", new String[]{from});
    }

    void delete(String file) {
        getWritableDatabase().delete("tracks", "file=?", new String[]{file});
    }
}
