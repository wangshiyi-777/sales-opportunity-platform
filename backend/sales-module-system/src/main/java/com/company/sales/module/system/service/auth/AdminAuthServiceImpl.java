package com.company.sales.module.system.service.auth;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.enums.CommonStatusEnum;
import com.company.sales.framework.common.enums.UserTypeEnum;
import com.company.sales.framework.common.util.monitor.TracerUtils;
import com.company.sales.framework.common.util.object.BeanUtils;
import com.company.sales.framework.common.util.servlet.ServletUtils;
import com.company.sales.framework.common.util.validation.ValidationUtils;
import com.company.sales.framework.datapermission.core.annotation.DataPermission;
import com.company.sales.module.system.api.logger.dto.LoginLogCreateReqDTO;
import com.company.sales.module.system.api.sms.SmsCodeApi;
import com.company.sales.module.system.api.sms.dto.code.SmsCodeUseReqDTO;
import com.company.sales.module.system.api.social.dto.SocialUserBindReqDTO;
import com.company.sales.module.system.api.social.dto.SocialUserRespDTO;
import com.company.sales.module.system.controller.admin.auth.vo.*;
import com.company.sales.module.system.convert.auth.AuthConvert;
import com.company.sales.module.system.dal.dataobject.oauth2.OAuth2AccessTokenDO;
import com.company.sales.module.system.dal.dataobject.user.AdminUserDO;
import com.company.sales.module.system.enums.logger.LoginLogTypeEnum;
import com.company.sales.module.system.enums.logger.LoginResultEnum;
import com.company.sales.module.system.enums.oauth2.OAuth2ClientConstants;
import com.company.sales.module.system.enums.sms.SmsSceneEnum;
import com.company.sales.module.system.service.logger.LoginLogService;
import com.company.sales.module.system.service.member.MemberService;
import com.company.sales.module.system.service.oauth2.OAuth2TokenService;
import com.company.sales.module.system.service.social.SocialUserService;
import com.company.sales.module.system.service.user.AdminUserService;
import com.anji.captcha.model.common.ResponseModel;
import com.anji.captcha.model.vo.CaptchaVO;
import com.anji.captcha.service.CaptchaService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import jakarta.validation.Validator;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.servlet.ServletUtils.getClientIP;
import static com.company.sales.module.system.enums.ErrorCodeConstants.*;

/**
 * Auth Service 实现类
 *
 * @author 渠道商机管理平台
 */
@Service
@Slf4j
public class AdminAuthServiceImpl implements AdminAuthService {

    @Resource
    private AdminUserService userService;
    @Resource
    private LoginLogService loginLogService;
    @Resource
    private OAuth2TokenService oauth2TokenService;
    @Resource
    private SocialUserService socialUserService;
    @Resource
    private MemberService memberService;
    @Resource
    private Validator validator;
    @Resource
    private CaptchaService captchaService;
    @Resource
    private SmsCodeApi smsCodeApi;
    @Resource
    private org.springframework.data.redis.core.StringRedisTemplate stringRedisTemplate;

    /**
     * 验证码的开关，默认为 true
     */
    /**
     * 只允许服务器本机内部通道登录的账号（例如探针专用的全权限账号 probebot）。
     * 公网经 nginx 来的登录请求，即使密码正确也一律按「账号或密码错误」处理，并计入失败锁定。
     */
    @Value("${sales.security.local-only-usernames:probebot}")
    private String localOnlyUsernames;

    @Value("${sales.captcha.enable:true}")
    @Setter // 为了单测：开启或者关闭验证码
    private Boolean captchaEnable;

    // ========== 登录失败锁定（F-09） ==========

    /** 同一用户名连续失败达到该次数即锁定 */
    private static final int LOGIN_MAX_FAIL_ATTEMPTS = 5;
    /** 失败计数 / 锁定窗口（分钟） */
    private static final long LOGIN_LOCK_MINUTES = 15;
    private static final String LOGIN_FAIL_KEY_PREFIX = "system_login_fail:";

    /** 登录失败计数 key：租户 + 用户名（不按 IP，规避 XFF 伪造） */
    private String loginFailKey(Long tenantId, String username) {
        return LOGIN_FAIL_KEY_PREFIX + (tenantId == null ? 0 : tenantId) + ":"
                + (username == null ? "" : username.trim().toLowerCase());
    }

