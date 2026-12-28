package com.takeda.xbox360presence;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Registro local e simples do tempo de jogo, usado pela aba Estatísticas.
 *
 * Os dados começam do zero nesta versão: nada é estimado ou inventado.
 * O tempo só é acumulado enquanto o monitoramento detecta um jogo, por meio
 * de checkpoints periódicos e do encerramento da sessão (troca de jogo,
 * Xbox sem jogo ou parada do monitoramento).
 *
 * Todas as operações são defensivas: qualquer falha aqui é ignorada para
 * nunca quebrar o monitoramento nem a Rich Presence.
 */
public final class PlayStatsStore {

    private static final String PREFS = "discbox_play_stats";

    private static final String KEY_CURRENT_TITLE = "current_title";
    private static final String KEY_CURRENT_NAME = "current_name";
    private static final String KEY_CURRENT_SINCE = "current_since";
    private static final String KEY_TOTAL_MS = "total_ms";
    private static final String KEY_PLAYED_DAYS = "played_days";

    private static final String PREFIX_DAY_MS = "day_ms_";

    private static final String PREFIX_GAME_MS = "game_ms_";
    private static final String PREFIX_GAME_DAY_MS = "game_day_ms_";
    private static final String PREFIX_GAME_NAME = "game_name_";
    private static final String PREFIX_GAME_SESSIONS = "game_sessions_";
    private static final String PREFIX_GAME_LAST_DAY = "game_last_day_";
    private static final String PREFIX_GAME_STREAK = "game_streak_";
    private static final String PREFIX_GAME_LAST_PLAYED = "game_last_played_";

    /**
     * Teto de tempo creditado em um único checkpoint. Protege contra
     * sessões esquecidas (processo morto, aparelho desligado) virarem
     * horas falsas quando o app volta.
     */
    private static final long MAX_CREDIT_PER_CHECKPOINT_MS = 15L * 60L * 1000L;

    private PlayStatsStore() {
    }

    public static final class GameStat {
        public final String titleId;
        public final String name;
        public final long millis;
        public final long sessions;
        public final int streak;
        public final long lastPlayed;

