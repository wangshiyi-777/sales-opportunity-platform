package com.company.sales.module.channel.dal.dataobject.opportunity;

import java.time.LocalDate;

import lombok.*;
import java.util.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 渠道商机 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_opportunity")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OpportunityDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 商机编码
     */
    private String code;
    /**
     * 商机名称
     */
    private String name;
    /**
     * 商机负责人
     */
    private Long ownerUserId;
    /**
     * 负责部门，用于部门数据权限
     */
    private Long ownerDeptId;
    /**
     * 阶段
     *
     */
    private String stage;
    /**
     * 来源编码，后续配置字典
     */
    private String source;
    /**
     * 主渠道主体，用于商机数量唯一归属
     */
    private Long primaryChannelPartyId;
    /**
     * 客户预算，未知为空
     */
    private BigDecimal customerBudget;
    /**
     * 中标金额，未知为空，不代替客户合同额
     */
    private BigDecimal awardedAmount;
    /**
     * 成本价：我们报的开发成本，为空时取确认报价的我方成本
     */
    private BigDecimal costPrice;
    /**
     * 约定价：电信约定给我们的价格，为空时取确认报价的给渠道结算价
     */
    private BigDecimal agreedPrice;
    /**
     * 预计合同价（接单影响预估用）
     */
    private BigDecimal expectedContractAmount;
    /**
     * 结算方式：bidding 招投标、cloud 云公司、selection 甄选（经季总）
     */
    private String settlementMethod;
    /**
     * 回款通道主体（如季总），为空表示直接回款
     */
    private Long collectionPartyId;
    /**
     * 不计入电信欠款（如不经电信的直签项目）
     */
    private Boolean debtExempt;
    /**
     * 不计欠款原因
     */
    private String debtExemptReason;
    /**
     * 留存利润（原表填写的值）：电信多给我们、存在我们公司的部分；为空时按约定价−成本价的正数部分推算
     */
    private BigDecimal retainedProfit;
    /**
     * 欠款产生日：本方合同签订日，无合同取赢单日；用于账龄与诉讼时效参考（手工补录）
     */
    private LocalDate debtSinceDate;
    /**
     * 币种，首期人民币
     */
    private String currency;
    /**
     * 最后跟进时间，由跟进记录同步
     */
    private LocalDateTime lastFollowUpTime;
    /**
     * 下次跟进时间
     */
    private LocalDateTime nextFollowUpTime;
    /**
     * 下一步动作
     */
    private String nextAction;
    /**
     * 预计签约日期
     */
    private LocalDate expectedSignDate;
    /**
     * 赢单或丢单时间
     */
    private LocalDateTime closedTime;
    /**
     * 赢单或丢单说明
     */
    private String closeReason;
    /**
     * 拿单作战卡：赢单把握度（20/50/80/95；赢单 100、丢单 0）
     */
    private Integer winProbability;
    /**
     * 当前卡点标签（JSON 数组：预设 value 与自定义短语混存）
     */
    private String blockerTags;
    /**
     * 关键决策人（一句话）
     */
    private String decisionMaker;
    /**
     * 竞争对手（一句话）
     */
    private String competitorInfo;
    /**
     * 丢单主因分类：price / relationship / budget / feature / schedule / other
     */
    private String lostReasonCode;
    /**
     * 把握度最近变动时间（用于「本周下调」红灯）
     */
    private LocalDateTime winProbabilityChangedTime;
    /**
     * 备注
     */
    private String remark;
    /**
     * 并发版本，更新时条件比较并递增
     */
    private Integer lockVersion;


}
