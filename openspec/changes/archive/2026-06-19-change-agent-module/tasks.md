# Tasks: AI Agent 平台

## Phase 1: 基础引擎（已完成）

### M1: LLM 对话引擎
- [x] 1.1 在根 `pom.xml` 新增 `agent-module` 模块
- [x] 1.2 创建 `agent-module/pom.xml`（Spring Boot 3.2 + Spring AI 1.0.0）
- [x] 1.3 创建 `AgentApplication.java`（Spring Boot 启动类，端口 8081）
- [x] 1.4 创建 `ChatProvider.java` 接口（多厂商抽象）
- [x] 1.5 创建 `ZhipuChatProvider.java`（智谱，Spring AI ChatClient）
- [x] 1.6 创建 `QwenChatProvider.java`（千问，Spring AI ChatClient）
- [x] 1.7 创建 `ChatProviderFactory.java`（自动路由）
- [x] 1.8 创建 `AgentController.java`（`POST /agent/chat`、`GET /agent/health`）
- [x] 1.9 配置 `application.yml`（智谱/千问 API Key、Base URL、Model）
- [x] 1.10 本地启动验证，真实 Key 调通智谱接口

### M2: 流式输出 (Streaming)
- [x] 2.1 在 `ChatProvider` 接口新增 `stream(String message)` 方法（返回 `Flux<String>`）
- [x] 2.2 `ZhipuChatProvider` 实现 `stream()`（调用 `chatClient.prompt().user().stream().content()`）
- [x] 2.3 `QwenChatProvider` 实现 `stream()`
- [x] 2.4 `AgentController` 新增 `GET /agent/chat/stream`（SSE，`SseEmitter` 实现）
- [x] 2.5 前端页面 `index.html`（Vue 3 CDN + 原生 SSE 消费）
- [x] 2.6 修复 TCP 分包断行、Vue Proxy 响应式、`data:` 空格兼容等问题
- [x] 2.7 本地启动验证流式输出正常

---

## Phase 2: 记忆与上下文（进行中）

### M3: 记忆系统 (Memory)

#### 3.1 短期记忆（Redis）
- [x] 3.1.1 引入 `spring-boot-starter-data-redis` 依赖
- [x] 3.1.2 创建 `ShortTermMemory` 接口（`addMessage`, `getMessages`, `clear`, `trim`）
- [x] 3.1.3 创建 `RedisShortTermMemory` 实现（Redis List + LTRIM + TTL）
- [x] 3.1.4 配置 Redis 连接（`application.yml`）
- [x] 3.1.5 实现 Token 上限控制（默认 8k tokens，超限丢弃旧消息）
- [ ] 3.1.6 降级策略：Redis 不可用时自动降级为 `InMemoryShortTermMemory`

#### 3.2 长期记忆（向量数据库）
- [x] 3.2.1 向量数据库选型确认（Milvus，用于学习生产环境分布式场景）
- [x] 3.2.2 引入对应向量库依赖（`milvus-sdk-java` v2.5.4）
- [x] 3.2.3 创建 `VectorMemoryStore` 接口（`save`, `search`, `clear`）
- [x] 3.2.4 实现向量存储适配器（`MilvusVectorStore`）
- [x] 3.2.5 集成 Embedding API（智谱 API，维度 2048）
- [x] 3.2.6 实现相似度阈值过滤（默认 < 0.7 的结果丢弃）
- [x] 3.2.7 实现记忆摘要/压缩（阈值 15 条触发，异步压缩最早 5 条到 Milvus）
- [x] 3.2.8 实现跨 session 长期记忆（摘要存为 global，检索同时查 session + global）
- [x] 3.2.9 实现 Redis 故障降级（本地 ConcurrentHashMap 缓存，异常自动切换）
- [x] 3.2.10 实现记忆去重（Milvus 插入前检查相似度 ≥ 0.95 则跳过）
- [x] 3.2.11 实现用户反馈标记（Redis Set 存储 down，检索时过滤，前端 👍/👎）

