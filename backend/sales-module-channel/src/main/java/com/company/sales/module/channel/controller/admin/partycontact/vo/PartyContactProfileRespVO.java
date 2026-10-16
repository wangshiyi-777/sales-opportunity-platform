package com.company.sales.module.channel.controller.admin.partycontact.vo;

import com.company.sales.module.channel.controller.admin.debt.vo.CollectionLogRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 对接人档案（联系人与价格凭证、还款承诺、催款记录的关联）")
@Data
public class PartyContactProfileRespVO {

    private Long id;
    private Long partyId;
    private String partyName;
    private String name;
    private String position;
    private String phone;
    private String email;
    private Boolean isPrimary;
    private String remark;

    @Schema(description = "价格凭证数")
    private Integer evidenceCount;
    @Schema(description = "还款承诺数")
    private Integer promiseCount;
    @Schema(description = "待兑现承诺金额合计")
    private BigDecimal openPromiseAmount;
    @Schema(description = "催款记录数")
    private Integer logCount;
    @Schema(description = "最近一次催款日期")
    private LocalDate lastLogDate;

    @Schema(description = "关联的价格凭证（按对方经办人姓名匹配）")
    private List<EvidenceItem> evidences;
    @Schema(description = "关联的还款承诺（按渠道 + 承诺人姓名匹配）")
    private List<PromiseItem> promises;
    @Schema(description = "关联的催款记录（按对接联系人匹配）")
    private List<CollectionLogRespVO> logs;

    @Schema(description = "价格凭证")
    @Data
    public static class EvidenceItem {
        private Long id;
        private Long opportunityId;
        private String opportunityName;
        private String priceType;
        private BigDecimal amount;
        private String evidenceType;
        private LocalDate occurredDate;
        private String content;
    }

    @Schema(description = "还款承诺")
    @Data
    public static class PromiseItem {
        private Long id;
        private BigDecimal amount;
        private LocalDate promisedDate;
        private LocalDate madeDate;
        private Boolean written;
        private String status;
        private BigDecimal fulfilledAmount;
        private String source;
    }
}
