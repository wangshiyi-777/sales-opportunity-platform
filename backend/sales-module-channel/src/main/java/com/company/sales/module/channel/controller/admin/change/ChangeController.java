package com.company.sales.module.channel.controller.admin.change;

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

import com.company.sales.module.channel.controller.admin.change.vo.*;
import com.company.sales.module.channel.dal.dataobject.change.ChangeDO;
import com.company.sales.module.channel.service.change.ChangeService;

@Tag(name = "管理后台 - 项目需求变更单")
@RestController
@RequestMapping("/channel/change")
@Validated
public class ChangeController {

    @Resource
    private com.company.sales.module.channel.service.permission.ChannelPriceMasker priceMasker;

    @Resource
    private ChangeService changeService;

    @Resource
    private com.company.sales.module.channel.service.delivery.ChannelDeliveryService workflowService;

    @PostMapping("/save-draft")
    @PreAuthorize("@ss.hasAnyPermissions('channel:change:create', 'channel:change:update')")
    public CommonResult<Long> saveDraft(@Valid @RequestBody ChangeDraftReqVO request) {
        return success(workflowService.saveChangeDraft(request));
    }

    @PostMapping("/change-status")
    @PreAuthorize("@ss.hasPermission('channel:change:change-status')")
    public CommonResult<Boolean> changeStatus(@Valid @RequestBody com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO request) {
        workflowService.changeChangeStatus(request);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得项目需求变更单")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:change:query')")
    public CommonResult<ChangeRespVO> getChange(@RequestParam("id") Long id) {
        ChangeDO change = changeService.getChange(id);
        return success(priceMasker.mask(BeanUtils.toBean(change, ChangeRespVO.class)));
    }

    @GetMapping("/page")
    @Operation(summary = "获得项目需求变更单分页")
    @PreAuthorize("@ss.hasPermission('channel:change:query')")
    public CommonResult<PageResult<ChangeRespVO>> getChangePage(@Valid ChangePageReqVO pageReqVO) {
        PageResult<ChangeDO> pageResult = changeService.getChangePage(pageReqVO);
        PageResult<ChangeRespVO> result = BeanUtils.toBean(pageResult, ChangeRespVO.class);
        result.getList().forEach(priceMasker::mask);
        return success(result);
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出项目需求变更单 Excel")
    @PreAuthorize("@ss.hasPermission('channel:change:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportChangeExcel(@Valid ChangePageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<ChangeDO> list = changeService.getChangePage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "项目需求变更单.xls", "数据", ChangeRespVO.class,
                        BeanUtils.toBean(list, ChangeRespVO.class).stream().map(priceMasker::mask).toList());
    }

}
