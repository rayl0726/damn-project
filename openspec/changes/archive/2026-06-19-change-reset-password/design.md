# Design: 密码修改与重置

## 技术方案

### 新增文件

```
login-module/src/main/java/meet/login/
├── model/
│   ├── ChangePasswordRequest.java    # 修改密码请求
│   ├── SendResetCodeRequest.java     # 发送验证码请求
│   └── ResetPasswordRequest.java     # 重置密码请求
├── service/
│   └── VerificationCodeCache.java    # 验证码缓存（内存实现）
├── dao/
│   └── UserDao.java                  # 新增 updatePassword() 方法
└── controller/
    └── AuthController.java           # 新增 3 个 API 端点
```

### API 端点

| 端点 | 方法 | 请求体 | 响应 |
|------|------|--------|------|
| `/api/auth/change-password` | POST | `{userId, oldPassword, newPassword}` | `ApiResponse<LoginResponse>` |
| `/api/auth/send-reset-code` | POST | `{phone}` | `ApiResponse<Void>` |
| `/api/auth/reset-password` | POST | `{phone, code, newPassword}` | `ApiResponse<LoginResponse>` |

### 验证码缓存设计

- 使用 `ConcurrentHashMap<String, VerificationCode>` 存储
- VerificationCode: `{phone, code, expireTime}`
- 自动清理：`ScheduledExecutorService` 每 60 秒清理过期条目
- 发送频率限制：同一手机号 60 秒内不可重复发送

```java
@Component
public class VerificationCodeCache {
    
    private final ConcurrentHashMap<String, CodeEntry> cache = new ConcurrentHashMap<>();
    
    static class CodeEntry {
        String code;
        Instant sentAt;
        Instant expiresAt;
    }
    
    public String generate(String phone) {
        // 检查 60 秒频率限制
        // 生成 6 位随机码
        // 存入 cache
        // 返回 code（或打印日志模拟发送）
    }
    
    public boolean verify(String phone, String code) {
        // 比对 code，检查是否过期
    }
    
    public void remove(String phone) {
        cache.remove(phone);
    }
}
```

### 数据层变更

`UserDao.java` 新增：
```java
public void updatePassword(Long userId, String hashedPassword) {
    jdbcTemplate.update(
        "UPDATE users SET password = ?, updated_at = NOW() WHERE user_id = ?",
        hashedPassword, userId
    );
}
```

### 安全性

- 验证码 6 位数字，5 分钟过期，一次有效
- 60 秒发送频率限制，防短信轰炸
- SQL 使用参数化查询，防注入
- 密码 SHA-256 哈希存储（随项目整体策略）

### 权衡

| 决策 | 选择 | 理由 |
|------|------|------|
| 验证码存储 | 内存 ConcurrentHashMap | 原型阶段，简单可用；后续可迁移到 Redis |
| 短信模拟 | System.out.println | 无需真实短信服务，日志输出即可验证 |
| 频率限制 | 60 秒 | 与验证码 5 分钟过期匹配，合理防滥用 |