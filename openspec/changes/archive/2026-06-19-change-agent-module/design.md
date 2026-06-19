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
| 记忆摘要/压缩 | 阈值 15 条触发，取最早 5 条调用 LLM 生成摘要（≤100 字），存入 Milvus，异步 `@Async` 不阻塞对话 | `SummarizationService.java` | 2026-06-17 |
| 跨 session 长期记忆 | 摘要标记为 `session_id='global'`，检索时 filter 条件同时查当前 session + global，Top-K 扩容后截断 | `MilvusVectorStore.java` | 2026-06-17 |
| Redis 故障降级 | `RedisShortTermMemory` 内部增加 `ConcurrentHashMap` 本地缓存，Redis 异常时自动降级，所有方法 try-catch 保护，对话不中断 | `RedisShortTermMemory.java` | 2026-06-17 |
| 记忆去重 | `MilvusVectorStore.save/saveGlobal` 插入前调用 `isDuplicate()`，Top-1 检索相似度 ≥ 0.95 则跳过，避免重复内容浪费空间 | `MilvusVectorStore.java` | 2026-06-17 |
| 用户反馈标记 | `FeedbackService` 用 Redis Set 存储被标记为 down 的内容，`MemoryChatService.buildMessages()` 过滤掉 down 记忆；前端每条 AI 消息旁增加 👍/👎 按钮 | `FeedbackService.java`, `MemoryChatService.java`, `index.html` | 2026-06-17 |
| PromptTemplate 模板引擎 | 实现 `{变量}` 占位符替换，支持从 `application.yml` 加载 `agent.prompt.memory-template`，替换硬编码 system prompt | `PromptTemplate.java`, `MemoryChatService.java` | 2026-06-17 |
| Prompt 调试日志 | `MemoryChatService.buildMessages()` 增加 DEBUG 日志，记录 systemMessages/historyMessages/currentMessageTokens/totalMessages | `MemoryChatService.java` | 2026-06-17 |
| AgentRole 角色配置 | `AgentRoleConfig` 从 `application.yml` 加载角色 system prompt，支持 default、coder、translator；角色不存在自动回退 default | `AgentRoleConfig.java`, `application.yml` | 2026-06-17 |
| 角色 system prompt 注入 | `MemoryChatService.buildMessages()` 开头注入角色 system prompt，长期记忆和角色 prompt 共存 | `MemoryChatService.java` | 2026-06-17 |
| 前端角色切换 | index.html 增加角色下拉框（通用助手/代码专家/翻译助手），session-info 显示当前角色，请求带 role 参数 | `index.html` | 2026-06-17 |
| WeatherTool 天气查询 | `FunctionToolCallback` 注册 `getWeather` 工具，Mock 数据返回城市天气（状况/温度/建议），演示 Agent 调用外部 API | `WeatherTool.java` | 2026-06-17 |
| CalculatorTool 计算器 | `FunctionToolCallback` 注册 `calculate` 工具，支持 add/subtract/multiply/divide 四则运算，保证数学计算准确 | `CalculatorTool.java` | 2026-06-17 |
| ToolRegistry 工具注册表 | 收集 Spring 容器中所有 `ToolCallback` bean，提供 `getAllTools()` 和 `hasTools()` 供上层查询 | `ToolRegistry.java` | 2026-06-17 |
| ChatProvider 工具调用接口 | 接口增加 `chat(String, List<Message>, List<ToolCallback>)` 和 `stream(..., List<ToolCallback>)` 方法，智谱/千问均实现 | `ChatProvider.java`, `ZhipuChatProvider.java`, `QwenChatProvider.java` | 2026-06-17 |
| MemoryChatService 集成工具 | `chat()` 和 `stream()` 中检测 `toolRegistry.hasTools()`，有工具时传入 `toolRegistry.getAllTools()` 启用 Function Calling | `MemoryChatService.java` | 2026-06-17 |
| RAG 文档切分 | `DocumentService.splitText()` 三级切分策略：段落 → 句子 → 固定长度；chunkSize=512，overlap=100，减少边界信息丢失 | `DocumentService.java` | 2026-06-17 |
| RAG 向量存储 | `RagVectorStore` 创建独立 Milvus collection `agent_rag`（无 session_id，全局检索），与记忆 collection 物理隔离 | `RagVectorStore.java` | 2026-06-17 |
| RAG 检索注入 | `RagEngine.retrieve()` 检索 Top-K 文档块，组装为 system message 注入 prompt；参与 token 预算计算 | `RagEngine.java`, `MemoryChatService.java` | 2026-06-17 |
| RAG 文档上传接口 | `AgentController.uploadDocument()` 接收 name+content，调用 `DocumentService.processDocument()` | `AgentController.java` | 2026-06-17 |
| RAG 前端上传区 | sidebar 底部增加知识库上传区域：textarea 粘贴文档 + 上传按钮 + 状态提示 | `index.html` | 2026-06-17 |
| 角色-工具绑定 | `AgentRoleConfig.RoleDefinition` 增加 `tools` 字段，`application.yml` 按角色配置可用工具列表；`ToolRegistry.getToolsByNames()` 按名称过滤；`MemoryChatService` 按角色传入工具子集 | `AgentRoleConfig.java`, `ToolRegistry.java`, `MemoryChatService.java`, `application.yml` | 2026-06-17 |
| 虚拟线程支持 | `application.yml` 开启 `spring.threads.virtual.enabled: true`，Spring Boot 3.2 + Tomcat 自动将请求调度到虚拟线程 | `application.yml` | 2026-06-17 |
| 结构化输出 POJO | `MovieRecommendation` 定义电影推荐结构化数据格式（title, year, director, reason） | `MovieRecommendation.java` | 2026-06-17 |
| 结构化输出服务 | `StructuredOutputService.recommendMovies()`：system prompt 强制 JSON 格式约束 → 调用 ChatProvider → Jackson 反序列化；兼容智谱/千问，不依赖 Spring AI `entity()` | `StructuredOutputService.java` | 2026-06-17 |
| 结构化输出接口 | `AgentController` 新增 `POST /agent/structured/movies`，返回 `{ "movies": [...] }` | `AgentController.java` | 2026-06-17 |
| 结构化输出前端 | sidebar 增加「🎬 结构化输出」区域：输入查询 → 调用后端 → 卡片渲染电影推荐结果（title/year/director/reason） | `index.html` | 2026-06-17 |
| ReAct 步骤记录 | `ReActStep` 记录单步 Thought/Action/ActionInput/Observation/FinalAnswer，支持前端展示完整推理链 | `ReActStep.java` | 2026-06-17 |
| ReAct 规划器 | `ReActPlanner` 手动实现 ReAct 循环：system prompt 注入工具列表和格式约束 → LLM 输出 Thought/Action → 解析并执行工具 → Observation 加入历史 → 循环直到 Final Answer；最大迭代 10 次防死循环 | `ReActPlanner.java` | 2026-06-17 |
| ReAct 接口 | `AgentController` 新增 `POST /agent/react`，按角色绑定工具执行多步推理，返回完整 steps 和 finalAnswer | `AgentController.java` | 2026-06-17 |
| ReAct 前端 | sidebar 增加「🔄 ReAct 推理」区域：输入问题 → 展示每一步 Thought/Action/Observation → 绿色卡片展示 Final Answer | `index.html` | 2026-06-17 |

