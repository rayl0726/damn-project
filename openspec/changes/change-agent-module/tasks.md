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

#### 3.3 记忆注入与 API 改造
- [x] 3.3.1 创建 `MemoryChatService` 组合短期 + 长期记忆
- [x] 3.3.2 在 `ChatProvider.chat()` 和 `.stream()` 中注入历史消息
- [x] 3.3.3 `AgentController` 接口新增 `sessionId` 字段（可选，默认生成 UUID）
- [x] 3.3.4 前端页面新增 `sessionId` 管理和"新会话"按钮
- [x] 3.3.5 本地验证：同一 session 多轮对话能记住上文
- [x] 3.3.6 本地验证：跨 session 记忆隔离正常

### M4: Prompt 管理
- [ ] 4.1 创建 `PromptTemplate` 类（支持 `{变量}` 替换）
- [ ] 4.2 创建 `AgentRole` 枚举/配置（定义系统提示词，如 `default`, `coder`, `analyst`）
- [ ] 4.3 `AgentController.chat()` 新增可选 `role` 字段
- [ ] 4.4 在 `ChatProvider.chat()` 中根据 `role` 拼接 system prompt
- [ ] 4.5 本地验证：不同 role 的回复风格不同

---

## Phase 3: 工具与知识

### M5: 工具调用 (Tool Calling)
- [ ] 5.1 创建 `@Tool` 注解（`description` 属性）
- [ ] 5.2 创建 `ToolRegistry` 类（扫描并注册所有 `@Tool` 方法）
- [ ] 5.3 实现示例工具：`WeatherTool.getWeather(String city)`
- [ ] 5.4 实现示例工具：`CalculatorTool.calculate(String expression)`
- [ ] 5.5 在 `ChatProvider` 中集成 `ToolCallingAdvisor`
- [ ] 5.6 `AgentController` 新增 `POST /agent/tool/test` 接口（手动触发工具）
- [ ] 5.7 本地验证：AI 能自动调用天气/计算器工具并返回结果

### M6: RAG (检索增强生成)
- [ ] 6.1 引入向量数据库依赖（Chroma Java Client 或 `spring-ai-chroma-store`）
- [ ] 6.2 引入文档解析依赖（Apache Tika）
- [ ] 6.3 创建 `DocumentService` 类（上传、解析、切分文档）
- [ ] 6.4 创建 `VectorStoreService` 类（文档 Embedding + 存储到向量库）
- [ ] 6.5 创建 `RagEngine` 类（接收 query → Embedding → 检索 top-K → 注入 prompt）
- [ ] 6.6 `AgentController` 新增 `POST /agent/rag/upload`（文档上传）
- [ ] 6.7 `AgentController.chat()` 新增可选 `useRag` 字段
- [ ] 6.8 本地验证：上传文档后，相关问题能引用文档内容回答

---

## Phase 4: 高级能力

### M7: 结构化输出 (Structured Output)
- [ ] 7.1 创建示例 POJO（如 `MovieRecommendation`）
- [ ] 7.2 `AgentController` 新增 `POST /agent/structured` 接口（指定输出类名）
- [ ] 7.3 使用 Spring AI `.call().entity(Pojo.class)` 实现
- [ ] 7.4 本地验证：AI 返回严格符合 JSON Schema 的结构化数据

### M8: 规划与推理 (Planning / ReAct)
- [ ] 8.1 创建 `ReActPlanner` 类（管理 Observation → Thought → Action 循环）
- [ ] 8.2 定义 `PlanStep` 实体（stepId, description, status, result）
- [ ] 8.3 创建 `TaskPlanner` 类（将复杂任务拆分为子任务列表）
- [ ] 8.4 `AgentController` 新增 `POST /agent/plan` 接口（输入任务，返回执行计划）
- [ ] 8.5 实现迭代上限（默认 maxIterations=10，防死循环）
- [ ] 8.6 本地验证：复杂任务（如"查天气并计算穿衣指数"）能被拆解为多步执行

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
