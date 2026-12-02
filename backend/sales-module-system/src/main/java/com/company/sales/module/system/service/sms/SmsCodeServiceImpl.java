package com.company.sales.module.system.service.sms;

import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.lang.Assert;
import cn.hutool.core.map.MapUtil;
import com.company.sales.module.system.api.sms.dto.code.SmsCodeSendReqDTO;
import com.company.sales.module.system.api.sms.dto.code.SmsCodeUseReqDTO;
import com.company.sales.module.system.api.sms.dto.code.SmsCodeValidateReqDTO;
import com.company.sales.module.system.dal.dataobject.sms.SmsCodeDO;
import com.company.sales.module.system.dal.mysql.sms.SmsCodeMapper;
import com.company.sales.module.system.enums.sms.SmsSceneEnum;
import com.company.sales.module.system.framework.sms.config.SmsCodeProperties;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import jakarta.annotation.Resource;
import java.time.LocalDateTime;

import static cn.hutool.core.util.RandomUtil.randomInt;
import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.date.DateUtils.isToday;
import static com.company.sales.module.system.enums.ErrorCodeConstants.*;

/**
 * 短信验证码 Service 实现类
 *
 * @author 渠道商机管理平台
 */
@Service
@Validated
public class SmsCodeServiceImpl implements SmsCodeService {

    @Resource
    private SmsCodeProperties smsCodeProperties;

    @Resource
    private SmsCodeMapper smsCodeMapper;

    @Resource
    private SmsSendService smsSendService;

    /** 四期：同一个手机号 + 场景，验证码最多可试错几次 */
    private static final int MAX_VERIFY_ATTEMPTS = 5;

    @Resource
    private org.springframework.data.redis.core.StringRedisTemplate stringRedisTemplate;

    @Override
    public void sendSmsCode(SmsCodeSendReqDTO reqDTO) {
        SmsSceneEnum sceneEnum = SmsSceneEnum.getCodeByScene(reqDTO.getScene());
        Assert.notNull(sceneEnum, "验证码场景({}) 查找不到配置", reqDTO.getScene());
        // 创建验证码
        String code = createSmsCode(reqDTO.getMobile(), reqDTO.getScene(), reqDTO.getCreateIp());
        // 四期：发了新码就清掉旧码的失败计数，否则上一个码被猜爆后，新码也会被挡住
        stringRedisTemplate.delete(attemptsKey(reqDTO.getMobile(), reqDTO.getScene()));
        // 发送验证码
        smsSendService.sendSingleSms(reqDTO.getMobile(), null, null,
                sceneEnum.getTemplateCode(), MapUtil.of("code", code));
    }

    private String createSmsCode(String mobile, Integer scene, String ip) {
        // 校验是否可以发送验证码，不用筛选场景
        SmsCodeDO lastSmsCode = smsCodeMapper.selectLastByMobile(mobile, null, null);
        if (lastSmsCode != null) {
            if (LocalDateTimeUtil.between(lastSmsCode.getCreateTime(), LocalDateTime.now()).toMillis()
                    < smsCodeProperties.getSendFrequency().toMillis()) { // 发送过于频繁
                throw exception(SMS_CODE_SEND_TOO_FAST);
            }
            if (isToday(lastSmsCode.getCreateTime()) && // 必须是今天，才能计算超过当天的上限
                    lastSmsCode.getTodayIndex() >= smsCodeProperties.getSendMaximumQuantityPerDay()) { // 超过当天发送的上限。
                throw exception(SMS_CODE_EXCEED_SEND_MAXIMUM_QUANTITY_PER_DAY);
            }
            // TODO 渠道商机管理平台：提升，每个 IP 每天可发送数量
            // TODO 渠道商机管理平台：提升，每个 IP 每小时可发送数量
        }

        // 创建验证码记录
        String code = String.format("%0" + smsCodeProperties.getEndCode().toString().length() + "d",
                randomInt(smsCodeProperties.getBeginCode(), smsCodeProperties.getEndCode() + 1));
        SmsCodeDO newSmsCode = SmsCodeDO.builder().mobile(mobile).code(code).scene(scene)
                .todayIndex(lastSmsCode != null && isToday(lastSmsCode.getCreateTime()) ? lastSmsCode.getTodayIndex() + 1 : 1)
                .createIp(ip).used(false).build();
        smsCodeMapper.insert(newSmsCode);
        return code;
    }

    @Override
    public void useSmsCode(SmsCodeUseReqDTO reqDTO) {
        // 检测验证码是否有效
        SmsCodeDO lastSmsCode = validateSmsCode0(reqDTO.getMobile(), reqDTO.getCode(), reqDTO.getScene());
        // 使用验证码
        smsCodeMapper.updateById(SmsCodeDO.builder().id(lastSmsCode.getId())
                .used(true).usedTime(LocalDateTime.now()).usedIp(reqDTO.getUsedIp()).build());
    }

    @Override
    public void validateSmsCode(SmsCodeValidateReqDTO reqDTO) {
        validateSmsCode0(reqDTO.getMobile(), reqDTO.getCode(), reqDTO.getScene());
    }

    private SmsCodeDO validateSmsCode0(String mobile, String code, Integer scene) {
        // 四期安全修复：先查「这个手机号最近一次发的码」有没有被猜爆。
        // 原来 6 位码 10 分钟内可以无限次尝试（90 万种组合），接口又是免登录的。
        String attemptsKey = attemptsKey(mobile, scene);
        String attempts = stringRedisTemplate.opsForValue().get(attemptsKey);
        if (attempts != null && Integer.parseInt(attempts) >= MAX_VERIFY_ATTEMPTS) {
            throw exception(SMS_CODE_VERIFY_TOO_MANY_TIMES);
        }

        // 校验验证码
        SmsCodeDO lastSmsCode = smsCodeMapper.selectLastByMobile(mobile, code, scene);
        // 若验证码不存在，抛出异常（同时计一次失败）
        if (lastSmsCode == null) {
            recordFailedAttempt(attemptsKey);
            throw exception(SMS_CODE_NOT_FOUND);
        }
        // 超过时间
        if (LocalDateTimeUtil.between(lastSmsCode.getCreateTime(), LocalDateTime.now()).toMillis()
                >= smsCodeProperties.getExpireTimes().toMillis()) { // 验证码已过期
            throw exception(SMS_CODE_EXPIRED);
        }
        // 判断验证码是否已被使用
        if (Boolean.TRUE.equals(lastSmsCode.getUsed())) {
            throw exception(SMS_CODE_USED);
        }
        // 校验通过：清掉失败计数
        stringRedisTemplate.delete(attemptsKey);
        return lastSmsCode;
    }

    /** 失败计数 key：按手机号 + 场景，有效期与验证码相同 */
    private String attemptsKey(String mobile, Integer scene) {
        return "sms_code_attempts:" + scene + ":" + mobile;
    }

    /** 计一次失败；到阈值后连 key 一起保留到验证码过期，期间这个号的新码也不放行 */
    private void recordFailedAttempt(String attemptsKey) {
        Long count = stringRedisTemplate.opsForValue().increment(attemptsKey);
        if (count != null && count == 1L) {
            // 与验证码同寿命：过期后自动放开
            stringRedisTemplate.expire(attemptsKey, smsCodeProperties.getExpireTimes());
        }
    }

}
