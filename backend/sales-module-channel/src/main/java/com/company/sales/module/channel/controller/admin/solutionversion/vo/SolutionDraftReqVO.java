package com.company.sales.module.channel.controller.admin.solutionversion.vo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class SolutionDraftReqVO {
    private Long id;
    private Integer lockVersion;
    @NotNull
    @Positive
    private Long opportunityId;
    @NotBlank
    @Size(max = 200)
    private String title;
    private String content;
    private String attachmentFileIds;
    @Valid
    @NotEmpty
    @Size(max = 500)
    private List<Item> items;

    @Data
    public static class Item {
        private Long requirementId;
        @NotBlank
        @Size(max = 100)
        private String moduleName;
        @NotBlank
        @Size(max = 200)
        private String name;
        @Size(max = 65535)
        private String description;
        @Size(max = 65535)
        private String acceptanceCriteria;
        private BigDecimal estimatedDays;
        private String remark;
    }
}
