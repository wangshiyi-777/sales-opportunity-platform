package com.company.sales.module.channel.dal.dataobject.dev;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;
import lombok.*;

/**
 * 同组仓库 DO。
 *
 * @author 渠道经营平台
 */
@TableName("channel_dev_repo_group")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DevRepoGroupDO extends TenantBaseDO {

    @TableId
    private Long id;
    private Long repositoryId;
    private String groupKey;
    private String reason;

}
