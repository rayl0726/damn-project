# Skill: Test-Driven Development

## Purpose
强制执行 TDD 循环：**RED → GREEN → REFACTOR**。先写失败的测试，再写最简代码通过测试，最后重构。

## When to Use
- 实现任何新功能时
- 修复 bug 时（先写复现测试）
- 重构已有代码时

## Rules

### IF A SKILL APPLIES, YOU MUST USE IT

1. **绝不跳过 RED**：在实现代码前，测试必须先运行并**失败**。
2. **最简实现**：只写让测试通过的最少代码 - 不过度设计。
3. **REFACTOR 是小步快跑**：每次重构保持测试绿色。
4. **测试就是规范的可执行版本**：测试方法名就是需求场景。

## TDD Cycle

```
1. RED    → 写测试，运行，确认失败
2. GREEN  → 写最简实现，运行，确认通过
3. REFACTOR → 优化代码结构，运行，确认仍通过
4. 重复
```

## Test Template for This Project

```java
package meet.login.service;

import meet.login.dao.UserDao;
import meet.login.model.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class UserServiceImplTest {

    @Autowired
    private UserService userService;
    
    @Autowired
    private UserDao userDao;

    @BeforeEach
    void setUp() {
        // 清理测试数据
        userDao.deleteAll();
    }

    @Test
    @DisplayName("register_newUser_shouldSucceed")
    void register_newUser_shouldSucceed() {
        // Given
        RegisterRequest req = new RegisterRequest();
        req.setUsername("newuser");
        req.setPhone("13900000000");
        req.setPassword("pass1234");

        // When
        LoginResponse resp = userService.register(req);

        // Then
        assertNotNull(resp);
        assertEquals("newuser", resp.getUsername());
    }
}
```

## Verification

每个 TDD 循环结束时：
```bash
./mvnw test -pl login-module -Dtest=TheTestClass
```

全部完成后：
```bash
./mvnw test
```