##### 待完成

M3 记忆系统设计阶段所有子项已完成。

##### 二期规划（记忆系统进阶）

| 设计项 | 说明 | 参考业界做法 |
|---|---|---|
| 结构化记忆提取 | 当前摘要为纯文本，应输出 JSON 结构化数据（`identity`、`preferences`、`facts` 等字段），便于精确检索和增量更新 | OpenAI ChatGPT "自定义指令"、Claude Projects |
| 记忆冲突检测 | 用户前后表述矛盾时（如先称喜欢红色，后改口喜欢蓝色），需检测冲突并覆盖旧记忆，防止矛盾信息同时注入 prompt | 生产级 Agent 必备 |
| 记忆重要性评分 | 给每条记忆赋予重要性权重（如用户主动确认 > AI 自动提取 > 低频提及），检索时按 `score × weight` 排序，避免无关琐事占据 Top-K | LangChain `VectorStoreRetrieverMemory` 扩展 |
| 记忆 TTL 衰减 | 旧记忆随时间自动降低权重，或超过 N 天未命中则归档/删除，防止记忆无限膨胀 | 长期运行 Agent 的必选项 |
| 记忆可视化界面 | 前端增加「记忆管理」页面，用户可查看、编辑、删除单条记忆，类似 OpenAI 的 "Manage Memory" | ChatGPT Settings > Personalization |

