package com.company.sales.module.channel.service.importexcel;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 备注时间线解析：原表的「备注」是倒序流水账，形如 {@code 10.10 暂无进展 9.30暂无进展 9.17 已开票 …}，日期只有月日。
 *
 * <ol>
 *   <li>按日期标记切分为「日期 + 内容」：支持 M.D、M．D、M，D、M,D、M.D号/日、MMDD；排除金额（如 2.5万、6.8一年、（5.55））；</li>
 *   <li>补年份：最新一条取导入当年（月份大于当月则取上一年）；往前（更早）月份跳大 3 个月以上视为跨年；不允许晚于今天；</li>
 *   <li>按关键词归类：收款、开票、签约、中标、投标、报价、无进展、其他，并提取金额；命中排除词或格式可疑的标为「存疑」；</li>
 *   <li>另外从全文提取结构化线索：扣点（通道费）、年费、付款条款、欠款说法，只供确认，不自动入账。</li>
 * </ol>
 */
public final class RemarkTimeline {

    private RemarkTimeline() {
    }

    public static final String RECEIPT = "receipt";
    public static final String INVOICE = "invoice";
    public static final String SIGN = "sign";
    public static final String WON = "won";
    public static final String BID = "bid";
    public static final String QUOTE = "quote";
    public static final String NO_PROGRESS = "no_progress";
    public static final String OTHER = "other";
    public static final String IGNORE = "ignore";

    public static final Map<String, String> KIND_LABEL = new LinkedHashMap<>();

    static {
        KIND_LABEL.put(RECEIPT, "收款");
        KIND_LABEL.put(INVOICE, "开票");
        KIND_LABEL.put(SIGN, "签约");
        KIND_LABEL.put(WON, "中标");
        KIND_LABEL.put(BID, "投标");
        KIND_LABEL.put(QUOTE, "报价");
        KIND_LABEL.put(NO_PROGRESS, "无进展");
        KIND_LABEL.put(OTHER, "其他");
        KIND_LABEL.put(IGNORE, "忽略");
    }

    /** M.D / M．D / M，D / M,D，可带「号」「日」 */
    private static final Pattern MONTH_DAY = Pattern.compile("(?<![\\d.．])(\\d{1,2})\\s*[.．，,]\\s*(\\d{1,2})(?![\\d.])\\s*(?:号|日)?");
    /** MMDD，如 0430 */
    private static final Pattern MMDD = Pattern.compile("(?<![\\d.．])(0[1-9]|1[0-2])([0-3]\\d)(?![\\d.])");
    /** 紧跟在后面说明这是金额而非日期 */
    private static final Pattern AMOUNT_AFTER = Pattern.compile("^\\s*(?:万|w|W|元|%|）|\\)|一年|每年|/年|年|个点|点)");
    /** 紧挨在前面说明这是金额而非日期 */
    private static final Pattern AMOUNT_BEFORE = Pattern.compile("(?:（|\\(|价|费|额|共|计|欠|给|付|是|为|w|W|万|元|\\+|-|\\*|×)$");
    private static final Pattern IDLE_PREFIX = Pattern.compile("^(?:暂无进展|暂无反馈|暂无)");
    private static final Pattern MONEY = Pattern.compile("(\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?|\\d+(?:\\.\\d+)?)\\s*(万|w|W|元)?");
    private static final Pattern FEE_POINTS = Pattern.compile("扣(?:掉|除|了)?\\s*(\\d+(?:\\.\\d+)?)\\s*个?\\s*点");
    private static final Pattern ANNUAL_FEE = Pattern.compile("(?:每年|一年|/年|年费|维护费|维保)");
    private static final Pattern PAYMENT_TERMS = Pattern.compile("(?:\\d+\\s*%|百分之|分[一二三四五六七八九十\\d]+年|签合同给|交付给|验收之?后|首付|尾款)");
    private static final Pattern DEBT_HINT = Pattern.compile("欠\\s*(?:我们)?\\s*\\d+(?:\\.\\d+)?\\s*(?:万|w|W|元)?");
    /** 还款说法：付款动词 */
    private static final Pattern PROMISE_VERB = Pattern.compile("还|还款|付|付款|打款|回款|结清|结款|转账");
    /** 还款说法：承诺语气（「前」不能是「以前/之前」；「底/末」是日期锚点） */
    private static final Pattern PROMISE_TONE = Pattern.compile("承诺|答应|保证|说|预计|计划|争取|准备|安排|会|(?<![以之])前|底|末");
    /** 还款说法：已发生的说法 */
    private static final Pattern PROMISE_DONE = Pattern.compile("已|收到|到账|付了|还了|打了");
    /** 还款说法：否定/进行中说法（「还没开票」「还在走流程」不是还款承诺） */
    private static final Pattern PROMISE_NEGATIVE = Pattern.compile("还没|还在|还有|还是|尚未|尚无");
    /** 时长说法，先去掉，避免「3个月内」被当成 3 月 */
    private static final Pattern DURATION = Pattern.compile("\\d+\\s*个?\\s*(?:天|日|周|月|年)\\s*(?:之内|以内|之后|以后|[内后])");
    /** 还款日期：X月Y号/日 */
    private static final Pattern PROMISE_DAY = Pattern.compile("(\\d{1,2})\\s*月\\s*(\\d{1,2})\\s*[号日]");
    /** 还款日期：X月中旬 */
    private static final Pattern PROMISE_MID = Pattern.compile("(\\d{1,2})\\s*月\\s*(?:中旬|中)");
    /** 还款日期：X月上旬/初 */
    private static final Pattern PROMISE_EARLY = Pattern.compile("(\\d{1,2})\\s*月\\s*(?:上旬|初)");
    /** 还款日期：X月（含 X月底、X月末、X月份） */
    private static final Pattern PROMISE_MONTH = Pattern.compile("(\\d{1,2})\\s*月份?");
    private static final Pattern PROMISE_NEXT_MONTH = Pattern.compile("下个?月");
    private static final Pattern PROMISE_THIS_MONTH_END = Pattern.compile("本?月底");
    private static final Pattern PROMISE_YEAR_END = Pattern.compile("年底|年前|年内");
    /** 分期：N% */
    private static final Pattern PERCENT = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*%");

