package com.company.sales.module.channel.controller.admin.change.vo;

import com.company.sales.module.channel.controller.admin.changeitem.vo.ChangeItemSaveReqVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
public class ChangeDraftReqVO extends ChangeSaveReqVO {
    @Valid
    @NotEmpty
    @Size(max = 500)
    private List<ChangeItemSaveReqVO> items;
}
