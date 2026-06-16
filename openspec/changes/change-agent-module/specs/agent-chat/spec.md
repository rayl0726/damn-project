# Agent 平台规范

AI Agent 平台，参考 LangChain、CrewAI、AutoGen、Dify 等主流框架，按模块化方式逐步建设完整的 Agent 基础设施。

---

## 模块清单与优先级

### Phase 1: 基础引擎（已完成）
- **M1: LLM 对话引擎** — 多厂商模型接入，统一 `ChatProvider` 接口
- **M2: 流式输出 (Streaming)** — SSE 实时返回，支持打字机效果

### Phase 2: 记忆与上下文（进行中）
- **M3: 记忆系统 (Memory)** — 短期对话历史（Redis）+ 长期向量记忆（向量数据库）
- **M4: Prompt 管理** — 系统提示词模板、角色定义、动态 Prompt 组装

### Phase 3: 工具与知识
- **M5: 工具调用 (Tool Calling)** — 让 AI 调用外部 API / 自定义函数（`@Tool` 注解）
- **M6: RAG (检索增强生成)** — 向量数据库（Milvus / Chroma / PGVector）+ 文档切分 + 检索召回

### Phase 4: 高级能力
- **M7: 结构化输出 (Structured Output)** — JSON Schema / POJO 映射，强制模型输出结构化数据
- **M8: 规划与推理 (Planning / ReAct)** — 思维链 (CoT)、思维树 (ToT)、ReAct 循环（观察→推理→行动）

### Phase 5: 协作与编排
- **M9: 多 Agent 协作 (Multi-Agent)** — 多角色 Agent 编排，任务委托与交接
- **M10: 工作流编排 (Workflow)** — DAG / 状态机驱动的复杂任务流水线

### Phase 6: 生产保障
- **M11: Guardrails / 安全护栏** — 输入输出校验、敏感词过滤、迭代上限、成本封顶
- **M12: 观测与评估 (Observability)** — 对话日志、Token 消耗统计、Tracing、用户反馈收集

---

## Requirements

### Requirement: M1 — LLM 对话引擎
- The system SHALL support chat via HTTP POST `/agent/chat`.
- The system SHALL accept a `message` field containing the user's input.
- The system SHALL accept a `provider` integer field to select the AI model vendor.
- The system SHALL return the AI response in a unified JSON format.

### Requirement: M2 — 流式输出
- The system SHALL support SSE endpoint `GET /agent/chat/stream`.
- The system SHALL stream token-by-token response to the client.

### Requirement: M3 — 记忆系统

#### 短期记忆（Redis）
- The system SHALL store conversation history in Redis per `sessionId`.
- The system SHALL use Redis List structure (`LPUSH` + `LTRIM`) to keep the most recent **20 messages** (configurable).
- The system SHALL enforce a **token ceiling** (default 8k tokens) for short-term memory; when exceeded, oldest messages SHALL be dropped.
- The system SHALL set a TTL (default 24 hours) on short-term memory keys to avoid unbounded growth.

#### 长期记忆（向量数据库）
- The system SHALL persist conversation turns as vector embeddings for semantic retrieval.
- The system SHALL retrieve top-K (default 5) relevant historical turns via vector similarity search.
- The system SHALL support pluggable vector stores: **PgVector** (recommended for simplicity) or **Qdrant** (recommended for performance).

#### 记忆注入策略
- The system SHALL inject short-term memory (recent N messages) into every prompt.
- The system SHALL inject long-term memory (top-K vector retrieval) only when the user query is semantically similar to past conversations.
- The system SHALL ensure memory isolation: one session cannot access another session's history.

#### 向量数据库选型约束
- PgVector: preferred when PostgreSQL is already in use; zero additional infra; good for <10M vectors.
- Qdrant: preferred when high throughput or standalone deployment is needed; Docker single-node; Rust-based.
- Milvus: reserved for large-scale distributed scenarios (billions of vectors); heavier ops overhead.
- Chroma: not recommended for Java/Spring Boot stacks (Python-native, weak Java SDK).

#### 生产风险约束
- The system SHALL prevent context window overflow by enforcing token limits on injected memory.
- The system SHALL provide a mechanism to clear/reset session memory on demand.
- The system SHALL handle Redis failures gracefully (degrade to in-memory or no-memory mode).

### Requirement: M4 — Prompt 管理
- The system SHALL support configurable system prompts per agent/role.
- The system SHALL support prompt templates with variable substitution.

### Requirement: M5 — 工具调用
- The system SHALL allow registering Java methods as tools via `@Tool` annotation.
- The system SHALL let the LLM decide when to invoke a tool based on the user query.
- The system SHALL feed tool execution results back into the LLM for final response generation.

### Requirement: M6 — RAG
- The system SHALL support document ingestion (txt, pdf, md).
- The system SHALL chunk documents and store embeddings in a vector database.
- The system SHALL retrieve top-K relevant chunks and inject them into the prompt.

### Requirement: M7 — 结构化输出
- The system SHALL support defining output schemas (JSON Schema or Java class).
- The system SHALL parse LLM output into structured objects automatically.

### Requirement: M8 — 规划与推理
- The system SHALL support ReAct loop: Observation → Thought → Action.
- The system SHALL support sub-task decomposition for complex queries.

### Requirement: M9 — 多 Agent 协作
- The system SHALL support defining multiple agents with distinct roles.
- The system SHALL support agent-to-agent task delegation and handoff.

### Requirement: M10 — 工作流编排
- The system SHALL support defining workflows as DAGs or state machines.
- The system SHALL support conditional branching and parallel execution.

### Requirement: M11 — Guardrails
- The system SHALL validate user input against predefined rules.
- The system SHALL filter sensitive content in LLM output.
- The system SHALL enforce max iteration count and token cost ceiling.

### Requirement: M12 — 观测与评估
- The system SHALL log all LLM interactions (input, output, tokens, latency).
- The system SHALL expose metrics endpoint for monitoring.
- The system SHALL collect user feedback (thumbs up/down) for continuous improvement.
