package com.company.sales.module.channel.controller.admin.changeitem;

import org.springframework.web.bind.annotation.*;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.security.access.prepost.PreAuthorize;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Operation;

import jakarta.validation.constraints.*;
import jakarta.validation.*;
import jakarta.servlet.http.*;
import java.util.*;
import java.io.IOException;

import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import static com.company.sales.framework.common.pojo.CommonResult.success;

import com.company.sales.framework.excel.core.util.ExcelUtils;

import com.company.sales.framework.apilog.core.annotation.ApiAccessLog;
import static com.company.sales.framework.apilog.core.enums.OperateTypeEnum.*;

import com.company.sales.module.channel.controller.admin.changeitem.vo.*;
import com.company.sales.module.channel.dal.dataobject.changeitem.ChangeItemDO;
import com.company.sales.module.channel.service.changeitem.ChangeItemService;

@Tag(name = "管理后台 - 项目变更明细")
@RestController
@RequestMapping("/channel/change-item")
@Validated
public class ChangeItemController {

    @Resource
    private ChangeItemService changeItemService;

    @GetMapping("/get")
    @Operation(summary = "获得项目变更明细")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:change-item:query')")
    public CommonResult<ChangeItemRespVO> getChangeItem(@RequestParam("id") Long id) {
        ChangeItemDO changeItem = changeItemService.getChangeItem(id);
        return success(BeanUtils.toBean(changeItem, ChangeItemRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得项目变更明细分页")
    @PreAuthorize("@ss.hasPermission('channel:change-item:query')")
    public CommonResult<PageResult<ChangeItemRespVO>> getChangeItemPage(@Valid ChangeItemPageReqVO pageReqVO) {
        PageResult<ChangeItemDO> pageResult = changeItemService.getChangeItemPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ChangeItemRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出项目变更明细 Excel")
    @PreAuthorize("@ss.hasPermission('channel:change-item:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportChangeItemExcel(@Valid ChangeItemPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<ChangeItemDO> list = changeItemService.getChangeItemPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "项目变更明细.xls", "数据", ChangeItemRespVO.class,
                        BeanUtils.toBean(list, ChangeItemRespVO.class));
    }

}
