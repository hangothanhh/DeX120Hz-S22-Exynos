// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 hangothanhh

package com.dex120.s22;

import java.util.Arrays;

/** The only operations accepted by the display utility service. */
public enum DisplayAction {
    SIZE, DENSITY, ROTATION;

    public String[] arguments(int displayId, String value) {
        String wm = "/system/bin/wm";
        String id = String.valueOf(displayId);
        if (displayId <= 0 || value == null) throw new IllegalArgumentException("Màn hình ngoài không hợp lệ");
        switch (this) {
            case SIZE:
                if ("reset".equals(value) || validSize(value)) return new String[]{wm, "size", value, "-d", id};
                break;
            case DENSITY:
                if ("reset".equals(value) || inRange(value, 72, 640)) return new String[]{wm, "density", value, "-d", id};
                break;
            case ROTATION:
                if ("free".equals(value)) return new String[]{wm, "user-rotation", "-d", id, "free"};
                if (Arrays.asList("0", "1", "2", "3").contains(value)) {
                    return new String[]{wm, "user-rotation", "-d", id, "lock", value};
                }
                break;
            default: break;
        }
        throw new IllegalArgumentException("Giá trị ngoài phạm vi");
    }

    private static boolean validSize(String value) {
        String[] dims = value.split("x", -1);
        return dims.length == 2 && inRange(dims[0], 200, 8192) && inRange(dims[1], 200, 8192);
    }

    private static boolean inRange(String text, int min, int max) {
        if (text == null || !text.matches("[1-9][0-9]{0,3}")) return false;
        int parsed = Integer.parseInt(text);
        return parsed >= min && parsed <= max;
    }
}
