package com.shuzhangben.app.core;

import java.util.Calendar;

/**
 * 把阿拉伯数字念成中文：给离线朗读用（朗读模型的词典里没有 0-9 这些数字，必须写成汉字）。
 * 45 -> 四十五；120 -> 一百二十；105 -> 一百零五；1240 -> 一千二百四十；12000 -> 一万二千。
 */
public final class Spoken {

    private static final String[] DIG = {"零", "一", "二", "三", "四", "五", "六", "七", "八", "九"};
    private static final String[] UNIT = {"", "十", "百", "千"};

    private Spoken() {
    }

    /** 非负整数读法，范围 0 ~ 99,999,999。 */
    public static String intZh(long n) {
        if (n < 0) n = -n;
        if (n == 0) return "零";
        if (n >= 100000000L) return String.valueOf(n);
        long wan = n / 10000;
        int low = (int) (n % 10000);
        StringBuilder sb = new StringBuilder();
        if (wan > 0) {
            sb.append(section(wan, true)).append("万");
            if (low > 0 && low < 1000) sb.append("零");
        }
        if (low > 0) sb.append(section(low, wan == 0));
        return sb.toString();
    }

    /** 1 ~ 9999 的读法；allowLeadingShi 为真时，开头的「十」读成「十」而不是「一十」。 */
    private static String section(long s, boolean allowLeadingShi) {
        int[] d = new int[4];
        long t = s;
        for (int i = 0; i < 4; i++) {
            d[i] = (int) (t % 10);
            t /= 10;
        }
        StringBuilder sb = new StringBuilder();
        boolean zero = false;
        for (int i = 3; i >= 0; i--) {
            if (d[i] == 0) {
                if (sb.length() > 0) zero = true;
            } else {
                if (zero) {
                    sb.append("零");
                    zero = false;
                }
                if (i == 1 && d[i] == 1 && sb.length() == 0 && allowLeadingShi) {
                    sb.append("十");
                } else {
                    sb.append(DIG[d[i]]).append(UNIT[i]);
                }
            }
        }
        return sb.toString();
    }

    /**
     * 金额（分）的读法，带单位：4500 -> 四十五块；4550 -> 四十五块五毛；4505 -> 四十五块零五分；
     * 4150 -> 四十一块五毛；50 -> 五毛；5 -> 五分；0 -> 零块。
     */
    public static String money(long cents) {
        if (cents < 0) cents = -cents;
        long yuan = cents / 100;
        int jiao = (int) ((cents / 10) % 10);
        int fen = (int) (cents % 10);
        StringBuilder sb = new StringBuilder();
        if (yuan > 0) {
            sb.append(intZh(yuan)).append("块");
            if (jiao == 0 && fen == 0) return sb.toString();
            if (jiao == 0) sb.append("零");
        }
        if (jiao > 0) sb.append(DIG[jiao]).append("毛");
        if (fen > 0) sb.append(DIG[fen]).append("分");
        if (sb.length() == 0) return "零块";
        return sb.toString();
    }

    /** 日期念法：12月5日 -> 十二月五日。 */
    public static String md(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return intZh(c.get(Calendar.MONTH) + 1) + "月" + intZh(c.get(Calendar.DAY_OF_MONTH)) + "日";
    }
}
