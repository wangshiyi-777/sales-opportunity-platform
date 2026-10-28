package com.company.sales.module.channel.service.dev;

import cn.hutool.core.util.StrUtil;

/**
 * 错误 → 中文原因 + 怎么办（研发日志 1.4）。
 * 日志写三样：原因（一句中文）、怎么办（一句）、原始错误（前端默认折叠）。
 */
public final class DevErrorHint {

    private DevErrorHint() {
    }

    /** 识别结果：原因 + 怎么办 */
    public record Hint(String reason, String hint) {
    }

    public static Hint of(String error) {
        String value = StrUtil.blankToDefault(error, "");
        String upper = value.toUpperCase();
        if (upper.contains("401") && (upper.contains("CODEUP") || upper.contains("TOKEN") || value.contains("令牌"))) {
            return new Hint("令牌失效或过期", "去研发设置更换令牌");
        }
        if (value.contains("令牌") && value.contains("过期")) {
            return new Hint("令牌失效或过期", "去研发设置更换令牌");
        }
        if (upper.contains("403")) {
            return new Hint("令牌对这个仓库没有读权限", "在 Codeup 里把令牌账号加进仓库，或换令牌");
        }
        if (upper.contains("404")) {
            return new Hint("仓库已删除或改名", "下次同步目录后会标记已删除，不用处理");
        }
        if (value.contains("超时") || value.contains("Timeout") || value.contains("timed out")
                || value.contains("Connection") || value.contains("连接")) {
            return new Hint("Codeup 响应慢或网络不通", "下一轮会自动重试；连续失败就检查服务器网络");
        }
        if (value.contains("合法 JSON") || value.contains("解析")) {
            return new Hint("模型输出格式不对（已重试）", "点重新分析；连续失败就检查 AI 模型配置");
        }
        if (value.contains("余额不足") || value.contains("402") || value.contains("Insufficient")) {
            return new Hint("模型余额不足", "去模型平台充值，充值后到「AI 设置」点「恢复」");
        }
        if (value.contains("熔断") || value.contains("已暂停")) {
            return new Hint("已熔断，本次未调用", "先处理上面那条原因，再到「AI 设置」点「恢复」");
        }
        if (value.contains("密钥失效") || value.contains("Invalid API key")) {
            return new Hint("模型密钥失效", "到「AI 设置」更换密钥");
        }
        if (value.contains("限流") || value.contains("429")) {
            return new Hint("模型限流", "会自动放慢，不用处理");
        }
        if (value.contains("额度")) {
            return new Hint("今日 AI 额度已用完", "明天自动继续，或在研发设置里调高上限");
        }
        if (value.contains("模型") && (value.contains("失败") || value.contains("不可用"))) {
            return new Hint("模型服务不可用或密钥失效", "检查 AI 模型配置");
        }
        if (value.contains("认证") || value.contains("authentication") || value.contains("could not read")) {
            return new Hint("令牌不能用来克隆", "检查令牌权限，或在研发设置里配克隆账号");
        }
        if (value.contains("磁盘") || value.contains("No space")) {
            return new Hint("服务器磁盘空间不足", "清理磁盘或在研发设置里调低副本上限");
        }
        if (value.contains("已达上限") || value.contains("尝试次数")) {
            return new Hint("自动分析已失败 2 次，不再自动重试", "打开仓库手动点「重新分析」");
        }
        if (value.contains("过大")) {
            return new Hint("仓库过大", "这个仓库只走接口方式，不保留本地副本");
        }
        return new Hint("未知错误", "把原始错误发给管理员");
    }
}
