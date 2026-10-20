package com.company.sales.module.ai.dal.dataobject.model;

import com.company.sales.module.ai.enums.model.AiPlatformEnum;
import com.company.sales.framework.common.enums.CommonStatusEnum;
import com.company.sales.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.company.sales.framework.mybatis.core.type.PrefixedEncryptTypeHandler;
import lombok.*;

/**
 * AI API 秘钥 DO
 *
 * @author 渠道商机管理平台
 */
@TableName(value = "ai_api_key", autoResultMap = true)
@KeySequence("ai_api_key_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiApiKeyDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 名称
     */
    private String name;
    /**
     * 密钥（加密存储，读出时自动解密；旧的明文也能读）
     */
    @TableField(typeHandler = PrefixedEncryptTypeHandler.class)
    private String apiKey;
    /**
     * 平台
     *
     * 枚举 {@link AiPlatformEnum}
     */
    private String platform;
    /**
     * API 地址
     */
    private String url;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}
     */
    private Integer status;

}
