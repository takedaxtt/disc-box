package com.takeda.xbox360presence;

import android.content.Context;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.zip.ZipOutputStream;
import java.util.zip.ZipEntry;
import java.io.FileOutputStream;
import java.io.FileInputStream;

public final class Diagnostics {
    private static File sessionDirectory;

    private Diagnostics() {}

    public static synchronized void startSession(Context context) {
        File base = new File(context.getFilesDir(), "diagnostics");
        sessionDirectory = new File(
            base,
            "session-" + System.currentTimeMillis()
        );

        if (!sessionDirectory.mkdirs()) {
            if (!sessionDirectory.isDirectory()) {
                sessionDirectory = null;
                android.util.Log.e("DiscBox", "Não foi possível criar pasta de diagnóstico.");
                return;
            }
        }

        log("diagnostics_session_started");
    }

    public static synchronized String getDirectory() {
        return sessionDirectory == null
            ? ""
            : sessionDirectory.getAbsolutePath();
    }

    public static synchronized void log(String message) {
        if (sessionDirectory == null) return;

        File file = new File(sessionDirectory, "events.log");

        try (FileWriter writer = new FileWriter(file, true)) {
            writer.write(
                System.currentTimeMillis() + " " + message + "\n"
            );
        } catch (IOException e) {
            android.util.Log.e("DiscBox", "Erro ao gravar diagnóstico.", e);
        }
    }

    public static synchronized File createExportArchive(Context context)
            throws IOException {
        File base = new File(context.getFilesDir(), "diagnostics");

        if (!base.isDirectory()) {
            throw new IOException("Pasta de diagnósticos não encontrada.");
        }

        File archive = new File(
            context.getCacheDir(),
            "discbox-diagnostics-" + System.currentTimeMillis() + ".zip"
        );

        try (ZipOutputStream zip =
                new ZipOutputStream(new FileOutputStream(archive))) {

            File[] sessions = base.listFiles();

            if (sessions == null) {
                throw new IOException("Não foi possível listar as sessões.");
            }

            for (File session : sessions) {
                if (session.isDirectory()) {
                    addDiagnosticFiles(session, base, zip);
                }
            }
        } catch (IOException e) {
            archive.delete();
            throw e;
        }

        if (archive.length() == 0L) {
            archive.delete();
            throw new IOException("Nenhum registro encontrado.");
        }

        return archive;
    }

    private static void addDiagnosticFiles(
            File directory, File base, ZipOutputStream zip)
            throws IOException {

        File[] files = directory.listFiles();
        if (files == null) return;

        for (File file : files) {
            if (file.isDirectory()) {
                addDiagnosticFiles(file, base, zip);
                continue;
            }

            String name = file.getName();

            if (!name.equals("events.log")
                    && !name.equals("native-events.log")
                    && !name.equals("discord.log")) {
                continue;
            }

            String entryName = base.toPath()
                    .relativize(file.toPath())
                    .toString()
                    .replace(File.separatorChar, '/');

            zip.putNextEntry(new ZipEntry(entryName));

            try (FileInputStream input = new FileInputStream(file)) {
                byte[] buffer = new byte[8192];
                int count;

                while ((count = input.read(buffer)) != -1) {
                    zip.write(buffer, 0, count);
                }
            }

            zip.closeEntry();
        }
    }

}
