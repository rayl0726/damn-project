# Rules 项目规则集

> 本目录定义项目的编码规范、测试规范、安全规约与评审规则。

## 目录

1. [编码规范](#编码规范)
2. [测试规范](#测试规范)
3. [安全规约](#安全规约)
4. [Git 工作流](#git-工作流)
5. [代码评审规则](#代码评审规则)

---

## 编码规范

### Java 编码

```yaml
java:
  version: "1.8"
  package_pattern: "meet.<module>.<layer>"

  naming:
    class: PascalCase           # UserService
    method: camelCase           # findUserById
    constant: UPPER_SNAKE       # MAX_RETRY_COUNT
    package: lowercase          # meet.login.controller

  injection: constructor        # 必须使用构造器注入，禁止 @Autowired 字段注入

  exception:
    business: IllegalArgumentException  # 业务异常
    message: 中文                        # 异常信息中文，便于前端展示

  database:
    table_name: snake_case      # user_login_log
    column_name: snake_case     # created_at
    must_have: [id, created_at, updated_at]
```

### API 规范

```yaml
api:
  prefix: /api/<module>         # /api/auth

  response:
    wrapper: ApiResponse<T>     # 统一响应体
    success_code: 0
    failure_code: 1

  validation:
    - 入参使用 @Valid + javax.validation 注解
    - 校验失败返回 field error message
```

---

## 测试规范

### 覆盖率要求

| 层级 | 覆盖率要求 | 测试类型 |
|------|----------|----------|
| Controller | >= 70% | @WebMvcTest / @SpringBootTest + MockMvc |
| Service | >= 80% | @SpringBootTest + H2 |
| DAO | >= 70% | @SpringBootTest + H2 |
| Util | >= 90% | 纯 JUnit 5 单元测试 |

### 命名规范

```
测试类: {TargetClass}Test
测试方法: {methodName}_{scenario}_{expectedResult}
示例:    register_duplicateUsername_shouldThrowException
```

### 禁止事项

- 禁止测试依赖执行顺序
- 禁止测试依赖外部服务（MySQL、Redis 等，统一用 H2 模拟）
- 禁止 `@Test` 方法间共享可变状态
- 每个 `@BeforeEach` 必须清理数据库

---

## 安全规约

### 密码安全

- 生产环境: 使用 BCrypt / Argon2，**禁止**明文或弱哈希（MD5/SHA-1）
- 当前阶段: SHA-256（仅用于演示，上线前需升级）
- 密码长度: 6-32 位

### SQL 注入防护

- **必须** 使用 `PreparedStatement` 参数化查询
- **禁止** 字符串拼接 SQL
- **禁止** 动态表名/列名直接拼接（如确需，必须白名单校验）

### 敏感信息

- 数据库密码等敏感配置：通过环境变量注入，**禁止**硬编码
- `.env` / `.env.local` 已在 `.gitignore` 中排除

---

## Git 工作流

```yaml
branches:
  main: 生产就绪分支，仅通过 PR 合入
  develop: 开发分支
  feature/<name>: 功能分支，从 develop 切出
  bugfix/<name>: 修复分支
  release/<version>: 发布分支

commits:
  format: "type(scope): description"
  types: [feat, fix, refactor, test, docs, chore, style]

  examples:
    - "feat(login): 添加用户注册接口"
    - "fix(dao): 修复 H2 多自增键兼容问题"
    - "test(login): 补充 AuthController 测试"

pr:
  min_approvals: 1
  must_pass_ci: true
  squash_merge: true
```

---

## 代码评审规则

### 必查项

- [ ] 代码逻辑正确，无边界情况遗漏
- [ ] 异常处理完整，无吞异常
- [ ] 测试覆盖新增/修改的代码路径
- [ ] 不包含硬编码的密码、密钥、内部 IP
- [ ] SQL 使用参数化查询
- [ ] 日志不打印敏感信息（密码、手机号）

### 建议项

- [ ] 方法长度不超过 50 行
- [ ] 类职责单一，不超过 300 行
- [ ] 复杂逻辑有注释说明