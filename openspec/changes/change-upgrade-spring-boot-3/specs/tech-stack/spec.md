# Tech Stack Specification

项目基础技术栈规范。

---

## Requirements

### Requirement: Java 运行时
- The system SHALL use Java 17 as the minimum runtime version.
- The system SHALL set `maven.compiler.source` and `maven.compiler.target` to `17`.

### Requirement: Spring Boot 版本
- The system SHALL use Spring Boot 3.2.x or higher.
- The system SHALL manage Spring Boot versions via `spring-boot-dependencies` BOM.

### Requirement: 依赖注入规范
- The system SHALL use constructor injection for all Spring-managed beans.
- The system SHALL NOT use field `@Autowired` injection.

### Requirement: Jakarta EE 迁移
- The system SHALL use `jakarta.*` packages instead of `javax.*` for all Jakarta EE APIs.
- The system SHALL use `jakarta.validation` for bean validation.
- The system SHALL use `jakarta.annotation` for annotations like `@PostConstruct`.

### Requirement: AI 模块依赖
- The system SHALL include `spring-ai-starter-model-openai` in the agent-module for AI model integration.
- The system SHALL manage Spring AI versions via BOM or explicit version property.
