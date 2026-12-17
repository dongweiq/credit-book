package com.shuzhangben.app.core;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 把一句口语变成一笔账：谁、赊还是还、多少钱、买什么。
 * 纯规则，不联网、不调大模型。听不准也没关系，界面会让人改。
 */
public final class Parser {

    public static final int TYPE_CREDIT = 0; // 赊账：他欠我
    public static final int TYPE_REPAY = 1;  // 还款：他给我

    public static final class Result {
        public int type = TYPE_CREDIT;
        public String name;           // 可能为 null：没听出是谁
        public long amountCents = -1; // -1：没听出多少钱
        public String item = "";      // 事由，如「两条烟」；没听出时为空
        public String raw = "";
    }

    private static final Pattern NUM_RE = Pattern.compile("[0-9]+(?:\\.[0-9]+)?");
    private static final Pattern CN_RE = Pattern.compile("[零一二两三四五六七八九十百千万]+");

    private static final String[] REPAY_CUES = {
            "还了", "还清", "还完", "还我", "还你", "还钱", "还款", "还账", "还帐", "还前",
            "结清", "结账", "付了", "付清", "已付", "给了", "清了", "清账", "销账"
    };

    // 名字后面紧跟的动词/记账词：名字取它前面那一截
    // 末尾一串是识别模型常把「赊」听成的同音字（纳/社/设/射/蛇/折/舌/奢…），按「赊」对待
    private static final String CUE_CHARS = "赊欠还拿借要买取记送收刷喝抽吃纳社射蛇设折舌奢";

    private static final String[] NAME_LEAD = {
            "今天", "昨天", "上午", "下午", "晚上", "刚才", "刚刚", "早上", "中午",
            "隔壁", "门口", "对面", "村里", "村口",
            "找", "问", "去", "到", "是", "在", "跟", "和", "向", "给", "帮", "替", "让"
    };
    private static final String[] NAME_TAIL = {"的账", "的", "家", "那儿", "那里", "这边", "那边", "呢", "啊"};

    private static final String[] ITEM_STOP = {
            "记一笔", "给了我", "拿走了", "记账", "记上", "挂账", "赊账", "欠账", "还款", "还钱", "还清", "还完", "还账", "还前", "还帐",
            "结清", "结账", "付清", "已付", "赊了", "欠了", "还了", "付了", "给了", "拿了", "拿走", "借了", "要了",
            "买了", "取了", "送了", "收了",
            "赊", "欠", "拿", "借", "要", "买", "取", "送", "收", "刷", "喝", "抽", "吃", "记",
            "纳", "社", "射", "蛇", "设", "折", "舌", "奢",
            "还剩", "还差", "一共", "总共", "块钱", "元钱", "块", "元", "圆", "毛", "角",
            "上回", "上次", "今天", "昨天", "刚才", "隔壁", "门口", "对面", "村里", "村口",
            "还", "了", "的", "钱", "帮", "给", "是", "在", "吧", "啊", "呢", "嗯"
    };

    private Parser() {
    }