### M4: Prompt 管理

Prompt 管理是 Agent 的"大脑配置层"，负责 system prompt 的模板化、动态组装和持久化。
当前痛点：`MemoryChatService.buildMessages()` 中 `"以下是与当前问题相关的历史记忆：\n"` 等 system prompt 完全硬编码，无法按需调整角色、注入变量或热更新。

#### 4.1 PromptTemplate 模板引擎（高）
- 支持 `{变量}` 占位符替换，如 `"你好 {userName}，当前时间 {currentTime}"`
- 实现类 `PromptTemplate`，方法 `render(Map<String, Object> variables)`
- 内部用正则 `\{([^}]+)\}` 匹配并替换

#### 4.2 AgentRole 角色配置（高）
- 定义多种预设角色（通用助手、代码专家、翻译、创意写作等）
- 每个角色有独立的 `systemPrompt` 模板
- 用户可在前端下拉框切换角色
- 配置源：`application.yml` 或数据库表 `agent_roles`

#### 4.3 System Prompt 动态组装（高）
- 对话前自动拼接完整 system prompt：
  `角色定义 + 长期记忆摘要 + 当前时间 + 可用工具列表`
- 当前这些组件散落在 `MemoryChatService` 各处，应集中到 `SystemPromptBuilder`
- 组装后的 prompt 通过 `PromptTemplate.render()` 生成最终文本

#### 4.4 Prompt 持久化（中）
- 角色配置和 prompt 模板从 `application.yml` 加载
- 支持数据库表 `agent_prompts`（id, name, system_prompt, template）
- 启动时加载到内存，运行时通过配置中心或定时刷新更新

#### 4.5 Prompt 版本与热更新（低）
- 支持 prompt 修改后自动生效
- demo 阶段可用 `@Scheduled` 定时重载 YAML
- 生产环境可接入 Nacos / Apollo 配置中心

#### 4.6 Prompt 调试日志（中）
- DEBUG 级别打印每次对话最终组装好的完整 prompt
- 便于排查 "AI 为什么这样回答"
- 包含：system prompt、历史消息数、注入的长期记忆条数

### M5: 工具调用

#### 5.1 核心原理

**ReAct 循环**（Reasoning + Acting）：

```
用户提问
  ↓
系统把「可用工具列表」以 JSON Schema 格式注入 prompt
  ↓
LLM 第一次返回 → 不是回答，而是 tool_calls 指令
  ↓
后端解析 tool_calls → 找到对应 Java 方法 → 传入参数执行
  ↓
工具返回结果 → 再次发给 LLM（作为 assistant/tool 消息）
  ↓
LLM 第二次返回 → 基于工具结果生成最终回答
  ↓
返回给用户
```

**关键数据结构**：

注入 LLM 的工具描述（JSON Schema）：
```json
{
  "type": "function",
  "function": {
    "name": "getWeather",
    "description": "查询指定城市的天气",
    "parameters": {
      "type": "object",
      "properties": {
        "city": {"type": "string", "description": "城市名"}
      },
      "required": ["city"]
    }
  }
}
```

