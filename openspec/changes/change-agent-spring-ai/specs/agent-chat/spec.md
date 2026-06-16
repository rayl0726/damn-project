# Agent Chat Module

AI Agent 智能对话模块，支持多厂商大语言模型接入。

---

## Requirements

### Requirement: 多厂商对话
- The system SHALL support chat via HTTP POST `/agent/chat`.
- The system SHALL accept a `message` field containing the user's input.
- The system SHALL accept an `provider` integer field to select the AI model vendor (1 = 智谱, 2 = 千问).
- The system SHALL return the AI response in a unified JSON format.
- The system SHALL return `provider` and `providerName` in the response for UI identification.
- The system SHALL reject unsupported `provider` values with a clear error message.

#### Scenario: 正常对话（智谱）
- GIVEN a valid request with `provider=1` and `message="你好"`
- WHEN the user calls `POST /agent/chat`
- THEN the system SHALL return a JSON response containing `provider=1`, `providerName="智谱"`, and a non-empty `reply`

#### Scenario: 正常对话（千问）
- GIVEN a valid request with `provider=2` and `message="你好"`
- WHEN the user calls `POST /agent/chat`
- THEN the system SHALL return a JSON response containing `provider=2`, `providerName="千问"`, and a non-empty `reply`

#### Scenario: 未配置 API Key
- GIVEN `provider=1` but the 智谱 API key is not configured
- WHEN the user calls `POST /agent/chat`
- THEN the system SHALL return `reply="错误：未配置 智谱 的 api-key..."`
