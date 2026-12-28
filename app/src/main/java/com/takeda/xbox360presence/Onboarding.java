package com.takeda.xbox360presence;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

public class Onboarding {
    private static final String[][] PAGES = {
        {"Bem-vindo ao Disc Box", "Seu Xbox 360 conectado ao Discord, com capa, tempo e Gamerscore.", "discbox_logo_branco"},
        {"Início", "Veja o console, o jogo atual ao vivo e seus últimos jogos.", "onb_inicio"},
        {"Comunidade", "Notícias, desbloqueio, ports e homebrew do Xbox 360.", "onb_comunidade"},
        {"Estatísticas", "Gamerscore, streak, tempo total e jogos mais jogados.", "onb_stats"},
        {"Discord", "Atividade automática “Jogando no Xbox” com login oficial OAuth.", "onb_discord"},
        {"Arquivos", "Gerencie o celular e o Xbox 360 por FTP, nos dois sentidos.", "onb_arquivos"},
        {"Configurações", "Conexões, monitoramento automático e notificações.", "onb_config"},
    };

    public static void showIfFirst(Context context) {
        android.content.SharedPreferences prefs =
                context.getSharedPreferences("discbox_onboarding", Context.MODE_PRIVATE);
        if (prefs.getBoolean("seen", false)) return;
        show(context, prefs);
    }

    public static void show(Context context, android.content.SharedPreferences prefs) {
        int dp = (int) context.getResources().getDisplayMetrics().density;
        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackgroundColor(0xFF050705);
        int pageWidth = context.getResources().getDisplayMetrics().widthPixels;
        for (String[] page : PAGES) {
            LinearLayout col = new LinearLayout(context);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.setPadding(20 * dp, 20 * dp, 20 * dp, 12 * dp);
            col.setLayoutParams(new LinearLayout.LayoutParams(pageWidth,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            ImageView img = new ImageView(context);
            int res = context.getResources().getIdentifier(page[2], "drawable",
                    context.getPackageName());
            if (res != 0) img.setImageResource(res);
            img.setAdjustViewBounds(true);
            img.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 560 * dp));
            img.setScaleType(ImageView.ScaleType.FIT_CENTER);
            col.addView(img);
            TextView title = new TextView(context);
            title.setText(page[0]);
            title.setTextColor(Color.WHITE);
            title.setTextSize(24);
            title.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
            title.setGravity(Gravity.CENTER);
            title.setPadding(0, 16 * dp, 0, 8 * dp);
            col.addView(title);
            TextView desc = new TextView(context);
            desc.setText(page[1]);
            desc.setTextColor(0xFFB9C4B9);
            desc.setTextSize(15);
            desc.setGravity(Gravity.CENTER);
            col.addView(desc);
            row.addView(col);
        }
        scroll.addView(row);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF050705);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        TextView hint = new TextView(context);
        hint.setText("Arraste para o lado  ›");
        hint.setTextColor(0xFF7CFF8A);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, 8 * dp, 0, 8 * dp);
        root.addView(hint);
        Button skip = new Button(context);
        skip.setText("Começar");
        skip.setTextColor(0xFFFFFFFF);
        skip.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        skip.setBackgroundColor(0xFF107C10);
        LinearLayout.LayoutParams skipLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 56 * dp);
        skipLp.setMargins(20 * dp, 8 * dp, 20 * dp, 24 * dp);
        skip.setLayoutParams(skipLp);
        root.addView(skip);

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setView(root).setCancelable(false).create();
        skip.setOnClickListener(v -> {
            prefs.edit().putBoolean("seen", true).apply();
            dialog.dismiss();
        });
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.black);
            dialog.getWindow().setLayout(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT);
        }
    }
}
