package com.company.sales.module.channel.dal.dataobject.requirement;

import lombok.*;
import java.util.*;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 需求与待确认问题 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_requirement")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RequirementDO extends TenantBaseDO {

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
     * 来源沟通记录
     */
    private Long followUpId;
    /**
     * 类型
     *
     */
    private String kind;
    /**
     * 需求或问题标题
     */
    private String title;
    /**
     * 详细内容
     */
    private String content;
    /**
     * 状态
     *
     */
    private String status;
    /**
     * 确认负责人
     */
    private Long ownerUserId;
    /**
     * 录入确认结果的内部用户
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
     * 确认依据或答复
     */
    private String confirmationEvidence;
    /**
     * 确认附件编号数组
     */
    private String attachmentFileIds;
    /**
     * 并发版本
     */
    private Integer lockVersion;


}
