# AI Agent 平台

AI Agent 基础设施平台，提供多厂商 LLM 接入、记忆系统、工具调用、RAG 检索增强、ReAct 推理、工作流编排、安全护栏与观测评估等核心能力。

---

## 模块清单

| 模块 | 说明 | 状态 |
|---|---|---|
| M1: LLM 对话引擎 | 多厂商模型统一接入（智谱/千问） | 已完成 |
| M2: 流式输出 | SSE 实时流式返回 | 已完成 |
| M3: 记忆系统 | 短期记忆（Redis）+ 长期向量记忆（Milvus） | 已完成 |
| M4: Prompt 管理 | 模板引擎 + 角色配置 | 已完成 |
| M5: 工具调用 | Function Calling，角色-工具绑定 | 已完成 |
| M6: RAG 检索增强 | 文档切分 + 向量检索 + Prompt 注入 | 已完成 |
| M7: 结构化输出 | JSON Schema / POJO 映射 | 已完成 |
| M8: ReAct 规划与推理 | Thought → Action → Observation 循环 | 已完成 |
| M10: DAG 工作流编排 | 并行 I/O + 虚拟线程 | 已完成 |
| M11: Guardrails 安全护栏 | 输入校验 + 输出过滤 | 已完成 |
| M12: 观测与评估 | 内存指标 + 监控页面 | 已完成 |

---

## Requirements

### Requirement: M1 — LLM 对话引擎

- The system SHALL support chat via HTTP POST `/agent/chat`.
- The system SHALL accept a `message` field containing the user's input.
- The system SHALL accept a `provider` integer field (`1`=智谱, `2`=千问) to select the AI model vendor.
- The system SHALL accept an optional `sessionId` field; if omitted, a UUID SHALL be generated automatically.
- The system SHALL accept an optional `role` field (e.g., `default`, `coder`, `translator`) to select agent persona.
- The system SHALL return the AI response in a unified JSON format: `{ sessionId, provider, role, reply }`.
- The system SHALL provide a `ChatProvider` abstraction to unify multi-vendor implementations.
- The system SHALL route to the correct provider via `ChatProviderFactory` based on the `provider` code.

#### Scenario: 正常对话

- GIVEN a POST request to `/agent/chat` with `{ "message": "你好", "provider": 1 }`
- WHEN the system processes the request
- THEN the response SHALL contain a non-empty `reply` field
- AND the response SHALL contain a generated `sessionId`

#### Scenario: 指定角色对话

- GIVEN a POST request with `{ "message": "写一个快速排序", "provider": 1, "role": "coder" }`
- WHEN the system processes the request
- THEN the response SHALL contain code-oriented content in the `reply` field

---

### Requirement: M2 — 流式输出

- The system SHALL support SSE endpoint `GET /agent/chat/stream`.
- The system SHALL accept query parameters: `message`, `sessionId`, `provider`, `role`.
- The system SHALL stream token-by-token response to the client via `SseEmitter`.
- The system SHALL handle connection errors gracefully without crashing the stream.

#### Scenario: 流式对话

- GIVEN a GET request to `/agent/chat/stream?message=你好&provider=1`
- WHEN the client consumes the SSE stream
- THEN the client SHALL receive multiple `data:` events containing incremental text

---

### Requirement: M3 — 记忆系统

#### 短期记忆（Redis）

- The system SHALL store conversation history in Redis per `sessionId`.
- The system SHALL use Redis List structure (`LPUSH` + `LTRIM`) to keep the most recent **20 messages** (configurable via `agent.memory.max-messages`).
- The system SHALL enforce a **token ceiling** (default 8k tokens) for short-term memory; when exceeded, oldest messages SHALL be dropped.
- The system SHALL set a TTL (default 24 hours) on short-term memory keys to avoid unbounded growth.
- The system SHALL gracefully degrade to an in-memory `ConcurrentHashMap` when Redis is unavailable, ensuring conversation continuity.

#### 长期记忆（向量数据库）

- The system SHALL persist conversation turns as vector embeddings for semantic retrieval.
- The system SHALL store vectors in a dedicated Milvus collection (`agent_memory`).
- The system SHALL retrieve top-K (default 3) relevant historical turns via vector similarity search.
- The system SHALL filter results by `session_id` to ensure session isolation.
- The system SHALL discard results with similarity score below the threshold (default 0.7).
- The system SHALL deduplicate memories: if a new memory's similarity to an existing one is ≥ 0.95, it SHALL be skipped.
- The system SHALL support cross-session global memories: conversation summaries SHALL be stored with `session_id='global'` and retrieved alongside session-specific memories.
- The system SHALL trigger asynchronous summarization when short-term memory exceeds 15 messages, compressing the oldest 5 into a summary stored in Milvus.

