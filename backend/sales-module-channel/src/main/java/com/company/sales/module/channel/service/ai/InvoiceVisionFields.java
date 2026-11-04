package com.company.sales.module.channel.service.ai;

import lombok.Data;

/**
 * 发票照片的看图识别原始字段（模型按提示词输出的 JSON）。
 *
 * <p>字段一律用 String 接：模型可能把金额写成「1,234.56 元」、日期写成各种格式，
 * 由调用方归一化后再落到业务字段，避免反序列化失败整条识别报废。
 */
@Data
public class InvoiceVisionFields {

    /** 价税合计（元） */
    private String amount;
    /** 发票号码 */
    private String invoiceNo;
    /** 开票日期 */
    private String invoiceDate;
    /** 购买方名称 */
    private String buyerName;
    /** 销售方名称 */
    private String sellerName;
}
