# Design: AI Agent 平台

## 整体架构

参考 LangChain / CrewAI / AutoGen 的核心设计，Agent 平台由以下分层组成：

```
┌─────────────────────────────────────────────────────────────┐
│  API Layer                                                  │
│  ├─ /agent/chat        (同步对话)                           │
│  ├─ /agent/chat/stream (SSE 流式)                          │
│  ├─ /agent/tool/invoke (工具调用测试)                       │
│  ├─ /agent/rag/upload  (文档上传)                          │
│  ├─ /agent/workflow    (工作流执行)                         │
│  └─ /agent/metrics     (观测指标)                          │
├─────────────────────────────────────────────────────────────┤
│  Agent Core Layer                                           │
│  ├─ ChatProvider (多厂商模型)                              │
│  ├─ MemoryManager (记忆管理)                               │
│  ├─ PromptManager (Prompt 模板)                            │
│  ├─ ToolRegistry (工具注册表)                              │
│  ├─ RagEngine (RAG 检索引擎)                               │
│  ├─ Planner (ReAct / CoT 规划器)                           │
│  ├─ OutputParser (结构化输出解析)                          │
│  └─ Guardrails (安全护栏)                                  │
├─────────────────────────────────────────────────────────────┤
│  Infra Layer                                                │
│  ├─ Vector Store (向量数据库)                              │
│  ├─ Document Store (文档存储)                              │
│  ├─ Conversation Store (对话历史存储)                      │
│  └─ Metrics Store (指标存储)                               │
└─────────────────────────────────────────────────────────────┘
```

## 模块设计

### M1: LLM 对话引擎（已完成）
- 统一 `ChatProvider` 接口
- `ChatProviderFactory` 自动路由
- Spring AI `ChatClient` 封装多厂商

### M2: 流式输出（已完成）
- 复用现有 `ChatClient`，调用 `.stream()`
- Spring MVC `SseEmitter` 实现 SSE
- 端点：`GET /agent/chat/stream?message=xxx&provider=1`
- 前端 Vue 3 + `ReadableStream` 消费，解决 TCP 分包、Vue Proxy 响应式陷阱

### M3: 记忆系统（设计中）

#### 架构分层
```
┌─────────────────────────────────────────────┐
│  ChatProvider.chat() / .stream()            │
│  ├─ 读取 ShortTermMemory (Redis)           │
│  ├─ 读取 LongTermMemory (Vector Store)     │
│  └─ 拼接历史消息 → 构造 Prompt              │
├─────────────────────────────────────────────┤
│  ShortTermMemory                            │
│  ├─ Redis List: sessionId → [Message]      │
│  ├─ LTRIM 保留最近 N 条（默认 20）         │
│  ├─ Token 上限（默认 8k）超限丢弃旧消息     │
│  └─ TTL 24h，自动清理过期会话               │
├─────────────────────────────────────────────┤
│  LongTermMemory                             │
│  ├─ 每轮对话 → Embedding → Vector Store    │
│  ├─ 查询时：query → Embedding → Top-K 检索 │
│  └─ 阈值过滤（相似度 < 0.7 的结果丢弃）    │
├─────────────────────────────────────────────┤
│  Vector Store（可插拔）                     │
│  ├─ PgVector: PostgreSQL 插件，最轻量       │
│  └─ Qdrant: Docker 单节点，高性能           │
└─────────────────────────────────────────────┘
```

#### 向量数据库选型对比

| 维度 | PgVector | Qdrant | Milvus | Chroma | Pinecone |
|------|----------|--------|--------|--------|----------|
| 部署成本 | 极低（PG 插件） | 低（Docker） | 高（Etcd+MinIO+...） | 低 | 无（托管） |
| Java SDK | JDBC/Native | REST/gRPC | 完善 | 弱 | REST |
| 性能 | 中等 | 高 | 极高 | 低 | 高 |
| 扩展性 | 单机 | 单机/集群 | 分布式 | 单机 | 自动 |
| 事务支持 | 完整 ACID | 有限 | 有限 | 无 | 无 |
| 适用规模 | <1000万向量 | <1亿向量 | 十亿级 | <100万 | 任意 |
| 推荐场景 | Demo/SMB | 性能优先 | 大规模生产 | 不推荐 | 不想运维 |

**本工程推荐**：Demo 阶段用 **PgVector**（如果已有 PG）或 **Qdrant**（Docker 一键启动）。Milvus 留到真正需要分布式时再引入。

#### 生产环境常见风险