        GameStat(String titleId, String name, long millis, long sessions, int streak, long lastPlayed) {
            this.titleId = titleId;
            this.name = name;
            this.millis = millis;
            this.sessions = sessions;
            this.streak = streak;
            this.lastPlayed = lastPlayed;
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Chamado quando um jogo é detectado (início ou troca de jogo). */
    public static synchronized void onGameStarted(
            Context context, String titleId, String name, long now) {
        try {
            if (context == null || titleId == null || titleId.isEmpty()) return;
            SharedPreferences prefs = prefs(context);
            String currentTitle = prefs.getString(KEY_CURRENT_TITLE, "");

            if (titleId.equals(currentTitle)) {
                long since = prefs.getLong(KEY_CURRENT_SINCE, 0L);
                // Mesma sessão retomada após uma pausa longa: não credita o intervalo.
                if (since <= 0L || now - since > MAX_CREDIT_PER_CHECKPOINT_MS) {
                    prefs.edit()
                            .putString(KEY_CURRENT_NAME, name != null ? name : "")
                            .putLong(KEY_CURRENT_SINCE, now)
                            .apply();
                }
                prefs.edit().putLong(PREFIX_GAME_LAST_PLAYED + titleId, now).apply();
                markDayPlayed(prefs, now);
                markGameDayPlayed(prefs, titleId, now);
                return;
            }

            // Troca de jogo: fecha a sessão anterior antes de abrir a nova.
            accumulate(prefs, now);
            long sessions = prefs.getLong(PREFIX_GAME_SESSIONS + titleId, 0L);
            prefs.edit()
                    .putLong(PREFIX_GAME_SESSIONS + titleId, sessions + 1L)
                    .putString(KEY_CURRENT_TITLE, titleId)
                    .putString(KEY_CURRENT_NAME, name != null ? name : "")
                    .putLong(KEY_CURRENT_SINCE, now)
                    .putLong(PREFIX_GAME_LAST_PLAYED + titleId, now)
                    .apply();
            markDayPlayed(prefs, now);
            markGameDayPlayed(prefs, titleId, now);
        } catch (Exception ignored) {
            // Estatísticas nunca devem quebrar o monitoramento.
        }
    }

    /** Checkpoint periódico enquanto o mesmo jogo continua rodando. */
    public static synchronized void checkpoint(Context context, long now) {
        try {
            if (context == null) return;
            SharedPreferences prefs = prefs(context);
            String titleId = prefs.getString(KEY_CURRENT_TITLE, "");
            if (titleId.isEmpty()) return;
            accumulate(prefs, now);
            markDayPlayed(prefs, now);
            markGameDayPlayed(prefs, titleId, now);
        } catch (Exception ignored) {
        }
    }

    /** Chamado quando o Xbox fica sem jogo ou o monitoramento para. */
    public static synchronized void onGameStopped(Context context, long now) {
        try {
            if (context == null) return;
            SharedPreferences prefs = prefs(context);
            accumulate(prefs, now);
            prefs.edit()
                    .remove(KEY_CURRENT_TITLE)
                    .remove(KEY_CURRENT_NAME)
                    .remove(KEY_CURRENT_SINCE)
                    .apply();
        } catch (Exception ignored) {
        }
    }

    private static void accumulate(SharedPreferences prefs, long now) {
        String titleId = prefs.getString(KEY_CURRENT_TITLE, "");
        long since = prefs.getLong(KEY_CURRENT_SINCE, 0L);
        if (titleId.isEmpty() || since <= 0L || now <= since) {
            if (!titleId.isEmpty()) {
                prefs.edit().putLong(KEY_CURRENT_SINCE, now).apply();
            }
            return;
        }

        long elapsed = Math.min(now - since, MAX_CREDIT_PER_CHECKPOINT_MS);
        String name = prefs.getString(KEY_CURRENT_NAME, "");

        SharedPreferences.Editor editor = prefs.edit();
        editor.putLong(PREFIX_GAME_MS + titleId,
                prefs.getLong(PREFIX_GAME_MS + titleId, 0L) + elapsed);
        if (name != null && !name.isEmpty()) {
            editor.putString(PREFIX_GAME_NAME + titleId, name);
        }
        editor.putLong(KEY_TOTAL_MS, prefs.getLong(KEY_TOTAL_MS, 0L) + elapsed);
        editor.putLong(KEY_CURRENT_SINCE, now);

        // Distribui o tempo creditado entre os dias atravessados.
        // O limite de 15 minutos continua sendo aplicado antes desta etapa.
        addDailyMillis(prefs, editor, now - elapsed, now, titleId);

        editor.apply();
    }

    private static void addDailyMillis(
            SharedPreferences prefs,
            SharedPreferences.Editor editor,
            long start,
            long end,
            String titleId) {

        if (start >= end) return;

        Set<String> days = new HashSet<>(
                prefs.getStringSet(KEY_PLAYED_DAYS, Collections.emptySet()));

        Calendar cursor = Calendar.getInstance();
        cursor.setTimeInMillis(start);

        while (cursor.getTimeInMillis() < end) {
            long segmentStart = cursor.getTimeInMillis();

            Calendar nextDay = (Calendar) cursor.clone();
            nextDay.set(Calendar.HOUR_OF_DAY, 0);
            nextDay.set(Calendar.MINUTE, 0);
            nextDay.set(Calendar.SECOND, 0);
            nextDay.set(Calendar.MILLISECOND, 0);
            nextDay.add(Calendar.DAY_OF_YEAR, 1);

            long segmentEnd = Math.min(end, nextDay.getTimeInMillis());
            if (segmentEnd <= segmentStart) break;

            String day = dayKey(segmentStart);
            long duration = segmentEnd - segmentStart;

            editor.putLong(
                    PREFIX_DAY_MS + day,
                    prefs.getLong(PREFIX_DAY_MS + day, 0L) + duration);

            String gameDayKey =
                    PREFIX_GAME_DAY_MS + titleId + "_" + day;

            editor.putLong(
                    gameDayKey,
                    prefs.getLong(gameDayKey, 0L) + duration);

            days.add(day);
            cursor.setTimeInMillis(segmentEnd);
        }

        editor.putStringSet(KEY_PLAYED_DAYS, days);
    }

    private static String dayKey(long timeMillis) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US)
                .format(new java.util.Date(timeMillis));
    }

