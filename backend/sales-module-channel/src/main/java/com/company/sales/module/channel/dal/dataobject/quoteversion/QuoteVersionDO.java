package com.company.sales.module.channel.dal.dataobject.quoteversion;

import java.time.LocalDate;

import lombok.*;
import java.util.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 分层报价版本 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_quote_version")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuoteVersionDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 商机编号
     */
    private Long opportunityId;
    /**
     * 对应方案及功能清单版本
     */
    private Long solutionVersionId;
    /**
     * 面向的渠道主体，直客可为空
     */
    private Long channelPartyId;
    /**
     * 商机内报价版本号
     */
    private Integer versionNo;
    /**
     * 状态
     *
     */
    private String status;
    /**
     * 我方成本估算，由业务代码汇总
     */
    private BigDecimal ourCostAmount;
    /**
     * 给渠道的结算报价，直客为本方报价
     */
    private BigDecimal channelSettlementAmount;
    /**
     * 渠道对外报价，如不可获知则为空
     */
    private BigDecimal channelExternalAmount;
    /**
     * 币种
     */
    private String currency;
    /**
     * 报价有效期
     */
    private LocalDate validUntil;
    /**
     * 报价发出时间
     */
    private LocalDateTime sentTime;
    /**
     * 反馈截止时间
     */
    private LocalDateTime feedbackDueTime;
    /**
     * 录入确认的内部用户
     */
    private Long confirmedBy;
    /**
     * 外部确认联系人
     */
    private Long confirmedContactId;
    /**
     * 确认时间
     */
    private LocalDateTime confirmedTime;
    /**
     * 确认依据
     */
    private String confirmationEvidence;
    /**
     * 报价及确认附件编号数组
     */
    private String attachmentFileIds;
    /**
     * 报价口径与税费说明
     */
    private String remark;
    /**
     * 并发版本
     */
    private Integer lockVersion;


}
