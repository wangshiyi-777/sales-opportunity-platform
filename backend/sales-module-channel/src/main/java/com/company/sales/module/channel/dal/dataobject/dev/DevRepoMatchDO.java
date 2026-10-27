package com.company.sales.module.channel.dal.dataobject.dev;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 仓库匹配推荐 DO：推荐仓库挂到哪个项目/商机，全部需人工确认。
 *
 * @author 渠道经营平台
 */
@TableName("channel_dev_repo_match")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DevRepoMatchDO extends TenantBaseDO {

    @TableId
    private Long id;
    private Long repositoryId;
    /** project / opportunity */
    private String candidateType;
    private Long candidateId;
    private BigDecimal ruleScore;
    private BigDecimal aiConfidence;
    private String reason;
    /** AI 看法：picked/rejected */
    private String aiVerdict;
    private String ruleDetail;
    /** suggested / confirmed / rejected */
    private String status;
    private Long confirmedBy;
    private LocalDateTime confirmedTime;

}
