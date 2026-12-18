package com.company.sales.module.channel.controller.admin.mobile;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.mobile.vo.ChannelMobileChatReqVO;
import com.company.sales.module.channel.controller.admin.mobile.vo.ChannelMobileChatRespVO;
import com.company.sales.module.channel.controller.admin.mobile.vo.ChannelMobileConfirmReqVO;
import com.company.sales.module.channel.controller.admin.mobile.vo.ChannelMobileOnsiteFeedbackReqVO;
import com.company.sales.module.channel.controller.admin.mobile.vo.ChannelMobileProjectVO;
import com.company.sales.module.channel.service.mobile.ChannelMobileActionService;
import com.company.sales.module.channel.service.mobile.ChannelMobileBootstrapService;
import com.company.sales.module.channel.service.mobile.ChannelMobileQueryService;
import com.company.sales.module.channel.service.mobile.ChannelMobileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 移动端业务助手")
@RestController
@RequestMapping("/channel/mobile")
@Validated
public class ChannelMobileController {

    @Resource
    private ChannelMobileService channelMobileService;
    @Resource
    private ChannelMobileQueryService queryService;
    @Resource
    private ChannelMobileBootstrapService bootstrapService;
    @Resource
    private ChannelMobileActionService actionService;

    @PostMapping("/chat")
    @Operation(summary = "移动端 AI 对话：查询直接返回；写操作只返回预览，需调用 confirm 确认后执行")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public CommonResult<ChannelMobileChatRespVO> chat(@Valid @RequestBody ChannelMobileChatReqVO reqVO) {
        return success(channelMobileService.chat(reqVO.getMessage(), reqVO.getOpportunityId()));
    }

    @PostMapping("/confirm")
    @Operation(summary = "移动端：确认或取消 AI 预览的写操作（执行时按正式接口重新校验权限与版本）")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public CommonResult<ChannelMobileChatRespVO> confirm(@Valid @RequestBody ChannelMobileConfirmReqVO reqVO) {
        return success(channelMobileService.confirm(reqVO.getActionId(), reqVO.getAccept()));
    }

    @GetMapping("/home")
    @Operation(summary = "移动端首页：我的待办、今日应跟进商机、我负责的金额汇总")
    @PreAuthorize("@ss.hasPermission('channel:task:query')")
    public CommonResult<Map<String, Object>> home() {
        return success(queryService.home());
    }

    @GetMapping("/opportunities")
    @Operation(summary = "移动端：搜索可见商机")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:query')")
    public CommonResult<List<Map<String, Object>>> opportunities(@RequestParam(value = "keyword", required = false) String keyword,
                                                                 @RequestParam(value = "mine", required = false) Boolean mine,
                                                                 @RequestParam(value = "limit", required = false) Integer limit) {
        return success(queryService.opportunities(keyword, mine, limit));
    }

    @GetMapping("/opportunity")
    @Operation(summary = "移动端：商机详情（金额概览、最近跟进、待办、联系人）")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:query')")
    public CommonResult<Map<String, Object>> opportunity(@RequestParam("id") Long id) {
        return success(queryService.opportunity(id));
    }

    @GetMapping("/bootstrap")
    @Operation(summary = "移动端身份聚合：能力集、可用视角、底部导航、AI 快捷词（一次下发，前端不再猜权限）")
    @PreAuthorize("@ss.hasPermission('channel:task:query')")
    public CommonResult<Map<String, Object>> bootstrap() {
        return success(bootstrapService.bootstrap());
    }

    @GetMapping("/nav-counts")
    @Operation(summary = "PC 左栏主入口轻量计数（工作台待办 / 在跟项目 / 待处理票据），无数字入口不显示角标")
    @PreAuthorize("@ss.hasPermission('channel:task:query')")
    public CommonResult<Map<String, Object>> navCounts() {
        return success(queryService.navCounts());
    }

    @GetMapping("/my-work")
    @Operation(summary = "移动端：我名下未关闭的交付事项 + 临期里程碑")
    @PreAuthorize("@ss.hasPermission('channel:delivery-item:query')")
    public CommonResult<Map<String, Object>> myWork() {
        return success(actionService.myWork());
    }

