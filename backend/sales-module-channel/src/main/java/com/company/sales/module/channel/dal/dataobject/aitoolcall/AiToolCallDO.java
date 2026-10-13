package com.company.sales.module.channel.dal.dataobject.aitoolcall;

import lombok.*;
import java.util.*;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * AI受限工具调用及确认留痕 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_ai_tool_call")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiToolCallDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * AI业务运行编号
     */
    private Long aiRunId;
    /**
     * 运行内调用序号
     */
    private Integer sequenceNo;
    /**
     * 白名单工具编码
     */
    private String toolCode;
    /**
     * 类型：read读取、write写入
     *
     */
    private String operation;
    /**
     * 脱敏输入参数及资源引用
     */
    private String inputSnapshot;
    /**
     * 写操作预览内容及版本
     */
    private String previewSnapshot;
    /**
     * 脱敏执行结果或引用
     */
    private String outputSnapshot;
    /**
     * 状态
     *
     */
    private String status;
    /**
     * 写操作确认用户
     */
    private Long confirmedBy;
    /**
     * 确认时间
     */
    private LocalDateTime confirmedTime;
    /**
     * 执行开始时间
     */
    private LocalDateTime startedTime;
    /**
     * 执行结束时间
     */
    private LocalDateTime endedTime;
    /**
     * 调用幂等键
     */
    private String requestKey;
    /**
     * 错误摘要，不含密钥
     */
    private String errorSummary;


}
