package com.takeda.xbox360presence;

import org.apache.commons.net.ftp.FTP;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;
import org.apache.commons.net.ftp.FTPReply;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class FtpClientManager {

    private final FTPClient client = new FTPClient();
    private final Object lock = new Object();

    public static class RemoteEntry {
        public final String name;
        public final String path;
        public final boolean directory;
        public final long size;
        public final long modifiedTime;

        public RemoteEntry(String name, String path, boolean directory,
                           long size, long modifiedTime) {
            this.name = name;
            this.path = path;
            this.directory = directory;
            this.size = size;
            this.modifiedTime = modifiedTime;
        }
    }

    public boolean connect(String host, int port,
                           String username, String password) throws IOException {
        synchronized (lock) {
            disconnectInternal();

            client.setConnectTimeout(10000);
            client.setDefaultTimeout(10000);
            client.setDataTimeout(15000);
            client.setControlEncoding("UTF-8");

            client.connect(host, port);

            if (!FTPReply.isPositiveCompletion(client.getReplyCode())) {
                disconnectInternal();
                throw new IOException("O servidor FTP recusou a conexão: "
                        + client.getReplyString());
            }

            if (!client.login(username, password)) {
                String reply = client.getReplyString();
                disconnectInternal();
                throw new IOException("Falha na autenticação FTP: " + reply);
            }

            client.enterLocalPassiveMode();
            client.setFileType(FTP.BINARY_FILE_TYPE);
            client.setBufferSize(64 * 1024);
            client.setControlKeepAliveTimeout(30);

            return true;
        }
    }

    public List<RemoteEntry> listFiles() throws IOException {
        synchronized (lock) {
            ensureConnected();

            FTPFile[] files = client.listFiles();
            List<RemoteEntry> result = new ArrayList<>();

            if (files == null) {
                throw new IOException("Não foi possível listar a pasta: "
                        + client.getReplyString());
            }

            String basePath = client.printWorkingDirectory();
            if (basePath == null || basePath.isEmpty()) {
                basePath = "/";
            }
            if (!basePath.endsWith("/")) {
                basePath += "/";
            }

            for (FTPFile file : files) {
                String name = file.getName();

                if (".".equals(name) || "..".equals(name)) {
                    continue;
                }

                String path = basePath + name;

                result.add(new RemoteEntry(
                        name,
                        path,
                        file.isDirectory(),
                        file.getSize(),
                        file.getTimestamp() != null
                                ? file.getTimestamp().getTimeInMillis() : 0L
                ));
            }

            Collections.sort(result, (a, b) -> {
                if (a.directory != b.directory) {
                    return a.directory ? -1 : 1;
                }
                return a.name.compareToIgnoreCase(b.name);
            });

            return result;
        }
    }

    public boolean changeDirectory(String path) throws IOException {
        synchronized (lock) {
            ensureConnected();

            if (!client.changeWorkingDirectory(path)) {
                throw new IOException("Não foi possível abrir a pasta: "
                        + client.getReplyString());
            }

            return true;
        }
    }

    public boolean goToParent() throws IOException {
        synchronized (lock) {
            ensureConnected();

            return client.changeToParentDirectory();
        }
    }

    public String getCurrentPath() throws IOException {
        synchronized (lock) {
            ensureConnected();

            String path = client.printWorkingDirectory();
            return path != null ? path : "/";
        }
    }

    public interface ProgressListener {
        void onProgress(long done, long total);
    }

    public boolean upload(java.io.File source, String remoteName,
                          ProgressListener progress) throws IOException {
        synchronized (lock) {
            ensureConnected();
            return uploadInternal(source, remoteName, progress,
                    new long[]{0L}, totalSize(source));
        }
    }

    private boolean uploadInternal(java.io.File source, String remoteName,
                                   ProgressListener progress,
                                   long[] done, long total)
            throws IOException {
        if (source.isDirectory()) {
            client.makeDirectory(remoteName);
            String current = client.printWorkingDirectory();
            if (!client.changeWorkingDirectory(remoteName)) return false;
            java.io.File[] children = source.listFiles();
            boolean ok = true;
            if (children != null) {
                for (java.io.File child : children) {
                    if (!uploadInternal(child, child.getName(),
                            progress, done, total)) {
                        ok = false;
                        break;
                    }
                }
            }
            client.changeWorkingDirectory(current);
            return ok;
        }
        try (java.io.FileInputStream in =
                     new java.io.FileInputStream(source);
             java.io.OutputStream out =
                     client.storeFileStream(remoteName)) {
            if (out == null) return false;
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
                done[0] += read;
                if (progress != null) progress.onProgress(done[0], total);
            }
        }
        return client.completePendingCommand();
    }

    public boolean download(String remotePath, java.io.File target,
                            boolean directory, ProgressListener progress)
            throws IOException {
        synchronized (lock) {
            ensureConnected();
            if (!directory) {
                long total = remoteSize(remotePath);
                try (java.io.OutputStream out =
                             new java.io.FileOutputStream(target);
                     java.io.InputStream in =
                             client.retrieveFileStream(remotePath)) {
                    if (in == null) return false;
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    long done = 0;
                    while ((read = in.read(buffer)) > 0) {
                        out.write(buffer, 0, read);
                        done += read;
                        if (progress != null) {
                            progress.onProgress(done, total);
                        }
                    }
                }
                return client.completePendingCommand();
            }
            if (!target.exists() && !target.mkdirs()) return false;
            String current = client.printWorkingDirectory();
            if (!client.changeWorkingDirectory(remotePath)) return false;
            FTPFile[] files = client.listFiles();
            boolean ok = true;
            if (files != null) {
                for (FTPFile file : files) {
                    String name = file.getName();
                    if (".".equals(name) || "..".equals(name)) continue;
                    String childPath = remotePath.endsWith("/")
                            ? remotePath + name
                            : remotePath + "/" + name;
                    // volta pra pasta pai antes de recursar
                    client.changeWorkingDirectory(current);
                    synchronized (lock) {
                        // download recursivo sem travar de novo:
                        // usa caminho absoluto
                    }
                    ok = downloadAbsolute(childPath,
                            new java.io.File(target, name),
                            file.isDirectory(), progress) && ok;
                    client.changeWorkingDirectory(remotePath);
                }
            }
            client.changeWorkingDirectory(current);
            return ok;
        }
    }

    private boolean downloadAbsolute(String remotePath,
                                     java.io.File target,
                                     boolean directory,
                                     ProgressListener progress)
            throws IOException {
        if (!directory) {
            long total = remoteSize(remotePath);
            try (java.io.OutputStream out =
                         new java.io.FileOutputStream(target);
                 java.io.InputStream in =
                         client.retrieveFileStream(remotePath)) {
                if (in == null) return false;
                byte[] buffer = new byte[64 * 1024];
                int read;
                long done = 0;
                while ((read = in.read(buffer)) > 0) {
                    out.write(buffer, 0, read);
                    done += read;
                    if (progress != null) progress.onProgress(done, total);
                }
            }
            return client.completePendingCommand();
        }
        if (!target.exists() && !target.mkdirs()) return false;
        String current = client.printWorkingDirectory();
        if (!client.changeWorkingDirectory(remotePath)) return false;
        FTPFile[] files = client.listFiles();
        boolean ok = true;
        if (files != null) {
            for (FTPFile file : files) {
                String name = file.getName();
                if (".".equals(name) || "..".equals(name)) continue;
                String childPath = remotePath.endsWith("/")
                        ? remotePath + name
                        : remotePath + "/" + name;
                client.changeWorkingDirectory(current);
                ok = downloadAbsolute(childPath,
                        new java.io.File(target, name),
                        file.isDirectory(), progress) && ok;
                client.changeWorkingDirectory(remotePath);
            }
        }
        client.changeWorkingDirectory(current);
        return ok;
    }

    private long remoteSize(String remotePath) {
        try {
            FTPFile[] files = client.listFiles(remotePath);
            if (files != null && files.length > 0) {
                return files[0].getSize();
            }
        } catch (Exception ignored) {
        }
        return 0L;
    }

    private long totalSize(java.io.File file) {
        if (!file.isDirectory()) return file.length();
        long total = 0;
        java.io.File[] children = file.listFiles();
        if (children != null) {
            for (java.io.File child : children) {
                total += totalSize(child);
            }
        }
        return total;
    }

    public boolean makeDirectory(String name) throws IOException {
        synchronized (lock) {
            ensureConnected();
            return client.makeDirectory(name);
        }
    }

    public boolean rename(String remotePath, String newName)
            throws IOException {
        synchronized (lock) {
            ensureConnected();
            String parent = remotePath;
            int slash = remotePath.lastIndexOf('/');
            parent = slash > 0 ? remotePath.substring(0, slash) : "/";
            String target = parent.endsWith("/")
                    ? parent + newName : parent + "/" + newName;
            return client.rename(remotePath, target);
        }
    }

    public boolean renameTo(String from, String to) throws IOException {
        synchronized (lock) {
            ensureConnected();
            return client.rename(from, to);
        }
    }

    public boolean delete(String remotePath, boolean directory)
            throws IOException {
        synchronized (lock) {
            ensureConnected();
            return deleteInternal(remotePath, directory);
        }
    }

    private boolean deleteInternal(String remotePath, boolean directory)
            throws IOException {
        if (!directory) {
            return client.deleteFile(remotePath);
        }
        String current = client.printWorkingDirectory();
        if (!client.changeWorkingDirectory(remotePath)) return false;
        FTPFile[] files = client.listFiles();
        if (files != null) {
            for (FTPFile file : files) {
                String name = file.getName();
                if (".".equals(name) || "..".equals(name)) continue;
                String childPath = remotePath.endsWith("/")
                        ? remotePath + name
                        : remotePath + "/" + name;
                client.changeWorkingDirectory(current);
                deleteInternal(childPath, file.isDirectory());
                client.changeWorkingDirectory(remotePath);
            }
        }
        client.changeWorkingDirectory(current);
        return client.removeDirectory(remotePath);
    }

    public boolean isConnected() {
        synchronized (lock) {
            return client.isConnected() && client.isAvailable();
        }
    }

    public void disconnect() {
        synchronized (lock) {
            disconnectInternal();
        }
    }

    private void ensureConnected() throws IOException {
        if (!client.isConnected()) {
            throw new IOException("Não há conexão FTP ativa.");
        }
    }

    private void disconnectInternal() {
        try {
            if (client.isConnected()) {
                try {
                    client.logout();
                } catch (Exception ignored) {
                }

                client.disconnect();
            }
        } catch (Exception ignored) {
        }
    }
}
