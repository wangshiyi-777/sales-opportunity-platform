package com.company.sales.module.channel.controller.admin.followup.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 商机跟进记录 Response VO")
@Data
@ExcelIgnoreUnannotated
public class FollowUpRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("商机编号")
    private Long opportunityId;

    @Schema(description = "跟进人", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("跟进人")
    private Long authorUserId;

    @Schema(description = "实际跟进时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("实际跟进时间")
    private LocalDateTime occurredTime;

    @Schema(description = "跟进方式编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "跟进方式编码", converter = DictConvert.class)
    @DictFormat("channel_follow_up_method")
    private String method;

    @Schema(description = "沟通联系人")
    @ExcelProperty("沟通联系人")
    private Long contactId;

    @Schema(description = "沟通内容及催办结果", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("沟通内容及催办结果")
    private String content;

    @Schema(description = "下一步动作")
    @ExcelProperty("下一步动作")
    private String nextAction;

    @Schema(description = "建议下次跟进时间")
    @ExcelProperty("建议下次跟进时间")
    private LocalDateTime nextFollowUpTime;

    @Schema(description = "关联的催签或催收待办")
    @ExcelProperty("关联的催签或催收待办")
    private Long taskId;

    @Schema(description = "附件编号数组，关联infra_file")
    @ExcelProperty("附件编号数组，关联infra_file")
    private String attachmentFileIds;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