#### 用户反馈

- The system SHALL allow users to mark memories as low-quality (thumbs down) via `/agent/feedback`.
- The system SHALL exclude down-voted memories from future retrieval.

#### 记忆注入

- The system SHALL inject short-term memory (recent N messages) into every prompt.
- The system SHALL inject long-term memory (top-K vector retrieval) into the system message when relevant.
- The system SHALL ensure memory isolation: one session cannot access another session's history.

#### Scenario: 多轮记忆

- GIVEN a session with previous messages stored in Redis and Milvus
- WHEN the user sends a follow-up question referencing prior context
- THEN the system SHALL recall relevant history and generate a contextually coherent reply

---

### Requirement: M4 — Prompt 管理

- The system SHALL support configurable system prompts per agent role.
- The system SHALL support prompt templates with `{variable}` placeholder substitution via `PromptTemplate`.
- The system SHALL load role definitions (name, systemPrompt, tools) from `application.yml`.
- The system SHALL fallback to the `default` role if the requested role is not found.
- The system SHALL inject the role's system prompt at the beginning of every conversation's message list.
- The system SHALL log the assembled prompt at DEBUG level for troubleshooting.

#### Scenario: 角色切换

- GIVEN roles `default`, `coder`, `translator` configured in `application.yml`
- WHEN the user sends a request with `role=coder`
- THEN the system SHALL inject the coder's system prompt (e.g., "You are a code expert...")

---

### Requirement: M5 — 工具调用

- The system SHALL allow registering Spring `ToolCallback` beans as executable tools.
- The system SHALL collect all tools via `ToolRegistry` at runtime.
- The system SHALL let the LLM decide when to invoke a tool based on the user query.
- The system SHALL feed tool execution results back into the LLM for final response generation.
- The system SHALL support role-based tool binding: each role SHALL have a configurable subset of available tools.
- The system SHALL provide built-in tools: `WeatherTool` (mock weather query) and `CalculatorTool` (arithmetic operations).
- The system SHALL handle tool execution errors gracefully, returning error messages to the LLM instead of crashing.

#### Scenario: 天气查询

- GIVEN a user asks "北京天气怎么样"
- WHEN the LLM decides to call `getWeather` with argument `{"city": "北京"}`
- THEN the system SHALL execute the tool and return the weather result to the LLM
- AND the final reply SHALL contain weather information

---

### Requirement: M6 — RAG 检索增强

- The system SHALL support document ingestion via HTTP POST `/agent/rag/upload`.
- The system SHALL chunk documents using an overlapping sliding window strategy (chunkSize=512, overlap=100).
- The system SHALL store document chunks as embeddings in a dedicated Milvus collection (`agent_rag`), physically isolated from memory vectors.
- The system SHALL retrieve top-K relevant chunks based on the user's query.
- The system SHALL inject retrieved content into the system message as reference material.
- The system SHALL participate in token budget calculation to prevent prompt overflow.

#### Scenario: 文档问答

- GIVEN a document about "Spring Boot 虚拟线程" has been uploaded
- WHEN the user asks "什么是虚拟线程"
- THEN the system SHALL retrieve relevant chunks from the document
- AND the reply SHALL reference concepts from the uploaded document

---

### Requirement: M7 — 结构化输出

- The system SHALL support defining output schemas via Java POJOs.
- The system SHALL constrain the LLM to return valid JSON matching the schema via prompt engineering.
- The system SHALL parse LLM output into structured objects using Jackson.
- The system SHALL be compatible with both 智谱 and 千问 models.

#### Scenario: 电影推荐

- GIVEN a POST request to `/agent/structured/movies` with `{ "query": "推荐科幻电影" }`
- WHEN the system processes the request
- THEN the response SHALL be a JSON array of `MovieRecommendation` objects with fields `title`, `year`, `director`, `reason`

---

### Requirement: M8 — ReAct 规划与推理

- The system SHALL support multi-step reasoning via ReAct loop: Thought → Action → Observation.
- The system SHALL expose `POST /agent/react` for explicit ReAct execution.
- The system SHALL bind tools to the ReAct planner based on the user's role.
- The system SHALL enforce a maximum iteration limit (default 10) to prevent infinite loops.
- The system SHALL detect dead-loop scenarios: if the same action fails consecutively 2 times, the system SHALL force the LLM to output `Final Answer`.
- The system SHALL return the complete reasoning chain (`steps`) alongside the `finalAnswer`.
- The system SHALL handle cases where no tools are bound by allowing the LLM to directly output `Final Answer`.

