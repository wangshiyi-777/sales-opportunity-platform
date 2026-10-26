package com.company.sales.module.channel.dal.dataobject.dev;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;
import lombok.*;

import java.time.LocalDateTime;

/**
 * AI Review 问题 DO。
 *
 * @author 渠道经营平台
 */
@TableName("channel_ai_review_issue")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiReviewIssueDO extends TenantBaseDO {

    @TableId
    private Long id;
    private Long taskId;
    private Long repositoryId;
    private Long changeRequestId;
    private String filePath;
    private Integer lineStart;
    private Integer lineEnd;
    /** blocker/major/minor/info */
    private String severity;
    private String category;
    private String title;
    private String detail;
    private String suggestion;
    /** md5(文件+分类+标题)，判断后续版本是否已修复 */
    private String fingerprint;
    /** open/adopted/dismissed/fixed */
    private String status;
    private String feedback;
    private Long handledBy;
    private LocalDateTime handledTime;

}
