// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 hangothanhh

package com.dex120.s22;

import android.app.Activity;
import android.content.ComponentName;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Display;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import rikka.shizuku.Shizuku;

final class ShizukuDisplayControls implements ServiceConnection {
    private static final int REQUEST_PERMISSION = 411;
    private final Activity activity;
    private final DisplayManager displays;
    private final Shizuku.UserServiceArgs serviceArgs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService commands = Executors.newSingleThreadExecutor();
    private final Shizuku.OnRequestPermissionResultListener permissionListener =
            (request, result) -> {
                if (request == REQUEST_PERMISSION) main.post(() -> onPermission(result));
            };
    private final Runnable timeout = () -> fail("Không kết nối được dịch vụ Shizuku.");
    private Runnable pending;
    private IBinder service;
    private boolean bound;
    private boolean running;
    private boolean closed;

    ShizukuDisplayControls(Activity activity) {
        this.activity = activity;
        displays = activity.getSystemService(DisplayManager.class);
        serviceArgs = new Shizuku.UserServiceArgs(new ComponentName(activity, DisplayUserService.class))
                .tag("dex_display_controls").processNameSuffix("display_controls").version(1).daemon(false);
        Shizuku.addRequestPermissionResultListener(permissionListener);
    }

    void apply(Display display, DisplayAction action, String value) {
        if (pending != null || running) {
            notifyUser("Đang xử lý thay đổi trước.");
            return;
        }
        try {
            if (!Shizuku.pingBinder() || Shizuku.getVersion() < 13) {
                notifyUser("Cần khởi động Shizuku 13 trở lên.");
                return;
            }
            pending = () -> runCommand(display, action, value);
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                connect();
            } else if (Shizuku.shouldShowRequestPermissionRationale()) {
                fail("Hãy cấp quyền ứng dụng này trong Shizuku.");
            } else {
                Shizuku.requestPermission(REQUEST_PERMISSION);
            }
        } catch (RuntimeException e) {
            fail("Dịch vụ Shizuku không sẵn sàng.");
        }
    }

    private void onPermission(int result) {
        if (closed || pending == null) return;
        if (result == PackageManager.PERMISSION_GRANTED) connect();
        else fail("Bạn chưa cấp quyền Shizuku.");
    }

    private void connect() {
        if (service != null && service.pingBinder()) {
            runPending();
            return;
        }
        try {
            bound = true;
            main.postDelayed(timeout, 8000);
            Shizuku.bindUserService(serviceArgs, this);
        } catch (RuntimeException e) {
            fail("Không mở được dịch vụ Shizuku.");
        }
    }

    @Override
    public void onServiceConnected(ComponentName name, IBinder binder) {
        main.post(() -> {
            if (closed || !bound) return;
            service = binder;
            runPending();
        });
    }

    @Override
    public void onServiceDisconnected(ComponentName name) {
        main.post(() -> {
            service = null;
            if (!closed && pending != null) fail("Shizuku đã ngắt kết nối.");
        });
    }

    private void runPending() {
        main.removeCallbacks(timeout);
        Runnable task = pending;
        pending = null;
        if (task != null) task.run();
    }

    private void runCommand(Display selected, DisplayAction action, String value) {
        Display current = displays.getDisplay(selected.getDisplayId());
        if (current == null || current.getDisplayId() == Display.DEFAULT_DISPLAY
                || (current.getFlags() & Display.FLAG_PRESENTATION) == 0
                || !current.getName().equals(selected.getName())) {
            notifyUser("Màn hình đã ngắt kết nối. Hãy chọn lại.");
            return;
        }
        IBinder binder = service;
        running = true;
        commands.execute(() -> {
            String message;
            try {
                RootShell.Result result = DisplayUserService.apply(binder, action, current.getDisplayId(), value);
                message = result.isOk()
                        ? "Đã gửi cấu hình cho " + current.getName()
                        : "Android không áp dụng được: " + (result.stderr.isEmpty() ? result.stdout : result.stderr);
            } catch (Exception e) {
                message = "Shizuku đã ngắt kết nối hoặc từ chối lệnh.";
            }
            String finished = message;
            main.post(() -> {
                running = false;
                notifyUser(finished);
            });
        });
    }

    private void fail(String message) {
        pending = null;
        main.removeCallbacks(timeout);
        disconnect();
        notifyUser(message);
    }

    private void disconnect() {
        service = null;
        if (!bound) return;
        bound = false;
        try {
            Shizuku.unbindUserService(serviceArgs, this, true);
        } catch (RuntimeException ignored) {
            // Shizuku may already have been stopped.
        }
    }

    private void notifyUser(String message) {
        if (!closed) Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }

    void close() {
        closed = true;
        pending = null;
        main.removeCallbacks(timeout);
        Shizuku.removeRequestPermissionResultListener(permissionListener);
        disconnect();
        commands.shutdownNow();
    }
}
