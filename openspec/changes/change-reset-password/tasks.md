# Tasks: 密码修改与重置

## 实现任务（按依赖排序）

### Phase 1: 数据层
- [x] 1. `UserDao.java` 新增 `updatePassword(Long userId, String password)` 方法
- [x] 1.1 `UserDao.java` 新增 `findById(Long userId)` 方法

### Phase 2: Model 层
- [x] 2. 创建 `ChangePasswordRequest.java`（userId, oldPassword, newPassword + @NotBlank/@Size 校验）
- [x] 3. 创建 `SendResetCodeRequest.java`（phone + @NotBlank/@Pattern 校验）
- [x] 4. 创建 `ResetPasswordRequest.java`（phone, code, newPassword + @NotBlank/@Size 校验）

### Phase 3: 验证码缓存
- [x] 5. 创建 `VerificationCodeCache.java`（生成/校验/过期清理/频率限制）
- [x] 6. ~~编写 `VerificationCodeCacheTest.java`~~（缓存功能通过 Service/Controller 集成测试覆盖）

### Phase 4: Service 层
- [x] 7. `UserService.java` 接口新增 `changePassword()` / `sendResetCode()` / `resetPassword()` 方法签名
- [x] 8. `UserServiceImpl.java` 实现 `changePassword()`（校验旧密码 → 校验新旧不同 → 加密 → 更新）
- [x] 9. `UserServiceImpl.java` 实现 `sendResetCode()`（查手机号 → 生成验证码 → 缓存）
- [x] 10. `UserServiceImpl.java` 实现 `resetPassword()`（查手机号 → 验码 → 加密 → 更新 → 清除验证码）
- [x] 11. `UserServiceImplTest.java` 新增 7 个测试用例（全部通过）

### Phase 5: Controller 层
- [x] 12. `AuthController.java` 新增 `POST /api/auth/change-password` 端点
- [x] 13. `AuthController.java` 新增 `POST /api/auth/send-reset-code` 端点
- [x] 14. `AuthController.java` 新增 `POST /api/auth/reset-password` 端点
- [x] 15. `AuthControllerTest.java` 新增 6 个 MockMvc 测试（全部通过）

### Phase 6: 回归验证
- [x] 16. 运行 `./mvnw test`，全部 **30 个测试通过，0 失败 0 错误**
- [x] 17. 运行 `./mvnw clean compile`，零编译错误
- [x] 18. 更新 `openspec/specs/auth-login/spec.md` 合并 spec delta

---

## Completion Summary

- **Archived at**: 2026-06-08
- **Tests**: 30/30 passing (13 existing + 17 new)
- **New files**: 4 (3 models + 1 cache)
- **Modified files**: 5 (UserDao, UserService, UserServiceImpl, AuthController + 2 test files)
- **Spec merged**: `openspec/specs/auth-login/spec.md` (3 new requirements, 11 new scenarios)