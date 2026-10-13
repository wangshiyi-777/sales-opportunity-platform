package com.company.sales.module.channel.dal.dataobject.quoteitem;

import lombok.*;
import java.util.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 分层报价明细快照 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_quote_item")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuoteItemDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 报价版本编号
     */
    private Long quoteVersionId;
    /**
     * 对应功能明细，费用项可为空
     */
    private Long solutionItemId;
    /**
     * 报价内明细序号
     */
    private Integer itemNo;
    /**
     * 功能或费用名称快照
     */
    private String name;
    /**
     * 报价范围快照
     */
    private String description;
    /**
     * 本项我方成本估算
     */
    private BigDecimal ourCostAmount;
    /**
     * 本项给渠道结算报价
     */
    private BigDecimal channelSettlementAmount;
    /**
     * 本项渠道对外报价，未知为空
     */
    private BigDecimal channelExternalAmount;


}
