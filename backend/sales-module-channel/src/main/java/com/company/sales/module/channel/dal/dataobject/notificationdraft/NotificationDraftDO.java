package com.company.sales.module.channel.dal.dataobject.notificationdraft;

import lombok.*;
import java.util.*;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 待人工确认的外部消息 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_notification_draft")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationDraftDO extends TenantBaseDO {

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
     * 来源业务待办
     */
    private Long taskId;
    /**
     * 拟发送渠道
     */
    private String channel;
    /**
     * 拟发送联系人
     */
    private Long recipientContactId;
    /**
     * 收件地址或账号快照
     */
    private String recipientSnapshot;
    /**
     * 待确认消息正文
     */
    private String content;
    /**
     * 状态
     *
     */
    private String status;
    /**
     * 授权发送用户
     */
    private Long approvedBy;
    /**
     * 授权时间
     */
    private LocalDateTime approvedTime;
    /**
     * 已确认正文与收件人哈希
     */
    private String approvedContentHash;
    /**
     * 实际发送时间
     */
    private LocalDateTime sentTime;
    /**
     * 外部消息服务回执编号
     */
    private String providerMessageId;
    /**
     * 外部发送幂等键
     */
    private String requestKey;
    /**
     * 失败原因摘要，不含密钥
     */
    private String errorSummary;
    /**
     * 并发版本
     */
    private Integer lockVersion;


}
