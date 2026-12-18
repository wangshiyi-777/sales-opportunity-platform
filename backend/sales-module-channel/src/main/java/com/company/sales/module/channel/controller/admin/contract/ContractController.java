package com.company.sales.module.channel.controller.admin.contract;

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

import com.company.sales.module.channel.controller.admin.contract.vo.*;
import com.company.sales.module.channel.dal.dataobject.contract.ContractDO;
import com.company.sales.module.channel.service.contract.ContractService;

@Tag(name = "管理后台 - 上游与本方合同")
@RestController
@RequestMapping("/channel/contract")
@Validated
public class ContractController {

    @Resource
    private com.company.sales.module.channel.service.permission.ChannelPriceMasker priceMasker;

    @Resource
    private ContractService contractService;

    @PostMapping("/create")
    @PreAuthorize("@ss.hasPermission('channel:contract:create')")
    public CommonResult<Long> createContract(@Valid @RequestBody ContractSaveReqVO reqVO) { return success(contractService.createContract(reqVO)); }

    @PutMapping("/update")
    @PreAuthorize("@ss.hasPermission('channel:contract:update')")
    public CommonResult<Boolean> updateContract(@Valid @RequestBody ContractSaveReqVO reqVO) { contractService.updateContract(reqVO); return success(true); }

    @DeleteMapping("/delete")
    @PreAuthorize("@ss.hasPermission('channel:contract:delete')")
    public CommonResult<Boolean> deleteContract(@RequestParam Long id) { contractService.deleteContract(id); return success(true); }

    @PutMapping("/annual")
    @PreAuthorize("@ss.hasPermission('channel:contract:update')")
    public CommonResult<Boolean> updateAnnual(@RequestParam("id") Long id, @RequestParam("annual") Boolean annual,
                                              @RequestParam(value = "annualAmount", required = false) java.math.BigDecimal annualAmount,
                                              @RequestParam(value = "endDate", required = false)
                                              @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
                                              java.time.LocalDate endDate) {
        contractService.updateAnnual(id, annual, annualAmount, endDate);
        return success(true);
    }

    @PostMapping("/change-status")
    @PreAuthorize("@ss.hasPermission('channel:contract:change-status')")
    public CommonResult<Boolean> changeStatus(@Valid @RequestBody com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO request) {
        contractService.changeStatus(request);
        return success(true);
    }

    @PutMapping("/quick-sign")
    @Operation(summary = "合同列表行内补签署日并转为已签")
    @PreAuthorize("@ss.hasPermission('channel:contract:change-status')")
    public CommonResult<Boolean> quickSign(@Valid @RequestBody ContractQuickSignReqVO request) {
        contractService.quickSign(request.getId(), request.getLockVersion(), request.getSignedDate());
        return success(true);
    }

    @lombok.Data
    public static class ContractQuickSignReqVO {
        @jakarta.validation.constraints.NotNull(message = "合同编号不能为空")
        @jakarta.validation.constraints.Positive(message = "合同编号必须为正整数")
        private Long id;
        @jakarta.validation.constraints.NotNull(message = "版本号不能为空")
        @jakarta.validation.constraints.Min(value = 0, message = "版本号不能为负数")
        private Integer lockVersion;
        @jakarta.validation.constraints.NotNull(message = "签署日期不能为空")
        private java.time.LocalDate signedDate;
    }

    @PostMapping("/link-party")
    @PreAuthorize("@ss.hasPermission('channel:contract:update')")
    public CommonResult<Boolean> linkParty(@Valid @RequestBody ContractPartyLinkReqVO request) {
        contractService.linkParty(request);
        return success(true);
    }

    @PostMapping("/unlink-party")
    @PreAuthorize("@ss.hasPermission('channel:contract:update')")
    public CommonResult<Boolean> unlinkParty(@Valid @RequestBody ContractPartyLinkReqVO request) {
        contractService.unlinkParty(request);
        return success(true);
    }

    @PostMapping("/link-relation")
    @PreAuthorize("@ss.hasPermission('channel:contract:relate')")
    public CommonResult<Boolean> linkRelation(@Valid @RequestBody ContractRelationLinkReqVO request) {
        contractService.linkRelation(request);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得上游与本方合同")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:contract:query')")
    public CommonResult<ContractRespVO> getContract(@RequestParam("id") Long id) {
        ContractDO contract = contractService.getContract(id);
        return success(mask(BeanUtils.toBean(contract, ContractRespVO.class)));
    }

    @GetMapping("/page")
    @Operation(summary = "获得上游与本方合同分页")
    @PreAuthorize("@ss.hasPermission('channel:contract:query')")
    public CommonResult<PageResult<ContractRespVO>> getContractPage(@Valid ContractPageReqVO pageReqVO) {
        PageResult<ContractDO> pageResult = contractService.getContractPage(pageReqVO);
        PageResult<ContractRespVO> page = BeanUtils.toBean(pageResult, ContractRespVO.class);
        page.getList().forEach(this::mask);
        return success(page);
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出上游与本方合同 Excel")
    @PreAuthorize("@ss.hasPermission('channel:contract:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportContractExcel(@Valid ContractPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        // P2-13：全量导出统一上限，避免一次性把几十万行拉进内存；超出请缩小筛选后分批导
        pageReqVO.setPageSize(com.company.sales.module.channel.util.ChannelExportLimiter.cap());
        List<ContractDO> list = contractService.getContractPage(pageReqVO).getList();
        com.company.sales.module.channel.util.ChannelExportLimiter.assertWithinLimit(list, "渠道 / 类型 / 时间");
        // 导出 Excel
        ExcelUtils.write(response, "上游与本方合同.xls", "数据", ContractRespVO.class,
                        BeanUtils.toBean(list, ContractRespVO.class).stream().map(this::mask).toList());
    }

    private ContractRespVO mask(ContractRespVO value) {
        if (value != null && (!priceMasker.contract() || "upstream".equals(value.getKind()) && !priceMasker.secret())) {
            value.setAmount(null);
            value.setAnnualAmount(null);
            value.setSettlementChannelPartyId(null);
        }
        return value;
    }
}
