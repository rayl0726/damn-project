# AI Agents 配置

> 本目录存放 Harness 平台的 AI Agent 配置，用于智能化代码更新、审查与部署。

## 当前 Agents

| Agent 名称 | 职责 | 触发条件 | 状态 |
|-----------|------|----------|------|
| code-reviewer | 代码审查 | PR 创建时自动触发 | 待配置 |
| test-generator | 测试用例生成 | 新增 Service/Controller 类时触发 | 待配置 |
| dependency-updater | 依赖版本更新 | 每周定时扫描 | 待配置 |

## Agent 配置模板

每个 Agent 需包含以下 YAML 配置文件：

```yaml
# .harness/agents/<agent-name>.yaml

agent:
  name: code-reviewer
  identifier: code_reviewer
  description: 自动代码审查 Agent
  type: AI
  spec:
    model: gpt-4      # 使用的 AI 模型
    prompt: |
      你是代码审查专家。请针对以下代码变更，检查：
      1. 逻辑正确性
      2. 安全漏洞（SQL 注入、XSS 等）
      3. 性能问题
      4. 代码风格与最佳实践
    triggers:
      - event: pull_request
        actions: [opened, synchronize]
    target:
      filePatterns:
        - "**/*.java"
        - "**/*.xml"
        - "**/*.yml"
      excludePatterns:
        - "**/target/**"
        - "**/test/**"
    actions:
      - type: comment_on_pr
        format: markdown
      - type: block_merge
        condition: critical_issue_found
```

## Agent 注册流程

1. 在 `agents/` 目录下创建 `<agent-name>.yaml` 配置文件
2. 遵循上方模板填写 agent 元信息、触发器和动作
3. 在 Harness 平台中关联 agent 到对应的 Pipeline
4. 提交 PR 由团队评审通过后合并