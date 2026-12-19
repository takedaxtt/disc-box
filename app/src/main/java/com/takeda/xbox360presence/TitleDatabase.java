package com.takeda.xbox360presence;

import android.content.Context;
import org.json.JSONObject;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

public class TitleDatabase {

    private final Map<String, String> titles = new HashMap<>();

    public TitleDatabase(Context context) {
        try {
            InputStream input = context.getAssets().open("titles.json");
            byte[] data = new byte[input.available()];
            input.read(data);
            input.close();

            JSONObject json = new JSONObject(
                new String(data, StandardCharsets.UTF_8)
            );

            Iterator<String> keys = json.keys();

            while (keys.hasNext()) {
                String id = keys.next();
                titles.put(id.replace("0x", "").toUpperCase(),
                           json.getString(id));
            }

        } catch (Exception e) {
            e.printStackTrace();
        }

        titles.put("43430821", "Ultimate Marvel vs. Capcom 3");
    }

    public String getTitle(String titleId) {
        if (titleId == null) return "Jogo desconhecido";

        String id = titleId.replace("0x", "").toUpperCase();

        return titles.getOrDefault(
            id,
            "Jogo desconhecido (" + id + ")"
        );
    }

    public int size() {
        return titles.size();
    }
}