    /** 登录前检查是否处于锁定期，命中直接抛中文锁定提示 */
    private void ensureLoginNotLocked(String username) {
        org.springframework.data.redis.core.ValueOperations<String, String> ops = opsValue();
        if (ops == null) {
            return; // 单测未注入 Redis 时降级放行（生产环境必有 Redis）
        }
        String value = ops.get(loginFailKey(currentTenantId(), username));
        if (value != null && Integer.parseInt(value) >= LOGIN_MAX_FAIL_ATTEMPTS) {
            throw exception(AUTH_LOGIN_LOCKED, String.valueOf(LOGIN_LOCK_MINUTES));
        }
    }

    /** 记录一次失败；达到阈值时把计数刷新为完整 15 分钟作为锁定期 */
    /**
     * 原子记录一次失败：INCR 与 EXPIRE 用 Lua 脚本一次执行，避免「INCR 成功但 EXPIRE 前进程崩溃」
     * 导致计数永不过期（账号被永久锁死）。
     *
     * <p>语义：
     * <ul>
     *   <li>首次失败（INCR 返回 1）：设置 TTL = 15 分钟；</li>
     *   <li>失败达到阈值（>= 5）：把 TTL 重置为完整 15 分钟作为锁定期，避免卡在过期边界；</li>
     *   <li>其余情况保持原 TTL。</li>
     * </ul>
     */
    // 补充：TTL < 0（key 存在但没有过期时间）也补设过期，防止历史遗留的无 TTL key 永久计数把账号永久锁死。
    private static final String RECORD_FAIL_LUA =
            "local c = redis.call('INCR', KEYS[1]) "
          + "local ttl = tonumber(ARGV[1]) "
          + "local limit = tonumber(ARGV[2]) "
          + "if c == 1 or c >= limit or redis.call('TTL', KEYS[1]) < 0 then redis.call('EXPIRE', KEYS[1], ttl) end "
          + "return c";

    private void recordLoginFailure(String username) {
        if (stringRedisTemplate == null) {
            return;
        }
        String key = loginFailKey(currentTenantId(), username);
        try {
            stringRedisTemplate.execute(
                    new org.springframework.data.redis.core.script.DefaultRedisScript<>(
                            RECORD_FAIL_LUA, Long.class),
                    java.util.Collections.singletonList(key),
                    String.valueOf(LOGIN_LOCK_MINUTES * 60),
                    String.valueOf(LOGIN_MAX_FAIL_ATTEMPTS));
        } catch (Exception e) {
            log.warn("[recordLoginFailure][key({}) 记录失败次数异常]", key, e);
        }
    }

    /** 登录成功清零 */
    private void clearLoginFailures(String username) {
        if (stringRedisTemplate == null) {
            return;
        }
        stringRedisTemplate.delete(loginFailKey(currentTenantId(), username));
    }

    /** 安全获取 ValueOperations：redisTemplate 或其 opsForValue 为空时返回 null（单测降级） */
    private org.springframework.data.redis.core.ValueOperations<String, String> opsValue() {
        if (stringRedisTemplate == null) {
            return null;
        }
        try {
            return stringRedisTemplate.opsForValue();
        } catch (Exception e) {
            return null;
        }
    }

