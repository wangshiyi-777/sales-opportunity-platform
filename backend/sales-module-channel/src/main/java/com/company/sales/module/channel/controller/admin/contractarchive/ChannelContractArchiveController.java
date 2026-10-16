package com.company.sales.module.channel.controller.admin.contractarchive;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.contractarchive.vo.ContractArchiveCreateReqVO;
import com.company.sales.module.channel.controller.admin.contractarchive.vo.ContractArchiveRespVO;
import com.company.sales.module.channel.service.contractarchive.ChannelContractArchiveService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 合同文件归档与核对")
@RestController
@RequestMapping("/channel/contract-archive")
@Validated
public class ChannelContractArchiveController {

    @Resource
    private ChannelContractArchiveService contractArchiveService;

    @GetMapping("/list")
    @Operation(summary = "合同归档与核对列表")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<ContractArchiveRespVO>> list() {
        return success(contractArchiveService.list());
    }

    @PostMapping("/create")
    @Operation(summary = "上传盖章合同并核对金额（无 OCR 模型，金额手工填写）")
    @PreAuthorize("@ss.hasPermission('channel:contract:update')")
    public CommonResult<ContractArchiveRespVO> create(@Valid @RequestBody ContractArchiveCreateReqVO request) {
        return success(contractArchiveService.create(request));
    }
}
