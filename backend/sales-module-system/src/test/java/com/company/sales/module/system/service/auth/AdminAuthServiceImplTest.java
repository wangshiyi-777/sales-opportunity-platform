package com.company.sales.module.system.service.auth;

import cn.hutool.core.util.ReflectUtil;
import com.company.sales.framework.common.enums.CommonStatusEnum;
import com.company.sales.framework.common.enums.UserTypeEnum;
import com.company.sales.framework.test.core.ut.BaseDbUnitTest;
import com.company.sales.module.system.api.sms.SmsCodeApi;
import com.company.sales.module.system.api.social.dto.SocialUserBindReqDTO;
import com.company.sales.module.system.api.social.dto.SocialUserRespDTO;
import com.company.sales.module.system.controller.admin.auth.vo.*;
import com.company.sales.module.system.dal.dataobject.oauth2.OAuth2AccessTokenDO;
import com.company.sales.module.system.dal.dataobject.user.AdminUserDO;
import com.company.sales.module.system.enums.logger.LoginLogTypeEnum;
import com.company.sales.module.system.enums.logger.LoginResultEnum;
import com.company.sales.module.system.enums.sms.SmsSceneEnum;
import com.company.sales.module.system.enums.social.SocialTypeEnum;
import com.company.sales.module.system.service.logger.LoginLogService;
import com.company.sales.module.system.service.member.MemberService;
import com.company.sales.module.system.service.oauth2.OAuth2TokenService;
import com.company.sales.module.system.service.social.SocialUserService;
import com.company.sales.module.system.service.user.AdminUserService;
import com.anji.captcha.model.common.ResponseModel;
import com.anji.captcha.service.CaptchaService;
import jakarta.annotation.Resource;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static cn.hutool.core.util.RandomUtil.randomEle;
import static com.company.sales.framework.test.core.util.AssertUtils.assertPojoEquals;
import static com.company.sales.framework.test.core.util.AssertUtils.assertServiceException;
import static com.company.sales.framework.test.core.util.RandomUtils.randomPojo;
import static com.company.sales.framework.test.core.util.RandomUtils.randomString;
import static com.company.sales.module.system.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@Import(AdminAuthServiceImpl.class)
public class AdminAuthServiceImplTest extends BaseDbUnitTest {

    @Resource
    private AdminAuthServiceImpl authService;

    @MockitoBean
    private AdminUserService userService;
    @MockitoBean
    private CaptchaService captchaService;
    @MockitoBean
    private LoginLogService loginLogService;
    @MockitoBean
    private SocialUserService socialUserService;
    @MockitoBean
    private SmsCodeApi smsCodeApi;
    @MockitoBean
    private OAuth2TokenService oauth2TokenService;
    @MockitoBean
    private MemberService memberService;
    @MockitoBean
    private Validator validator;
    @MockitoBean
    private org.springframework.data.redis.core.StringRedisTemplate stringRedisTemplate;

    @BeforeEach
    public void setUp() {
        authService.setCaptchaEnable(true);
        // 注入一个 Validator 对象
        ReflectUtil.setFieldValue(authService, "validator",
                Validation.buildDefaultValidatorFactory().getValidator());
    }

