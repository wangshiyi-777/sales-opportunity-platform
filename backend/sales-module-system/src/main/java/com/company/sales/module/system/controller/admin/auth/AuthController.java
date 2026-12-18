package com.company.sales.module.system.controller.admin.auth;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.enums.CommonStatusEnum;
import com.company.sales.framework.common.enums.UserTypeEnum;
import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.datapermission.core.annotation.DataPermission;
import com.company.sales.framework.ratelimiter.core.annotation.RateLimiter;
import com.company.sales.framework.ratelimiter.core.keyresolver.impl.ClientIpRateLimiterKeyResolver;
import com.company.sales.framework.security.config.SecurityProperties;
import com.company.sales.framework.security.core.util.SecurityFrameworkUtils;
import com.company.sales.module.system.controller.admin.auth.vo.*;
import com.company.sales.module.system.convert.auth.AuthConvert;
import com.company.sales.module.system.dal.dataobject.permission.MenuDO;
import com.company.sales.module.system.dal.dataobject.permission.RoleDO;
import com.company.sales.module.system.dal.dataobject.user.AdminUserDO;
import com.company.sales.module.system.enums.logger.LoginLogTypeEnum;
import com.company.sales.module.system.service.auth.AdminAuthService;
import com.company.sales.module.system.service.permission.MenuService;
import com.company.sales.module.system.service.permission.PermissionService;
import com.company.sales.module.system.service.permission.RoleService;
import com.company.sales.module.system.service.social.SocialClientService;
import com.company.sales.module.system.service.user.AdminUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.List;
import java.util.Set;

import static com.company.sales.framework.common.pojo.CommonResult.success;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertSet;
import static com.company.sales.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 认证")
@RestController
@RequestMapping("/system/auth")
@Validated
@Slf4j
public class AuthController {

    @Resource
    private AdminAuthService authService;
    @Resource
    private AdminUserService userService;
    @Resource
    private RoleService roleService;
    @Resource
    private MenuService menuService;
    @Resource
    private PermissionService permissionService;
    @Resource
    private SocialClientService socialClientService;

    @Resource
    private SecurityProperties securityProperties;

    @PostMapping("/login")
    @PermitAll
    @Operation(summary = "使用账号密码登录")
    public CommonResult<AuthLoginRespVO> login(@RequestBody @Valid AuthLoginReqVO reqVO) {
        return success(authService.login(reqVO));
    }

    @PostMapping("/logout")
    @PermitAll
    @Operation(summary = "登出系统")
    public CommonResult<Boolean> logout(HttpServletRequest request) {
        String token = SecurityFrameworkUtils.obtainAuthorization(request,
                securityProperties.getTokenHeader(), securityProperties.getTokenParameter());
        if (StrUtil.isNotBlank(token)) {
            authService.logout(token, LoginLogTypeEnum.LOGOUT_SELF.getType());
        }
        return success(true);
    }

    @PostMapping("/refresh-token")
    @PermitAll
    @Operation(summary = "刷新令牌")
    @Parameter(name = "refreshToken", description = "刷新令牌", required = true)
    public CommonResult<AuthLoginRespVO> refreshToken(
            // H5-6：优先从请求体取刷新令牌（避免出现在 URL 与访问日志）；兼容旧客户端仍从查询参数取
            @RequestBody(required = false) com.company.sales.module.system.controller.admin.auth.vo.AuthRefreshTokenReqVO body,
            @RequestParam(value = "refreshToken", required = false) String refreshToken) {
        String token = body != null && org.springframework.util.StringUtils.hasText(body.getRefreshToken())
                ? body.getRefreshToken() : refreshToken;
        if (!org.springframework.util.StringUtils.hasText(token)) {
            return CommonResult.error(400, "刷新令牌不能为空");
        }
        return success(authService.refreshToken(token));
    }

