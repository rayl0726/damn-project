# Design: 技术栈升级至 Spring Boot 3 + JDK 17

## 升级范围

### 根 POM 变更

```xml
<properties>
    <maven.compiler.source>17</maven.compiler.source>
    <maven.compiler.target>17</maven.compiler.target>
    <spring.boot.version>3.2.12</spring.boot.version>
    <spring-ai.version>1.0.0</spring-ai.version>
</properties>
```

### login-module 适配

1. **依赖更新**：`spring-boot-starter-validation` 已内置 Jakarta Validation
2. **代码迁移**：所有 `javax.validation.*` 包改为 `jakarta.validation.*`
   - `RegisterRequest.java`
   - `LoginRequest.java`
   - `ChangePasswordRequest.java`
   - `SendResetCodeRequest.java`
   - `ResetPasswordRequest.java`
   - `AuthController.java` (`javax.validation.Valid` → `jakarta.validation.Valid`)

### agent-module 适配

1. **代码迁移**：`javax.annotation.PostConstruct` → `jakarta.annotation.PostConstruct`
2. **新增依赖**：`spring-ai-starter-model-openai`
3. **配置迁移**：RestTemplate 方案保留，后续任务迁移到 `ChatClient`

### 验证策略

1. `./mvnw clean compile` 全模块零编译错误
2. `./mvnw test` login-module 所有现有测试通过
3. 本地启动 agent-module，健康检查通过

## 风险与回退

| 风险 | 缓解措施 |
|------|----------|
| Spring Boot 3 破坏性变更 | 仅涉及 javax→jakarta，范围可控 |
| 测试失败 | 修复后逐个验证 |
| JDK 17 环境缺失 | macOS 用户通过 `brew install openjdk@17` 安装 |
