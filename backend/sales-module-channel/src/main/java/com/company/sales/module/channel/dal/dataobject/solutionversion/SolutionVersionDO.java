package com.company.sales.module.channel.dal.dataobject.solutionversion;

import lombok.*;
import java.util.*;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 方案及功能清单版本 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_solution_version")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SolutionVersionDO extends TenantBaseDO {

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
     * 商机内方案版本号
     */
    private Integer versionNo;
    /**
     * 方案标题
     */
    private String title;
    /**
     * 方案正文
     */
    private String content;
    /**
     * 状态
     *
     */
    private String status;
    /**
     * 对外发送时间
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
     * 方案及确认附件编号数组
     */
    private String attachmentFileIds;
    /**
     * 并发版本
     */
    private Integer lockVersion;


}
