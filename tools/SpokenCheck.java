package com.shuzhangben.app.core;

/** 汉字数字念法自测（纯 Java，本机直接跑）。 */
public final class SpokenCheck {

    private static int pass = 0;
    private static int fail = 0;

    private static void eq(String label, String got, String want) {
        if (want.equals(got)) {
            pass++;
        } else {
            fail++;
            System.out.println("FAIL " + label + " got=[" + got + "] want=[" + want + "]");
        }
    }

    public static void main(String[] args) {
        // 整数
        long[] ns = {0, 1, 5, 9, 10, 11, 12, 19, 20, 21, 45, 99, 100, 105, 110, 111, 120, 145, 200, 999,
                1000, 1005, 1010, 1050, 1100, 1240, 2000, 2500, 9999,
                10000, 10010, 10100, 11000, 12000, 25000, 99999,
                100000, 120000, 345000, 1000000, 1240000, 10000000, 99999999};
        String[] ws = {"零", "一", "五", "九", "十", "十一", "十二", "十九", "二十", "二十一", "四十五", "九十九",
                "一百", "一百零五", "一百一十", "一百一十一", "一百二十", "一百四十五", "二百", "九百九十九",
                "一千", "一千零五", "一千零一十", "一千零五十", "一千一百", "一千二百四十", "二千", "二千五百", "九千九百九十九",
                "一万", "一万零一十", "一万零一百", "一万一千", "一万二千", "二万五千", "九万九千九百九十九",
                "十万", "十二万", "三十四万五千", "一百万", "一百二十四万", "一千万", "九千九百九十九万九千九百九十九"};
        for (int i = 0; i < ns.length; i++) {
            eq("intZh(" + ns[i] + ")", Spoken.intZh(ns[i]), ws[i]);
        }

        // 金额（分）
        eq("money(0)", Spoken.money(0), "零块");
        eq("money(50)", Spoken.money(50), "五毛");
        eq("money(5)", Spoken.money(5), "五分");
        eq("money(55)", Spoken.money(55), "五毛五分");
        eq("money(4500)", Spoken.money(4500), "四十五块");
        eq("money(4550)", Spoken.money(4550), "四十五块五毛");
        eq("money(4505)", Spoken.money(4505), "四十五块零五分");
        eq("money(4150)", Spoken.money(4150), "四十一块五毛");
        eq("money(1250)", Spoken.money(1250), "十二块五毛");
        eq("money(124000)", Spoken.money(124000), "一千二百四十块");
        eq("money(34500)", Spoken.money(34500), "三百四十五块");
        eq("money(100000000)", Spoken.money(100000000L), "一百万块");

        System.out.println("SpokenCheck pass=" + pass + " fail=" + fail);
        if (fail > 0) System.exit(1);
    }
}
