package com.company.sales.module.channel.agent.tool;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.controller.admin.receipt.vo.ReceiptSaveReqVO;
import com.company.sales.module.channel.service.receipt.ReceiptService;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 登记到账（写操作，需人工确认后执行）。登记后自动确认入账。
 */
@Component
public class RegisterReceiptTool extends AbstractChannelTool {

    private final ReceiptService receiptService;

    public RegisterReceiptTool(ReceiptService receiptService) {
        super("register_receipt", "登记到账",
                "登记一笔实际到账流水（登记后自动确认）。需要商机编号、付款主体编号、金额。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"opportunityId\":{\"type\":\"integer\",\"description\":\"商机编号\"},"
                        + "\"payerPartyId\":{\"type\":\"integer\",\"description\":\"实际付款主体编号\"},"
                        + "\"amount\":{\"type\":\"number\",\"description\":\"到账金额（元）\"},"
                        + "\"bankReference\":{\"type\":\"string\",\"description\":\"银行交易参考号\"},"
                        + "\"remark\":{\"type\":\"string\",\"description\":\"备注\"}"
                        + "},\"required\":[\"opportunityId\",\"payerPartyId\",\"amount\"]}",
                false);
        this.receiptService = receiptService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        Long opportunityId = input.getLong("opportunityId");
        Long payerPartyId = input.getLong("payerPartyId");
        java.math.BigDecimal amount = input.getBigDecimal("amount");
        if (opportunityId == null || payerPartyId == null || amount == null) {
            return error("商机编号、付款主体、金额不能为空");
        }
        long ts = System.currentTimeMillis();
        ReceiptSaveReqVO req = new ReceiptSaveReqVO();
        req.setOpportunityId(opportunityId);
        req.setCode("RC" + ts);
        req.setRequestKey("receipt-" + ts);
        req.setPayerPartyId(payerPartyId);
        req.setAmount(amount);
        req.setCurrency("CNY");
        req.setReceivedTime(LocalDateTime.now());
        req.setBankReference(input.getStr("bankReference"));
        req.setRemark(input.getStr("remark"));
        req.setStatus("draft");
        Long id = receiptService.createReceipt(req);
        receiptService.confirmReceipt(id, 0);
        return ok("已登记并确认到账 " + amount + " 元", Map.of("receiptId", id, "amount", amount));
    }
}