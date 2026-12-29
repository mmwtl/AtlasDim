package com.mmwtl.atlasdim;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.IOException;

/** Один сеанс чтения только для видимого слота. */
final class BinaryLog extends LinearLayout {
    private final TextView title;
    private final TextView output;
    private final ScrollView scroll;
    private final Button pause;
    private final Button copy;
    private int slot;
    private String host;
    private String password;
    private boolean active;
    private boolean paused;
    private boolean readingHistory;
    private volatile Thread reader;
    private QnxShell connection;

    BinaryLog(Context context) {
        super(context);
        setOrientation(VERTICAL);
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        title = Ui.text(context, "", 15, Ui.TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(title, new LayoutParams(0, -2, 1));
        pause = Ui.button(context, "Пауза");
        pause.setOnClickListener(v -> {
            paused = !paused;
            pause.setText(paused ? "Продолжить" : "Пауза");
            readingHistory = false;
            if (!paused) scrollToEnd();
            restart(false);
        });
        row.addView(pause);
        Button clear = Ui.button(context, "Очистить");
        clear.setOnClickListener(v -> new AlertDialog.Builder(context, android.R.style.Theme_Material_Dialog_Alert)
                .setMessage("Очистить лог слота " + slot + " на QNX?")
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Очистить", (d, which) -> restart(true)).show());
        row.addView(clear);
        copy = Ui.button(context, "Копировать");
        copy.setEnabled(false);
        row.addView(copy);
        addView(row);
        scroll = new ScrollView(context);
        scroll.setBackground(Ui.rounded(0xff141719, Ui.dp(context, 8)));
        output = Ui.text(context, "", 14, 0xffc7dce5);
        output.setTypeface(Typeface.MONOSPACE);
        output.setLineSpacing(0, 1.18f);
        int pad = Ui.dp(context, 12);
        output.setPadding(pad, pad, pad, pad);
        scroll.addView(output);
        copy.setOnClickListener(v -> {
            context.getSystemService(ClipboardManager.class)
                    .setPrimaryClip(ClipData.newPlainText("QNX " + slot, output.getText()));
            android.widget.Toast.makeText(context, "Лог скопирован", android.widget.Toast.LENGTH_SHORT).show();
        });
        scroll.setOnTouchListener((v, event) -> {
            if (scroll.canScrollVertically(-1) || scroll.canScrollVertically(1)) {
                v.getParent().requestDisallowInterceptTouchEvent(true);
            }
            return false;
        });
        scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
            if (y < oldY && v.canScrollVertically(1)) readingHistory = true;
            if (!v.canScrollVertically(1)) readingHistory = false;
        });
        addView(scroll, new LayoutParams(-1, Ui.dp(context, 320)));
    }

    void select(int number) {
        slot = number;
        paused = readingHistory = false;
        pause.setText("Пауза");
        display("");
        restart(false);
    }

    void watch(boolean visible, String address, String secret) {
        active = visible;
        host = address;
        password = secret;
        restart(false);
    }

    private void display(String text) {
        copy.setEnabled(!text.isEmpty());
        String value = text.isEmpty() ? "Нет записей" : text;
        if (!value.contentEquals(output.getText())) {
            output.setText(value);
            scrollToEnd();
        }
    }

    private void scrollToEnd() {
        scroll.post(() -> scroll.scrollTo(0, output.getHeight()));
    }

    private synchronized void restart(boolean clear) {
        if (reader != null) reader.interrupt();
        reader = null;
        if (connection != null) connection.close();
        connection = null;
        if (!active) return;
        title.setText("Лог " + slot + (paused ? " · пауза" : " · подключение…"));
        if (paused && !clear) return;
        String address = host;
        String secret = password;
        String file = CustomBinary.path(slot) + ".log";
        reader = new Thread(() -> read(address, secret, file, clear), "QnxLog");
        reader.start();
    }

    private void read(String address, String secret, String file, boolean clear) {
        Thread current = Thread.currentThread();
        while (!current.isInterrupted()) {
            long start = SystemClock.elapsedRealtime();
            try (QnxShell shell = QnxShell.open(address, "root", secret)) {
                synchronized (this) {
                    if (current != reader) return;
                    connection = shell;
                }
                if (clear) {
                    if (!shell.exec(": > " + file).ok()) throw new IOException("Очистка");
                    clear = false;
                    post(() -> {
                        if (reader != current) return;
                        readingHistory = false;
                        display("");
                        if (paused) restart(false);
                    });
                }
                while (!current.isInterrupted()) {
                    QnxShell.Result result = shell.exec("if test -f " + file
                            + "; then tail -c 65536 " + file + " | tail -500; fi", 5000);
                    if (!result.ok()) throw new IOException("Чтение");
                    post(() -> {
                        if (reader != current || paused || readingHistory) return;
                        title.setText("Лог " + slot + " · 1 с");
                        display(result.output);
                    });
                    Thread.sleep(Math.max(0, 1000 - (SystemClock.elapsedRealtime() - start)));
                    start = SystemClock.elapsedRealtime();
                }
            } catch (IOException e) {
                if (current.isInterrupted()) return;
                boolean failedClear = clear;
                clear = false;
                post(() -> {
                    if (reader != current) return;
                    title.setText("Лог " + slot + " · ошибка");
                    if (failedClear) android.widget.Toast.makeText(getContext(),
                            "Не удалось очистить лог", android.widget.Toast.LENGTH_LONG).show();
                    if (paused) restart(false);
                });
                try {
                    Thread.sleep(3000);
                } catch (InterruptedException stopped) {
                    return;
                }
            } catch (InterruptedException e) {
                return;
            }
        }
    }
}
