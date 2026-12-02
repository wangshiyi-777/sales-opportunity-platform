package com.company.sales.module.channel.controller.admin.delivery.vo;

import cn.idev.excel.annotation.ExcelProperty;
import lombok.Data;

/**
 * 交付修改池「客户核对表」导出 VO。
 *
 * <p><b>脱敏</b>：不含人天、成本、赠送标记、内部备注，也不含处理人姓名——
 * 这张表是发给客户的，内部信息一律不出现在列定义里（从结构上就不可能泄露）。
 */
@Data
public class DeliveryItemCustomerExportVO {

    @ExcelProperty("类型")
    private String kind;

    @ExcelProperty("事项")
    private String title;

    @ExcelProperty("状态")
    private String status;

    @ExcelProperty("预计完成日")
    private String dueDate;

    @ExcelProperty("备注")
    private String note;
}
