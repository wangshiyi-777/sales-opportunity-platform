package com.company.sales.module.channel.dal.dataobject.importclue;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Excel 备注识别出的待确认线索 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_import_clue")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImportClueDO extends TenantBaseDO {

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
     * fee_points 扣点、annual_fee 年费、payment_terms 付款条款、debt_hint 欠款说法、debt_promise 还款说法
     */
    private String clueType;
    /**
     * 备注原文
     */
    private String clueText;
    /**
     * md5(类型|原文)，同一句不重复生成
     */
    private String textHash;
    /**
     * 这句话所在的备注日期
     */
    private LocalDate clueDate;
    /**
     * 扣点时为点数
     */
    private BigDecimal clueValue;
    /**
     * pending 待确认、adopted 已采纳、ignored 已忽略
     */
    private String status;
    /**
     * 采纳结果说明
     */
    private String result;

}