    @GetMapping("/get-permission-info")
    @Operation(summary = "获取登录用户的权限信息")
    @DataPermission(enable = false) // 忽略数据权限，避免因为过滤，导致无法查询用户。类似：https://t.zsxq.com/LHnrp
    public CommonResult<AuthPermissionInfoRespVO> getPermissionInfo() {
        // 1.1 获得用户信息
        AdminUserDO user = userService.getUser(getLoginUserId());
        if (user == null) {
            return success(null);
        }

        // 1.2 获得角色列表
        Set<Long> roleIds = permissionService.getUserRoleIdListByUserId(getLoginUserId());
        if (CollUtil.isEmpty(roleIds)) {
            return success(AuthConvert.INSTANCE.convert(user, Collections.emptyList(), Collections.emptyList()));
        }
        List<RoleDO> roles = roleService.getRoleList(roleIds);
        roles.removeIf(role -> !CommonStatusEnum.ENABLE.getStatus().equals(role.getStatus())); // 移除禁用的角色

        // 1.3 获得菜单列表
        Set<Long> menuIds = permissionService.getRoleMenuListByRoleId(convertSet(roles, RoleDO::getId));
        List<MenuDO> menuList = menuService.getMenuList(menuIds);
        menuList = menuService.filterDisableMenus(menuList);
        menuList = menuService.withNavigationAncestors(menuList);

        // 2. 拼接结果返回
        return success(AuthConvert.INSTANCE.convert(user, roles, menuList));
    }

    @PostMapping("/register")
    @PermitAll
    @Operation(summary = "注册用户")
    public CommonResult<AuthLoginRespVO> register(@RequestBody @Valid AuthRegisterReqVO registerReqVO) {
        return success(authService.register(registerReqVO));
    }

    // ========== 短信登录相关 ==========

    @PostMapping("/sms-login")
    @PermitAll
    @Operation(summary = "使用短信验证码登录")
    // 四期安全修复：免登录接口必须限流。按「来源 IP」1 分钟最多 6 次，
    // 配合 SmsCodeServiceImpl 里的「错 5 次作废」，6 位码不再可被暴力猜。
    // 安全（F-09）：不再把手机号拼进限流 key——否则换一个手机号就等于清零计数，可对同一号轮换绕过。
    @RateLimiter(time = 60, count = 6, keyResolver = ClientIpRateLimiterKeyResolver.class)
    public CommonResult<AuthLoginRespVO> smsLogin(@RequestBody @Valid AuthSmsLoginReqVO reqVO) {
        return success(authService.smsLogin(reqVO));
    }

    @PostMapping("/send-sms-code")
    @PermitAll
    @Operation(summary = "发送手机验证码")
    // 四期：按来源 IP 限流，每分钟最多 10 次，防止拿这个接口批量探测手机号是否注册
    // 安全（F-09）：按纯 IP 限流，不拼手机号，换号无法重置计数
    @RateLimiter(time = 60, count = 10, keyResolver = ClientIpRateLimiterKeyResolver.class)
    public CommonResult<Boolean> sendLoginSmsCode(@RequestBody @Valid AuthSmsSendReqVO reqVO) {
        authService.sendSmsCode(reqVO);
        return success(true);
    }

    @PostMapping("/reset-password")
    @PermitAll
    @Operation(summary = "重置密码")
    // 四期：按来源 IP 限流，与短信登录同口径（安全 F-09：不拼手机号，避免换号重置）
    @RateLimiter(time = 60, count = 6, keyResolver = ClientIpRateLimiterKeyResolver.class)
    public CommonResult<Boolean> resetPassword(@RequestBody @Valid AuthResetPasswordReqVO reqVO) {
        authService.resetPassword(reqVO);
        return success(true);
    }

    // ========== 社交登录相关 ==========

    @GetMapping("/social-auth-redirect")
    @PermitAll
    @Operation(summary = "社交授权的跳转")
    @Parameters({
            @Parameter(name = "type", description = "社交类型", required = true),
            @Parameter(name = "redirectUri", description = "回调路径")
    })
    public CommonResult<String> socialLogin(@RequestParam("type") Integer type,
                                            @RequestParam("redirectUri") String redirectUri) {
        return success(socialClientService.getAuthorizeUrl(
                type, UserTypeEnum.ADMIN.getValue(), redirectUri));
    }

    @PostMapping("/social-login")
    @PermitAll
    @Operation(summary = "社交快捷登录，使用 code 授权码", description = "适合未登录的用户，但是社交账号已绑定用户")
    public CommonResult<AuthLoginRespVO> socialQuickLogin(@RequestBody @Valid AuthSocialLoginReqVO reqVO) {
        return success(authService.socialLogin(reqVO));
    }

}
