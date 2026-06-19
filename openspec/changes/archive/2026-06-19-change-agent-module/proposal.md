# Change: AI Agent 平台

## Why
项目需要从单一的"对话接口"升级为完整的 AI Agent 平台。参考 LangChain、CrewAI、AutoGen、Dify 等主流框架，一个生产级 Agent 需要具备：对话引擎、记忆系统、工具调用、RAG、规划推理、多 Agent 协作等核心能力。按模块逐步建设，最终形成可扩展的 Agent 基础设施。

## What Changes
- 在现有 `agent-module` 基础上，按阶段扩展为完整的 Agent 平台
- 逐模块实现市面上主流 Agent 框架的核心能力
- 每个模块独立可测、可插拔，保持现有 `ChatProvider` 架构的扩展性

## Impact
- Affected specs: `openspec/specs/agent-chat/spec.md`（扩展为 Agent 平台规范）
- Affected modules: `agent-module`（持续迭代）
- Breaking: No
