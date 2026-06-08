# Skill: Writing Plans

## Purpose
将需求和设计文档拆解为小而可验证的实现步骤，每个步骤 2-5 分钟可完成。

## When to Use
- OpenSpec tasks.md 需要填充具体任务时
- 任何需要分步实现的代码变更

## Rules

1. **每个任务 <= 5 分钟**：如果预估超过 5 分钟，继续拆分。
2. **每个任务可独立验证**：完成后应有明确的验证方式（测试通过、编译成功等）。
3. **按依赖排序**：先基础再上层（DAO → Service → Controller → Test）。
4. **最后写测试**：TDD 模式下，先写好测试，再实现代码。

## Task Format

```markdown
- [ ] 1. 创建测试：<场景>, 预期 <结果>
- [ ] 2. 实现 <类名/方法名>: <职责>
- [ ] 3. 验证：运行 <命令>，确认 <预期>
```

## Order Convention

```
1. Model/DTO 定义
2. DAO 层（数据访问）
3. Service 接口
4. Service 实现
5. Controller
6. 集成测试
7. 回归验证（./mvnw test）
```

## Example

```markdown
# Tasks: 添加密码重置功能

- [ ] 1. 创建 ResetPasswordRequest.java（newPassword, confirmPassword）
- [ ] 2. UserDao 新增 updatePassword(userId, hashedPwd) 方法
- [ ] 3. UserService 新增 resetPassword(ResetPasswordRequest) 方法签名
- [ ] 4. UserServiceImpl 实现密码重置逻辑（校验 → 加密 → 更新）
- [ ] 5. AuthController 新增 POST /api/auth/reset-password 端点
- [ ] 6. 编写 PasswordResetTest.java 集成测试
- [ ] 7. 运行 ./mvnw test -pl login-module 验证全部通过
```

## Integration with OpenSpec

此技能生成的任务列表写入 `openspec/changes/<change-id>/tasks.md`。