#### Scenario: 多步推理

- GIVEN a user asks "北京和上海哪个天气更适合户外运动"
- WHEN the system executes ReAct
- THEN the system SHALL perform multiple steps: query Beijing weather → query Shanghai weather → compare → recommend
- AND the response SHALL contain all intermediate steps and a final recommendation

---

### Requirement: M10 — DAG 工作流编排

- The system SHALL parallelize independent I/O operations using `CompletableFuture`.
- The system SHALL execute the chat pipeline with virtual threads (Java 21) enabled.
- The system SHALL parallelize: long-term memory retrieval, short-term memory retrieval, and RAG retrieval in Phase 1.
- The system SHALL block on all parallel Phase 1 operations before proceeding to prompt assembly and LLM call in Phase 2.
- The system SHALL handle failures in parallel nodes gracefully, returning empty results instead of failing the entire request.

#### Scenario: 并行检索

- GIVEN a chat request requiring Redis history, Milvus long-term memory, and RAG document retrieval
- WHEN the system processes the request
- THEN all three retrievals SHALL execute concurrently
- AND the total latency SHALL be close to the slowest single retrieval rather than the sum

---

### Requirement: M11 — Guardrails 安全护栏

#### 输入校验

- The system SHALL validate all user input via `InputValidator` before processing.
- The system SHALL reject input exceeding the maximum length (default 10,000 characters).
- The system SHALL detect and block SQL injection patterns.
- The system SHALL detect and block XSS attack patterns.
- The system SHALL detect and block command injection patterns.
- The system SHALL detect and block sensitive political keywords.
- The system SHALL return a clear rejection message with the `blocked: true` flag when input is invalid.

#### 输出过滤

- The system SHALL filter sensitive keywords from LLM output via `OutputFilter`.
- The system SHALL replace sensitive words with `***`.
- The system SHALL support configurable sensitive word lists via `application.yml`.

#### 迭代限制

- The system SHALL enforce `MAX_ITERATIONS = 10` for ReAct loops.

#### Scenario: 敏感输入拦截

- GIVEN a chat request with `message` containing a sensitive political keyword
- WHEN the system processes the request
- THEN the response SHALL have `blocked: true` and an error message explaining the rejection

---

### Requirement: M12 — 观测与评估

- The system SHALL collect runtime metrics in memory: total requests, success count, failure count, blocked count.
- The system SHALL record per-request latency and calculate AVG / P50 / P95 / P99 percentiles.
- The system SHALL track endpoint-level counters (`chat`, `stream`, `react`, etc.).
- The system SHALL track provider-level counters (`zhipu`, `qwen`).
- The system SHALL track Guardrails statistics: input blocked count, output filtered count.
- The system SHALL track ReAct statistics: average steps per inference.
- The system SHALL expose metrics via `GET /agent/monitor/stats`.
- The system SHALL provide a web-based monitoring dashboard at `/monitor.html` with auto-refresh (5s interval).
- The monitoring dashboard SHALL display: key metric cards, endpoint distribution charts, latency distribution charts, provider distribution charts, status distribution charts, and error detail tables.

#### Scenario: 监控数据查询

- GIVEN multiple chat and react requests have been processed
- WHEN a client calls `GET /agent/monitor/stats`
- THEN the response SHALL contain accurate counters for total requests, success rate, latency percentiles, and endpoint breakdowns

---

## API 汇总

| 方法 | 端点 | 说明 |
|---|---|---|
| POST | `/agent/chat` | 同步对话 |
| GET | `/agent/chat/stream` | SSE 流式对话 |
| POST | `/agent/react` | ReAct 多步推理 |
| POST | `/agent/rag/upload` | 文档上传 |
| POST | `/agent/structured/movies` | 结构化输出示例 |
| POST | `/agent/feedback` | 用户反馈（👍/👎） |
| GET | `/agent/monitor/stats` | 监控指标 API |
| GET | `/monitor.html` | 监控仪表盘页面 |

---

## 技术栈

| 组件 | 选型 | 版本 |
|---|---|---|
| 框架 | Spring Boot | 3.2.x |
| LLM 接入 | Spring AI | 1.0.0 |
| 模型 | 智谱 GLM-4 / 千问 | - |
| 向量数据库 | Milvus | 2.5.4 |
| 短期记忆 | Redis | - |
| 文档切分 | 重叠滑动窗口 | chunkSize=512, overlap=100 |
| 并发 | Java 21 Virtual Threads | - |
| 监控 | 内存指标 + Chart.js | - |
