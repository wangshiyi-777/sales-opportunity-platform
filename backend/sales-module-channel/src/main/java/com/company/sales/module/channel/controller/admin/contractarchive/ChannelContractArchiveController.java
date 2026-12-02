package com.company.sales.module.channel.controller.admin.contractarchive;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.contractarchive.vo.ContractArchiveCreateReqVO;
import com.company.sales.module.channel.controller.admin.contractarchive.vo.ContractArchiveRespVO;
import com.company.sales.module.channel.controller.admin.contractarchive.vo.ContractRecognitionResultVO;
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
    @PreAuthorize("@ss.hasPermission('channel:finance:cost-accounting')")
    public CommonResult<List<ContractArchiveRespVO>> list() {
        return success(contractArchiveService.list());
    }

    @PostMapping("/create")
    @Operation(summary = "上传盖章合同并核对金额（有看图模型时可先识别预填金额）")
    @PreAuthorize("@ss.hasPermission('channel:contract:update')")
    public CommonResult<ContractArchiveRespVO> create(@Valid @RequestBody ContractArchiveCreateReqVO request) {
        return success(contractArchiveService.create(request));
    }

    @PostMapping("/recognize")
    @Operation(summary = "看图识别盖章合同，返回字段用于预填（无可用看图模型时返回提示，不报错）")
    @PreAuthorize("@ss.hasPermission('channel:contract:update')")
    public CommonResult<ContractRecognitionResultVO> recognize(@RequestParam("fileId") Long fileId) {
        return success(contractArchiveService.recognize(fileId));
    }
}
