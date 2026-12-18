package com.company.sales.module.channel.controller.admin.inbox;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.ratelimiter.core.annotation.RateLimiter;
import com.company.sales.framework.ratelimiter.core.keyresolver.impl.ClientIpRateLimiterKeyResolver;
import com.company.sales.framework.ratelimiter.core.keyresolver.impl.UserRateLimiterKeyResolver;
import com.company.sales.framework.tenant.core.aop.TenantIgnore;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.inbox.ChannelInboxTokenService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

import static com.company.sales.framework.common.pojo.CommonResult.success;

/**
 * 个人随手记入站令牌（十期 Batch 2）。
 *
 * <p>前三个接口是本人管理令牌；最后一个 {@code token-in} 免登录，凭
 * {@code Authorization: Bearer cit_xxx} 投递，把投递人认定为令牌持有人本人。
 *
 * <p>与 {@code web-admin/src/api/channel/inbox/index.ts} 的 {@code InboxTokenApi} 逐字对齐。
 */
@Tag(name = "管理后台 - 随手记入站令牌")
@RestController
@RequestMapping("/channel/inbox")
@Validated
public class ChannelInboxTokenController {

    @Resource
    private ChannelInboxTokenService tokenService;
    @Resource
    private ChannelBusinessGuard businessGuard;

    @GetMapping("/token/mine")
    @Operation(summary = "我的令牌现状（不出明文，只有脱敏提示）")
    @PreAuthorize("@ss.hasPermission('channel:inbox:create')")
    public CommonResult<Map<String, Object>> mine() {
        return success(tokenService.mine(businessGuard.actor()));
    }

    @PostMapping("/token/reset")
    @Operation(summary = "生成 / 重置令牌：旧令牌立即失效，新明文只在本次回传")
    @PreAuthorize("@ss.hasPermission('channel:inbox:create')")
    @RateLimiter(time = 60, count = 5, keyResolver = UserRateLimiterKeyResolver.class)
    public CommonResult<Map<String, Object>> reset(@RequestBody(required = false) ResetRequest request) {
        Integer lockVersion = request == null ? null : request.lockVersion();
        return success(tokenService.reset(businessGuard.actor(), lockVersion));
    }

    @PutMapping("/token/disable")
    @Operation(summary = "停用令牌：保留记录但拒绝投递")
    @PreAuthorize("@ss.hasPermission('channel:inbox:create')")
    public CommonResult<Boolean> disable(@RequestBody DisableRequest request) {
        tokenService.disable(businessGuard.actor(), request == null ? null : request.lockVersion());
        return success(true);
    }

    /**
     * 免登录入站：手机快捷指令带 {@code Authorization: Bearer cit_xxx} 直接投递。
     *
     * <p>按 IP 限流（60 秒 30 次），验令牌后再按令牌二次限流；任何无效状态统一 401。
     */
    @PostMapping("/token-in")
    @PermitAll
    @TenantIgnore
    @Operation(summary = "个人令牌入站（免登录，凭 Bearer 令牌）")
    @RateLimiter(time = 60, count = 30, keyResolver = ClientIpRateLimiterKeyResolver.class)
    public CommonResult<Map<String, Object>> receive(HttpServletRequest request) {
        return success(tokenService.authenticateAndConsume(request));
    }

    /** 重置入参：已有令牌时必填 lockVersion。 */
    public record ResetRequest(Integer lockVersion) {
    }

    /** 停用入参。 */
    public record DisableRequest(Integer lockVersion) {
    }
}