LLM 返回的 tool_calls：
```json
{
  "tool_calls": [{
    "id": "call_123",
    "type": "function",
    "function": {
      "name": "getWeather",
      "arguments": "{\"city\": \"北京\"}"
    }
  }]
}
```

**业界对比**：
| 框架 | 方式 |
|---|---|
| OpenAI | `functions` 参数 + `function_call` |
| Claude | `tools` + `tool_use` block |
| LangChain | `@tool` 装饰器 |
| Spring AI | `Function` 接口 / `ToolCallback` |

#### 5.2 设计细节

**模型兼容性**：智谱 GLM-4、千问均支持 OpenAI 兼容格式的 function calling，无需切换 API。

**实现分层**：
1. **注解层**：`@Tool` 标记可调用的方法，定义名称、描述
2. **注册层**：`ToolRegistry` Spring 启动时扫描所有 `@Tool`，构建 `name → ToolDefinition` 映射
3. **调用层**：`ToolExecutor` 接收 LLM 的 tool_calls，反射调用 Java 方法，返回结果
4. **对话层**：`MemoryChatService` 在 buildMessages 时注入工具列表，处理 tool → answer 的多轮流转

**防死循环**：
- 最大 tool 调用轮次：3 轮（对话层限制）
- 单轮最多调用工具数：5 个
- 工具执行异常时，把异常信息回传 LLM，让 LLM 自行处理

#### 5.3 文件规划

| 文件 | 说明 |
|---|---|
| `meet.agent.tool.Tool` | `@Tool` 注解 |
| `meet.agent.tool.ToolDefinition` | 工具元数据（name, description, parameters schema） |
| `meet.agent.tool.ToolRegistry` | 扫描注册器，Spring Bean 启动时自动收集 |
| `meet.agent.tool.ToolExecutor` | 执行器，解析 tool_calls 并反射调用 |
| `meet.agent.tool.WeatherTool` | 示例：天气查询（mock 数据） |
| `meet.agent.tool.CalculatorTool` | 示例：四则运算 |
| `meet.agent.service.ChatToolService` | 对话层工具集成，管理 tool/answer 多轮 |

### M6: RAG（检索增强生成）

#### 6.1 核心原理

RAG 解决 LLM 无法回答**私有数据**的问题（公司内部文档、个人笔记、产品手册）。核心流程：

```
文档上传 → 文本切分 → Embedding → 向量存储(Milvus)
                                              ↓
用户提问 → 查询 Embedding → 相似度检索 Top-K → 文本块注入 Prompt → LLM 生成回答
```

#### 6.2 切分策略选型

| 策略 | 优点 | 缺点 | 我们的选择 |
|---|---|---|---|
| 固定字符数 | 简单快速 | 易切断语义 | ❌ |
| 按段落 | 保持语义完整 | 长度极不均匀 | ❌ |
| **重叠滑动窗口** | 减少边界丢失，性价比高 | 存储冗余 20~50% | ✅ 采用 |
| 语义切分 | 质量最高 | 成本高速度慢 | 二期考虑 |
| Agentic 切分 | 质量最高 | 成本极高 | ❌ |

**本次实现**：`TokenTextSplitter`，chunkSize=512 token，overlap=100 token。与 LLM 上下文对齐，且通过重叠减少边界信息丢失。

#### 6.3 知识图谱（GraphRAG）说明

微软 2024 年提出的进阶方案，**不是替代传统 RAG，而是补充**：

- **原理**：LLM 提取文档中的实体（Entity）和关系（Relation），构建知识图谱；查询时做图遍历而非向量相似度检索
- **优点**：能回答全局性/跨文档关联问题（如"总结所有文档主题"、"对比 A 和 B 的观点差异"）
- **缺点**：构建成本极高（大文档需数百次 API 调用）、查询慢、增量更新困难
- **适用**：文档 > 1000 页、需要全局关联的企业级知识库
- **我们的定位**：一期传统 RAG 已够用，GraphRAG 放入二期规划

#### 6.4 业界进阶方案（二期储备）

