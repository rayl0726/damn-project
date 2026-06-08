# Auth Login Module

用户认证登录模块规范。

---

## Requirements

### Requirement: 用户注册

- The system SHALL support user registration with username, phone, and password.
- The system SHALL encrypt passwords using SHA-256 before storage.
- The system SHALL validate that username is unique.
- The system SHALL validate that phone number is unique.
- The system SHALL return a unique `userId` upon successful registration.
- The system SHALL reject registrations with empty username, phone, or password.
- The system SHALL reject passwords shorter than 6 or longer than 32 characters.

#### Scenario: 正常注册

- GIVEN a new username "testuser", phone "13800138000", and password "pass123"
- WHEN the user calls `POST /api/auth/register`
- THEN the system SHALL return `code=0` with `message="注册成功"`
- AND the response SHALL contain `userId`, `username`, `phone`

#### Scenario: 重复用户名

- GIVEN username "existinguser" already registered
- WHEN a new user tries to register with username "existinguser"
- THEN the system SHALL return `code=1` with `message="用户名已存在"`

#### Scenario: 重复手机号

- GIVEN phone "13800138000" already registered
- WHEN a new user tries to register with phone "13800138000"
- THEN the system SHALL return `code=1` with `message="手机号已存在"`

#### Scenario: 密码过短

- GIVEN a registration request with password "123"
- WHEN the user calls `POST /api/auth/register`
- THEN the system SHALL return `code=1` with validation error message

---

### Requirement: 用户登录

- The system SHALL support login by username or phone number.
- The system SHALL verify password against the stored SHA-256 hash.
- The system SHALL return user information upon successful login.
- The system SHALL not distinguish between "user not found" and "wrong password" in error messages (return "用户名或密码错误" for both).

#### Scenario: 正常登录

- GIVEN a registered user "testuser" with password "pass123"
- WHEN the user calls `POST /api/auth/login` with account "testuser" and password "pass123"
- THEN the system SHALL return `code=0` with `message="登录成功"`
- AND the response SHALL contain `userId`, `username`, `phone`

#### Scenario: 密码错误

- GIVEN a registered user "testuser" with password "pass123"
- WHEN the user calls `POST /api/auth/login` with account "testuser" and wrong password "wrongpass"
- THEN the system SHALL return `code=1` with `message="用户名或密码错误"`

#### Scenario: 用户不存在

- GIVEN no user with phone "13900000000" exists
- WHEN the user calls `POST /api/auth/login` with account "13900000000"
- THEN the system SHALL return `code=1` with `message="用户名或密码错误"`

#### Scenario: 手机号登录

- GIVEN a registered user with phone "13800138000"
- WHEN the user calls `POST /api/auth/login` with account "13800138000" and correct password
- THEN the system SHALL return `code=0` and the user's information

---

### Requirement: API 响应规范

- The system SHALL wrap all responses in `ApiResponse<T>` format.
- The system SHALL use `code=0` for success, `code=1` for business errors.
- The system SHALL provide Chinese-language error messages for end-user readability.

#### Scenario: 统一成功响应格式

- GIVEN any successful API call
- WHEN the response is returned
- THEN the JSON structure SHALL be `{ "code": 0, "message": "...", "data": {...} }`

#### Scenario: 统一失败响应格式

- GIVEN any failed API call
- WHEN the response is returned
- THEN the JSON structure SHALL be `{ "code": 1, "message": "错误描述", "data": null }`

---

### Requirement: 已登录用户修改密码

- The system SHALL support password change for authenticated users.
- The system SHALL require old password verification before change.
- The system SHALL reject when old password does not match, returning message "密码已变更".
- The system SHALL reject when new password is identical to old password, returning message "新密码不能与旧密码相同".
- The system SHALL enforce password length 6-32 characters.
- The system SHALL hash the new password with SHA-256 before storage.

#### Scenario: 正常修改密码
- GIVEN user "testuser" with current password "oldPass123"
- WHEN calling `POST /api/auth/change-password` with `{userId, oldPassword: "oldPass123", newPassword: "newPass456"}`
- THEN the system SHALL return `code=0` with `message="密码修改成功"`
- AND the new password SHALL be effective for subsequent logins

#### Scenario: 旧密码错误
- GIVEN user "testuser" with current password "oldPass123"
- WHEN calling `POST /api/auth/change-password` with oldPassword "wrongOldPass"
- THEN the system SHALL return `code=1` with `message="密码已变更"`

#### Scenario: 新旧密码相同
- GIVEN user "testuser" with current password "samePass123"
- WHEN calling `POST /api/auth/change-password` with newPassword also "samePass123"
- THEN the system SHALL return `code=1` with `message="新密码不能与旧密码相同"`

#### Scenario: 新密码不符合长度要求
- GIVEN any valid user
- WHEN calling `POST /api/auth/change-password` with newPassword length < 6 or > 32
- THEN the system SHALL return `code=1` with validation error message

---

### Requirement: 忘记密码 — 发送验证码

- The system SHALL support sending a 6-digit verification code to a registered phone number.
- The system SHALL verify the phone number is registered before sending.
- The system SHALL store the verification code with a 5-minute expiry.
- The system SHALL limit sending frequency to once per 60 seconds per phone number.

#### Scenario: 正常发送验证码
- GIVEN phone "13800138000" is registered
- WHEN calling `POST /api/auth/send-reset-code` with `{phone: "13800138000"}`
- THEN the system SHALL return `code=0` with `message="验证码已发送"`
- AND a 6-digit code SHALL be cached for 5 minutes

#### Scenario: 手机号未注册
- GIVEN phone "13900000000" is NOT registered
- WHEN calling `POST /api/auth/send-reset-code` with `{phone: "13900000000"}`
- THEN the system SHALL return `code=1` with `message="该手机号未注册"`

#### Scenario: 频繁发送限制（60秒内）
- GIVEN a verification code was sent to phone "13800138000" within 60 seconds
- WHEN another `POST /api/auth/send-reset-code` request arrives
- THEN the system SHALL return `code=1` with `message="验证码已发送，请60秒后重试"`

---

### Requirement: 忘记密码 — 验证码重置

- The system SHALL support password reset using phone + verification code.
- The system SHALL verify the code matches and has not expired.
- The system SHALL clear the verification code after successful reset.
- The system SHALL reject when new password is identical to current password.
- The system SHALL enforce password length 6-32 characters.

#### Scenario: 正常重置密码
- GIVEN valid verification code "123456" cached for phone "13800138000"
- WHEN calling `POST /api/auth/reset-password` with `{phone, code: "123456", newPassword: "newPass789"}`
- THEN the system SHALL return `code=0` with `message="密码重置成功"`
- AND the verification code SHALL be removed from cache

#### Scenario: 验证码错误
- GIVEN cached code is "123456" for phone "13800138000"
- WHEN calling with code "654321"
- THEN the system SHALL return `code=1` with `message="验证码错误"`

#### Scenario: 验证码已过期
- GIVEN verification code was sent 6 minutes ago (expired)
- WHEN calling `POST /api/auth/reset-password`
- THEN the system SHALL return `code=1` with `message="验证码已过期，请重新获取"`