package com.company.sales.module.channel.controller.admin.quoteversion.vo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
public class QuoteDraftReqVO {
    private Long id;
    private Integer lockVersion;
    @NotNull
    @Positive
    private Long opportunityId;
    @NotNull
    @Positive
    private Long solutionVersionId;
    private Long channelPartyId;
    private LocalDate validUntil;
    private String attachmentFileIds;
    private String remark;
    @Valid
    @NotEmpty
    @Size(max = 500)
    private List<Item> items;

    @Data
    public static class Item {
        private Long solutionItemId;
        @NotBlank
        @Size(max = 200)
        private String name;
        @Size(max = 65535)
        private String description;
        private BigDecimal ourCostAmount;
        private BigDecimal channelSettlementAmount;
        private BigDecimal channelExternalAmount;
    }
}
