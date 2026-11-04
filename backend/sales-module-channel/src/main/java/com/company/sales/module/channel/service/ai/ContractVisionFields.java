package com.company.sales.module.channel.service.ai;

import lombok.Data;

/**
 * 盖章合同照片的看图识别原始字段（模型按提示词输出的 JSON）。
 *
 * <p>与发票一样用 String 接、由调用方归一化；合同名 / 双方 / 签署日只用于人工核对展示，
 * 目前不单独落库（归档表只存识别金额）。
 */
@Data
public class ContractVisionFields {

    /** 合同名称 */
    private String contractName;
    /** 合同金额（元） */
    private String amount;
    /** 签署日期 */
    private String signedDate;
    /** 甲方（或本方）名称 */
    private String partyA;
    /** 乙方（或对方）名称 */
    private String partyB;
}