| 方案 | 原理 | 适用场景 |
|---|---|---|
| HyDE | LLM 先生成"假设回答"，再用假设回答做向量检索，解决 query 和文档表述不一致 | 检索不准时 |
| RAPTOR | 递归摘要树：叶子是原始 chunk，父节点是子节点摘要，检索自顶向下 | 文档层级深 |
| Self-RAG | LLM 自己判断"是否需要检索"，避免过度调用 | 减少无效检索 |
| Rerank | 初筛 Top-20 → 重排序模型精排 Top-5，提高精度 | 检索质量要求高 |

#### 6.5 设计细节

**向量存储隔离**：
- 记忆向量：`agent_memory` collection（已有）
- RAG 文档向量：`agent_rag` collection（新建）
- 两ollection 物理隔离，避免检索时互相污染

**注入 Prompt 模板**：
```
以下是与用户问题相关的参考资料：
{ragContent}

请基于以上资料回答。如果资料不足以回答，请明确说明。
```

**文件规划**：

| 文件 | 说明 |
|---|---|
| `meet.agent.rag.DocumentService` | 文档上传、读取、切分 |
| `meet.agent.rag.RagVectorStore` | RAG 专用 Milvus collection 操作（与记忆隔离） |
| `meet.agent.rag.RagEngine` | 检索 + Prompt 注入 |
| `meet.agent.controller.AgentController` | 新增 `POST /agent/rag/upload` 文档上传接口 |
| `index.html` | 增加文档上传区域 |

#### 6.6 二期规划（RAG 进阶）

| 设计项 | 说明 |
|---|---|
| PDF/Word 解析 | 引入 Apache Tika 支持多格式文档 |
| 语义切分 | 用 Embedding 相似度判断语义边界 |
| HyDE | 假设文档嵌入，改善 query-document 语义偏移 |
| Rerank | 引入 cross-encoder 重排序模型 |
| GraphRAG | 实体关系提取 + 知识图谱构建 |

### M7: 结构化输出（Structured Output）

#### 7.1 核心原理

LLM 默认返回自由文本，结构化输出通过 prompt 约束 + 模型 JSON Mode，让 LLM 返回严格格式的数据（如 JSON），程序可直接消费，无需写正则解析。

**为什么需要**：
- 前端渲染卡片/表格：直接 `JSON.parse()` 渲染，不用正则提取
- 存入数据库：直接映射到 POJO 入库
- 调用下游 API：严格符合 API Schema
- 多轮对话状态机：输出 `intent: "book_flight"` 驱动流程

#### 7.2 业界做法

| 框架 | 方式 | 说明 |
|---|---|---|
| OpenAI | `response_format: {type: "json_object"}` + JSON Schema | 最成熟，强制 JSON 输出 |
| Claude | `tool_use` 或 prompt 工程 | 无原生 JSON Mode，靠提示词约束 |
| Spring AI | `.call().entity(Pojo.class)` | 自动组装 prompt + 解析 JSON → POJO |
| LangChain | `PydanticOutputParser` | Python 生态，类似 Spring AI 的 entity |

#### 7.3 设计细节

**模型兼容性**：智谱 GLM-4 和千问均支持 `response_format: {"type": "json_object"}`，与 OpenAI 兼容。

**实现方式**：
1. **Spring AI `entity()`**：读取 POJO 字段生成 JSON Schema 注入 prompt，自动解析返回（推荐）
2. **Prompt Engineering + 手动解析**：在 prompt 中明确要求 JSON 格式，后端用 Jackson 解析（兜底）

**示例场景**：电影推荐
- 输入：`推荐3部关于时间旅行的科幻电影`
- 输出：`List<MovieRecommendation>`，每个包含 title, year, director, reason

#### 7.4 文件规划

| 文件 | 说明 |
|---|---|
| `meet.agent.structured.MovieRecommendation` | 示例 POJO：电影推荐结构化数据 |
| `meet.agent.service.structured.StructuredOutputService` | 结构化输出服务，封装 `chatClient.call().entity()` |
| `meet.agent.controller.AgentController` | 新增 `POST /agent/structured/movies` 接口 |
| `index.html` | 增加结构化输出示例标签页/区域，展示 JSON 和卡片渲染 |