    /** 时间线中的一条 */
    public static class Entry {
        public LocalDate date;
        /** 原文中的日期写法，如 9.17 */
        public String dateText;
        public String text;
        public String kind;
        public BigDecimal amount;
        public boolean doubtful;
        public String doubtReason;
        /** 原文哈希（日期写法 + 内容），用于记住人工修正、跟进去重 */
        public String hash;
        /** 是否被人工修正过 */
        public boolean fixed;

        public boolean isEvent() {
            return !NO_PROGRESS.equals(kind) && !IGNORE.equals(kind);
        }
    }

    /** 结构化线索：只供确认，不自动入账 */
    public static class Clue {
        /** fee_points 扣点、annual_fee 年费、payment_terms 付款条款、debt_hint 欠款说法 */
        public String type;
        public String text;
        public LocalDate date;
        /** fee_points 时为点数，如 6 */
        public BigDecimal value;
    }

    /** 分期：付款条款拆出来的一期 */
    public static class Share {
        /** 分期名称，如「签合同给」「其余」 */
        public String name;
        /** 百分比，如 30 表示 30% */
        public BigDecimal percent;
    }

    public static class Result {
        public final List<Entry> entries = new ArrayList<>();
        public final List<Clue> clues = new ArrayList<>();
        /** 没有日期的文字（如「已完结」「暂无」） */
        public String undated;
        /** 跟在「暂无进展」后面的整体说明（不归到某一天） */
        public final List<String> notes = new ArrayList<>();

        /** 最近一条某类事件（不含存疑） */
        public Entry latest(String kind) {
            return entries.stream().filter(entry -> kind.equals(entry.kind) && !entry.doubtful).findFirst().orElse(null);
        }

        /** 最近一次真实进展（排除无进展、忽略） */
        public LocalDate lastProgress() {
            return entries.stream().filter(Entry::isEvent).map(entry -> entry.date).findFirst().orElse(null);
        }
    }

    private record Token(int start, int end, int month, int day, String text, boolean compact) {
    }