#### 3.3 记忆注入与 API 改造
- [x] 3.3.1 创建 `MemoryChatService` 组合短期 + 长期记忆
- [x] 3.3.2 在 `ChatProvider.chat()` 和 `.stream()` 中注入历史消息
- [x] 3.3.3 `AgentController` 接口新增 `sessionId` 字段（可选，默认生成 UUID）
- [x] 3.3.4 前端页面新增 `sessionId` 管理和"新会话"按钮
- [x] 3.3.5 本地验证：同一 session 多轮对话能记住上文
- [x] 3.3.6 本地验证：跨 session 记忆隔离正常

### M4: Prompt 管理
- [x] 4.1 创建 `PromptTemplate` 类（支持 `{变量}` 替换），`MemoryChatService` 接入替换硬编码 system prompt
- [x] 4.2 创建 `AgentRoleConfig` 配置类，从 `application.yml` 加载角色 system prompt（default/coder/translator）
- [x] 4.3 `AgentController.chat()` 和 `stream()` 新增 `role` 字段，透传到 `MemoryChatService`
- [x] 4.4 `MemoryChatService.buildMessages()` 根据 `role` 注入对应 system prompt，与长期记忆共存
- [x] 4.5 前端增加角色切换下拉框，session-info 显示当前角色，本地验证不同 role 回复风格不同
- [x] 4.6 `MemoryChatService.buildMessages()` 增加 DEBUG 日志，记录 prompt 组装详情

---

## Phase 3: 工具与知识

### M5: 工具调用 (Tool Calling)
- [x] 5.1 创建 `FunctionToolCallback` bean：`WeatherTool`（`getWeather`：查询城市天气，Mock 数据）
- [x] 5.2 创建 `FunctionToolCallback` bean：`CalculatorTool`（`calculate`：四则运算）
- [x] 5.3 创建 `ToolRegistry`（收集 Spring 容器中所有 `ToolCallback`，提供查询接口）
- [x] 5.4 `ChatProvider` 接口新增 `chat(..., List<ToolCallback>)` 和 `stream(..., List<ToolCallback>)`，智谱/千问实现
- [x] 5.5 `MemoryChatService.chat()` 和 `stream()` 集成工具调用（有工具时自动传入）
- [ ] 5.6 `AgentController` 新增 `POST /agent/tool/test` 接口（手动触发工具）—— demo 暂不需要
- [x] 5.7 本地验证：AI 能自动调用天气/计算器工具并返回结果
- [x] 5.8 角色-工具绑定：`AgentRoleConfig.RoleDefinition` 增加 `tools` 字段，`application.yml` 按角色配置可用工具
- [x] 5.9 `ToolRegistry.getToolsByNames()` 按名称过滤工具，`MemoryChatService` 按当前角色传入工具子集

### M6: RAG（检索增强生成）
- [x] 6.1 创建 `DocumentService`：重叠滑动窗口切分（chunkSize=512，overlap=100），按段落→句子→固定长度三级策略
- [x] 6.2 创建 `RagVectorStore`：RAG 专用 Milvus collection（`agent_rag`），与记忆 collection 物理隔离
- [x] 6.3 创建 `RagEngine`：检索 Top-K 文档块，按模板组装成参考资料文本
- [x] 6.4 `MemoryChatService.buildMessages()` 集成 RAG：检索 → 注入 system message → 参与 token 预算
- [x] 6.5 `AgentController` 新增 `POST /agent/rag/upload` 文档上传接口
- [x] 6.6 前端 sidebar 增加知识库上传区域（textarea + 上传按钮 + 状态提示）
- [x] 6.7 本地验证：上传文档后，相关问题引用文档内容回答
- [ ] 6.8 PDF/Word 多格式解析（二期：引入 Apache Tika）

---

## Phase 4: 高级能力

### M7: 结构化输出 (Structured Output)
- [x] 7.1 创建示例 POJO：`MovieRecommendation`（title, year, director, reason）
- [x] 7.2 创建 `StructuredOutputService`：Prompt Engineering 约束 JSON 格式 + Jackson 反序列化（兼容智谱/千问）
- [x] 7.3 `AgentController` 新增 `POST /agent/structured/movies` 接口
- [x] 7.4 前端 sidebar 增加结构化输出区域：输入查询 → 卡片渲染电影推荐结果
- [x] 7.5 本地验证：AI 返回严格符合 JSON 格式的结构化数据，前端正确渲染卡片