#### 7.5 二期规划

| 设计项 | 说明 |
|---|---|
| 动态 JSON Schema | 用户自定义输出 Schema，不硬编码 POJO |
| 嵌套结构 | 支持复杂嵌套对象（如 `Movie` 内含 `List<Actor>`） |
| Schema 校验 | 输出后用 JSON Schema 校验，不匹配时自动重试 |
| 多类型输出 | 一个接口支持多种输出类型（通过 `type` 参数切换 POJO） |

### M8: 规划与推理（ReAct）

#### 8.1 核心原理

ReAct = **Re**asoning + **Act**ing，让 LLM 进入自主迭代循环：

```
用户提问 → LLM 思考(Thought) → 决定行动(Action) → 执行工具 → 观察结果(Observation)
    ↑___________________________________________________________↓
    └────────────────── 循环直到得到最终答案 ─────────────────────┘
```

**与 M5 单次工具调用的区别**：
- M5：LLM 一次调用一个工具，直接出答案
- M8：LLM 可能调用多次工具，每次根据上一步结果决定下一步

#### 8.2 ReAct Prompt 格式

```
Question: the input question you must answer
Thought: you should always think about what to do
Action: the action to take, should be one of [getWeather, calculate]
Action Input: the input to the action (must be valid JSON)
Observation: the result of the action
... (repeat N times)
Thought: I now know the final answer
Final Answer: the final answer to the original input question
```

#### 8.3 实现细节

**手动实现 vs Spring AI 自动工具调用**：
- Spring AI 的 `ChatClient` 自动工具调用是黑盒，看不到中间步骤
- `ReActPlanner` 手动控制每一步，可记录完整推理链

**循环控制**：
- `MAX_ITERATIONS = 10`，防止死循环
- 每步解析 LLM 输出，提取 Thought/Action/Final Answer
- Action 执行后，将 Observation 加入对话历史，再次调用 LLM

**工具执行**：
- 通过 `ToolRegistry.getToolsByNames()` 获取角色绑定的工具
- 正则匹配 Action 名称，找到对应 `ToolCallback` 执行
- Action Input 必须是合法 JSON，直接传给 `tool.call(json)`

#### 8.4 文件规划

| 文件 | 说明 |
|---|---|
| `meet.agent.planner.ReActStep` | 单步记录：stepNumber, thought, action, actionInput, observation, finalAnswer |
| `meet.agent.planner.ReActResult` | 推理结果：success, finalAnswer, steps, errorMessage |
| `meet.agent.planner.ReActPlanner` | ReAct 循环引擎：构建 prompt → 调用 LLM → 解析响应 → 执行工具 → 迭代 |
| `meet.agent.controller.AgentController` | `POST /agent/react`：按角色绑定工具执行 ReAct，返回完整推理链 |
| `index.html` | sidebar「🔄 ReAct 推理」区域：输入问题 → 展示每一步 Thought/Action/Observation → Final Answer |

#### 8.5 二期规划

| 设计项 | 说明 |
|---|---|
| 子任务分解 | `TaskPlanner` 将复杂任务拆分为子任务列表，每个子任务独立 ReAct |
| 反射机制 | LLM 评估自己上一步推理是否正确，错误时回溯重试 |
| 记忆注入 ReAct | ReAct 循环中注入长期记忆，让推理基于用户历史偏好 |
| 并行 ReAct | 无依赖的子任务并行执行（结合 M10 DAG） |

### M9: 多 Agent 协作
- `Agent` 实体：role, systemPrompt, tools, model
- `AgentTeam` 编排多个 Agent
- `DelegationAdvisor`：Agent 间任务委托
- 参考 CrewAI 的角色+任务模型

### M10: 工作流编排（DAG + 虚拟线程）

#### 10.1 为什么需要 DAG