    /**
     * @param text  备注原文
     * @param today 导入当天，用于补年份
     * @param fixes 人工修正：原文哈希 → [类型, 日期(yyyy-MM-dd，可空)]
     */
    public static Result parse(String text, LocalDate today, Map<String, String[]> fixes) {
        Result result = new Result();
        if (StrUtil.isBlank(text)) {
            return result;
        }
        String source = text.replace('\n', ' ').replace('\r', ' ');
        List<Token> tokens = tokens(source);
        result.undated = StrUtil.trimToNull(tokens.isEmpty() ? source : source.substring(0, tokens.get(0).start()));
        int year = today.getYear();
        Integer previousMonth = null;
        for (int index = 0; index < tokens.size(); index++) {
            Token token = tokens.get(index);
            int end = index + 1 < tokens.size() ? tokens.get(index + 1).start() : source.length();
            String segment = source.substring(token.end(), end).trim();
            Entry entry = new Entry();
            entry.dateText = token.text().trim();
            entry.text = segment;
            entry.hash = SecureUtil.sha256(entry.dateText + "|" + segment.replaceAll("\\s+", "")).substring(0, 32);
            // 补年份：第一条（最新）月份大于当月取上一年；往前月份跳大 3 个月以上视为跨年
            if (previousMonth == null) {
                if (token.month() > today.getMonthValue()) {
                    year--;
                }
            } else if (token.month() - previousMonth >= 3) {
                year--;
            } else if (token.month() > previousMonth) {
                entry.doubtful = true;
                entry.doubtReason = "日期顺序与前后不一致";
            }
            previousMonth = token.month();
            try {
                LocalDate date = LocalDate.of(year, token.month(), token.day());
                if (date.isAfter(today.plusDays(7))) {
                    date = date.minusYears(1);
                }
                entry.date = date;
            } catch (DateTimeException invalid) {
                continue;
            }
            if (token.compact() && !entry.doubtful && token.start() > 0 && !Character.isWhitespace(source.charAt(token.start() - 1))) {
                entry.doubtful = true;
                entry.doubtReason = "日期写法「" + entry.dateText + "」不常见，请确认";
            }
            // 「暂无进展 + 其他文字」：多半是写在最后的整体说明，不归到这一天
            Matcher idle = IDLE_PREFIX.matcher(segment);
            if (idle.find() && idle.end() < segment.length()) {
                String rest = segment.substring(idle.end()).replaceAll("^[\\s，,。.；;]+", "");
                if (!rest.replaceAll("(\\.?\\d{1,2}(?=暂无|\\s|$)|暂无进展|暂无反馈|暂无|[\\s，,。.；;、])", "").isEmpty()) {
                    result.notes.add(rest);
                }
                entry.text = segment.substring(0, idle.end()).trim();
            }
            classify(entry);
            String[] fix = fixes == null ? null : fixes.get(entry.hash);
            if (fix != null) {
                if (fix[0] != null) {
                    entry.kind = fix[0];
                }
                if (fix[1] != null) {
                    entry.date = LocalDate.parse(fix[1]);
                }
                entry.doubtful = false;
                entry.doubtReason = null;
                entry.fixed = true;
            }
            result.entries.add(entry);
        }
        clues(source, result);
        return result;
    }

    private static List<Token> tokens(String source) {
        List<Token> tokens = new ArrayList<>();
        Matcher matcher = MONTH_DAY.matcher(source);
        while (matcher.find()) {
            int month = Integer.parseInt(matcher.group(1));
            int day = Integer.parseInt(matcher.group(2));
            if (month < 1 || month > 12 || day < 1 || day > 31 || amountContext(source, matcher.start(), matcher.end())) {
                continue;
            }
            tokens.add(new Token(matcher.start(), matcher.end(), month, day, matcher.group(), false));
        }
        Matcher compact = MMDD.matcher(source);
        while (compact.find()) {
            int day = Integer.parseInt(compact.group(2));
            if (day < 1 || day > 31 || amountContext(source, compact.start(), compact.end()) || overlaps(tokens, compact.start())) {
                continue;
            }
            tokens.add(new Token(compact.start(), compact.end(), Integer.parseInt(compact.group(1)), day, compact.group(), true));
        }
        tokens.sort((a, b) -> Integer.compare(a.start(), b.start()));
        return tokens;
    }

    private static boolean overlaps(List<Token> tokens, int position) {
        return tokens.stream().anyMatch(token -> position >= token.start() && position < token.end());
    }

    private static boolean amountContext(String source, int start, int end) {
        String after = source.substring(end, Math.min(source.length(), end + 3));
        String before = source.substring(Math.max(0, start - 2), start);
        return AMOUNT_AFTER.matcher(after).find() || AMOUNT_BEFORE.matcher(before).find();
    }

