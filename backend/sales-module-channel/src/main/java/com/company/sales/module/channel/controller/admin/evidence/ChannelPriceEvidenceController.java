package com.company.sales.module.channel.controller.admin.evidence;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.evidence.vo.PriceEvidenceRespVO;
import com.company.sales.module.channel.controller.admin.evidence.vo.PriceEvidenceSaveReqVO;
import com.company.sales.module.channel.service.evidence.ChannelPriceEvidenceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 价格凭证")
@RestController
@RequestMapping("/channel/evidence")
@Validated
public class ChannelPriceEvidenceController {

    @Resource
    private ChannelPriceEvidenceService evidenceService;

    @GetMapping("/list")
    @Operation(summary = "某个项目的价格凭证")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<PriceEvidenceRespVO>> list(@RequestParam("opportunityId") Long opportunityId) {
        return success(evidenceService.list(opportunityId));
    }

    @PostMapping("/create")
    @Operation(summary = "登记价格凭证（可同时更新商机价格）")
    @PreAuthorize("@ss.hasPermission('channel:debt:create')")
    public CommonResult<Long> create(@Valid @RequestBody PriceEvidenceSaveReqVO request) {
        return success(evidenceService.create(request));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除价格凭证")
    @PreAuthorize("@ss.hasPermission('channel:debt:delete')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        evidenceService.delete(id);
        return success(true);
    }
}
