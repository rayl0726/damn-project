# Practice 工程 - Harness 配置

## 项目信息

| 属性 | 值 |
|------|-----|
| 项目名称 | practice |
| 项目类型 | Maven 多模块 Spring Boot 项目 |
| Java 版本 | 1.8 |
| Spring Boot | 2.7.18 |
| 构建工具 | Maven 3.9+ (wrapper: `./mvnw`) |
| 数据库 | MySQL 8.0 (生产) / H2 (测试) |

## 模块列表

| 模块 | 说明 | 端口 |
|------|------|------|
| login-module | 用户注册登录服务 | 8080 |

---

## 三者协同工作流

```
                     ┌──────────────────────────────┐
                     │        .harness/              │
                     │    CI/CD + 部署 + 运维         │
                     │  pipeline.yaml + agents/      │
                     │  + artifacts/ + rules/        │
                     └──────────────┬───────────────┘
                                    │ 自动构建测试发布
     ┌──────────────────────────────┼──────────────────────────────┐
     │                              │                              │
┌────▼─────┐                ┌───────▼───────┐              ┌───────▼───────┐
│ OpenSpec │                │  Superpowers   │              │  .harness/    │
│ 规范管理  │                │  开发纪律       │              │  CI/CD 配置   │
│          │                │               │              │               │
│ 管理 WHAT │─── 需求规范 ──▶│ 强制 HOW      │─── 代码 ────▶│ 自动化交付     │
│          │                │               │              │               │
│ specs/   │                │ .cursor/      │              │ pipeline.yaml │
│ changes/ │                │   skills/     │              │ agents/       │
└──────────┘                └───────────────┘              └───────────────┘
```

### 一天的标准开发流程

```
1. 需求分析
   用户: "帮我加个功能"
   AI:  触发 Superpowers brainstorming，逐轮澄清需求

2. 创建规范
   AI:  创建 OpenSpec change: /opsx:new add-remember-me
   AI:  生成 proposal.md → specs/ → design.md → tasks.md

3. TDD 实现
   AI:  读取 tasks.md，逐条实现
   AI:  Superpowers TDD: RED → GREEN → REFACTOR

4. 验证提交
   AI:  Superpowers verification: 跑全部测试 → 编译 → Lint
   AI:  Git 提交，PR

5. CI/CD 交付
   .github/workflows/ci.yml: 自动构建 + 测试
   .harness/pipeline.yaml: 构建 → 打包 → 部署
```

---

## 目录结构

```
practice/
├── .cursor/
│   ├── rules/project.md              # AI 开发规则
│   └── skills/                       # Superpowers 技能
│       ├── brainstorming.md          # 需求澄清
│       ├── writing-plans.md          # 任务拆解
│       ├── test-driven-development.md # TDD 纪律
│       └── verification-before-completion.md # 完成验证
│
├── openspec/                         # OpenSpec 规范管理
│   ├── AGENTS.md                     # AI Agent 工作流约定
│   ├── project.md                    # 项目上下文
│   ├── specs/                        # 存活规范（真相来源）
│   │   └── auth-login/spec.md        # 登录模块规范
│   ├── changes/                      # 变更提案
│   └── templates/                    # 规范/变更模板
│
├── .harness/                         # Harness 平台配置
│   ├── README.md                     # 本文件
│   ├── pipeline.yaml                 # CI/CD 流水线
│   ├── agents/README.md              # AI Agent 配置
│   ├── artifacts/README.md           # 制品管理
│   ├── rules/README.md               # 项目规则
│   └── skills/README.md              # 技能定义
│
└── .github/workflows/                # GitHub Actions
    ├── ci.yml                        # 代码检查 + 测试
    └── cd.yml                        # 构建打包
```

## 快速开始

```bash
# 构建
./mvnw clean compile

# 测试
./mvnw test

# 启动 login-module
./mvnw -pl login-module spring-boot:run

# 打包
./mvnw clean package -DskipTests
```

## 相关文档

- `openspec/AGENTS.md` - OpenSpec AI 工作流
- `openspec/project.md` - 项目完整上下文
- `openspec/specs/auth-login/spec.md` - 登录模块功能规范
- `.cursor/skills/` - Superpowers 开发纪律技能
- `.cursor/rules/project.md` - AI 编码规则
- `.github/workflows/ci.yml` - CI 流水线
- `.github/workflows/cd.yml` - CD 流水线