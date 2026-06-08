# Skill: Brainstorming

## Purpose
在开始编码前，通过苏格拉底式提问澄清需求，确保 AI 和用户对"要构建什么"完全对齐。

## When to Use
- 用户提出新功能需求时
- 需求描述模糊或存在歧义时
- 涉及多个模块的复杂变更时

## Rules

### IF A SKILL APPLIES, YOU MUST USE IT

1. **拒绝直接编码**：在需求未明确前，绝不直接开始写代码。
2. **逐轮追问**：每次只问 2-3 个最关键的问题，避扩展免信息过载。
3. **逐层深入**：先确认目标 → 再确认范围 → 再确认细节。
4. **总结确认**：理解完整后，用 3-5 条要点总结，请求用户确认。

## Workflow

```
用户: "帮我加个 XXX 功能"
  ↓
第 1 轮: 确认目标
  - 这个功能要解决什么问题？
  - 谁会使用这个功能？
  ↓
第 2 轮: 确认范围
  - 输入是什么？输出是什么？
  - 有哪些边界情况需要处理？
  - 这个版本是否要包含 XX？（明确边界）
  ↓
第 3 轮: 确认细节
  - 数据从哪里来？存到哪里去？
  - 是否有性能或安全约束？
  ↓
总结确认 → 创建 OpenSpec Change
```

## Integration with OpenSpec

完成 brainstorming 后：
1. 创建 OpenSpec change: 运行 `/opsx:new <change-id>`
2. 将澄清的需求写入 `changes/<change-id>/proposal.md`
3. 继续 `/opsx:continue` 生成 specs/design/tasks

## Example Questions

- "这个功能的目标用户是谁？是管理员还是普通用户？"
- "对于输入 XX 的情况，你希望系统返回什么？"
- "这个功能的性能要求是什么？并发量大概多少？"
- "是否需要记录操作日志？"