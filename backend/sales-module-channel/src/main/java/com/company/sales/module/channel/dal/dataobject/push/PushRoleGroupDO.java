package com.company.sales.module.channel.dal.dataobject.push;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.company.sales.framework.mybatis.core.type.EncryptTypeHandler;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;
import lombok.*;

import java.time.LocalDateTime;

/**
 * 角色群推送端点：7 个标准角色各一条（企微 / 飞书 / 钉钉）。
 *
 * <p>Webhook 地址与签名密钥由 {@link EncryptTypeHandler} 加密落库，
 * 接口只回显「主机名 + 末尾 4 位」，绝不吐明文。
 */
@TableName(value = "channel_push_role_group", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PushRoleGroupDO extends TenantBaseDO {

    @TableId
    private Long id;
    /** 标准角色码：channel_boss 等 7 类 */
    private String roleCode;
    /** 推送平台：wecom、feishu、dingtalk */
    private String platform;
    /** Webhook 地址（加密存储） */
    @TableField(typeHandler = EncryptTypeHandler.class)
    private String webhookUrl;
    /** 签名密钥（加密存储，可空） */
    @TableField(typeHandler = EncryptTypeHandler.class)
    private String signSecret;
    /** 是否启用 */
    private Boolean enabled;
    /** 最近一次推送结果：sent、failed */
    private String lastStatus;
    /** 最近一次推送时间 */
    private LocalDateTime lastTime;
    /** 并发版本，更新时条件比较并递增 */
    private Integer lockVersion;
}