1. **上下文窗口溢出**：记忆无限增长 → prompt token 超限 → API 报错/费用飙升。**解法**：双限（消息数 + token 数），超限滑动丢弃。
2. **召回精度差**：向量检索出的历史与当前话题不相关，污染回答。**解法**：加相似度阈值过滤；短文本 Embedding 效果差，可改用关键词辅助。
3. **短期记忆丢失**：Redis 宕机/过期导致对话中断。**解法**：Redis 持久化（AOF/RDB）；降级到 In-Memory；关键会话写 DB 备份。
4. **多轮污染**：AI 早期回答有误，被后续轮次反复引用，越聊越偏。**解法**：引入用户反馈（thumbs up/down），低质量记忆标记为不可检索。
5. **隐私合规**：敏感对话存入向量库后难以彻底删除。**解法**：向量数据与元数据分离，保留删除标记；定期重建索引清理。

#### 详细设计

##### 短期记忆（Redis）

- **Key 设计**：`agent:session:{sessionId}`
- **数据结构**：Redis List，每个元素为 JSON 字符串
  ```json
  {"role":"user|assistant","content":"...","timestamp":"..."}
  ```
- **写入策略**：`LPUSH` 新消息到头部，`LTRIM 0 19` 保留最近 20 条
- **过期策略**：`EXPIRE 86400`（24 小时），每次写入刷新 TTL
- **配置项**：`spring.data.redis.*`（host, port, database, timeout）

##### 长期记忆（Milvus）

- **Collection**：`agent_memory`
- **字段定义**：
  | 字段名 | 类型 | 属性 |
  |---|---|---|
  | id | Int64 | 主键，自增 |
  | session_id | VarChar(64) | 过滤字段 |
  | content | VarChar(65535) | 存储原始文本 |
  | vector | FloatVector(2048) | 向量字段 |
- **索引**：HNSW，MetricType=COSINE，M=16，efConstruction=200
- **检索**：Top-K=3，过滤条件 `session_id == '{sid}'`，相似度阈值 `similarity-threshold=0.7`
- **配置项**：`milvus.*`（host, port, collection, dimension, similarity-threshold）

##### Embedding 服务

- **实现**：`EmbeddingService`，调用智谱 `embedding-3` API
- **维度**：2048
- **配置**：`zhipu.api-key`、`zhipu.base-url`

##### 记忆注入流程（MemoryChatService）

1. 接收 `(sessionId, message, providerCode)`
2. 查询长期记忆：`vectorMemoryStore.search(sessionId, message, 3)`
3. 查询短期记忆：`shortTermMemory.getMessages(sessionId, 20)`
4. 构建消息列表：
   - SystemMessage（长期记忆摘要，如果有）
   - UserMessage / AssistantMessage（短期历史，按时间顺序）
   - UserMessage（当前消息）
5. **Token 上限控制**：`estimateTokens = text.length() / 2 + 1`，默认上限 8000 tokens（`agent.memory.max-tokens`）
   - 先扣当前消息 + 长期记忆 token
   - 剩余额度从最新历史消息往前保留，超限丢弃旧消息
6. 调用 `ChatProvider.chat()` / `.stream()`

##### 流式输出记忆保存

- **用户消息**：流开始前同步保存到 Redis + Milvus
- **AI 回复**：`StringBuilder` 收集所有 token
- **落库时机**：`Flux.doFinally(SignalType.ON_COMPLETE)`，将完整回复保存到 Redis + Milvus
- **异常处理**：`safeVectorSave()` 捕获异常不中断流；Redis 异常会抛到 `doFinally` 中（待修复降级）

##### 前端 Session 管理

- **技术**：Vue 3 CDN + localStorage
- **数据结构**：
  - `agent_sessions`：会话列表 `[{sessionId, title, timestamp}]`
  - `agent_current_session`：当前会话 ID
  - `agent_messages:{sid}`：各会话消息历史
- **功能**：新会话、切换、删除、自动生成标题（第一条用户消息前 20 字）

#### 设计实现状态

##### 已完成

