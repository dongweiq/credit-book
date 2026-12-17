package com.shuzhangben.app.core;

import java.util.Calendar;

/** 日期显示。 */
public final class Fmt {

    private Fmt() {
    }

    /** "12月15日" */
    public static String md(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return (c.get(Calendar.MONTH) + 1) + "月" + c.get(Calendar.DAY_OF_MONTH) + "日";
    }

    /** 同年显示 "12月15日 14:20"；跨年显示 "2025年12月15日" */
    public static String when(long millis) {
        Calendar now = Calendar.getInstance();
        int nowYear = now.get(Calendar.YEAR);
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        int y = c.get(Calendar.YEAR);
        int m = c.get(Calendar.MONTH) + 1;
        int d = c.get(Calendar.DAY_OF_MONTH);
        if (y != nowYear) return y + "年" + m + "月" + d + "日";
        int hh = c.get(Calendar.HOUR_OF_DAY);
        int mm = c.get(Calendar.MINUTE);
        return m + "月" + d + "日 " + (hh < 10 ? "0" + hh : String.valueOf(hh)) + ":" + (mm < 10 ? "0" + mm : String.valueOf(mm));
    }
}