    @PostMapping("/task/complete")
    @Operation(summary = "手机待办原地完成（可选填一句结果，会同时记一条跟进）")
    @PreAuthorize("@ss.hasPermission('channel:task:update')")
    public CommonResult<Boolean> completeTask(@RequestParam("kind") String kind,
                                              // 四期（M-1）：渠道级待办（还款承诺 / 诉讼时效）没有关联商机，
                                              // 原来必填，传 null 直接 400。改为可选，服务端按「商机或渠道」二选一。
                                              @RequestParam(value = "opportunityId", required = false) Long opportunityId,
                                              @RequestParam(value = "channelPartyId", required = false) Long channelPartyId,
                                              @RequestParam(value = "fingerprint", required = false) String fingerprint,
                                              @RequestParam(value = "result", required = false) String result) {
        actionService.completeTask(kind, opportunityId, channelPartyId, fingerprint, result);
        return success(true);
    }

    @PostMapping("/task/postpone")
    @Operation(summary = "手机待办顺延：1 天 / 3 天 / 下周一")
    @PreAuthorize("@ss.hasPermission('channel:task:update')")
    public CommonResult<Boolean> postponeTask(@RequestParam("kind") String kind,
                                              @RequestParam(value = "opportunityId", required = false) Long opportunityId,
                                              @RequestParam(value = "channelPartyId", required = false) Long channelPartyId,
                                              @RequestParam(value = "fingerprint", required = false) String fingerprint,
                                              @RequestParam(value = "preset", required = false) String preset) {
        actionService.postponeTask(kind, opportunityId, channelPartyId, fingerprint, preset);
        return success(true);
    }

    @PutMapping("/delivery-item/status")
    @Operation(summary = "手机端交付事项打勾：todo → doing → to_verify → closed")
    @PreAuthorize("@ss.hasPermission('channel:delivery-item:update-status')")
    public CommonResult<Boolean> changeDeliveryStatus(@RequestParam("id") Long id, @RequestParam("status") String status) {
        actionService.changeDeliveryStatus(id, status);
        return success(true);
    }

    @PostMapping("/onsite-feedback")
    @Operation(summary = "手机端记一条客户现场反馈（写进该商机跟进）")
    @PreAuthorize("@ss.hasPermission('channel:inbox:create')")
    public CommonResult<Long> recordOnsiteFeedback(
            @RequestBody(required = false) ChannelMobileOnsiteFeedbackReqVO body,
            // 兼容旧版移动端：正文曾走 URL 查询串（R7-16），过渡期仍接受，但优先取请求体
            @RequestParam(value = "opportunityId", required = false) Long opportunityId,
            @RequestParam(value = "text", required = false) String text,
            @RequestParam(value = "projectId", required = false) Long projectId) {
        Long resolvedOpportunityId = body != null && body.getOpportunityId() != null ? body.getOpportunityId() : opportunityId;
        String resolvedText = body != null && body.getText() != null ? body.getText() : text;
        Long resolvedProjectId = body != null && body.getProjectId() != null ? body.getProjectId() : projectId;
        if (resolvedOpportunityId == null || resolvedText == null) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION.getCode(),
                    "缺少商机编号或反馈正文");
        }
        return success(actionService.recordOnsiteFeedback(resolvedOpportunityId, resolvedText, resolvedProjectId));
    }

    @PostMapping("/acceptance/submit")
    @Operation(summary = "手机端拍照上传验收单并提交里程碑完成")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:confirm')")
    public CommonResult<Boolean> submitAcceptance(@RequestParam("milestoneId") Long milestoneId,
                                                  @RequestParam("fileIds") String fileIds,
                                                  @RequestParam(value = "result", required = false) String result) {
        actionService.submitAcceptance(milestoneId, fileIds, result);
        return success(true);
    }

    @GetMapping("/instruction-targets")
    @Operation(summary = "手机端：可对哪个合同期次发开票/查账指令")
    @PreAuthorize("@ss.hasPermission('channel:finance:instruction:create')")
    public CommonResult<List<Map<String, Object>>> instructionTargets(@RequestParam("opportunityId") Long opportunityId) {
        return success(actionService.instructionTargets(opportunityId));
    }

    @GetMapping("/customer-contacts")
    @Operation(summary = "手机端：最终客户可拨号联系人（仅 channel:customer-contact:view）")
    @PreAuthorize("@ss.hasPermission('channel:customer-contact:view')")
    public CommonResult<List<Map<String, Object>>> customerContacts(@RequestParam("opportunityId") Long opportunityId) {
        return success(actionService.customerContacts(opportunityId));
    }

    @GetMapping("/projects")
    @Operation(summary = "移动端：全部项目进展（含本方合同额、应收、已收、未收）")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:query')")
    public CommonResult<List<ChannelMobileProjectVO>> projects() {
        return success(channelMobileService.listProjects());
    }

}
