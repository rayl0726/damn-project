# Change: AI Agent 对接 Spring AI

## 背景
agent-module 目前已实现多厂商对话功能，但底层使用 RestTemplate 手写 HTTP 调用，代码冗余且难以扩展 Spring AI 的高级能力（流式输出、Function Calling、Chat Memory 等）。

## 目标
将 agent-module 的对话实现从 RestTemplate 手动调用迁移到 **Spring AI ChatClient**，在保留多厂商路由架构的前提下，获得：
- 统一的模型抽象接口
- 流式响应支持（为后续 SSE 接口预留）
- 结构化输出、Function Calling、Advisor 链等高级能力
- 更简洁的代码（无需手动拼 JSON、解析响应）

## 影响范围
- agent-module: `ZhipuChatProvider`, `QwenChatProvider`
- agent-module: `application.yml` 配置
- 删除 `RestTemplate` 和 `ObjectMapper` 的手动调用代码

## 验收标准
- [x] 编译通过
- [x] 智谱、千问两个 Provider 均使用 `ChatClient` 实现
- [x] 接口行为与迁移前一致（POST /agent/chat 正常返回）
- [x] 保留多厂商路由架构（`ChatProvider` + `ChatProviderFactory`）
