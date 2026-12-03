package com.company.sales.module.channel.service.receivableledger;

import com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerChaseRespVO;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * 回款单行「一键催办」话术生成：纯函数，便于单测。
 *
 * <p>只把数据结构里已有的客观事实拼成句子，不臆造金额、不替对方承诺账期。
 * 结构：称呼 + 项目 + 期次金额 → 逾期/到期情况 → 发票号（有才写）→ 上次承诺（有才写）→ 一句请求。
 * 空数据一律跳过，绝不输出「— 天」这类噪音。
 */
public final class ChannelChaseDraftText {

    private ChannelChaseDraftText() {
    }

    public static String text(ReceivableLedgerChaseRespVO draft) {
        String who = draft.getContactName();
        if (who == null || who.isBlank()) {
            who = draft.getChannelName() == null ? "您好" : draft.getChannelName().trim();
        }
        StringBuilder sb = new StringBuilder();
        sb.append(who).append("，");
        if ("signed_not_invoiced".equals(draft.getKind())) {
            sb.append("关于「").append(nvl(draft.getOpportunityName())).append("」");
            if (draft.getContractCode() != null && !draft.getContractCode().isBlank()) {
                sb.append("（合同号 ").append(draft.getContractCode()).append("）");
            }
            sb.append("，合同已签但还没开票，待开 ").append(wan(draft.getAmount()));
            if (draft.getSignedDays() != null && draft.getSignedDays() > 0) {
                sb.append("，签约已 ").append(draft.getSignedDays()).append(" 天");
            }
            sb.append("，麻烦您确认一下开票信息。");
            return sb.toString();
        }
        sb.append("关于「").append(nvl(draft.getOpportunityName())).append("」").append(installmentPhrase(draft.getInstallments()))
                .append("的应付款 ").append(wan(draft.getAmount())).append(" 还没收到。");

        Integer days = draft.getOverdueDays();
        if (days != null) {
            if (days > 0) {
                sb.append("已逾期 ").append(days).append(" 天。");
            } else if (days == 0) {
                sb.append("今天到期。");
            } else {
                sb.append("还有 ").append(-days).append(" 天到期。");
            }
        }

        List<String> invoiceNos = draft.getInvoiceNos() == null ? List.of() : draft.getInvoiceNos();
        if (!invoiceNos.isEmpty()) {
            sb.append("发票号 ").append(String.join("、", invoiceNos)).append("。");
        }

        if (draft.getLastPromiseDate() != null) {
            sb.append("上次沟通您提到 ").append(draft.getLastPromiseDate()).append(" 处理，想确认下进展。");
        } else if (draft.getDaysSinceLastLog() != null && draft.getDaysSinceLastLog() >= 7) {
            sb.append("距离上次沟通已有 ").append(draft.getDaysSinceLastLog()).append(" 天，想再跟您对一下。");
        }

        sb.append("麻烦您帮忙确认一下到账时间，我这边好安排后续。谢谢！");
        return sb.toString();
    }

    private static String installmentPhrase(List<String> installments) {
        if (installments == null || installments.isEmpty()) {
            return "";
        }
        return "（" + String.join("、", installments) + "）";
    }

    private static String nvl(String value) {
        return value == null || value.isBlank() ? "该项目" : value.trim();
    }

    /** 金额直白表达：≥1 万用「万元」最多两位小数（14.99 万元），小额保留到元 */
    public static String wan(BigDecimal amount) {
        if (amount == null) {
            return "0";
        }
        if (amount.abs().compareTo(BigDecimal.valueOf(10000)) >= 0) {
            return amount.divide(BigDecimal.valueOf(10000), 2, RoundingMode.HALF_UP)
                    .stripTrailingZeros().toPlainString() + " 万元";
        }
        return amount.stripTrailingZeros().toPlainString() + " 元";
    }
}
