package com.company.sales.module.channel.controller.admin.contractrelation;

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

import com.company.sales.module.channel.controller.admin.contractrelation.vo.*;
import com.company.sales.module.channel.dal.dataobject.contractrelation.ContractRelationDO;
import com.company.sales.module.channel.service.contractrelation.ContractRelationService;

@Tag(name = "管理后台 - 上游合同与本方合同对应关系")
@RestController
@RequestMapping("/channel/contract-relation")
@Validated
public class ContractRelationController {

    @Resource
    private ContractRelationService contractRelationService;

    @GetMapping("/get")
    @Operation(summary = "获得上游合同与本方合同对应关系")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:contract-relation:query')")
    public CommonResult<ContractRelationRespVO> getContractRelation(@RequestParam("id") Long id) {
        ContractRelationDO contractRelation = contractRelationService.getContractRelation(id);
        return success(BeanUtils.toBean(contractRelation, ContractRelationRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得上游合同与本方合同对应关系分页")
    @PreAuthorize("@ss.hasPermission('channel:contract-relation:query')")
    public CommonResult<PageResult<ContractRelationRespVO>> getContractRelationPage(@Valid ContractRelationPageReqVO pageReqVO) {
        PageResult<ContractRelationDO> pageResult = contractRelationService.getContractRelationPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ContractRelationRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出上游合同与本方合同对应关系 Excel")
    @PreAuthorize("@ss.hasPermission('channel:contract-relation:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportContractRelationExcel(@Valid ContractRelationPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<ContractRelationDO> list = contractRelationService.getContractRelationPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "上游合同与本方合同对应关系.xls", "数据", ContractRelationRespVO.class,
                        BeanUtils.toBean(list, ContractRelationRespVO.class));
    }

}
