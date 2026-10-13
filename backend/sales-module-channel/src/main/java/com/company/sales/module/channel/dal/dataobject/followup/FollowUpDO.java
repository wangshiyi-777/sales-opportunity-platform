package com.company.sales.module.channel.dal.dataobject.followup;

import lombok.*;
import java.util.*;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 商机跟进记录 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_follow_up")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FollowUpDO extends TenantBaseDO {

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
     * 跟进人
     */
    private Long authorUserId;
    /**
     * 实际跟进时间
     */
    private LocalDateTime occurredTime;
    /**
     * 跟进方式编码
     *
     */
    private String method;
    /**
     * 沟通联系人
     */
    private Long contactId;
    /**
     * 沟通内容及催办结果
     */
    private String content;
    /**
     * 下一步动作
     */
    private String nextAction;
    /**
     * 建议下次跟进时间
     */
    private LocalDateTime nextFollowUpTime;
    /**
     * 关联的催签或催收待办
     */
    private Long taskId;
    /**
     * 附件编号数组，关联infra_file
     */
    private String attachmentFileIds;


}