    private static void markDayPlayed(SharedPreferences prefs, long now) {
        Set<String> days = new HashSet<>(
                prefs.getStringSet(KEY_PLAYED_DAYS, Collections.emptySet()));
        if (days.add(dayKey(now))) {
            prefs.edit().putStringSet(KEY_PLAYED_DAYS, days).apply();
        }
    }

    /** Atualiza o streak exclusivo do jogo, no máximo uma vez por dia. */
    private static void markGameDayPlayed(SharedPreferences prefs, String titleId, long now) {
        if (titleId == null || titleId.isEmpty()) return;

        String today = dayKey(now);
        String lastDay = prefs.getString(PREFIX_GAME_LAST_DAY + titleId, "");
        if (today.equals(lastDay)) return;

        long streak = prefs.getLong(PREFIX_GAME_STREAK + titleId, 0L);
        streak = isYesterday(lastDay, now) ? streak + 1L : 1L;

        prefs.edit()
                .putString(PREFIX_GAME_LAST_DAY + titleId, today)
                .putLong(PREFIX_GAME_STREAK + titleId, streak)
                .apply();
    }

    private static boolean isYesterday(String day, long now) {
        if (day == null || day.isEmpty()) return false;

        Calendar yesterday = Calendar.getInstance();
        yesterday.setTimeInMillis(now);
        yesterday.set(Calendar.HOUR_OF_DAY, 0);
        yesterday.set(Calendar.MINUTE, 0);
        yesterday.set(Calendar.SECOND, 0);
        yesterday.set(Calendar.MILLISECOND, 0);
        yesterday.add(Calendar.DAY_OF_YEAR, -1);

        return day.equals(dayKey(yesterday.getTimeInMillis()));
    }

    private static int currentGameStreak(SharedPreferences prefs, String titleId, long now) {
        String lastDay = prefs.getString(PREFIX_GAME_LAST_DAY + titleId, "");
        if (!dayKey(now).equals(lastDay) && !isYesterday(lastDay, now)) return 0;

        long streak = prefs.getLong(PREFIX_GAME_STREAK + titleId, 0L);
        return (int) Math.min(Integer.MAX_VALUE, streak);
    }

    public static synchronized long totalMillis(Context context) {
        try {
            return prefs(context).getLong(KEY_TOTAL_MS, 0L);
        } catch (Exception e) {
            return 0L;
        }
    }

    public static synchronized List<GameStat> gamesByTime(Context context) {
        List<GameStat> result = new ArrayList<>();
        try {
            SharedPreferences prefs = prefs(context);
            Set<String> titleIds = new HashSet<>();

            for (String key : prefs.getAll().keySet()) {
                if (key.startsWith(PREFIX_GAME_MS)) {
                    titleIds.add(key.substring(PREFIX_GAME_MS.length()));
                } else if (key.startsWith(PREFIX_GAME_SESSIONS)) {
                    titleIds.add(key.substring(PREFIX_GAME_SESSIONS.length()));
                }
            }

            long now = System.currentTimeMillis();

            for (String titleId : titleIds) {
                long millis = prefs.getLong(PREFIX_GAME_MS + titleId, 0L);
                long sessions = prefs.getLong(PREFIX_GAME_SESSIONS + titleId, 0L);

                if (millis <= 0L && sessions <= 0L) continue;

                String name = prefs.getString(PREFIX_GAME_NAME + titleId, titleId);
                int streak = currentGameStreak(prefs, titleId, now);
                long lastPlayed = prefs.getLong(
                        PREFIX_GAME_LAST_PLAYED + titleId, 0L);

                result.add(new GameStat(
                        titleId, name, millis, sessions, streak, lastPlayed));
            }
        } catch (Exception ignored) {
        }

        Collections.sort(result, (a, b) -> {
            int timeOrder = Long.compare(b.millis, a.millis);
            if (timeOrder != 0) return timeOrder;
            return Long.compare(b.lastPlayed, a.lastPlayed);
        });

        return result;
    }

