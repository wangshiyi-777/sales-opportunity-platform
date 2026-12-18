package com.company.sales.module.channel.service.mobile;

import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 移动端身份聚合（三期 §4.2）。
 *
 * <p>一次把「这个人能干什么、该看到什么底部导航、默认落到哪个视角、AI 该给他什么快捷词」
 * 全下发，手机端不再猜权限、也不会因为缺某个菜单权限而 403 白屏。
 *
 * <p>与 PC 端同一套八个原子能力（见 {@code useChannelPerm.ts}），一人多职取并集。
 */
@Service
public class ChannelMobileBootstrapService {

    /** 视角 */
    public enum Lens { SALES, DELIVERY, FINANCE }

    @Resource
    private ChannelBusinessGuard businessGuard;

    public Map<String, Object> bootstrap() {
        businessGuard.requirePermission("channel:task:query");
        Long userId = businessGuard.actor();

        // ===== 原子能力（与 PC 端同口径） =====
        boolean capSecret = businessGuard.hasPermission("channel:finance:secret");
        boolean capPresales = businessGuard.hasPermission("channel:finance:presales");
        boolean capCustomerContact = businessGuard.hasPermission("channel:customer-contact:view");
        boolean capContractView = businessGuard.hasPermission("channel:finance:contract");
        // 四期（M-5）：「核账」页调的是财务指令处理接口（finance:instruction:handle），
        // 原来按开票/到账权限显示入口，于是入口看得到、点进去报无权限。
        boolean capFinanceOps = businessGuard.hasPermission("channel:finance:instruction:handle");
        boolean capDeliveryManage = businessGuard.hasPermission("channel:project:update")
                || businessGuard.hasPermission("channel:acceptance:create");
        boolean capDeliveryExec = businessGuard.hasPermission("channel:delivery-item:update-status")
                || businessGuard.hasPermission("channel:delivery-item:update");
        boolean capDevCode = businessGuard.hasPermission("channel:project-dev:query");
        // 十期 Batch 10：还款承诺登记与 PC 端同口径，必须同时持有 debt:create 与 finance:secret（仅总控）
        boolean capDebtPromise = businessGuard.hasPermission("channel:debt:create") && capSecret;

        Map<String, Object> caps = new LinkedHashMap<>();
        caps.put("capSecret", capSecret);
        caps.put("capDebtPromise", capDebtPromise);
        caps.put("capPresales", capPresales);
        caps.put("capCustomerContact", capCustomerContact);
        caps.put("capContractView", capContractView);
        caps.put("capFinanceOps", capFinanceOps);
        caps.put("capDeliveryManage", capDeliveryManage);
        caps.put("capDeliveryExec", capDeliveryExec);
        caps.put("capDevCode", capDevCode);

        // ===== 可用视角（单一职能不返回切换条） =====
        List<String> lenses = new ArrayList<>();
        if (capPresales) lenses.add("sales");
        if (capDeliveryManage || capDeliveryExec || capDevCode) lenses.add("delivery");
        if (capFinanceOps || capSecret) lenses.add("finance");
        boolean multiRole = lenses.size() >= 2;

        // ===== 底部导航：按视角拼，最多 4 项 =====
        List<Map<String, String>> tabs = new ArrayList<>();
        tabs.add(tab("today", "今日"));
        if (capPresales) tabs.add(tab("opps", "项目"));
        if (capDeliveryExec || capDeliveryManage || capDevCode) tabs.add(tab("tasks", "任务"));
        if (capFinanceOps) tabs.add(tab("finance", "核账"));
        if (capSecret) tabs.add(tab("approve", "审批"));
        tabs.add(tab("inbox", "随手记"));
        tabs.add(tab("chat", "助手"));
        // 手机屏放不下太多格：超过 4 个时只保留 4 个底栏标签，其余收纳进 extraTabs 场景入口
        List<Map<String, String>> extraTabs = new ArrayList<>();
        if (tabs.size() > 4) {
            Map<String, Map<String, String>> byKey = new LinkedHashMap<>();
            tabs.forEach(t -> byKey.put(t.get("key"), t));
            List<String> order = new ArrayList<>(List.of("today"));
            if (capSecret) {
                // 八期手机端标杆（B-10）：总控底栏固定「今日 / 项目 / 随手记 / 核账」，缺项按优先级补齐
                for (String key : List.of("opps", "inbox", "finance", "approve", "tasks", "chat")) {
                    if (byKey.containsKey(key) && order.size() < 4 && !order.contains(key)) {
                        order.add(key);
                    }
                }
            } else {
                // 非总控保持「今日 + 首要业务格 + 随手记 + 助手」，其余业务格落入 extraTabs（不丢权限入口）
                for (String key : List.of("opps", "tasks", "finance", "approve")) {
                    if (byKey.containsKey(key)) {
                        order.add(key);
                        break;
                    }
                }
                if (byKey.containsKey("inbox") && order.size() < 4) order.add("inbox");
                if (byKey.containsKey("chat") && order.size() < 4) order.add("chat");
            }
            for (String key : List.of("opps", "tasks", "finance", "approve", "chat")) {
                if (byKey.containsKey(key) && !order.contains(key)) {
                    extraTabs.add(byKey.get(key));
                }
            }
            tabs = order.stream().map(byKey::get).filter(java.util.Objects::nonNull).toList();
        }

        // ===== 默认视角：总控看全部；否则取第一个可用 =====
        String defaultLens = capSecret ? "all" : (lenses.isEmpty() ? "all" : lenses.get(0));

        // ===== AI 快捷词：按能力 =====
        List<String> prompts = new ArrayList<>();
        if (capSecret) {
            prompts.add("电信欠我们多少");
            prompts.add("这个项目成本价、约定价");
        }
        if (capPresales) {
            prompts.add("我有哪些超过 14 天没推进的商机？");
            prompts.add("记跟进：");
        }
        if (capDeliveryExec || capDeliveryManage) {
            prompts.add("我这个项目还有哪些没做完的事项？");
            prompts.add("记客户现场反馈：");
        }
        if (capFinanceOps) {
            prompts.add("今天有哪些待处理的开票和查账指令？");
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("userId", userId);
        result.put("capabilities", caps);
        result.put("lenses", lenses);
        result.put("multiRole", multiRole);
        result.put("defaultLens", defaultLens);
        result.put("tabs", tabs);
        result.put("extraTabs", extraTabs);
        result.put("aiPrompts", prompts);
        return result;
    }

    private static Map<String, String> tab(String key, String label) {
        Map<String, String> item = new LinkedHashMap<>();
        item.put("key", key);
        item.put("label", label);
        return item;
    }
}
