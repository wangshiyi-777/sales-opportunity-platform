package com.company.sales.module.channel.controller.admin.solutionitem;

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

import com.company.sales.module.channel.controller.admin.solutionitem.vo.*;
import com.company.sales.module.channel.dal.dataobject.solutionitem.SolutionItemDO;
import com.company.sales.module.channel.service.solutionitem.SolutionItemService;

@Tag(name = "管理后台 - 版本化功能清单明细")
@RestController
@RequestMapping("/channel/solution-item")
@Validated
public class SolutionItemController {

    @Resource
    private SolutionItemService solutionItemService;

    @GetMapping("/get")
    @Operation(summary = "获得版本化功能清单明细")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:solution-item:query')")
    public CommonResult<SolutionItemRespVO> getSolutionItem(@RequestParam("id") Long id) {
        SolutionItemDO solutionItem = solutionItemService.getSolutionItem(id);
        return success(BeanUtils.toBean(solutionItem, SolutionItemRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得版本化功能清单明细分页")
    @PreAuthorize("@ss.hasPermission('channel:solution-item:query')")
    public CommonResult<PageResult<SolutionItemRespVO>> getSolutionItemPage(@Valid SolutionItemPageReqVO pageReqVO) {
        PageResult<SolutionItemDO> pageResult = solutionItemService.getSolutionItemPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, SolutionItemRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出版本化功能清单明细 Excel")
    @PreAuthorize("@ss.hasPermission('channel:solution-item:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportSolutionItemExcel(@Valid SolutionItemPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<SolutionItemDO> list = solutionItemService.getSolutionItemPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "版本化功能清单明细.xls", "数据", SolutionItemRespVO.class,
                        BeanUtils.toBean(list, SolutionItemRespVO.class));
    }

}
