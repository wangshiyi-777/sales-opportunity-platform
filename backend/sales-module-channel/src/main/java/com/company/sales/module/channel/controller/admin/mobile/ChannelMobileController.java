package com.company.sales.module.channel.controller.admin.mobile;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.mobile.vo.ChannelMobileChatReqVO;
import com.company.sales.module.channel.controller.admin.mobile.vo.ChannelMobileChatRespVO;
import com.company.sales.module.channel.controller.admin.mobile.vo.ChannelMobileProjectVO;
import com.company.sales.module.channel.service.mobile.ChannelMobileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 移动端业务助手")
@RestController
@RequestMapping("/channel/mobile")
@Validated
public class ChannelMobileController {

    @Resource
    private ChannelMobileService channelMobileService;

    @PostMapping("/chat")
    @Operation(summary = "移动端 AI 对话：新增商机/调整版本/查项目进展/查已收未收")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public CommonResult<ChannelMobileChatRespVO> chat(@Valid @RequestBody ChannelMobileChatReqVO reqVO) {
        return success(channelMobileService.chat(reqVO.getMessage()));
    }

    @GetMapping("/projects")
    @Operation(summary = "移动端：全部项目进展（含本方合同额、应收、已收、未收）")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public CommonResult<List<ChannelMobileProjectVO>> projects() {
        return success(channelMobileService.listProjects());
    }

}
