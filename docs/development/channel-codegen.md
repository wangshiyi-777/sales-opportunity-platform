# 渠道业务代码生成

本次基础文件使用项目内置的 `CodegenBuilder`、`CodegenEngine` 和 Vue3 Element Plus 原生模板生成，未另起一套脚手架。

## 已生成范围

- 29 张 `channel_*` 表均已生成 DO、Mapper、XML、VO、Service、Controller、API 和列表页。
- 生成器只提供结构基础。商机、跟进、需求、方案报价、合同、应收回款、交付变更、验收、合同调整及风险提醒已有服务端动作接口；是否已可操作还取决于前端页面是否接入对应 API。
- 后端统一使用 `TenantBaseDO`，权限前缀为 `channel:<resource>:<action>`；前端路径为 `src/api/channel/<resource>` 和 `src/views/channel/<resource>`。
- 字典 SQL：[channel-business-dict.sql](../../backend/sql/mysql/channel-business-dict.sql)；菜单 SQL：[channel-business-menu.sql](../../backend/sql/mysql/channel-business-menu.sql)。
- 生成清单：[channel-codegen-manifest.json](channel-codegen-manifest.json)。

## 重新生成

先准备一个只包含业务表的可访问 MySQL 数据库。将后端编译产物和依赖放在 classpath 后执行：

```bash
cd backend
./mvnw -pl sales-server -am -DskipTests package
java -cp 'sales-server/target/sales-server.jar' \
  com.company.sales.module.infra.service.codegen.inner.ChannelNativeCodegen \
  'jdbc:mysql://127.0.0.1:3306/sales_platform?useSSL=false&serverTimezone=Asia/Shanghai' \
  '/tmp/channel-codegen-output' \
  "$PWD/script/channel-codegen-config.json"
```

当前仓库的验证命令使用已安装 Maven 的完整依赖 classpath；脚本源码在 `backend/script/ChannelNativeCodegen.java`，适配器在 `backend/script/adapt-channel-codegen.mjs`。
重新生成后，应先对比 manifest，再把需要的文件合并进模块；不要直接覆盖已手工实现的 Service 状态迁移、金额计算、核销和确认逻辑。

## 导入顺序

1. `channel-sales.sql`
2. `channel-business.sql`
3. `channel-business-init.sql`
4. `channel-business-dict.sql`
5. `channel-business-menu.sql`

菜单 SQL 默认创建 `渠道经营` 根目录和八个业务域目录。权限仍由后端 `@PreAuthorize` 强制校验；数据库菜单只负责为当前用户提供可见入口。
首次基础导入之后，可增量执行 `channel-business-actions.sql` 添加动作权限，并按需执行 `channel-business-status-width.sql` 扩展变更状态字段。动作权限脚本可重复执行。

## 首期业务闭环

- 商机：阶段状态机、终态保护、负责人校验、金额与币种校验、乐观锁。
- 跟进：自然键幂等，自动同步商机最后/下次跟进信息。
- 需求：`pending -> confirmed/rejected` 确认状态机与确认依据校验。
- 合同：`draft -> pending_sign -> signed/void` 签署前置条件和签署状态保护。
- 应收回款：仅本方合同生成应收计划；到账幂等、确认、核销上限、核销冲销。
- 交付：项目从已确认方案复制范围基线；变更需评估和客户确认后更新范围；最终验收通过后允许关闭并触发应收日期。
- 合同调整：确认后才改变有效合同额，且不能低于已核销金额或有效应收计划。
- 提醒：六类规则生成内部任务，可手动扫描、周期去重及解除关闭；未注册定时调度。
- 文件：附件编号必须对应有效且由当前用户上传的 `infra_file` 记录。
- 尚未接入：业务前端表单、自动定时扫描、AI 执行与外部消息发送。