    /** 关键词归类，优先级：收款 > 开票 > 签约 > 中标 > 投标 > 报价 > 无进展 > 其他 */
    static void classify(Entry entry) {
        String t = entry.text.replaceAll("\\s+", "");
        String bare = t.replaceAll("(暂无进展|暂无反馈|暂无|无进展|\\.\\d{1,2}|[，,。.；;、])", "");
        if (bare.isEmpty()) {
            entry.kind = NO_PROGRESS;
            return;
        }
        boolean receiptNegated = has(t, "只能先给", "暂未收", "未收到", "催付款", "还没收", "很慢", "还没");
        if (has(t, "已收款", "收到款", "到账", "已回款", "收到钱") && !receiptNegated) {
            entry.kind = RECEIPT;
        } else if (has(t, "收款", "回款") && !receiptNegated && !has(t, "开票")) {
            entry.kind = RECEIPT;
            doubt(entry, "提到收款，但没说已到账");
        } else if (has(t, "开票") || t.contains("开") && t.contains("发票")) {
            entry.kind = INVOICE;
            if (has(t, "暂未开票", "未开票", "待开票")) {
                doubt(entry, "提到开票但像是还没开");
            }
        } else if (has(t, "已签约", "已签合同", "签合同完成", "签约完成", "合同已签")) {
            entry.kind = SIGN;
        } else if (has(t, "签约", "签合同") && !has(t, "中标")) {
            entry.kind = has(t, "待签", "沟通合同条款", "签合同需要", "签合同给", "需要签") ? OTHER : SIGN;
            if (SIGN.equals(entry.kind)) {
                doubt(entry, "提到签约，但没说已签");
            }
        } else if (t.startsWith("中标") || t.startsWith("已中标") || has(t, "已中标")) {
            entry.kind = WON;
        } else if (has(t, "中标") && !has(t, "待中标", "中标价低", "中标价是", "真实中标")) {
            entry.kind = WON;
            doubt(entry, "提到中标，但没说已中标");
        } else if (has(t, "已投标", "投标", "开标", "招标公示")) {
            entry.kind = has(t, "拟招标", "待投标") ? OTHER : BID;
        } else if (has(t, "报价")) {
            entry.kind = QUOTE;
        } else {
            entry.kind = OTHER;
        }
        if (MONEY_KINDS.contains(entry.kind)) {
            entry.amount = amount(entry.text);
        }
    }

    private static final java.util.Set<String> MONEY_KINDS = java.util.Set.of(RECEIPT, INVOICE, WON);

    private static boolean has(String text, String... words) {
        for (String word : words) {
            if (text.contains(word)) {
                return true;
            }
        }
        return false;
    }

    private static void doubt(Entry entry, String reason) {
        entry.doubtful = true;
        entry.doubtReason = reason;
    }

    /** 内容中的金额：带万/w 的乘 1 万；不带单位的取不小于 100 的第一个数（排除「6 个点」「90%」这类） */
    static BigDecimal amount(String text) {
        Matcher matcher = MONEY.matcher(text);
        while (matcher.find()) {
            String after = text.substring(matcher.end(), Math.min(text.length(), matcher.end() + 2));
            if (after.startsWith("%") || after.startsWith("个") || after.startsWith("点") || after.startsWith("年")) {
                continue;
            }
            BigDecimal value = new BigDecimal(matcher.group(1).replace(",", ""));
            String unit = matcher.group(2);
            if (unit != null && !"元".equals(unit)) {
                return value.multiply(new BigDecimal("10000")).setScale(2, RoundingMode.HALF_UP);
            }
            if (value.compareTo(new BigDecimal("100")) >= 0) {
                return value.setScale(2, RoundingMode.HALF_UP);
            }
        }
        return null;
    }

    private static void clues(String source, Result result) {
        for (Entry entry : result.entries) {
            clue(entry.text, entry.date, result);
        }
        if (result.undated != null) {
            clue(result.undated, null, result);
        }
        for (String note : result.notes) {
            clue(note, null, result);
        }
    }

    private static void clue(String text, LocalDate date, Result result) {
        if (StrUtil.isBlank(text)) {
            return;
        }
        Matcher points = FEE_POINTS.matcher(text);
        if (points.find()) {
            add(result, "fee_points", text, date, new BigDecimal(points.group(1)));
        }
        if (DEBT_HINT.matcher(text).find()) {
            add(result, "debt_hint", text, date, null);
        }
        if (PAYMENT_TERMS.matcher(text).find()) {
            add(result, "payment_terms", text, date, null);
        } else if (ANNUAL_FEE.matcher(text).find() && MONEY.matcher(text).find()) {
            add(result, "annual_fee", text, date, null);
        }
        // 还款说法与付款条款互不排斥：同一句可以两类都出，各自采纳
        if (PROMISE_VERB.matcher(text).find() && PROMISE_TONE.matcher(text).find()
                && !PROMISE_DONE.matcher(text).find() && !PROMISE_NEGATIVE.matcher(text).find()
                && promiseDate(text, date) != null) {
            add(result, "debt_promise", text, date, null);
        }
    }

