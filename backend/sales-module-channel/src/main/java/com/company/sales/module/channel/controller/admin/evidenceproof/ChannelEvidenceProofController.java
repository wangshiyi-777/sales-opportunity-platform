package com.company.sales.module.channel.controller.admin.evidenceproof;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.evidenceproof.vo.EvidenceProofRespVO;
import com.company.sales.module.channel.controller.admin.evidenceproof.vo.EvidenceProofVerifyRespVO;
import com.company.sales.module.channel.service.evidence.ChannelEvidenceProofService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 价格凭证存证")
@RestController
@RequestMapping("/channel/evidence-proof")
@Validated
public class ChannelEvidenceProofController {

    @Resource
    private ChannelEvidenceProofService evidenceProofService;

    @PostMapping("/stamp")
    @Operation(summary = "给价格凭证存证（内容哈希 + 时间戳）")
    @PreAuthorize("@ss.hasPermission('channel:debt:create')")
    public CommonResult<EvidenceProofRespVO> stamp(@RequestParam("id") Long id,
                                                   @RequestParam(value = "remark", required = false) String remark) {
        return success(evidenceProofService.stamp(id, remark));
    }

    @GetMapping("/verify")
    @Operation(summary = "校验价格凭证存证是否一致")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<EvidenceProofVerifyRespVO> verify(@RequestParam("id") Long id) {
        return success(evidenceProofService.verify(id));
    }
}
