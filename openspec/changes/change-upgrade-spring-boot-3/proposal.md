# Change: 技术栈升级至 Spring Boot 3 + JDK 17

## Why
当前项目基于 Spring Boot 2.7 + JDK 8，无法引入 Spring AI（要求 Spring Boot 3.2+ + JDK 17+）。为了使用 `spring-ai-starter-model-openai` 构建 AI Agent，必须升级基础技术栈。

## What Changes
- JDK 8 → **17**
- Spring Boot 2.7.18 → **3.2.x**
- `javax.validation` → `jakarta.validation`
- `javax.annotation` → `jakarta.annotation`
- agent-module 引入 `spring-ai-starter-model-openai`

## Impact
- Affected specs: `openspec/specs/tech-stack/spec.md`（新建）
- Affected modules: `login-module`, `agent-module`
- Breaking: **Yes**（JDK 和 Spring Boot 大版本升级）
