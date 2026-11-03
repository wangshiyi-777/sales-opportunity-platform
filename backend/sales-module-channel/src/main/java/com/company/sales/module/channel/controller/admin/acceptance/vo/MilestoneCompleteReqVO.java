package com.company.sales.module.channel.controller.admin.acceptance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

/**
 * 完成里程碑（可传完成日期 / 验收结论 / 附件 / 本次触发的应收到期日）。
 *
 * @author 渠道经营平台
 */
@Schema(description = "管理后台 - 完成里程碑 Request VO")
@Data
public class MilestoneCompleteReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "编号不能为空")
    @Positive(message = "编号必须为正数")
    private Long id;

    @Schema(description = "完成日期，默认今天")
    private LocalDate completedDate;

    @Schema(description = "验收结论或待整改项")
    @Size(max = 65535, message = "验收结论或待整改项长度超限")
    private String result;

    @Schema(description = "客户验收联系人")
    private Long confirmedContactId;

    @Schema(description = "验收附件编号数组")
    private String attachmentFileIds;

    @Schema(description = "本次完成触发的应收到期日；不传 = 完成日 + 账期天数")
    private LocalDate paymentDueDate;

}
