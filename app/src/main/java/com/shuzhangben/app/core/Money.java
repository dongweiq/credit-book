package com.shuzhangben.app.core;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 金额工具：内部一律用「分」存，避免小数误差。
 */
public final class Money {

    private Money() {
    }

    /** 把用户输入的元（"45" / "45.5" / "45块"）解析成分；不合法返回 -1。 */
    public static long parseYuan(String s) {
        if (s == null) return -1;
        s = s.trim();
        s = s.replace("块钱", "").replace("元钱", "")
                .replace("块", "").replace("元", "").replace("圆", "")
                .replace("钱", "").replace("¥", "").replace("￥", "").trim();
        if (s.isEmpty()) return -1;
        try {
            BigDecimal d = new BigDecimal(s);
            if (d.signum() < 0) return -1;
            return d.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
        } catch (Exception e) {
            return -1;
        }
    }

    /** 45 -> "45"；45.5 -> "45.5"；带分 -> "45.25"。给朗读用，不带符号。 */
    public static String fmt(long cents) {
        long v = cents < 0 ? -cents : cents;
        long y = v / 100;
        long c = v % 100;
        if (c == 0) return String.valueOf(y);
        if (c % 10 == 0) return y + "." + (c / 10);
        return y + "." + (c < 10 ? "0" + c : String.valueOf(c));
    }

    /** 显示用：¥1,240 / ¥45.5 / ¥0 */
    public static String display(long cents) {
        boolean neg = cents < 0;
        long v = neg ? -cents : cents;
        long y = v / 100;
        long c = v % 100;
        String s = "¥" + String.format("%,d", y);
        if (c != 0) {
            if (c % 10 == 0) s += "." + (c / 10);
            else s += "." + (c < 10 ? "0" + c : String.valueOf(c));
        }
        return neg ? "-" + s : s;
    }
}
