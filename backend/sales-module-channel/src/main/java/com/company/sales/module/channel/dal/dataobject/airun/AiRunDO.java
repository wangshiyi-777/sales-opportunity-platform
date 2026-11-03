package com.company.sales.module.channel.dal.dataobject.airun;

import lombok.*;
import java.util.*;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * AI业务运行与人工采纳 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_ai_run")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiRunDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 授权业务上下文商机编号
     */
    private Long opportunityId;
    /**
     * 发起用户，工具复用其身份
     */
    private Long actorUserId;
    /**
     * 助手编码
     */
    private String agentCode;
    /**
     * 渠道商机管理平台 AI模型编号
     */
    private Long modelId;
    /**
     * 提示词版本
     */
    private String promptVersion;
    /**
     * 输入资源引用及版本，按权限裁剪
     */
    private String inputReferences;
    /**
     * AI草稿或风险建议
     */
    private String outputContent;
    /**
     * 输出资源引用
     */
    private String outputReferences;
    /**
     * 运行状态
     *
     */
    private String status;
    /**
     * 采纳状态
     *
     */
    private String adoptionStatus;
    /**
     * 人工采纳用户
     */
    private Long adoptedBy;
    /**
     * 人工采纳时间
     */
    private LocalDateTime adoptedTime;
    /**
     * 采纳后的资源、修改内容与版本引用
     */
    private String adoptionResult;
    /**
     * 开始时间
     */
    private LocalDateTime startedTime;
    /**
     * 结束时间
     */
    private LocalDateTime endedTime;
    /**
     * 错误摘要，不含密钥
     */
    private String errorSummary;
    /**
     * 输入 token
     */
    private Integer inputTokens;
    /**
     * 输出 token
     */
    private Integer outputTokens;
    /**
     * 耗时毫秒
     */
    private Long durationMs;

}