当前调用链路是串行的：

```
用户提问 → 记忆检索 → RAG检索 → 组装Prompt → LLM → 保存记忆
```

当链路扩展到 M7/M8 后，多个 I/O 操作（Redis、Milvus、外部 API）之间无依赖，串行执行浪费大量等待时间。DAG 编排可以将无依赖节点并行化，显著降低延迟。

#### 10.2 DAG 节点设计

```
                    ┌→ [MemoryRetrieveNode] 记忆检索(Redis)
                    │
[StartNode] ────────┼→ [RagRetrieveNode]   RAG检索(Milvus)
                    │
                    └→ [IntentNode]        意图识别(LLM)
                               │
                               ↓
                    [PromptBuildNode]      组装Prompt
                               │
                               ↓
                    [LlmCallNode]          LLM调用
                               │
                               ↓
                    [SaveMemoryNode]       保存记忆(Redis+Milvus)
                               │
                               ↓
                    [SummaryNode]          摘要生成(异步)
```

**节点类型**：

| 节点 | 职责 | 输入 | 输出 |
|---|---|---|---|
| `StartNode` | 接收用户请求 | `UserRequest` | - |
| `MemoryRetrieveNode` | 短期记忆检索 | `sessionId` | `List<Message>` |
| `RagRetrieveNode` | 文档向量检索 | `query` | `List<String>` |
| `IntentNode` | 用户意图识别 | `query` | `IntentResult` |
| `PromptBuildNode` | 组装完整 prompt | 上游所有节点输出 | `List<Message>` |
| `LlmCallNode` | 调用 LLM | `List<Message>` | `String reply` |
| `SaveMemoryNode` | 保存短期+长期记忆 | `sessionId, messages` | `void` |
| `SummaryNode` | 触发摘要生成(异步) | `sessionId` | `void` |

#### 10.3 虚拟线程（Java 21 Virtual Threads）

**配置**（已完成）：
```yaml
spring:
  threads:
    virtual:
      enabled: true
```

**为什么用虚拟线程**：
- Agent 调用链路是 I/O 密集型（Redis、Milvus、LLM API 均为网络调用）
- 虚拟线程创建成本极低（~1KB 栈 vs 平台线程 ~1MB），可轻松创建数万个
- 阻塞时自动让出平台线程，不占用 OS 线程资源
- Spring Boot 3.2 + Tomcat 已原生支持：每个请求自动运行在虚拟线程上

**DAG 执行与虚拟线程结合**：
```java
// 并行执行无依赖节点
CompletableFuture<List<Message>> memoryFuture = CompletableFuture
    .supplyAsync(() -> memoryRetrieveNode.execute(ctx), virtualThreadExecutor);

CompletableFuture<List<String>> ragFuture = CompletableFuture
    .supplyAsync(() -> ragRetrieveNode.execute(ctx), virtualThreadExecutor);

// 等待所有前置节点完成
CompletableFuture.allOf(memoryFuture, ragFuture).join();

// 组装 prompt（依赖上游全部输出）
PromptBuildNode.execute(ctx, memoryFuture.join(), ragFuture.join());
```

#### 10.4 文件规划

| 文件 | 说明 |
|---|---|
| `meet.agent.workflow.WorkflowNode` | DAG 节点接口，`execute(Context)` |
| `meet.agent.workflow.WorkflowEngine` | DAG 执行引擎，拓扑排序 + 虚拟线程调度 |
| `meet.agent.workflow.nodes.*` | 各业务节点实现 |
| `meet.agent.workflow.ChatWorkflow` | 对话主流程的 DAG 定义 |

#### 10.5 二期触发条件

当前链路短，串行够用。当满足以下任一条件时启动 DAG 重构：
- 单次对话涉及 ≥3 个可并行 I/O 操作
- P99 延迟 > 2 秒且 CPU 利用率 < 30%（I/O 等待瓶颈）
- 引入多 Agent 协作（M9），需要跨 Agent 并行调用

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
