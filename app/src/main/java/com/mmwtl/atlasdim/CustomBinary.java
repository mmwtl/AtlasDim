package com.mmwtl.atlasdim;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class CustomBinary {
    static final int SLOTS = 5;
    static final String DEFAULT_SCRIPT =
            "cd /tmp\n"
            + "export PATH=\"/tmp/bin:$PATH\"\n"
            + "export LD_LIBRARY_PATH=\"/apps/cluster/FX11_J1/lib:/apps/cluster/common/lib:/usr/lib64:$LD_LIBRARY_PATH\"";
    enum Action { BOOT, IMPORT, STATUS, START, STOP, DELETE }

    private final int boot;
    private final String path;
    private final String shared;
    private final File target;
    private final SharedPreferences metadata;

    static String path(int slot) {
        return "/tmp/atlasdim-user-" + slot;
    }

    CustomBinary(Context context, int slot) {
        boot = android.provider.Settings.Global.getInt(context.getContentResolver(),
                android.provider.Settings.Global.BOOT_COUNT, 0);
        String name = "atlasdim-user-" + slot;
        path = path(slot);
        shared = DimDaemon.SHARED_QNX + "/" + name;
        target = new File(DimDaemon.SHARED_ANDROID, name);
        metadata = context.getSharedPreferences(name, Context.MODE_PRIVATE);
    }

    static SharedPreferences environment(Context context) {
        return context.getSharedPreferences("qnx-environment", Context.MODE_PRIVATE);
    }

    boolean installed() {
        return metadata.contains("hash");
    }

    boolean autoStart() {
        return installed() && metadata.getBoolean("auto", false);
    }

    void setAutoStart(boolean enabled) {
        metadata.edit().putBoolean("auto", enabled).putInt("handled", boot).apply();
    }

    boolean pending() {
        return autoStart() && metadata.getInt("handled", -1) != boot;
    }

    String description() {
        return metadata.contains("hash") ? metadata.getString("name", "") + "\nSHA-256  "
                + metadata.getString("hash", "") : "Файл не выбран";
    }

    static String pid(String output, String path) throws IOException {
        Matcher match = Pattern.compile("(?m)^[ \\t]*(\\d+)[ \\t]+" + Pattern.quote(path)
                + "[ \\t]*\\r?$").matcher(output);
        if (!match.find()) return null;
        String id = match.group(1);
        if (match.find()) throw new IOException("Несколько процессов слота. Проверьте QNX.");
        return id;
    }

    private static String exec(QnxShell shell, String command) throws IOException {
        QnxShell.Result result = shell.exec(command);
        if (!result.ok()) throw new IOException(command + " — ошибка " + result.exitCode);
        return result.output;
    }

    private boolean matches(QnxShell shell, String file, String hash) throws IOException {
        QnxShell.Result result = shell.exec("openssl sha256 " + file);
        return result.ok() && result.output.contains("= " + hash);
    }

    // Сериализуем также операции из пересозданной Activity.
    String perform(Context context, String host, String password, Action action, Uri uri) throws Exception {
        synchronized (CustomBinary.class) {
            if (action == Action.BOOT && !pending()) return "Пропущен";
            if (action == Action.STOP) metadata.edit().putInt("handled", boot).apply();
            try (QnxShell shell = QnxShell.open(host, "root", password)) {
                String id = pid(exec(shell, "pidin ar"), path);
                if (action == Action.STATUS) return status(id);
                if (action == Action.STOP) {
                    if (id == null) return status(null);
                    exec(shell, "kill -TERM " + id);
                    exec(shell, "sleep 1");
                    return status(pid(exec(shell, "pidin ar"), path));
                }
                if (id != null && action == Action.BOOT) {
                    metadata.edit().putInt("handled", boot).apply();
                    return status(id);
                }
                if (id != null) return status(id) + ". Сначала остановите процесс.";
                if (action == Action.DELETE) {
                    exec(shell, "rm -f " + path + " " + path + ".new " + path + ".env " + path + ".log");
                    Files.deleteIfExists(target.toPath());
                    metadata.edit().clear().apply();
                    return "Файлы слота удалены";
                }
                if (action == Action.IMPORT) return install(context, shell, uri);
                String hash = metadata.getString("hash", "");
                if (hash.isEmpty() || !matches(shell, shared, hash)) {
                    throw new IOException("Копия в шаре отсутствует или изменена. Выберите файл заново.");
                }
                if (matches(shell, path, hash)) {
                    exec(shell, "test -x " + path + " || (chmod 755 " + path + " && test -x " + path + ")");
                } else {
                    exec(shell, "cp " + shared + " " + path + ".new");
                    if (!matches(shell, path + ".new", hash)) throw new IOException("Ошибка SHA-256 в /tmp");
                    exec(shell, "chmod 755 " + path + ".new && mv -f " + path + ".new " + path);
                }
                String script = environment(context).getString("script", DEFAULT_SCRIPT);
                String command = path;
                if (!script.trim().isEmpty()) {
                    String file = path + ".env";
                    byte[] bytes = wrapper(script, path).getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    exec(shell, "rm -f " + file + " && (umask 077; set -C; : > " + file + ")");
                    DimDaemon.appendViaTelnet(shell, bytes, file);
                    if (!matches(shell, file, ClusterFont.sha256(bytes))) {
                        throw new IOException("Ошибка SHA-256 скрипта окружения");
                    }
                    command = "sh -e " + file;
                }
                // После отправки команды потеря связи не должна приводить к повторному запуску.
                if (action == Action.BOOT && (!pending() || Thread.currentThread().isInterrupted())) {
                    return "Пропущен";
                }
                if (autoStart() && !metadata.edit().putInt("handled", boot).commit()) {
                    throw new IOException("Не удалось сохранить состояние автозапуска");
                }
                // O_APPEND позволяет обнулить лог без дыр в файле работающего процесса.
                exec(shell, ": > " + path + ".log");
                exec(shell, command + " </dev/null >>" + path + ".log 2>&1 &");
                exec(shell, "sleep 1");
                id = pid(exec(shell, "pidin ar"), path);
                return id == null ? "Процесс не найден. Лог QNX — " + path + ".log" : status(id);
            }
        }
    }

    // Отдельный shell сохраняет окружение только для слота. exec сохраняет PID.
    static String wrapper(String script, String path) {
        return "rm -f \"$0\"\n" + script.replace("\r\n", "\n").replace('\r', '\n')
                + "\nexec " + path + "\n";
    }

    private String status(String id) {
        return id == null ? "Не запущен" : "Запущен, PID " + id;
    }

    private String install(Context context, QnxShell shell, Uri uri) throws Exception {
        String name = uri.getLastPathSegment();
        try (Cursor cursor = context.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) name = cursor.getString(0);
        }
        File local = File.createTempFile("binary", ".tmp", context.getCacheDir());
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = context.getContentResolver().openInputStream(uri);
                 java.io.OutputStream out = Files.newOutputStream(local.toPath())) {
                if (input == null) throw new IOException("Не удалось открыть файл");
                byte[] buffer = new byte[32768];
                int n;
                while ((n = input.read(buffer)) != -1) {
                    digest.update(buffer, 0, n);
                    out.write(buffer, 0, n);
                }
            }
            if (local.length() == 0) throw new IOException("Пустой файл");
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) hex.append(String.format("%02x", b));
            String hash = hex.toString();
            boolean cached = matches(shell, shared, hash);
            if (!cached) {
                File part = File.createTempFile(target.getName(), ".part", target.getParentFile());
                try {
                    Files.copy(local.toPath(), part.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    if (!matches(shell, DimDaemon.SHARED_QNX + "/" + part.getName(), hash)) {
                        throw new IOException("Ошибка SHA-256 в шаре");
                    }
                    Files.move(part.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE);
                } finally {
                    Files.deleteIfExists(part.toPath());
                }
            }
            SharedPreferences.Editor edit = metadata.edit();
            if (!hash.equals(metadata.getString("hash", ""))) edit.remove("auto");
            edit.putString("name", name).putString("hash", hash).apply();
            return cached ? "Файл уже в шаре" : "Скопирован в шару";
        } finally {
            Files.deleteIfExists(local.toPath());
        }
    }
}
