package com.company.sales.module.channel.controller.admin.sharelink;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.sharelink.vo.ShareLinkCreateReqVO;
import com.company.sales.module.channel.controller.admin.sharelink.vo.ShareLinkRespVO;
import com.company.sales.module.channel.controller.admin.sharelink.vo.ShareLinkViewRespVO;
import com.company.sales.module.channel.service.sharelink.ChannelShareLinkService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import com.company.sales.framework.tenant.core.aop.TenantIgnore;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 分享链接安全")
@RestController
@RequestMapping("/channel/share-link")
@Validated
public class ChannelShareLinkController {

    @Resource
    private ChannelShareLinkService shareLinkService;

    @PostMapping("/create")
    @Operation(summary = "创建分享链接（有效期、水印），返回 token 与地址")
    @PreAuthorize("@ss.hasPermission('channel:debt:create')")
    public CommonResult<ShareLinkRespVO> create(@Valid @RequestBody ShareLinkCreateReqVO request) {
        return success(shareLinkService.create(request));
    }

    @GetMapping("/list")
    @Operation(summary = "分享链接列表（含查看次数）")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<ShareLinkRespVO>> list(@RequestParam(value = "opportunityId", required = false) Long opportunityId) {
        return success(shareLinkService.list(opportunityId));
    }

    @PutMapping("/revoke")
    @Operation(summary = "撤销分享链接")
    @PreAuthorize("@ss.hasPermission('channel:debt:delete')")
    public CommonResult<Boolean> revoke(@RequestParam("id") Long id) {
        shareLinkService.revoke(id);
        return success(true);
    }

    @GetMapping("/view")
    @PermitAll
    @TenantIgnore // 外部访客没有登录也不带租户编号；按 token 唯一定位
    @Operation(summary = "查看分享的商机摘要（对外公开，凭 token 访问，记录查看次数）")
    public CommonResult<ShareLinkViewRespVO> view(@RequestParam("token") String token) {
        return success(shareLinkService.view(token));
    }
}