    /**
     * 还款说法里的日期：「11月底」「年底前」「2月份」「下个月」「月底」「X月Y号」等。
     * 先去掉「N个月内」这类时长说法，避免「3个月内」被当成 3 月。认不出返回 null。
     *
     * @param said 这句话的备注日期，没有就用今天
     */
    public static LocalDate promiseDate(String text, LocalDate said) {
        if (StrUtil.isBlank(text)) {
            return null;
        }
        LocalDate base = said == null ? LocalDate.now() : said;
        String s = DURATION.matcher(text).replaceAll(" ");
        Matcher day = PROMISE_DAY.matcher(s);
        if (day.find()) {
            return shift(base, Integer.parseInt(day.group(1)), Integer.parseInt(day.group(2)));
        }
        Matcher mid = PROMISE_MID.matcher(s);
        if (mid.find()) {
            return shift(base, Integer.parseInt(mid.group(1)), 15);
        }
        Matcher early = PROMISE_EARLY.matcher(s);
        if (early.find()) {
            return shift(base, Integer.parseInt(early.group(1)), 5);
        }
        if (PROMISE_YEAR_END.matcher(s).find()) {
            return shift(base, 12, 31);
        }
        if (PROMISE_NEXT_MONTH.matcher(s).find()) {
            LocalDate next = base.plusMonths(1);
            return next.withDayOfMonth(next.lengthOfMonth());
        }
        Matcher month = PROMISE_MONTH.matcher(s);
        if (month.find()) {
            int value = Integer.parseInt(month.group(1));
            if (value < 1 || value > 12) {
                return null;
            }
            return shift(base, value, 31);
        }
        if (PROMISE_THIS_MONTH_END.matcher(s).find()) {
            return base.withDayOfMonth(base.lengthOfMonth());
        }
        return null;
    }

    /** 月份早于基准月份的算下一年；日期超过当月天数时取当月最后一天 */
    private static LocalDate shift(LocalDate base, int month, int day) {
        if (month < 1 || month > 12) {
            return null;
        }
        int year = base.getYear() + (month < base.getMonthValue() ? 1 : 0);
        return LocalDate.of(year, month, Math.min(day, YearMonth.of(year, month).lengthOfMonth()));
    }

    /**
     * 付款条款里的分期：按出现顺序取 N%，每期名称取百分比前面那段文字（到上一个逗号或句号为止），
     * 名称为空用「第 N 期」；比例合计不足 100% 时补一期「其余」。
     */
    public static List<Share> paymentShares(String text) {
        List<Share> shares = new ArrayList<>();
        if (StrUtil.isBlank(text)) {
            return shares;
        }
        String s = text.replace('\n', ' ').replace('\r', ' ');
        Matcher matcher = PERCENT.matcher(s);
        int previousEnd = 0;
        BigDecimal total = BigDecimal.ZERO;
        while (matcher.find()) {
            Share share = new Share();
            String before = s.substring(previousEnd, matcher.start()).replaceAll("^[\\s，,。.；;、]+", "")
                    .replaceAll("[\\s，,。.；;、]+$", "");
            share.name = StrUtil.maxLength(before.isEmpty() ? "第 " + (shares.size() + 1) + " 期" : before, 100);
            share.percent = new BigDecimal(matcher.group(1));
            shares.add(share);
            total = total.add(share.percent);
            previousEnd = matcher.end();
        }
        if (!shares.isEmpty() && total.compareTo(new BigDecimal("100")) < 0) {
            Share rest = new Share();
            rest.name = "其余";
            rest.percent = new BigDecimal("100").subtract(total);
            shares.add(rest);
        }
        return shares;
    }

    private static void add(Result result, String type, String text, LocalDate date, BigDecimal value) {
        String trimmed = StrUtil.maxLength(text.trim(), 120);
        boolean exists = result.clues.stream().anyMatch(clue -> clue.type.equals(type) && clue.text.equals(trimmed));
        if (exists) {
            return;
        }
        Clue clue = new Clue();
        clue.type = type;
        clue.text = trimmed;
        clue.date = date;
        clue.value = value;
        result.clues.add(clue);
    }
}
