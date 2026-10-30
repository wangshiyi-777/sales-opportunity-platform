# 结构化输出最小验证（探针）

三个探针，都不依赖 Spring 上下文：

| 文件 | 作用 | 是否需要网络/密钥 |
|---|---|---|
| `StructuredProbe.java` | 桩模型驱动 `ReActAgent`，区分原生 / 回退 / streamEvents 三条路 | 否 |
| `HarnessProbe.java` | 桩模型驱动 `HarnessAgent`（按平台真实建法），确认 responseFormat 透传 | 否 |
| `RealModelStructuredProbe.java` | 真机跑 Cline 等 OpenAI 兼容模型，测 json_schema / json_schema+工具 / json_object | 是 |

## 一、桩模型探针（本地必跑）

```bash
M2=~/.m2/repository
CP="$M2/io/agentscope/agentscope-core/2.0.0/agentscope-core-2.0.0.jar"
CP="$CP:$M2/io/agentscope/agentscope-harness/2.0.0/agentscope-harness-2.0.0.jar"
CP="$CP:$M2/io/projectreactor/reactor-core/3.8.6/reactor-core-3.8.6.jar"
CP="$CP:$M2/com/fasterxml/jackson/core/jackson-databind/2.21.4/jackson-databind-2.21.4.jar"
CP="$CP:$M2/com/fasterxml/jackson/core/jackson-core/2.21.4/jackson-core-2.21.4.jar"
CP="$CP:$M2/com/fasterxml/jackson/core/jackson-annotations/2.21/jackson-annotations-2.21.jar"
CP="$CP:$M2/com/fasterxml/jackson/datatype/jackson-datatype-jsr310/2.21.4/jackson-datatype-jsr310-2.21.4.jar"
CP="$CP:$M2/com/fasterxml/jackson/datatype/jackson-datatype-jdk8/2.21.4/jackson-datatype-jdk8-2.21.4.jar"
CP="$CP:$M2/com/fasterxml/jackson/module/jackson-module-parameter-names/2.21.2/jackson-module-parameter-names-2.21.2.jar"
CP="$CP:$M2/org/slf4j/slf4j-api/2.0.17/slf4j-api-2.0.17.jar"
CP="$CP:$M2/org/reactivestreams/reactive-streams/1.0.4/reactive-streams-1.0.4.jar"
CP="$CP:$M2/com/github/victools/jsonschema-generator/4.38.0/jsonschema-generator-4.38.0.jar"
CP="$CP:$M2/com/github/victools/jsonschema-module-jackson/4.38.0/jsonschema-module-jackson-4.38.0.jar"
CP="$CP:$M2/com/github/victools/jsonschema-module-swagger-2/4.38.0/jsonschema-module-swagger-2-4.38.0.jar"
CP="$CP:$M2/com/fasterxml/classmate/1.7.3/classmate-1.7.3.jar"
CP="$CP:$M2/com/networknt/json-schema-validator/2.0.0/json-schema-validator-2.0.0.jar"
CP="$CP:$M2/com/ethlo/time/itu/1.14.0/itu-1.14.0.jar"

javac -cp "$CP" StructuredProbe.java HarnessProbe.java
java  -cp "$CP:." StructuredProbe
java  -cp "$CP:." HarnessProbe
```

期望输出（要点）：

```
[CASE1 native]  result = {"module":"商机","score":7} | model calls = 1, responseFormat passed = true, tools seen = [[]]
[CASE2 fallback] result = {"module":"商机","score":7} | model calls = 2, tools seen = [[generate_response], [generate_response]]
[CASE3 streamEvents] model calls = 1, responseFormat passed = true, tools seen = [[repo_read]]
[CASE4 stream+schema] 走回退，事件流有 TOOL_RESULT / AGENT_RESULT（该重载已废弃）
[HARNESS] model calls = 1, responseFormat passed = true, tools seen = [[repo_read, wait_async_results]]
```

## 二、真机探针（在配了 Cline 的环境跑）

```bash
# 追加 openai 扩展及其依赖
CP="$CP:$M2/io/agentscope/agentscope-extensions-model-openai/2.0.0/agentscope-extensions-model-openai-2.0.0.jar"
CP="$CP:$M2/com/squareup/okhttp3/okhttp/5.3.2/okhttp-5.3.2.jar"
CP="$CP:$M2/com/squareup/okhttp3/okhttp-jvm/5.3.2/okhttp-jvm-5.3.2.jar"
CP="$CP:$M2/com/squareup/okio/okio-jvm/3.16.4/okio-jvm-3.16.4.jar"
CP="$CP:$M2/org/jetbrains/kotlin/kotlin-stdlib/2.3.21/kotlin-stdlib-2.3.21.jar"
CP="$CP:$M2/io/modelcontextprotocol/sdk/mcp/0.17.0/mcp-0.17.0.jar"
CP="$CP:$M2/org/yaml/snakeyaml/2.6/snakeyaml-2.6.jar"

javac -cp "$CP" RealModelStructuredProbe.java
java  -cp "$CP:." RealModelStructuredProbe <baseUrl> <apiKey> <modelName> [endpointPath]
```

**注意**：只在本地 / 开发环境跑，不要指向生产服务器 `146.103.24.138`。

结论见 `../融光接入-地基改动清单.md`。