    private Long currentTenantId() {
        try {
            return com.company.sales.framework.tenant.core.context.TenantContextHolder.getTenantId();
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public AdminUserDO authenticate(String username, String password) {
        final LoginLogTypeEnum logTypeEnum = LoginLogTypeEnum.LOGIN_USERNAME;
        // 校验账号是否存在
        AdminUserDO user = userService.getUserByUsername(username);
        if (user == null) {
            createLoginLog(null, username, logTypeEnum, LoginResultEnum.BAD_CREDENTIALS);
            throw exception(AUTH_LOGIN_BAD_CREDENTIALS);
        }
        if (!userService.isPasswordMatch(password, user.getPassword())) {
            createLoginLog(user.getId(), username, logTypeEnum, LoginResultEnum.BAD_CREDENTIALS);
            throw exception(AUTH_LOGIN_BAD_CREDENTIALS);
        }
        // 校验是否禁用
        if (CommonStatusEnum.isDisable(user.getStatus())) {
            createLoginLog(user.getId(), username, logTypeEnum, LoginResultEnum.USER_DISABLED);
            throw exception(AUTH_LOGIN_USER_DISABLED);
        }
        return user;
    }

    @Override
    @DataPermission(enable = false)
    public AuthLoginRespVO login(AuthLoginReqVO reqVO) {
        // 0. 登录失败锁定检查（F-09）：同一用户名连续失败 5 次锁 15 分钟
        ensureLoginNotLocked(reqVO.getUsername());

        // 校验验证码
        validateCaptcha(reqVO);

        // 使用账号密码，进行登录；密码错误累计失败次数，达阈值即锁定
        AdminUserDO user;
        try {
            if (isLocalOnlyUsername(reqVO.getUsername()) && !isTrustedLocalRequest()) {
                throw exception(AUTH_LOGIN_BAD_CREDENTIALS);
            }
            user = authenticate(reqVO.getUsername(), reqVO.getPassword());
        } catch (com.company.sales.framework.common.exception.ServiceException ex) {
            if (Objects.equals(ex.getCode(), AUTH_LOGIN_BAD_CREDENTIALS.getCode())) {
                recordLoginFailure(reqVO.getUsername());
            }
            throw ex;
        }

        // 如果 socialType 非空，说明需要绑定社交用户
        if (reqVO.getSocialType() != null) {
            socialUserService.bindSocialUser(new SocialUserBindReqDTO(user.getId(), getUserType().getValue(),
                    reqVO.getSocialType(), reqVO.getSocialCode(), reqVO.getSocialState()));
        }
        // 登录成功：清零失败计数
        clearLoginFailures(reqVO.getUsername());
        // 创建 Token 令牌，记录登录日志
        return createTokenAfterLoginSuccess(user.getId(), reqVO.getUsername(), LoginLogTypeEnum.LOGIN_USERNAME);
    }

    @Override
    public void sendSmsCode(AuthSmsSendReqVO reqVO) {
        // 如果是重置密码场景，需要校验图形验证码是否正确
        if (Objects.equals(SmsSceneEnum.ADMIN_MEMBER_RESET_PASSWORD.getScene(), reqVO.getScene())) {
            ResponseModel response = doValidateCaptcha(reqVO);
            if (!response.isSuccess()) {
                throw exception(AUTH_REGISTER_CAPTCHA_CODE_ERROR, response.getRepMsg());
            }
        }

        // 登录场景，验证是否存在
        // 安全（F-09）：手机号不存在时不再抛 AUTH_MOBILE_NOT_EXISTS（否则返回码的差异可被用来批量枚举
        // 系统内注册过哪些手机号）。与「存在但发送受限」一样返回成功语义，只是不发短信。
        if (userService.getUserByMobile(reqVO.getMobile()) == null) {
            log.info("[sendSmsCode][手机号({}) 不存在，按成功语义静默跳过发送]", maskMobile(reqVO.getMobile()));
            return;
        }
        // 发送验证码；发送频控/上限等异常按同一「成功」语义吞掉，避免返回差异被枚举（真正发送时才抛）
        try {
            smsCodeApi.sendSmsCode(AuthConvert.INSTANCE.convert(reqVO).setCreateIp(getClientIP()));
        } catch (com.company.sales.framework.common.exception.ServiceException ex) {
            log.info("[sendSmsCode][手机号({}) 发送受限 code({})，按成功语义返回]", maskMobile(reqVO.getMobile()), ex.getCode());
        }
    }

    private static String maskMobile(String mobile) {
        if (mobile == null || mobile.length() < 7) {
            return "***";
        }
        return mobile.substring(0, 3) + "****" + mobile.substring(mobile.length() - 4);
    }

    @Override
    public AuthLoginRespVO smsLogin(AuthSmsLoginReqVO reqVO) {
        // 校验验证码
        smsCodeApi.useSmsCode(AuthConvert.INSTANCE.convert(reqVO, SmsSceneEnum.ADMIN_MEMBER_LOGIN.getScene(), getClientIP()));

        // 获得用户信息
        AdminUserDO user = userService.getUserByMobile(reqVO.getMobile());
        if (user == null) {
            throw exception(USER_NOT_EXISTS);
        }

        // 创建 Token 令牌，记录登录日志
        return createTokenAfterLoginSuccess(user.getId(), reqVO.getMobile(), LoginLogTypeEnum.LOGIN_MOBILE);
    }

    private void createLoginLog(Long userId, String username,
                                LoginLogTypeEnum logTypeEnum, LoginResultEnum loginResult) {
        // 插入登录日志
        LoginLogCreateReqDTO reqDTO = new LoginLogCreateReqDTO();
        reqDTO.setLogType(logTypeEnum.getType());
        reqDTO.setTraceId(TracerUtils.getTraceId());
        reqDTO.setUserId(userId);
        reqDTO.setUserType(getUserType().getValue());
        reqDTO.setUsername(username);
        reqDTO.setUserAgent(ServletUtils.getUserAgent());
        reqDTO.setUserIp(ServletUtils.getClientIP());
        reqDTO.setResult(loginResult.getResult());
        loginLogService.createLoginLog(reqDTO);
        // 更新最后登录时间
        if (userId != null && Objects.equals(LoginResultEnum.SUCCESS.getResult(), loginResult.getResult())) {
            userService.updateUserLogin(userId, ServletUtils.getClientIP());
        }
    }

    @Override
    public AuthLoginRespVO socialLogin(AuthSocialLoginReqVO reqVO) {
        // 使用 code 授权码，进行登录。然后，获得到绑定的用户编号
        SocialUserRespDTO socialUser = socialUserService.getSocialUserByCode(UserTypeEnum.ADMIN.getValue(), reqVO.getType(),
                reqVO.getCode(), reqVO.getState());
        if (socialUser == null || socialUser.getUserId() == null) {
            throw exception(AUTH_THIRD_LOGIN_NOT_BIND);
        }

        // 获得用户
        AdminUserDO user = userService.getUser(socialUser.getUserId());
        if (user == null) {
            throw exception(USER_NOT_EXISTS);
        }

        // 创建 Token 令牌，记录登录日志
        return createTokenAfterLoginSuccess(user.getId(), user.getUsername(), LoginLogTypeEnum.LOGIN_SOCIAL);
    }

    @VisibleForTesting
    void validateCaptcha(AuthLoginReqVO reqVO) {
        ResponseModel response = doValidateCaptcha(reqVO);
        // 校验验证码
        if (!response.isSuccess()) {
            // 创建登录失败日志（验证码不正确)
            createLoginLog(null, reqVO.getUsername(), LoginLogTypeEnum.LOGIN_USERNAME, LoginResultEnum.CAPTCHA_CODE_ERROR);
            throw exception(AUTH_LOGIN_CAPTCHA_CODE_ERROR, response.getRepMsg());
        }
    }

    private ResponseModel doValidateCaptcha(CaptchaVerificationReqVO reqVO) {
        // 如果验证码关闭，则不进行校验
        if (!captchaEnable) {
            return ResponseModel.success();
        }
        // 安全（F-09）：仅当「请求来自本机回环/容器内网 且 不带 X-Real-IP（说明未经公网 nginx）」时，
        // 才允许免验证码——这是给部署机本机健康检查 / 探针用的内部通道。
        // 经 nginx 反代进来的公网请求，nginx 必定注入 X-Real-IP: $remote_addr，且源地址不是回环，
        // 因此该旁路不可能被公网请求利用（详见施工报告安全论证）。
        if (isTrustedLocalRequest()) {
            return ResponseModel.success();
        }
        ValidationUtils.validate(validator, reqVO, CaptchaVerificationReqVO.CodeEnableGroup.class);
        CaptchaVO captchaVO = new CaptchaVO();
        captchaVO.setCaptchaVerification(reqVO.getCaptchaVerification());
        return captchaService.verification(captchaVO);
    }

    /**
     * 是否为「可信内部直连」请求：TCP 对端是本机回环/内网，且请求头没有经过 nginx 注入的 X-Real-IP。
     *
     * <p>nginx 配置（deploy/tencent/nginx-site-sj.letoak.top.conf）对每个反代 location 都设置
     * {@code proxy_set_header X-Real-IP $remote_addr;}，公网请求经 nginx 进来必然带 X-Real-IP，
     * 且其 TCP 对端是宿主转发地址或容器网关而非 127.0.0.1；而部署脚本/探针经 SSH 在服务器本机
     * {@code curl 127.0.0.1:48080} 直连后端时既是对端 127.0.0.1，又不带 X-Real-IP。
     * 二者取交集才放行，公网伪造任意 X-Real-IP 也没用——只要带了该头就不认为可信。
     */
    private boolean isLocalOnlyUsername(String username) {
        if (StrUtil.isBlank(username) || StrUtil.isBlank(localOnlyUsernames)) {
            return false;
        }
        for (String name : localOnlyUsernames.split(",")) {
            if (name.trim().equalsIgnoreCase(username.trim())) {
                return true;
            }
        }
        return false;
    }

    private boolean isTrustedLocalRequest() {
        try {
            jakarta.servlet.http.HttpServletRequest request = ServletUtils.getRequest();
            if (request == null) {
                return false;
            }
            // 只要请求头里有 X-Real-IP（无论值是什么），说明经过了反向代理，不予信任
            if (StrUtil.isNotBlank(request.getHeader("X-Real-IP"))) {
                return false;
            }
            String remote = request.getRemoteAddr();
            return isLoopbackOrPrivate(remote);
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isLoopbackOrPrivate(String ip) {
        if (StrUtil.isBlank(ip)) {
            return false;
        }
        try {
            java.net.InetAddress addr = java.net.InetAddress.getByName(ip);
            return addr.isLoopbackAddress() || addr.isSiteLocalAddress() || addr.isLinkLocalAddress();
        } catch (Exception e) {
            // 解析失败一律不信任
            return false;
        }
    }

    private AuthLoginRespVO createTokenAfterLoginSuccess(Long userId, String username, LoginLogTypeEnum logType) {
        // 插入登陆日志
        createLoginLog(userId, username, logType, LoginResultEnum.SUCCESS);
        // 创建访问令牌
        OAuth2AccessTokenDO accessTokenDO = oauth2TokenService.createAccessToken(userId, getUserType().getValue(),
                OAuth2ClientConstants.CLIENT_ID_DEFAULT, null);
        // 构建返回结果
        return BeanUtils.toBean(accessTokenDO, AuthLoginRespVO.class);
    }

    @Override
    public AuthLoginRespVO refreshToken(String refreshToken) {
        OAuth2AccessTokenDO accessTokenDO = oauth2TokenService.refreshAccessToken(refreshToken, OAuth2ClientConstants.CLIENT_ID_DEFAULT);
        return BeanUtils.toBean(accessTokenDO, AuthLoginRespVO.class);
    }

    @Override
    public void logout(String token, Integer logType) {
        // 删除访问令牌
        OAuth2AccessTokenDO accessTokenDO = oauth2TokenService.removeAccessToken(token);
        if (accessTokenDO == null) {
            return;
        }
        // 删除成功，则记录登出日志
        createLogoutLog(accessTokenDO.getUserId(), accessTokenDO.getUserType(), logType);
    }

    private void createLogoutLog(Long userId, Integer userType, Integer logType) {
        LoginLogCreateReqDTO reqDTO = new LoginLogCreateReqDTO();
        reqDTO.setLogType(logType);
        reqDTO.setTraceId(TracerUtils.getTraceId());
        reqDTO.setUserId(userId);
        reqDTO.setUserType(userType);
        if (ObjectUtil.equal(getUserType().getValue(), userType)) {
            reqDTO.setUsername(getUsername(userId));
        } else {
            reqDTO.setUsername(memberService.getMemberUserMobile(userId));
        }
        reqDTO.setUserAgent(ServletUtils.getUserAgent());
        reqDTO.setUserIp(ServletUtils.getClientIP());
        reqDTO.setResult(LoginResultEnum.SUCCESS.getResult());
        loginLogService.createLoginLog(reqDTO);
    }

    private String getUsername(Long userId) {
        if (userId == null) {
            return null;
        }
        AdminUserDO user = userService.getUser(userId);
        return user != null ? user.getUsername() : null;
    }

    private UserTypeEnum getUserType() {
        return UserTypeEnum.ADMIN;
    }

    @Override
    public AuthLoginRespVO register(AuthRegisterReqVO registerReqVO) {
        // 1. 校验验证码
        validateCaptcha(registerReqVO);

        // 2. 校验用户名是否已存在
        Long userId = userService.registerUser(registerReqVO);

        // 3. 创建 Token 令牌，记录登录日志
        return createTokenAfterLoginSuccess(userId, registerReqVO.getUsername(), LoginLogTypeEnum.LOGIN_USERNAME);
    }

    @VisibleForTesting
    void validateCaptcha(AuthRegisterReqVO reqVO) {
        ResponseModel response = doValidateCaptcha(reqVO);
        // 验证不通过
        if (!response.isSuccess()) {
            throw exception(AUTH_REGISTER_CAPTCHA_CODE_ERROR, response.getRepMsg());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(AuthResetPasswordReqVO reqVO) {
        // 安全（F-09）：先校验并消费短信验证码，再查用户。
        // 手机号是否存在都不影响「验证码错误」这一共同返回，避免通过差异响应枚举注册手机号。
        smsCodeApi.useSmsCode(new SmsCodeUseReqDTO()
                .setCode(reqVO.getCode())
                .setMobile(reqVO.getMobile())
                .setScene(SmsSceneEnum.ADMIN_MEMBER_RESET_PASSWORD.getScene())
                .setUsedIp(getClientIP())
        );

        AdminUserDO userByMobile = userService.getUserByMobile(reqVO.getMobile());
        if (userByMobile == null) {
            // 验证码已通过但用户不存在属于极小概率（码是发给该号的），统一按验证码错误返回，不暴露 USER_MOBILE_NOT_EXISTS
            throw exception(SMS_CODE_NOT_FOUND);
        }

        userService.updateUserPassword(userByMobile.getId(), reqVO.getPassword());
    }
}
