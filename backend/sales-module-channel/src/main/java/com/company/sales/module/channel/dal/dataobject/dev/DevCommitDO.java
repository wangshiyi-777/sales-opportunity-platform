package com.company.sales.module.channel.dal.dataobject.dev;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;
import lombok.*;

import java.time.LocalDateTime;

/**
 * 仓库提交 DO。
 *
 * @author 渠道经营平台
 */
@TableName("channel_dev_commit")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DevCommitDO extends TenantBaseDO {

    @TableId
    private Long id;
    private Long repositoryId;
    private String sha;
    private String branch;
    private String authorName;
    private String authorEmail;
    /** 映射到的系统用户 */
    private Long userId;
    private String message;
    private LocalDateTime committedAt;
    private String url;

}
