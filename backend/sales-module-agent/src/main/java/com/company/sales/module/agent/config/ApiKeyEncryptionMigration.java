package com.company.sales.module.agent.config;

import com.company.sales.framework.mybatis.core.type.PrefixedEncryptTypeHandler;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 启动时把仍是明文的 AI 密钥加密（加 {@code enc:} 前缀）。可重复执行：已加密的不再处理。
 *
 * <p>读写由 {@link PrefixedEncryptTypeHandler} 负责，明文也能读，所以即使这里失败也不影响使用，只会在日志里提示。
 * 加密密钥为 {@code mybatis-plus.encryptor.password}（可用环境变量 MYBATIS_ENCRYPTOR_PASSWORD 覆盖），
 * 加密之后再改这个密钥会导致已加密的密钥无法解密，需要重新录入。
 */
@Slf4j
@Component
@Order(Integer.MAX_VALUE)
public class ApiKeyEncryptionMigration implements ApplicationRunner {

    private static final List<String[]> COLUMNS = List.of(
            new String[]{"ai_api_key", "api_key"},
            new String[]{"afv_api_config", "api_key"},
            new String[]{"afv_api_config", "proxy_password"},
            new String[]{"afv_api_config", "app_secret"});

    @Resource
    private JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        for (String[] column : COLUMNS) {
            try {
                List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT id, " + column[1] + " AS v FROM " + column[0]
                        + " WHERE " + column[1] + " IS NOT NULL AND " + column[1] + " <> '' AND " + column[1] + " NOT LIKE 'enc:%'");
                for (Map<String, Object> row : rows) {
                    jdbcTemplate.update("UPDATE " + column[0] + " SET " + column[1] + "=? WHERE id=? AND " + column[1] + "=?",
                            PrefixedEncryptTypeHandler.encrypt((String) row.get("v")), row.get("id"), row.get("v"));
                }
                if (!rows.isEmpty()) {
                    log.info("[ApiKeyEncryptionMigration][{}.{} 已加密 {} 条明文密钥]", column[0], column[1], rows.size());
                }
            } catch (RuntimeException error) {
                log.warn("[ApiKeyEncryptionMigration][{}.{} 加密失败，保持明文] {}", column[0], column[1], error.getMessage());
            }
        }
    }
}