    /** 全角数字、标点转成半角；标点换成空格（长度不变，方便按位置删词）。 */
    public static String normalize(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '０' && c <= '９') {
                c = (char) ('0' + (c - '０'));
            } else if (c == '．') {
                c = '.';
            } else if (c == '\u3000') {
                c = ' ';
            } else if ("，,。、；;：:！!？?（）()【】[]“”\"‘’'·".indexOf(c) >= 0) {
                c = ' ';
            }
            sb.append(c);
        }
        return sb.toString().trim();
    }

    public static Result parse(String raw, List<String> knownNames) {
        Result r = new Result();
        r.raw = raw == null ? "" : raw.trim();
        String s = normalize(raw);
        if (s.isEmpty()) return r;

        r.type = detectType(s);

        int[] span = new int[]{-1, -1};
        r.amountCents = findAmount(s, span);

        r.name = matchKnown(s, knownNames);
        if (r.name == null) r.name = extractName(s);

        r.item = extractItem(s, r.name, span[0], span[1], r.type);
        return r;
    }

    // ---------- 赊还是还 ----------

    private static int detectType(String s) {
        for (String c : REPAY_CUES) {
            if (s.contains(c)) return TYPE_REPAY;
        }
        // 光一个「还」后面直接跟数字：老张还 100
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) != '还') continue;
            int j = skipSpaces(s, i + 1);
            if (j >= s.length()) continue;
            char c = s.charAt(j);
            if ((c >= '0' && c <= '9') || cnDigit(c) >= 0) return TYPE_REPAY;
        }
        return TYPE_CREDIT;
    }

    // ---------- 金额 ----------

    private static long findAmount(String s, int[] span) {
        int len = s.length();
        long bestCents = -1;
        int bestStart = Integer.MAX_VALUE;
        int bestEnd = -1;
        int bestScore = -1;

        // 阿拉伯数字：45 / 45.5 / 45块 / 45元 / 45毛 / 45块5 / 45块5毛
        Matcher m = NUM_RE.matcher(s);
        while (m.find()) {
            int st = m.start();
            int en = m.end();
            double val;
            try {
                val = Double.parseDouble(m.group());
            } catch (Exception e) {
                continue;
            }
            int p = skipSpaces(s, en);
            int unit = 0; // 0 无单位, 1 元, 2 毛, 3 分
            int unitEnd = en;
            if (startsWith(s, p, "块钱") || startsWith(s, p, "元钱")) {
                unit = 1;
                unitEnd = p + 2;
            } else if (p < len && "块元圆".indexOf(s.charAt(p)) >= 0) {
                unit = 1;
                unitEnd = p + 1;
            } else if (p < len && "毛角".indexOf(s.charAt(p)) >= 0) {
                unit = 2;
                unitEnd = p + 1;
            } else if (p < len && s.charAt(p) == '分') {
                unit = 3;
                unitEnd = p + 1;
            }
            long cents;
            if (unit == 2) {
                cents = Math.round(val * 10);
            } else if (unit == 3) {
                cents = Math.round(val);
            } else {
                cents = Math.round(val * 100);
            }
            en = unitEnd;

            if (unit == 1) {
                // 「45块5」「45块5毛」算 45.5 元
                int q = skipSpaces(s, en);
                if (q < len && s.charAt(q) >= '0' && s.charAt(q) <= '9') {
                    int q2 = q + 1;
                    boolean single = q2 >= len || !(s.charAt(q2) >= '0' && s.charAt(q2) <= '9');
                    if (single) {
                        int d = s.charAt(q) - '0';
                        int q3 = skipSpaces(s, q2);
                        if (q3 < len && "毛角".indexOf(s.charAt(q3)) >= 0) {
                            cents += d * 10L;
                            en = q3 + 1;
                        } else if (q2 >= len) {
                            cents += d * 10L;
                            en = q2;
                        }
                    }
                }
            }

            // 带「块/元」的最像钱；其次看它是不是在句尾；都不带就看谁在前面
            int score = (unit != 0 ? 2 : 0) + (skipSpaces(s, en) >= len ? 1 : 0);
            if (cents > 0 && (score > bestScore || (score == bestScore && st < bestStart))) {
                bestStart = st;
                bestEnd = en;
                bestCents = cents;
                bestScore = score;
            }
        }

        // 中文数字：四十五块 / 两百 / 一百二 / 三十五
        Matcher cm = CN_RE.matcher(s);
        while (cm.find()) {
            int st = cm.start();
            int en = cm.end();
            String g = cm.group();
            int p = skipSpaces(s, en);
            int unit = 0;
            int unitEnd = en;
            if (startsWith(s, p, "块钱") || startsWith(s, p, "元钱")) {
                unit = 1;
                unitEnd = p + 2;
            } else if (p < len && "块元圆".indexOf(s.charAt(p)) >= 0) {
                unit = 1;
                unitEnd = p + 1;
            } else if (p < len && "毛角".indexOf(s.charAt(p)) >= 0) {
                unit = 2;
                unitEnd = p + 1;
            } else if (p < len && s.charAt(p) == '分') {
                unit = 3;
                unitEnd = p + 1;
            }
            boolean tailOk = false;
            if (unit == 0) {
                // 没有单位的中文数字：至少两个字，而且必须在句尾（后面最多跟个「整」）
                int q = skipSpaces(s, p);
                tailOk = g.length() >= 2 && (q >= len || (s.charAt(q) == '整' && skipSpaces(s, q + 1) >= len));
            }
            if (unit == 0 && !tailOk) continue;
            long v = chineseToLong(g);
            if (v <= 0) continue;
            long cents = unit == 2 ? v * 10 : (unit == 3 ? v : v * 100);
            int score = (unit != 0 ? 2 : 0) + (tailOk ? 1 : 0);
            if (score > bestScore || (score == bestScore && st < bestStart)) {
                bestStart = st;
                bestEnd = unitEnd;
                bestCents = cents;
                bestScore = score;
            }
        }

        if (bestStart == Integer.MAX_VALUE) return -1;
        span[0] = bestStart;
        span[1] = bestEnd;
        return bestCents;
    }

    private static boolean startsWith(String s, int p, String w) {
        return p >= 0 && p + w.length() <= s.length() && s.startsWith(w, p);
    }

    private static int skipSpaces(String s, int i) {
        while (i < s.length() && s.charAt(i) == ' ') i++;
        return i;
    }

    private static int cnDigit(char c) {
        switch (c) {
            case '零': return 0;
            case '一': return 1;
            case '二': return 2;
            case '两': return 2;
            case '三': return 3;
            case '四': return 4;
            case '五': return 5;
            case '六': return 6;
            case '七': return 7;
            case '八': return 8;
            case '九': return 9;
            default: return -1;
        }
    }

    private static int cnUnit(char c) {
        switch (c) {
            case '十': return 10;
            case '百': return 100;
            case '千': return 1000;
            case '万': return 10000;
            default: return 0;
        }
    }

    /** 中文数字转整数：四十五→45，一百二→120，一百零五→105，两千五→2500，一万二→12000 */
    private static long chineseToLong(String t) {
        long total = 0;
        long section = 0;
        long number = 0;
        int lastUnit = 1;
        boolean zeroPending = false;

        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            int d = cnDigit(c);
            if (d >= 0) {
                if (d == 0) {
                    zeroPending = true;
                    number = 0;
                } else {
                    number = d;
                }
            } else {
                int unit = cnUnit(c);
                if (unit == 10000) {
                    section = (section + number) * 10000;
                    total += section;
                    section = 0;
                    number = 0;
                    lastUnit = 10000;
                    zeroPending = false;
                } else if (unit > 0) {
                    // 省了「一」：十五、百四十（识别丢了「三」）、千二、万二
                    if (number == 0) number = 1;
                    section += number * unit;
                    number = 0;
                    lastUnit = unit;
                    zeroPending = false;
                }
            }
        }
        if (number > 0) {
            if (lastUnit >= 100 && !zeroPending) {
                section += number * (lastUnit / 10);
            } else {
                section += number;
            }
        }
        return total + section;
    }

    // ---------- 名字 ----------

    private static String matchKnown(String s, List<String> known) {
        if (known == null) return null;
        String best = null;
        int bestIdx = Integer.MAX_VALUE;
        for (String n : known) {
            if (n == null) continue;
            n = n.trim();
            if (n.isEmpty()) continue;
            int i = s.indexOf(n);
            if (i < 0) continue;
            if (i < bestIdx || (i == bestIdx && best != null && n.length() > best.length())) {
                best = n;
                bestIdx = i;
            }
        }
        return best;
    }

    private static String extractName(String s) {
        int idx = -1;
        for (int i = 0; i < s.length(); i++) {
            if (CUE_CHARS.indexOf(s.charAt(i)) >= 0) {
                idx = i;
                break;
            }
        }
        if (idx <= 0) return null;
        String p = s.substring(0, idx).replace(" ", "");
        boolean changed = true;
        while (changed && !p.isEmpty()) {
            changed = false;
            for (String t : NAME_LEAD) {
                if (p.length() > t.length() && p.startsWith(t)) {
                    p = p.substring(t.length());
                    changed = true;
                    break;
                }
            }
        }
        changed = true;
        while (changed && !p.isEmpty()) {
            changed = false;
            for (String t : NAME_TAIL) {
                if (p.length() > t.length() && p.endsWith(t)) {
                    p = p.substring(0, p.length() - t.length());
                    changed = true;
                    break;
                }
            }
        }
        while (!p.isEmpty() && (p.charAt(0) == '的' || p.charAt(0) == '了')) p = p.substring(1);
        if (p.isEmpty()) return null;
        if (p.length() > 5) p = p.substring(p.length() - 3);
        return p;
    }

    // ---------- 事由 ----------

    private static String extractItem(String s, String name, int amtStart, int amtEnd, int type) {
        String t = s;
        if (name != null && !name.isEmpty()) {
            t = t.replace(name, spaces(name.length()));
        }
        if (amtStart >= 0 && amtEnd > amtStart && amtEnd <= t.length()) {
            t = t.substring(0, amtStart) + spaces(amtEnd - amtStart) + t.substring(amtEnd);
        }
        for (String w : ITEM_STOP) t = t.replace(w, " ");
        t = t.replaceAll("[0-9]+(?:\\.[0-9]+)?\\s*(块钱|元钱|块|元|圆|毛|角|分)?", " ");
        t = t.replaceAll("[零一二两三四五六七八九十百千万]+\\s*(块钱|元钱|块|元|圆|毛|角|分)", " ");
        t = t.replaceAll("\\s+", " ").trim();
        if (t.isEmpty()) return type == TYPE_REPAY ? "还款" : "赊账";
        return t;
    }

    private static String spaces(int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) sb.append(' ');
        return sb.toString();
    }
}