### M8: 规划与推理 (Planning / ReAct)
- [x] 8.1 创建 `ReActStep`：记录单步 Thought/Action/Observation/FinalAnswer
- [x] 8.2 创建 `ReActResult`：包含最终答案和完整推理步骤列表
- [x] 8.3 创建 `ReActPlanner`：手动实现 ReAct 循环，Prompt Engineering 驱动 LLM 按格式输出
- [x] 8.4 `AgentController` 新增 `POST /agent/react` 接口，按角色绑定工具执行 ReAct
- [x] 8.5 实现迭代上限 `MAX_ITERATIONS = 10`，防止死循环
- [x] 8.6 前端 sidebar 增加「🔄 ReAct 推理」区域：展示每一步 Thought/Action/Observation 和 Final Answer
- [x] 8.7 本地验证：多步推理场景（如"查两城市天气并比较"）能被拆解为多步执行

---

## Phase 5: 协作与编排

### M9: 多 Agent 协作 (Multi-Agent)
- [ ] 9.1 创建 `AgentDefinition` 实体（id, name, role, systemPrompt, model, tools）
- [ ] 9.2 创建 `AgentTeam` 类（管理多个 Agent 的协作流程）
- [ ] 9.3 实现 Agent 间任务委托（一个 Agent 将子任务交给另一个 Agent）
- [ ] 9.4 `AgentController` 新增 `POST /agent/team/chat` 接口
- [ ] 9.5 本地验证：研究员 Agent + 写手 Agent 协作生成报告

### M10: 工作流编排 (Workflow)
- [ ] 10.1 创建 `WorkflowDefinition` 实体（DAG / 状态机定义）
- [ ] 10.2 创建 `WorkflowNode` 实体（类型：llm / tool / condition / parallel）
- [ ] 10.3 创建 `WorkflowEngine` 类（解析 DAG 并执行）
- [ ] 10.4 `AgentController` 新增 `POST /agent/workflow/execute` 接口
- [ ] 10.5 本地验证：预定义工作流（如"数据查询→分析→生成图表→发送邮件"）能自动执行

---

## Phase 6: 生产保障

### M11: Guardrails / 安全护栏
- [ ] 11.1 创建 `InputValidator` 类（正则/关键词过滤）
- [ ] 11.2 创建 `OutputFilter` 类（敏感词检测，替换为 ***）
- [ ] 11.3 在 `AgentController` 中统一接入 InputValidator 和 OutputFilter
- [ ] 11.4 实现迭代上限（ReAct / 工具调用循环 maxIterations）
- [ ] 11.5 实现 Token 消耗上限告警
- [ ] 11.6 本地验证：敏感输入被拦截，敏感输出被过滤

### M12: 观测与评估 (Observability)
- [ ] 12.1 创建 `ConversationLog` 实体（记录每次 LLM 交互）
- [ ] 12.2 创建 `ConversationLogRepository`（JPA 存储）
- [ ] 12.3 在 `ChatProvider.chat()` 中拦截并记录输入/输出/Token 数/延迟
- [ ] 12.4 接入 Micrometer Metrics（token 数、延迟、成功率）
- [ ] 12.5 `AgentController` 新增 `POST /agent/feedback`（thumbs up/down）
- [ ] 12.6 本地验证：对话有日志，指标可查询，反馈可提交

---

## 当前进度

| 模块 | 状态 |
|------|------|
| M1 LLM 对话引擎 | 已完成 |
| M2 流式输出 | 已完成 |
| M3 记忆系统 | 部分完成（核心功能已实现，缺 Token 上限、相似度阈值、降级策略等） |
| M4 Prompt 管理 | 待开发 |
| M5 工具调用 | 待开发 |
| M6 RAG | 待开发 |
| M7 结构化输出 | 待开发 |
| M8 规划与推理 | 待开发 |
| M9 多 Agent 协作 | 待开发 |
| M10 工作流编排 | 待开发 |
| M11 Guardrails | 待开发 |
| M12 观测与评估 | 待开发 |