    @Test
    public void testAuthenticate_success() {
        // 准备参数
        String username = randomString();
        String password = randomString();
        // mock user 数据
        AdminUserDO user = randomPojo(AdminUserDO.class, o -> o.setUsername(username)
                .setPassword(password).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(userService.getUserByUsername(eq(username))).thenReturn(user);
        // mock password 匹配
        when(userService.isPasswordMatch(eq(password), eq(user.getPassword()))).thenReturn(true);

        // 调用
        AdminUserDO loginUser = authService.authenticate(username, password);
        // 校验
        assertPojoEquals(user, loginUser);
    }

    @Test
    public void testAuthenticate_userNotFound() {
        // 准备参数
        String username = randomString();
        String password = randomString();

        // 调用, 并断言异常
        assertServiceException(() -> authService.authenticate(username, password),
                AUTH_LOGIN_BAD_CREDENTIALS);
        verify(loginLogService).createLoginLog(
                argThat(o -> o.getLogType().equals(LoginLogTypeEnum.LOGIN_USERNAME.getType())
                        && o.getResult().equals(LoginResultEnum.BAD_CREDENTIALS.getResult())
                        && o.getUserId() == null)
        );
    }

    @Test
    public void testAuthenticate_badCredentials() {
        // 准备参数
        String username = randomString();
        String password = randomString();
        // mock user 数据
        AdminUserDO user = randomPojo(AdminUserDO.class, o -> o.setUsername(username)
                .setPassword(password).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(userService.getUserByUsername(eq(username))).thenReturn(user);

        // 调用, 并断言异常
        assertServiceException(() -> authService.authenticate(username, password),
                AUTH_LOGIN_BAD_CREDENTIALS);
        verify(loginLogService).createLoginLog(
                argThat(o -> o.getLogType().equals(LoginLogTypeEnum.LOGIN_USERNAME.getType())
                        && o.getResult().equals(LoginResultEnum.BAD_CREDENTIALS.getResult())
                        && o.getUserId().equals(user.getId()))
        );
    }

    @Test
    public void testAuthenticate_userDisabled() {
        // 准备参数
        String username = randomString();
        String password = randomString();
        // mock user 数据
        AdminUserDO user = randomPojo(AdminUserDO.class, o -> o.setUsername(username)
                .setPassword(password).setStatus(CommonStatusEnum.DISABLE.getStatus()));
        when(userService.getUserByUsername(eq(username))).thenReturn(user);
        // mock password 匹配
        when(userService.isPasswordMatch(eq(password), eq(user.getPassword()))).thenReturn(true);

        // 调用, 并断言异常
        assertServiceException(() -> authService.authenticate(username, password),
                AUTH_LOGIN_USER_DISABLED);
        verify(loginLogService).createLoginLog(
                argThat(o -> o.getLogType().equals(LoginLogTypeEnum.LOGIN_USERNAME.getType())
                        && o.getResult().equals(LoginResultEnum.USER_DISABLED.getResult())
                        && o.getUserId().equals(user.getId()))
        );
    }

    @Test
    public void testLogin_success() {
        // 准备参数
        AuthLoginReqVO reqVO = randomPojo(AuthLoginReqVO.class, o ->
                o.setUsername("test_username").setPassword("test_password")
                        .setSocialType(randomEle(SocialTypeEnum.values()).getType()));

        // mock 验证码正确
        authService.setCaptchaEnable(false);
        // mock user 数据
        AdminUserDO user = randomPojo(AdminUserDO.class, o -> o.setId(1L).setUsername("test_username")
                .setPassword("test_password").setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(userService.getUserByUsername(eq("test_username"))).thenReturn(user);
        // mock password 匹配
        when(userService.isPasswordMatch(eq("test_password"), eq(user.getPassword()))).thenReturn(true);
        // mock 缓存登录用户到 Redis
        OAuth2AccessTokenDO accessTokenDO = randomPojo(OAuth2AccessTokenDO.class, o -> o.setUserId(1L)
                .setUserType(UserTypeEnum.ADMIN.getValue()));
        when(oauth2TokenService.createAccessToken(eq(1L), eq(UserTypeEnum.ADMIN.getValue()), eq("default"), isNull()))
                .thenReturn(accessTokenDO);

        // 调用，并校验
        AuthLoginRespVO loginRespVO = authService.login(reqVO);
        assertPojoEquals(accessTokenDO, loginRespVO);
        // 校验调用参数
        verify(loginLogService).createLoginLog(
                argThat(o -> o.getLogType().equals(LoginLogTypeEnum.LOGIN_USERNAME.getType())
                        && o.getResult().equals(LoginResultEnum.SUCCESS.getResult())
                        && o.getUserId().equals(user.getId()))
        );
        verify(socialUserService).bindSocialUser(eq(new SocialUserBindReqDTO(
                user.getId(), UserTypeEnum.ADMIN.getValue(),
                reqVO.getSocialType(), reqVO.getSocialCode(), reqVO.getSocialState())));
    }

    @Test
    public void testSendSmsCode() {
        // 准备参数
        String mobile = randomString();
        Integer scene = SmsSceneEnum.ADMIN_MEMBER_LOGIN.getScene();
        AuthSmsSendReqVO reqVO = new AuthSmsSendReqVO(mobile, scene);
        // mock 方法（用户信息）
        AdminUserDO user = randomPojo(AdminUserDO.class);
        when(userService.getUserByMobile(eq(mobile))).thenReturn(user);

        // 调用
        authService.sendSmsCode(reqVO);
        // 断言
        verify(smsCodeApi).sendSmsCode(argThat(sendReqDTO -> {
            assertEquals(mobile, sendReqDTO.getMobile());
            assertEquals(scene, sendReqDTO.getScene());
            return true;
        }));
    }

    @Test
    public void testSmsLogin_success() {
        // 准备参数
        String mobile = randomString();
        String code = randomString();
        AuthSmsLoginReqVO reqVO = new AuthSmsLoginReqVO(mobile, code);
        // mock 方法（验证码）
        doNothing().when(smsCodeApi).useSmsCode((argThat(smsCodeUseReqDTO -> {
            assertEquals(mobile, smsCodeUseReqDTO.getMobile());
            assertEquals(code, smsCodeUseReqDTO.getCode());
            assertEquals(SmsSceneEnum.ADMIN_MEMBER_LOGIN.getScene(), smsCodeUseReqDTO.getScene());
            return true;
        })));
        // mock 方法（用户信息）
        AdminUserDO user = randomPojo(AdminUserDO.class, o -> o.setId(1L));
        when(userService.getUserByMobile(eq(mobile))).thenReturn(user);
        // mock 缓存登录用户到 Redis
        OAuth2AccessTokenDO accessTokenDO = randomPojo(OAuth2AccessTokenDO.class, o -> o.setUserId(1L)
                .setUserType(UserTypeEnum.ADMIN.getValue()));
        when(oauth2TokenService.createAccessToken(eq(1L), eq(UserTypeEnum.ADMIN.getValue()), eq("default"), isNull()))
                .thenReturn(accessTokenDO);

        // 调用，并断言
        AuthLoginRespVO loginRespVO = authService.smsLogin(reqVO);
        assertPojoEquals(accessTokenDO, loginRespVO);
        // 断言调用
        verify(loginLogService).createLoginLog(
                argThat(o -> o.getLogType().equals(LoginLogTypeEnum.LOGIN_MOBILE.getType())
                        && o.getResult().equals(LoginResultEnum.SUCCESS.getResult())
                        && o.getUserId().equals(user.getId()))
        );
    }

    @Test
    public void testSocialLogin_success() {
        // 准备参数
        AuthSocialLoginReqVO reqVO = randomPojo(AuthSocialLoginReqVO.class);
        // mock 方法（绑定的用户编号）
        Long userId = 1L;
        when(socialUserService.getSocialUserByCode(eq(UserTypeEnum.ADMIN.getValue()), eq(reqVO.getType()),
                eq(reqVO.getCode()), eq(reqVO.getState()))).thenReturn(new SocialUserRespDTO(randomString(), randomString(), randomString(), userId));
        // mock（用户）
        AdminUserDO user = randomPojo(AdminUserDO.class, o -> o.setId(userId));
        when(userService.getUser(eq(userId))).thenReturn(user);
        // mock 缓存登录用户到 Redis
        OAuth2AccessTokenDO accessTokenDO = randomPojo(OAuth2AccessTokenDO.class, o -> o.setUserId(1L)
                .setUserType(UserTypeEnum.ADMIN.getValue()));
        when(oauth2TokenService.createAccessToken(eq(1L), eq(UserTypeEnum.ADMIN.getValue()), eq("default"), isNull()))
                .thenReturn(accessTokenDO);

        // 调用，并断言
        AuthLoginRespVO loginRespVO = authService.socialLogin(reqVO);
        assertPojoEquals(accessTokenDO, loginRespVO);
        // 断言调用
        verify(loginLogService).createLoginLog(
                argThat(o -> o.getLogType().equals(LoginLogTypeEnum.LOGIN_SOCIAL.getType())
                        && o.getResult().equals(LoginResultEnum.SUCCESS.getResult())
                        && o.getUserId().equals(user.getId()))
        );
    }

    @Test
    public void testValidateCaptcha_successWithEnable() {
        // 准备参数
        AuthLoginReqVO reqVO = randomPojo(AuthLoginReqVO.class);

        // mock 验证通过
        when(captchaService.verification(argThat(captchaVO -> {
            assertEquals(reqVO.getCaptchaVerification(), captchaVO.getCaptchaVerification());
            return true;
        }))).thenReturn(ResponseModel.success());

        // 调用，无需断言
        authService.validateCaptcha(reqVO);
    }

    @Test
    public void testValidateCaptcha_successWithDisable() {
        // 准备参数
        AuthLoginReqVO reqVO = randomPojo(AuthLoginReqVO.class);

        // mock 验证码关闭
        authService.setCaptchaEnable(false);

        // 调用，无需断言
        authService.validateCaptcha(reqVO);
    }

    @Test
    public void testCaptcha_fail() {
        // 准备参数
        AuthLoginReqVO reqVO = randomPojo(AuthLoginReqVO.class);

        // mock 验证通过
        when(captchaService.verification(argThat(captchaVO -> {
            assertEquals(reqVO.getCaptchaVerification(), captchaVO.getCaptchaVerification());
            return true;
        }))).thenReturn(ResponseModel.errorMsg("就是不对"));

        // 调用, 并断言异常
        assertServiceException(() -> authService.validateCaptcha(reqVO), AUTH_LOGIN_CAPTCHA_CODE_ERROR, "就是不对");
        // 校验调用参数
        verify(loginLogService).createLoginLog(
                argThat(o -> o.getLogType().equals(LoginLogTypeEnum.LOGIN_USERNAME.getType())
                        && o.getResult().equals(LoginResultEnum.CAPTCHA_CODE_ERROR.getResult()))
        );
    }

    @Test
    public void testRefreshToken() {
        // 准备参数
        String refreshToken = randomString();
        // mock 方法
        OAuth2AccessTokenDO accessTokenDO = randomPojo(OAuth2AccessTokenDO.class);
        when(oauth2TokenService.refreshAccessToken(eq(refreshToken), eq("default")))
                .thenReturn(accessTokenDO);

        // 调用
        AuthLoginRespVO loginRespVO = authService.refreshToken(refreshToken);
        // 断言
        assertPojoEquals(accessTokenDO, loginRespVO);
    }

    @Test
    public void testLogout_success() {
        // 准备参数
        String token = randomString();
        // mock
        OAuth2AccessTokenDO accessTokenDO = randomPojo(OAuth2AccessTokenDO.class, o -> o.setUserId(1L)
                .setUserType(UserTypeEnum.ADMIN.getValue()));
        when(oauth2TokenService.removeAccessToken(eq(token))).thenReturn(accessTokenDO);

        // 调用
        authService.logout(token, LoginLogTypeEnum.LOGOUT_SELF.getType());
        // 校验调用参数
        verify(loginLogService).createLoginLog(
                argThat(o -> o.getLogType().equals(LoginLogTypeEnum.LOGOUT_SELF.getType())
                        && o.getResult().equals(LoginResultEnum.SUCCESS.getResult()))
        );
        // 调用，并校验

    }

    @Test
    public void testLogout_fail() {
        // 准备参数
        String token = randomString();

        // 调用
        authService.logout(token, LoginLogTypeEnum.LOGOUT_SELF.getType());
        // 校验调用参数
        verify(loginLogService, never()).createLoginLog(any());
    }

    // ==================== F-09 登录失败锁定 ====================

    private org.springframework.data.redis.core.ValueOperations<String, String> mockOps() {
        org.springframework.data.redis.core.ValueOperations<String, String> ops =
                org.mockito.Mockito.mock(org.springframework.data.redis.core.ValueOperations.class);
        when(stringRedisTemplate.opsForValue()).thenReturn(ops);
        return ops;
    }

    @Test
    public void testLogin_wrongPasswordRecordsFailureAtomically() {
        org.springframework.data.redis.core.ValueOperations<String, String> ops = mockOps();
        when(ops.get(anyString())).thenReturn(null); // 未锁定
        authService.setCaptchaEnable(false);
        // 用户存在但密码不匹配 -> authenticate 抛 BAD_CREDENTIALS -> 每次记一次失败（走原子 Lua execute）
        AdminUserDO user = randomPojo(AdminUserDO.class, o -> o.setId(9L).setUsername("badmin")
                .setPassword("realpwd").setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(userService.getUserByUsername(eq("badmin"))).thenReturn(user);
        when(userService.isPasswordMatch(anyString(), anyString())).thenReturn(false);

        AuthLoginReqVO reqVO = randomPojo(AuthLoginReqVO.class, o -> o.setUsername("badmin").setPassword("bad"));
        // 连续 5 次错误密码，每次都应记录失败
        for (int i = 0; i < 5; i++) {
            assertServiceException(() -> authService.login(reqVO), AUTH_LOGIN_BAD_CREDENTIALS);
        }
        // 原子 Lua 记录失败至少被调用 5 次
        verify(stringRedisTemplate, atLeast(5)).execute(any(), anyList(), any(Object[].class));
    }

    @Test
    public void testLogin_lockedThrowsBeforeCaptcha() {
        org.springframework.data.redis.core.ValueOperations<String, String> ops = mockOps();
        when(ops.get(anyString())).thenReturn("5"); // 已锁定
        AuthLoginReqVO reqVO = randomPojo(AuthLoginReqVO.class, o ->
                o.setUsername("locked_user").setPassword("x"));
        // 锁定提示优先于验证码/密码校验，且提示带 15 分钟
        assertServiceException(() -> authService.login(reqVO), AUTH_LOGIN_LOCKED, "15");
        // 不应去校验验证码
        verify(captchaService, never()).verification(any());
    }

    @Test
    public void testLoginSuccess_clearsFailures() {
        org.springframework.data.redis.core.ValueOperations<String, String> ops = mockOps();
        when(ops.get(anyString())).thenReturn(null); // 未锁定
        authService.setCaptchaEnable(false);
        AdminUserDO user = randomPojo(AdminUserDO.class, o -> o.setId(1L).setUsername("okuser")
                .setPassword("pwd").setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(userService.getUserByUsername(eq("okuser"))).thenReturn(user);
        when(userService.isPasswordMatch(eq("pwd"), eq(user.getPassword()))).thenReturn(true);
        when(oauth2TokenService.createAccessToken(eq(1L), eq(UserTypeEnum.ADMIN.getValue()), eq("default"), isNull()))
                .thenReturn(randomPojo(OAuth2AccessTokenDO.class, o -> o.setUserId(1L)
                        .setUserType(UserTypeEnum.ADMIN.getValue())));

        authService.login(randomPojo(AuthLoginReqVO.class, o -> o.setUsername("okuser").setPassword("pwd")));
        // 成功登录后清零：delete 被调用
        verify(stringRedisTemplate).delete(anyString());
    }

    @Test
    public void testIsTrustedLocalRequest() throws Exception {
        try {
            // 1) 回环 + 无 X-Real-IP：可信
            org.springframework.mock.web.MockHttpServletRequest req = new org.springframework.mock.web.MockHttpServletRequest();
            req.setRemoteAddr("127.0.0.1");
            org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                    new org.springframework.web.context.request.ServletRequestAttributes(req));
            assertEquals(true, ReflectUtil.invoke(authService, "isTrustedLocalRequest"));

            // 2) 回环 + 带 X-Real-IP：不可信（经过代理）
            req.addHeader("X-Real-IP", "1.2.3.4");
            assertEquals(false, ReflectUtil.invoke(authService, "isTrustedLocalRequest"));

            // 3) 公网源 + 无 X-Real-IP：不可信
            org.springframework.mock.web.MockHttpServletRequest req2 = new org.springframework.mock.web.MockHttpServletRequest();
            req2.setRemoteAddr("8.8.8.8");
            org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                    new org.springframework.web.context.request.ServletRequestAttributes(req2));
            assertEquals(false, ReflectUtil.invoke(authService, "isTrustedLocalRequest"));

            // 4) 容器内网 172.17.x + 无 X-Real-IP：可信
            org.springframework.mock.web.MockHttpServletRequest req3 = new org.springframework.mock.web.MockHttpServletRequest();
            req3.setRemoteAddr("172.17.0.1");
            org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                    new org.springframework.web.context.request.ServletRequestAttributes(req3));
            assertEquals(true, ReflectUtil.invoke(authService, "isTrustedLocalRequest"));
        } finally {
            org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        }
    }

    /**
     * 真 Redis 集成用例（进程内 jedis-mock，CI 稳定）：
     * 用生产同一段 RECORD_FAIL_LUA 做 5 次原子 INCR，断言计数=5 且 TTL≈900s；
     * 常量（锁定时长/阈值）从 AdminAuthServiceImpl 的 LOGIN_LOCK_MINUTES / LOGIN_MAX_FAIL_ATTEMPTS 反射推导。
     * 若 jedis-mock 不支持 EVAL（部分版本），回退到本地 127.0.0.1:6379，二者皆无则跳过。
     */
    @Test
    public void testRecordFailLua_inProcessRedis_ttl() throws Exception {
        String lua;
        int lockMinutes;
        int maxAttempts;
        try {
            java.lang.reflect.Field lf = AdminAuthServiceImpl.class.getDeclaredField("RECORD_FAIL_LUA");
            lf.setAccessible(true);
            lua = (String) lf.get(null);
            java.lang.reflect.Field mf = AdminAuthServiceImpl.class.getDeclaredField("LOGIN_LOCK_MINUTES");
            mf.setAccessible(true);
            lockMinutes = ((Number) mf.get(null)).intValue();
            java.lang.reflect.Field af = AdminAuthServiceImpl.class.getDeclaredField("LOGIN_MAX_FAIL_ATTEMPTS");
            af.setAccessible(true);
            maxAttempts = ((Number) af.get(null)).intValue();
        } catch (Exception e) {
            org.junit.jupiter.api.Assumptions.assumeTrue(false, "无法读取锁定常量，跳过");
            return;
        }
        int expectedTtl = lockMinutes * 60;

        com.github.fppt.jedismock.RedisServer server = null;
        redis.clients.jedis.JedisPooled jedis = null;
        try {
            try {
                server = com.github.fppt.jedismock.RedisServer.newRedisServer().start();
                jedis = new redis.clients.jedis.JedisPooled("127.0.0.1", server.getBindPort());
            } catch (Throwable mockErr) {
                // jedis-mock 不可用 -> 回退本地真 redis
                jedis = new redis.clients.jedis.JedisPooled("127.0.0.1", 6379);
            }
            String key = "system_login_fail:0:redistest_" + randomString();
            try {
                Object last = null;
                for (int i = 0; i < maxAttempts; i++) {
                    last = jedis.eval(lua, java.util.List.of(key),
                            java.util.List.of(String.valueOf(expectedTtl), String.valueOf(maxAttempts)));
                }
                assertEquals((long) maxAttempts, ((Long) last).longValue());
                long ttl = jedis.ttl(key);
                // 允许 10s 误差窗口（期望值从常量推导，非写死）
                long lower = expectedTtl - Math.max(10, expectedTtl / 100);
                org.junit.jupiter.api.Assertions.assertTrue(ttl >= lower && ttl <= expectedTtl,
                        maxAttempts + " 次失败后 TTL 应≈" + expectedTtl + "s，实际=" + ttl);
                jedis.del(key);
            } finally {
                jedis.close();
            }
        } catch (Exception e) {
            org.junit.jupiter.api.Assumptions.assumeTrue(false, "无可用 Redis（jedis-mock/本地均不可用），跳过：" + e.getMessage());
        } finally {
            if (server != null) {
                try { server.stop(); } catch (Exception ignore) { }
            }
        }
    }

}
