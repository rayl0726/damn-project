# Skill: Verification Before Completion

## Purpose
在声称任务完成前，强制执行完整验证流程，确保交付质量。

## When to Use
- 完成 OpenSpec tasks.md 所有任务后
- 提交 PR 前
- 声称"完成了"之前

## Rules

### IF A SKILL APPLIES, YOU MUST USE IT

1. **绝不跳过验证**：不完成此检查清单，不声称"完成"。
2. **逐项确认**：每项通过才打勾，不通过则修复后重来。
3. **全量测试**：不只是跑本次改动的测试，跑全部测试。

## Verification Checklist

### 1. 测试验证
```bash
./mvnw test
```
- [ ] 所有测试通过（包括已有测试）
- [ ] 新增/修改的代码有测试覆盖（Service >= 80%，Controller >= 70%）
- [ ] 无跳过的测试（无 `@Disabled` 残留）

### 2. 编译验证
```bash
./mvnw clean compile
```
- [ ] 零编译错误
- [ ] 零编译警告（deprecation 除外）

### 3. 代码规范
- [ ] 构造器注入，无 `@Autowired` 字段注入
- [ ] 包名符合 `meet.login.*` 规范
- [ ] 异常信息中文
- [ ] 无硬编码的密码或密钥

### 4. OpenSpec 对齐
```
openspec/changes/<change-id>/
```
- [ ] `proposal.md` 描述了变更原因
- [ ] `specs/*/spec.md` 规范 delta 已更新
- [ ] `design.md`（如有）已编写
- [ ] `tasks.md` 全部勾选完成

### 5. Git 状态
```bash
git status
```
- [ ] 无意外文件（target/、.env、*.log 等已在 .gitignore 中）
- [ ] Commit message 符合 `type(scope): description` 格式

### 6. 安全自查
- [ ] SQL 使用参数化查询（JdbcTemplate 占位符）
- [ ] 密码已加密存储（SHA-256 或 BCrypt）
- [ ] 无敏感信息打印到日志

## Post-Verification

全部通过后：
1. 标记 OpenSpec tasks.md 最终状态
2. 提供 Commit message 建议
3. 询问是否需要 `/opsx:archive`