package com.shuzhangben.app.core;

import java.util.Arrays;
import java.util.List;

/** 纯 Java 自测：不依赖 Android，javac 直接编译运行。 */
public class ParserCheck {
    static int pass = 0, fail = 0;

    static void t(String text, String name, int type, long cents, String item) {
        Parser.Result r = Parser.parse(text, null);
        boolean ok = eq(r.name, name) && r.type == type && r.amountCents == cents && eq(r.item, item);
        if (ok) {
            pass++;
        } else {
            fail++;
            System.out.println("FAIL  [" + text + "]  got name=" + r.name + " type=" + r.type
                    + " cents=" + r.amountCents + " item=" + r.item
                    + "  || want name=" + name + " type=" + type + " cents=" + cents + " item=" + item);
        }
    }

    static void tk(String text, List<String> known, String name) {
        Parser.Result r = Parser.parse(text, known);
        if (eq(r.name, name)) pass++;
        else {
            fail++;
            System.out.println("FAIL-KNOWN [" + text + "] got=" + r.name + " want=" + name);
        }
    }

    static boolean eq(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    public static void main(String[] args) {
        t("老张拿两条烟赊账四十五块", "老张", 0, 4500, "两条烟");
        t("老张 赊 45", "老张", 0, 4500, "赊账");
        t("王秀英拿了三袋米120块记账", "王秀英", 0, 12000, "三袋米");
        t("老李还了200", "老李", 1, 20000, "还款");
        t("老李还款两百块", "老李", 1, 20000, "还款");
        t("给老张记账 一箱啤酒 60", "老张", 0, 6000, "一箱啤酒");
        t("张三赊了四十五", "张三", 0, 4500, "赊账");
        t("今天老李拿了 30 块的烟", "老李", 0, 3000, "烟");
        t("小李，赊 一包槟榔 12.5", "小李", 0, 1250, "一包槟榔");
        t("王二麻子赊了 35", "王二麻子", 0, 3500, "赊账");
        t("老张还清上回赊的烟钱", "老张", 1, -1, "烟");
        t("隔壁老王拿了瓶水 3 块", "老王", 0, 300, "瓶水");
        t("阿强 借 50 块", "阿强", 0, 5000, "赊账");
        t("张哥还了50块", "张哥", 1, 5000, "还款");
        t("老张还了 50块，还剩 350", "老张", 1, 5000, "还款");
        t("老张还 100", "老张", 1, 10000, "还款");
        t("45块5", null, 0, 4550, "赊账");
        t("一百零五块", null, 0, 10500, "赊账");
        t("两百五", null, 0, 25000, "赊账");
        t("一千二", null, 0, 120000, "赊账");
        t("还了200", null, 1, 20000, "还款");
        t("赊 45 块", null, 0, 4500, "赊账");
        t("王姐 拿了 2 箱奶 88", "王姐", 0, 8800, "箱奶");
        t("老张 拿了两条烟 赊 45 块", "老张", 0, 4500, "两条烟");
        t("   ", null, 0, -1, "");
        t("老张拿了 45.5 块", "老张", 0, 4550, "赊账");
        // 识别常见误听：赊→纳/社…；还钱→还前；三百四十丢成百四十
        t("老张纳四十五块", "老张", 0, 4500, "赊账");
        t("王师傅社了两条烟四十五块", "王师傅", 0, 4500, "两条烟");
        t("张哥还前二百块", "张哥", 1, 20000, "还款");
        t("三十斤猪肉 百四十块", null, 0, 14000, "三十斤猪肉");
        t("老张赊了两条烟 四十五块", "老张", 0, 4500, "两条烟");
        t("老张拿两条烟四十五块", "老张", 0, 4500, "两条烟");

        tk("张老板拿了一条烟赊 45", Arrays.asList("老张", "张老板"), "张老板");
        tk("张三丰拿了 20 块", Arrays.asList("张三", "张三丰"), "张三丰");
        tk("老张还了 30", Arrays.asList("老张", "张师傅"), "老张");
        tk("王秀英 赊 90", null, "王秀英");

        System.out.println("---- " + pass + " passed, " + fail + " failed ----");
        if (fail > 0) System.exit(1);
    }
}
