# Practice - 项目上下文

## 项目概述

多模块 Spring Boot 后端服务，当前包含用户认证登录模块。

## 技术栈

| 维度 | 选型 |
|------|------|
| 语言 | Java 17 |
| 框架 | Spring Boot 3.2.12 |
| 构建 | Maven 3.9+ (wrapper: `./mvnw`) |
| 数据库 | MySQL 8.0 (生产) / H2 (测试) |
| 数据访问 | Spring JDBC (JdbcTemplate) |
| 测试 | JUnit 5 + H2 内存数据库 |
| CI/CD | GitHub Actions + Harness 流水线 |

## 模块结构

```
practice/
├── pom.xml                    # 根 POM（多模块父项目）
├── login-module/              # 用户认证登录模块
│   ├── controller/            # REST 控制器（构造器注入）
│   ├── service/               # 业务逻辑层
│   ├── dao/                   # 数据访问层（JdbcTemplate）
│   ├── model/                 # 请求/响应/实体模型
│   └── util/                  # 工具类
├── openspec/                  # OpenSpec 规范管理
├── .harness/                  # Harness 平台配置
└── .github/workflows/         # GitHub Actions
```

## 包命名规范

```
meet.login.controller   - AuthController
meet.login.service      - UserService / UserServiceImpl
meet.login.dao          - UserDao
meet.login.model        - ApiResponse / User / LoginRequest 等
meet.login.util         - PasswordUtil / UserIdUtil
```

## API 约定

- 统一响应体: `ApiResponse<T> { code, message, data }`
- 成功: `code=0`, 失败: `code=1`
- 请求校验: `jakarta.validation` 注解 + `@Valid`
- 异常处理: Controller 层 `try-catch IllegalArgumentException` 返回业务错误

## 依赖注入

- **必须**使用构造器注入，**禁止** `@Autowired` 字段注入
- 组件注解: `@RestController`, `@Service`, `@Repository`

## 数据库表

```sql
CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    username VARCHAR(50) NOT NULL UNIQUE,
    phone VARCHAR(20) NOT NULL UNIQUE,
    password VARCHAR(64) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);
```

## 密码策略

- 当前阶段: SHA-256（演示用途）
- 密码长度: 6-32 位
- 生产上线前需升级为 BCrypt / Argon2

## 测试策略

- DAO/Service: `@SpringBootTest` + H2 内存数据库
- Controller: `@SpringBootTest` + MockMvc
- Util: 纯 JUnit 5 单元测试
- 测试方法命名: `{method}_{scenario}_{expected}`