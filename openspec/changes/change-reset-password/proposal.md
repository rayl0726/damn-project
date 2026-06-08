# Change: 密码修改与重置

## Why
当前系统只有注册和登录功能，用户无法修改密码。需要支持两种场景：
1. 已登录用户在个人设置中修改密码（需旧密码验证）
2. 忘记密码的用户通过手机验证码重置密码（无需旧密码）

## What Changes
- 新增 `POST /api/auth/change-password` - 已登录改密
- 新增 `POST /api/auth/send-reset-code` - 发送手机验证码
- 新增 `POST /api/auth/reset-password` - 验证码重置密码

## Impact
- Affected specs: `openspec/specs/auth-login/spec.md`
- Affected modules: `login-module`
- Breaking: No

---

## 时序图

### 场景 A：已登录用户修改密码

```mermaid
sequenceDiagram
    participant C as 客户端
    participant A as AuthController
    participant S as UserService
    participant D as UserDao
    participant DB as MySQL

    C->>A: POST /api/auth/change-password
    Note over C: {oldPassword, newPassword, userId}

    A->>A: @Valid 校验参数

    A->>S: changePassword(userId, oldPwd, newPwd)

    S->>D: findById(userId)
    D->>DB: SELECT * FROM users WHERE user_id=?
    DB-->>D: User
    D-->>S: User

    alt 用户不存在
        S-->>A: throw "用户不存在"
        A-->>C: {code:1, message:"用户不存在"}
    else 旧密码错误
        S->>S: PasswordUtil.matches(oldPwd, user.password)
        S-->>A: throw "密码已变更"
        A-->>C: {code:1, message:"密码已变更"}
    else 新旧密码相同
        S->>S: oldPwd.equals(newPwd)
        S-->>A: throw "新密码不能与旧密码相同"
        A-->>C: {code:1, message:"新密码不能与旧密码相同"}
    else 校验通过
        S->>S: PasswordUtil.encode(newPwd)
        S->>D: updatePassword(userId, hashedPwd)
        D->>DB: UPDATE users SET password=? WHERE user_id=?
        DB-->>D: OK
        D-->>S: OK
        S-->>A: LoginResponse
        A-->>C: {code:0, message:"密码修改成功", data:{...}}
    end
```

### 场景 B：忘记密码 — 发送验证码

```mermaid
sequenceDiagram
    participant C as 客户端
    participant A as AuthController
    participant S as UserService
    participant D as UserDao
    participant DB as MySQL
    participant SMS as 短信服务(模拟)

    C->>A: POST /api/auth/send-reset-code
    Note over C: {phone}

    A->>A: @Valid 校验手机号格式

    A->>S: sendResetCode(phone)

    S->>D: findByPhone(phone)
    D->>DB: SELECT * FROM users WHERE phone=?
    DB-->>D: User / null

    alt 手机号未注册
        S-->>A: throw "该手机号未注册"
        A-->>C: {code:1, message:"该手机号未注册"}
    else 手机号已注册
        S->>S: 生成 6 位随机验证码
        S->>S: 存入内存缓存 (5分钟有效)
        Note over S,SMS: 模拟短信发送 (打印日志)
        S->>SMS: sendSMS(phone, code)
        SMS-->>S: OK
        S-->>A: OK
        A-->>C: {code:0, message:"验证码已发送"}
    end
```

### 场景 C：忘记密码 — 验证码重置

```mermaid
sequenceDiagram
    participant C as 客户端
    participant A as AuthController
    participant S as UserService
    participant D as UserDao
    participant Cache as 验证码缓存
    participant DB as MySQL

    C->>A: POST /api/auth/reset-password
    Note over C: {phone, code, newPassword}

    A->>A: @Valid 校验参数

    A->>S: resetPassword(phone, code, newPwd)

    S->>D: findByPhone(phone)
    D->>DB: SELECT * FROM users WHERE phone=?
    DB-->>D: User
    D-->>S: User

    alt 手机号未注册
        S-->>A: throw "该手机号未注册"
        A-->>C: {code:1, message:"该手机号未注册"}
    end

    S->>Cache: getCode(phone)
    Cache-->>S: storedCode / null

    alt 验证码不存在或已过期
        S-->>A: throw "验证码已过期，请重新获取"
        A-->>C: {code:1, message:"验证码已过期，请重新获取"}
    else 验证码错误
        S-->>A: throw "验证码错误"
        A-->>C: {code:1, message:"验证码错误"}
    else 新密码与旧密码相同
        S->>S: PasswordUtil.matches(newPwd, user.password)
        S-->>A: throw "新密码不能与旧密码相同"
        A-->>C: {code:1, message:"新密码不能与旧密码相同"}
    else 验证通过
        S->>S: PasswordUtil.encode(newPwd)
        S->>D: updatePassword(userId, hashedPwd)
        D->>DB: UPDATE users SET password=? WHERE user_id=?
        DB-->>D: OK
        S->>Cache: removeCode(phone)
        S-->>A: LoginResponse
        A-->>C: {code:0, message:"密码重置成功", data:{...}}
    end
```