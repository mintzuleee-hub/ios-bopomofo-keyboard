package com.custom.iosime;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class BopomofoEngine {
    private static final String DB_NAME = "phonetic.db";
    private SQLiteDatabase db;
    private final Context context;

    private static final Map<String, String> BPMF_MAP = new HashMap<>();

    static {
        BPMF_MAP.put("ㄅ", "1"); BPMF_MAP.put("ㄆ", "q"); BPMF_MAP.put("ㄇ", "a"); BPMF_MAP.put("ㄈ", "z");
        BPMF_MAP.put("ㄉ", "2"); BPMF_MAP.put("ㄊ", "w"); BPMF_MAP.put("ㄋ", "s"); BPMF_MAP.put("ㄌ", "x");
        BPMF_MAP.put("ㄍ", "e"); BPMF_MAP.put("ㄎ", "d"); BPMF_MAP.put("ㄏ", "c"); BPMF_MAP.put("ㄐ", "r");
        BPMF_MAP.put("ㄑ", "f"); BPMF_MAP.put("ㄒ", "v"); BPMF_MAP.put("ㄓ", "5"); BPMF_MAP.put("ㄔ", "t");
        BPMF_MAP.put("ㄕ", "g"); BPMF_MAP.put("ㄖ", "b"); BPMF_MAP.put("ㄗ", "y"); BPMF_MAP.put("ㄘ", "h");
        BPMF_MAP.put("ㄙ", "n"); BPMF_MAP.put("ㄧ", "u"); BPMF_MAP.put("ㄨ", "j"); BPMF_MAP.put("ㄩ", "m");
        BPMF_MAP.put("ㄚ", "8"); BPMF_MAP.put("ㄛ", "i"); BPMF_MAP.put("ㄜ", "k"); BPMF_MAP.put("ㄝ", ",");
        BPMF_MAP.put("ㄞ", "9"); BPMF_MAP.put("ㄟ", "o"); BPMF_MAP.put("ㄠ", "l"); BPMF_MAP.put("ㄡ", ".");
        BPMF_MAP.put("ㄢ", "0"); BPMF_MAP.put("ㄣ", "p"); BPMF_MAP.put("ㄤ", ";"); BPMF_MAP.put("ㄥ", "/");
        BPMF_MAP.put("ㄦ", "-"); BPMF_MAP.put("ˊ", "6"); BPMF_MAP.put("ˇ", "3"); BPMF_MAP.put("ˋ", "4");
        BPMF_MAP.put("˙", "7");
    }

    public BopomofoEngine(Context context) {
        this.context = context;
        initDatabase();
    }

    private void initDatabase() {
        File dbFile = context.getDatabasePath(DB_NAME);
        if (!dbFile.exists() || dbFile.length() < 1000000) {
            dbFile.getParentFile().mkdirs();
            try (InputStream is = context.getAssets().open(DB_NAME);
                 FileOutputStream fos = new FileOutputStream(dbFile)) {
                byte[] buffer = new byte[16384];
                int read;
                while ((read = is.read(buffer)) != -1) {
                    fos.write(buffer, 0, read);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        try {
            db = SQLiteDatabase.openDatabase(dbFile.getPath(), null, SQLiteDatabase.OPEN_READONLY);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public String convertBpmfToCode(String bpmf) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < bpmf.length(); i++) {
            String ch = String.valueOf(bpmf.charAt(i));
            sb.append(BPMF_MAP.getOrDefault(ch, ch));
        }
        return sb.toString();
    }

    public List<String> getCandidates(String bopomofoQuery) {
        List<String> list = new ArrayList<>();
        if (db == null || !db.isOpen() || bopomofoQuery == null || bopomofoQuery.isEmpty()) return list;

        String code = convertBpmfToCode(bopomofoQuery);
        Cursor cursor = null;
        try {
            // 1. 完全比對與長詞前綴比對
            cursor = db.rawQuery(
                "SELECT word, related FROM phonetic WHERE word IS NOT NULL AND (code = ? OR code LIKE ?) ORDER BY (code = ?) DESC, length(word) DESC, score DESC LIMIT 50",
                new String[]{ code, code + "%", code }
            );
            while (cursor.moveToNext()) {
                String word = cursor.getString(0);
                if (word != null && !word.isEmpty() && !list.contains(word)) {
                    list.add(word);
                }
                String related = cursor.getString(1);
                if (related != null && !related.isEmpty()) {
                    String[] relWords = related.split("\\|");
                    for (String r : relWords) {
                        if (!r.isEmpty() && !list.contains(r) && list.size() < 60) {
                            list.add(r);
                        }
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            if (cursor != null) cursor.close();
        }

        // 2. 若為多字連打但無直出詞組時，遞迴拆分首字組合
        if (list.isEmpty() && bopomofoQuery.length() > 1) {
            for (int len = bopomofoQuery.length() - 1; len >= 1; len--) {
                String subQuery = bopomofoQuery.substring(0, len);
                String subCode = convertBpmfToCode(subQuery);
                try (Cursor subCur = db.rawQuery("SELECT word FROM phonetic WHERE code = ? ORDER BY score DESC LIMIT 10", new String[]{subCode})) {
                    while (subCur.moveToNext()) {
                        String w = subCur.getString(0);
                        if (!list.contains(w)) list.add(w);
                    }
                }
                if (!list.isEmpty()) break;
            }
        }

        return list;
    }
}
