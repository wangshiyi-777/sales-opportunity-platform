package com.company.sales.module.infra.service.codegen.inner;

import cn.hutool.core.util.ReflectUtil;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.generator.config.DataSourceConfig;
import com.baomidou.mybatisplus.generator.config.GlobalConfig;
import com.baomidou.mybatisplus.generator.config.StrategyConfig;
import com.baomidou.mybatisplus.generator.config.builder.ConfigBuilder;
import com.baomidou.mybatisplus.generator.config.po.TableInfo;
import com.baomidou.mybatisplus.generator.config.rules.DateType;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.infra.dal.dataobject.codegen.CodegenColumnDO;
import com.company.sales.module.infra.dal.dataobject.codegen.CodegenTableDO;
import com.company.sales.module.infra.framework.codegen.config.CodegenProperties;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.PreparedStatement;

public class ChannelNativeCodegen {

    public static void main(String[] arguments) throws Exception {
        if (arguments.length != 3) {
            throw new IllegalArgumentException("Expected JDBC URL, output directory and configuration JSON; credentials use CHANNEL_CODEGEN_USER/PASSWORD");
        }
        String username = System.getenv().getOrDefault("CHANNEL_CODEGEN_USER", "root");
        String password = System.getenv().getOrDefault("CHANNEL_CODEGEN_PASSWORD", "");
        Map<String, Map<String, String>> dictionaries = JsonUtils.parseObject(Files.readString(Path.of(arguments[2])), Map.class);
        DataSourceConfig source = new DataSourceConfig.Builder(arguments[0], username, password).build();
        StrategyConfig strategy = new StrategyConfig.Builder().enableSkipView().addInclude("channel_.*").build();
        GlobalConfig global = new GlobalConfig.Builder().dateType(DateType.TIME_PACK).build();
        List<TableInfo> tables = new ConfigBuilder(null, source, strategy, null, global, null).getTableInfoList();
        tables.sort(Comparator.comparing(TableInfo::getName));
        if (tables.size() != 29) {
            throw new IllegalStateException("Expected 29 channel tables, got " + tables.size());
        }

        CodegenProperties properties = new CodegenProperties()
                .setBasePackage("com.company.sales").setFrontType(20).setVoType(10)
                .setDeleteBatchEnable(false).setUnitTestEnable(false).setImportEnable(false);
        CodegenEngine engine = new CodegenEngine();
        ReflectUtil.setFieldValue(engine, "codegenProperties", properties);
        engine.setJakartaEnable(true);
        engine.setCloudEnable(false);
        engine.initGlobalBindingMap();
        CodegenBuilder builder = new CodegenBuilder();
        Path output = Path.of(arguments[1]).toAbsolutePath();
        Files.createDirectories(output);
        List<Map<String, Object>> manifest = new ArrayList<>();
        long tableId = 1;
        long columnId = 1;
        Set<String> searchable = Set.of("code", "name", "title", "stage", "status", "kind", "role",
                "ownerUserId", "opportunityId", "partyId", "contractId", "projectId", "createTime");
        Connection connection = DriverManager.getConnection(arguments[0], username, password);
        for (TableInfo info : tables) {
            CodegenTableDO table = builder.buildTable(info);
            table.setId(tableId++).setAuthor("渠道经营平台").setScene(1).setFrontType(20).setParentMenuId(0L);
            List<CodegenColumnDO> columns = builder.buildColumns(table.getId(), info.getFields());
            for (CodegenColumnDO column : columns) {
                column.setId(columnId++);
                column.setDictType(dictionaries.getOrDefault(info.getName(), Map.of()).getOrDefault(column.getColumnName(), ""));
                column.setExample(null);
                column.setListOperation(searchable.contains(column.getJavaField()));
                column.setHtmlType("LocalDateTime".equals(column.getJavaType()) ? "datetime" : "input");
                if ("LocalDate".equals(column.getJavaType())) {
                    column.setHtmlType("datetime");
                }
                if (!column.getDictType().isEmpty()) {
                    column.setHtmlType("select");
                }
                if ("LONGVARCHAR".equalsIgnoreCase(column.getDataType())) {
                    column.setJavaType("String").setHtmlType("textarea").setListOperation(false);
                }
                if (column.getColumnComment().length() > 24) {
                    String label = column.getColumnComment().split("[，：；（]", 2)[0];
                    column.setColumnComment(label);
                }
                if (Set.of("content", "description", "remark", "result", "confirmationEvidence").contains(column.getJavaField())) {
                    column.setHtmlType("textarea");
                    column.setListOperation(false);
                }
                if ("lockVersion".equals(column.getJavaField())) {
                    column.setCreateOperation(false).setUpdateOperation(false).setListOperationResult(false);
                }
            }
            Map<String, String> generated = engine.execute(DbType.MYSQL, table, columns, List.of(), List.of());
            Path tableOutput = output.resolve(table.getTableName());
            for (Map.Entry<String, String> file : generated.entrySet()) {
                Path target = tableOutput.resolve(file.getKey());
                Files.createDirectories(target.getParent());
                Files.writeString(target, file.getValue(), StandardCharsets.UTF_8);
            }
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("table", table);
            entry.put("columns", columns);
            List<Map<String, Object>> databaseColumns = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement("SELECT COLUMN_NAME, DATA_TYPE, COLUMN_TYPE, COLUMN_DEFAULT, CHARACTER_MAXIMUM_LENGTH FROM information_schema.columns WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=? ORDER BY ORDINAL_POSITION")) {
                statement.setString(1, info.getName());
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        Map<String, Object> columnMetadata = new LinkedHashMap<>();
                        columnMetadata.put("name", rows.getString(1));
                        columnMetadata.put("type", rows.getString(2));
                        columnMetadata.put("columnType", rows.getString(3));
                        columnMetadata.put("default", rows.getString(4));
                        columnMetadata.put("maxLength", rows.getObject(5));
                        databaseColumns.add(columnMetadata);
                    }
                }
            }
            entry.put("databaseColumns", databaseColumns);
            entry.put("files", generated.keySet());
            manifest.add(entry);
        }
        connection.close();
        Files.writeString(output.resolve("manifest.json"), JsonUtils.toJsonPrettyString(manifest), StandardCharsets.UTF_8);
        System.out.println("Native CodegenBuilder/CodegenEngine generated " + tables.size() + " resources into " + output);
    }
}