    /**
     * Ranking por período usando somente os registros diários por jogo.
     * O histórico total antigo permanece preservado.
     */
    public static synchronized List<GameStat> gamesByPeriod(
            Context context, long startTimeMillis) {

        List<GameStat> result = new ArrayList<>();

        try {
            SharedPreferences prefs = prefs(context);

            String startDay = dayKey(startTimeMillis);
            String endDay = dayKey(System.currentTimeMillis());

            Set<String> titleIds = new HashSet<>();
            Map<String, Long> totals = new java.util.HashMap<>();

            for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
                String key = entry.getKey();

                if (!key.startsWith(PREFIX_GAME_DAY_MS)
                        || !(entry.getValue() instanceof Long)) {
                    continue;
                }

                String value = key.substring(PREFIX_GAME_DAY_MS.length());
                int separator = value.indexOf('_');

                if (separator <= 0 || separator != 8) continue;

                String titleId = value.substring(0, separator);
                String day = value.substring(separator + 1);

                if (day.compareTo(startDay) < 0
                        || day.compareTo(endDay) > 0) {
                    continue;
                }

                long millis = (Long) entry.getValue();
                if (millis <= 0L) continue;

                titleIds.add(titleId);
                totals.put(titleId,
                        totals.getOrDefault(titleId, 0L) + millis);
            }

            long now = System.currentTimeMillis();

            for (String titleId : titleIds) {
                long millis = totals.getOrDefault(titleId, 0L);
                String name = prefs.getString(
                        PREFIX_GAME_NAME + titleId, titleId);
                long sessions = prefs.getLong(
                        PREFIX_GAME_SESSIONS + titleId, 0L);
                int streak = currentGameStreak(prefs, titleId, now);
                long lastPlayed = prefs.getLong(
                        PREFIX_GAME_LAST_PLAYED + titleId, 0L);

                result.add(new GameStat(
                        titleId, name, millis, sessions, streak, lastPlayed));
            }

        } catch (Exception ignored) {
        }

        Collections.sort(result, (a, b) -> {
            int timeOrder = Long.compare(b.millis, a.millis);
            if (timeOrder != 0) return timeOrder;
            return Long.compare(b.lastPlayed, a.lastPlayed);
        });

        return result;
    }

    public static synchronized Set<String> playedDays(Context context) {
        try {
            return new HashSet<>(prefs(context)
                    .getStringSet(KEY_PLAYED_DAYS, Collections.emptySet()));
        } catch (Exception e) {
            return Collections.emptySet();
        }
    }

    /** Tempo efetivamente registrado em um dia local específico. */
    public static synchronized long millisPlayedOnDay(
            Context context, long dayTimeMillis) {
        try {
            return prefs(context).getLong(
                    PREFIX_DAY_MS + dayKey(dayTimeMillis), 0L);
        } catch (Exception e) {
            return 0L;
        }
    }

    /** Soma do tempo registrado de segunda-feira até domingo da semana atual. */
    public static synchronized long weeklyMillis(Context context) {
        try {
            SharedPreferences prefs = prefs(context);
            Calendar day = Calendar.getInstance();

            int daysSinceMonday =
                    (day.get(Calendar.DAY_OF_WEEK) + 5) % 7;
            day.add(Calendar.DAY_OF_YEAR, -daysSinceMonday);
            day.set(Calendar.HOUR_OF_DAY, 0);
            day.set(Calendar.MINUTE, 0);
            day.set(Calendar.SECOND, 0);
            day.set(Calendar.MILLISECOND, 0);

            long total = 0L;
            for (int i = 0; i < 7; i++) {
                total += prefs.getLong(
                        PREFIX_DAY_MS + dayKey(day.getTimeInMillis()), 0L);
                day.add(Calendar.DAY_OF_YEAR, 1);
            }
            return total;
        } catch (Exception e) {
            return 0L;
        }
    }

    /**
     * Streak atual: dias consecutivos jogando terminando hoje ou, se hoje
     * ainda não jogou, terminando ontem (a sequência ainda está viva).
     */
    public static synchronized int currentStreak(Context context) {
        Set<String> days = playedDays(context);
        if (days.isEmpty()) return 0;

        Calendar cursor = Calendar.getInstance();
        if (!days.contains(dayKey(cursor.getTimeInMillis()))) {
            cursor.add(Calendar.DAY_OF_YEAR, -1);
            if (!days.contains(dayKey(cursor.getTimeInMillis()))) return 0;
        }

        int streak = 0;
        while (days.contains(dayKey(cursor.getTimeInMillis()))) {
            streak++;
            cursor.add(Calendar.DAY_OF_YEAR, -1);
        }
        return streak;
    }
}
