package com.company.sales.module.channel.service.importexcel.ai;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 一行的标准结构（§3.2）：AI 解析与规则解析都转换成这个结构。
 *
 * <p>金额一律「元」；stage / settlementMethod / kind / 线索类型都用现有枚举值。
 */
@Data
public class InterpretedRow {

    private String sheet;
    private Integer rowNo;
    /** 空行、小计行、作废行 */
    private Boolean skip;
    private String skipReason;

    /** 只放渠道；季总这类回款通道放 collectionAgent */
    private List<String> channels;
    private String customer;
    private String project;
    /** 原表「归属」列原文（识别项目用它，保证与规则解析一致，不受 AI 重排影响） */
    private String channelText;
    /** 原表「最新进展」原文（跟进用） */
    private String latest;
    /** 原表「备注」原文（跟进用） */
    private String remark;
    /** 原表「开发模式」原文（含「定开」即定开项目） */
    private String devMode;
    /** 原表「公司进展」原文（推进项目状态用） */
    private String devStatus;
    /** new/discovery/proposal/quotation/negotiation/won/lost */
    private String stage;
    private Boolean companySigned;

    private BigDecimal telecomAmount;
    private BigDecimal costPrice;
    private BigDecimal agreedPrice;
    private BigDecimal contractAmount;
    private BigDecimal invoiced;
    private BigDecimal received;
    private BigDecimal retained;

    /** bidding 招投标 / cloud 云公司 / selection 甄选 */
    private String settlementMethod;
    private String collectionAgent;

    /** 每个金额对应的原单元格文本，用于核对 */
    private Map<String, String> amountSources;

    private List<Timeline> timeline;
    private List<Clue> clues;
    private List<Doubt> doubts;

    @Data
    public static class Timeline {
        /** ISO 日期 */
        private String date;
        /** 原表里的写法，如 9.17 */
        private String dateText;
        /** 与 RemarkTimeline 的 kind 一致 */
        private String kind;
        private BigDecimal amount;
        private String text;
    }

    @Data
    public static class Clue {
        /** fee_points / annual_fee / payment_terms / debt_hint / debt_promise */
        private String type;
        private String text;
        private String date;
        /** fee_points 点数 */
        private BigDecimal points;
        /** payment_terms 分期 */
        private List<Share> shares;
        /** debt_promise 承诺日期 */
        private String promiseDate;
        private BigDecimal amount;
    }

    @Data
    public static class Share {
        private String name;
        private BigDecimal percent;
        /** signing / acceptance / milestone */
        private String trigger;
    }

    @Data
    public static class Doubt {
        private String field;
        private String reason;
    }

}
