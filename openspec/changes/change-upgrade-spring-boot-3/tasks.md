# Tasks: 技术栈升级至 Spring Boot 3 + JDK 17

## 实现任务（按依赖排序）

### Phase 1: 根 POM 升级
- [ ] 1. 根 `pom.xml`：`maven.compiler.source/target` 8 → 17
- [ ] 2. 根 `pom.xml`：`spring.boot.version` 2.7.18 → 3.2.12
- [ ] 3. 根 `pom.xml`：新增 `spring-ai.version` 属性（1.0.0）
- [ ] 4. 根 `pom.xml`：新增 Spring AI BOM 到 `dependencyManagement`

### Phase 2: login-module 适配
- [ ] 5. `RegisterRequest.java`：`javax.validation` → `jakarta.validation`
- [ ] 6. `LoginRequest.java`：`javax.validation` → `jakarta.validation`
- [ ] 7. `ChangePasswordRequest.java`：`javax.validation` → `jakarta.validation`
- [ ] 8. `SendResetCodeRequest.java`：`javax.validation` → `jakarta.validation`
- [ ] 9. `ResetPasswordRequest.java`：`javax.validation` → `jakarta.validation`
- [ ] 10. `AuthController.java`：`javax.validation.Valid` → `jakarta.validation.Valid`

### Phase 3: agent-module 适配与增强
- [ ] 11. `ChatProviderFactory.java`：`javax.annotation.PostConstruct` → `jakarta.annotation.PostConstruct`
- [ ] 12. `agent-module/pom.xml`：新增 `spring-ai-starter-model-openai` 依赖
- [ ] 13. `application.yml`：新增 `spring.ai.openai` 配置（Base URL、API Key、Model）

### Phase 4: 文档更新
- [ ] 14. `openspec/project.md`：更新技术栈为 Java 17 + Spring Boot 3.2.x

### Phase 5: 回归验证
- [ ] 15. `./mvnw clean compile` 全模块零编译错误
- [ ] 16. `./mvnw test` login-module 所有测试通过
- [ ] 17. 本地启动 agent-module，健康检查通过
- [ ] 18. 归档变更到 `openspec/specs/tech-stack/spec.md`

---

## Completion Summary

- **Created at**: 2026-06-16
- **Modified files**: 根 pom + login-module 6 个 Java 文件 + agent-module pom + agent-module 1 个 Java 文件 + yml
- **Breaking**: Yes（JDK + Spring Boot 大版本升级）
