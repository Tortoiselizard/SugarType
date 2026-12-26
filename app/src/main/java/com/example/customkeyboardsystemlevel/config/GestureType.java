package com.example.customkeyboardsystemlevel.config;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public enum GestureType {
    CLICK,
    HOLD,
    RIGHT,
    LEFT,
    UP,
    DOWN,
    UP_LEFT,
    UP_RIGHT,
    DOWN_LEFT,
    DOWN_RIGHT;

    public static final List<GestureType> DIRECTIONS = Collections.unmodifiableList(Arrays.asList(
            RIGHT,
            LEFT,
            UP,
            DOWN,
            UP_LEFT,
            UP_RIGHT,
            DOWN_LEFT,
            DOWN_RIGHT
    ));

    public static GestureType fromName(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        try {
            return GestureType.valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