| 设计项 | 设计说明 | 关键代码 | 完成时间 |
|---|---|---|---|
| 短期记忆 Redis | Key: `agent:session:{sid}`，List 结构，`LPUSH`+`LTRIM` 保留最近 20 条，TTL 24h | `RedisShortTermMemory.java` | 2026-06-17 |
| 长期记忆 Milvus | Collection `agent_memory`，字段 `id/session_id/content/vector`，HNSW + COSINE 索引 | `MilvusVectorStore.java` | 2026-06-17 |
| Embedding 服务 | 调用智谱 `embedding-3` API 生成文本向量（维度 2048） | `EmbeddingService.java` | 2026-06-17 |
| 记忆注入流程 | 每次对话前查询 Redis 历史（20条）+ Milvus Top-K（3条），拼入 prompt | `MemoryChatService.buildMessages()` | 2026-06-17 |
| Token 上限控制 | `estimateTokens = text.length() / 2 + 1`，默认上限 8000 tokens，超限时从最新消息往前保留 | `MemoryChatService.java` | 2026-06-17 |
| 相似度阈值过滤 | Milvus 检索过滤 `result.getScore() < similarityThreshold`（默认 0.7） | `MilvusVectorStore.java` | 2026-06-17 |
| 流式输出落库 | 流前存 user 消息，流后（`doFinally`+`ON_COMPLETE`）存 assistant 完整回复 | `MemoryChatService.stream()` | 2026-06-17 |
| 前端 Session 管理 | 左侧侧边栏：历史会话列表、切换、删除、新会话；消息持久化 localStorage | `index.html` | 2026-06-17 |
| 记忆隔离 | 所有查询按 `sessionId` 过滤，确保会话间数据隔离 | `RedisShortTermMemory`、`MilvusVectorStore` | 2026-06-17 |

##### 待完成

| 问题 | 说明 | 优先级 |
|---|---|---|
| 记忆摘要/压缩 | 超过 20 条后旧消息直接丢弃，未做自动摘要并存入长期记忆 | 中 |
| 跨 session 长期记忆 | Milvus 检索按 `session_id` 过滤，长期记忆只在同一会话内生效 | 中 |
| Redis 故障降级 | `stream()` 里 `shortTermMemory.addMessage` 无 try-catch，Redis 挂了流式输出会失败 | 中 |
| 记忆去重 | 相同内容重复存入 Milvus，浪费空间且影响检索质量 | 低 |
| 用户反馈标记 | Thumbs up/down 机制，用于标记低质量记忆防止多轮污染 | 低 |

### M4: Prompt 管理
- `PromptTemplate` 类：支持 `{变量}` 替换
- `AgentRole` 枚举/配置：定义系统提示词
- 数据库表：`agent_prompts`（id, name, system_prompt, template）

### M5: 工具调用
- `@Tool` 注解标记 Java 方法
- `ToolRegistry` 扫描并注册所有 `@Tool` 方法
- Spring AI `ToolCallingAdvisor` 集成
- 示例工具：天气查询、计算器、文件读取

### M6: RAG
- 文档解析：Apache Tika / PDFBox
- 文本切分：`TokenTextSplitter`
- Embedding：调用模型 Embedding API
- 向量库：Chroma（轻量）或 Milvus（生产）
- Spring AI `QuestionAnswerAdvisor` 集成

### M7: 结构化输出
- Spring AI `.call().entity(Pojo.class)`
- 或 `.call().responseEntity(new ParameterizedTypeReference<>(){})`
- JSON Schema 约束输出格式

### M8: 规划与推理
- **ReAct Loop**: 观察 → 思考 → 行动 → 循环
- `ReActPlanner` 类：管理迭代状态
- 最大迭代次数限制（防死循环）
- 子任务分解：`TaskPlanner` 将复杂任务拆分为子任务列表

### M9: 多 Agent 协作
- `Agent` 实体：role, systemPrompt, tools, model
- `AgentTeam` 编排多个 Agent
- `DelegationAdvisor`：Agent 间任务委托
- 参考 CrewAI 的角色+任务模型

### M10: 工作流编排
- 状态机 / DAG 定义工作流
- `WorkflowNode` = LLM 调用 / 工具调用 / 条件分支
- `WorkflowEngine` 执行并管理状态

### M11: Guardrails
- `InputValidator`：正则/关键词过滤
- `OutputFilter`：敏感词检测
- `IterationLimiter`：最大迭代上限（默认 10 次）
- `CostLimiter`：Token 消耗上限告警

### M12: 观测与评估
- `ConversationLog` 表：记录每次交互
- Micrometer Metrics：token 数、延迟、成功率
- 用户反馈： thumbs up/down 存储到 `feedback` 表

## 技术选型

| 组件 | 选型 | 说明 |
|------|------|------|
| LLM 框架 | Spring AI 1.0.0 | 已引入，OpenAI 兼容 |
| 向量数据库 | Chroma (本地) / Milvus (生产) | 轻量起步，可切换 |
| 文档解析 | Apache Tika | 支持多种格式 |
| 记忆存储 | In-Memory → Redis | 先本地，后分布式 |
| 工作流 | 自研状态机 | 轻量，不引入外部框架 |
| 指标 | Micrometer + Prometheus | Spring Boot 原生支持 |
