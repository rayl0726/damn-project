package meet.login;

import meet.login.dao.UserDao;
import meet.login.model.*;
import meet.login.service.UserServiceImpl;
import meet.login.service.VerificationCodeCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class UserServiceImplTest {

    @Autowired
    private UserServiceImpl userService;

    @Autowired
    private UserDao userDao;

    @Autowired
    private VerificationCodeCache codeCache;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM `user`");
    }

    @Test
    void register_validRequest_shouldSucceed() {
        RegisterRequest request = new RegisterRequest();
        request.setUsername("testuser");
        request.setPhone("13800138000");
        request.setPassword("123456");

        LoginResponse response = userService.register(request);
        assertNotNull(response);
        assertEquals("testuser", response.getUsername());
        assertEquals("13800138000", response.getPhone());
        assertNotNull(response.getUserId());
    }

    @Test
    void register_duplicateUsername_shouldThrow() {
        RegisterRequest request1 = new RegisterRequest();
        request1.setUsername("dupuser");
        request1.setPhone("13800138001");
        request1.setPassword("123456");
        userService.register(request1);

        RegisterRequest request2 = new RegisterRequest();
        request2.setUsername("dupuser");
        request2.setPhone("13800138002");
        request2.setPassword("123456");

        assertThrows(IllegalArgumentException.class, () -> userService.register(request2));
    }

    @Test
    void login_validCredentials_shouldSucceed() {
        RegisterRequest registerRequest = new RegisterRequest();
        registerRequest.setUsername("loginuser");
        registerRequest.setPhone("13800138003");
        registerRequest.setPassword("123456");
        userService.register(registerRequest);

        LoginRequest loginRequest = new LoginRequest();
        loginRequest.setAccount("loginuser");
        loginRequest.setPassword("123456");

        LoginResponse response = userService.login(loginRequest);
        assertNotNull(response);
        assertEquals("loginuser", response.getUsername());
    }

    @Test
    void login_wrongPassword_shouldThrow() {
        RegisterRequest registerRequest = new RegisterRequest();
        registerRequest.setUsername("pwuser");
        registerRequest.setPhone("13800138004");
        registerRequest.setPassword("rightPass");
        userService.register(registerRequest);

        LoginRequest loginRequest = new LoginRequest();
        loginRequest.setAccount("pwuser");
        loginRequest.setPassword("wrongPass");

        assertThrows(IllegalArgumentException.class, () -> userService.login(loginRequest));
    }

    @Test
    void login_nonexistentUser_shouldThrow() {
        LoginRequest loginRequest = new LoginRequest();
        loginRequest.setAccount("nobody");
        loginRequest.setPassword("123456");

        assertThrows(IllegalArgumentException.class, () -> userService.login(loginRequest));
    }

    @Test
    void changePassword_correctOldPassword_shouldSucceed() {
        RegisterRequest req = new RegisterRequest();
        req.setUsername("changepw");
        req.setPhone("13800138010");
        req.setPassword("oldPass123");
        LoginResponse registerResp = userService.register(req);

        ChangePasswordRequest changeReq = new ChangePasswordRequest();
        changeReq.setUserId(registerResp.getUserId());
        changeReq.setOldPassword("oldPass123");
        changeReq.setNewPassword("newPass456");

        LoginResponse response = userService.changePassword(changeReq);
        assertNotNull(response);
        assertEquals(registerResp.getUserId(), response.getUserId());
    }

    @Test
    void changePassword_wrongOldPassword_shouldThrow() {
        RegisterRequest req = new RegisterRequest();
        req.setUsername("wrongold");
        req.setPhone("13800138011");
        req.setPassword("correctPass");
        LoginResponse registerResp = userService.register(req);

        ChangePasswordRequest changeReq = new ChangePasswordRequest();
        changeReq.setUserId(registerResp.getUserId());
        changeReq.setOldPassword("wrongPass");
        changeReq.setNewPassword("newPass123");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> userService.changePassword(changeReq));
        assertEquals("密码已变更", ex.getMessage());
    }

    @Test
    void changePassword_sameOldNewPassword_shouldThrow() {
        RegisterRequest req = new RegisterRequest();
        req.setUsername("samepw");
        req.setPhone("13800138012");
        req.setPassword("samePass123");
        LoginResponse registerResp = userService.register(req);

        ChangePasswordRequest changeReq = new ChangePasswordRequest();
        changeReq.setUserId(registerResp.getUserId());
        changeReq.setOldPassword("samePass123");
        changeReq.setNewPassword("samePass123");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> userService.changePassword(changeReq));
        assertEquals("新密码不能与旧密码相同", ex.getMessage());
    }

    @Test
    void sendResetCode_existingPhone_shouldNotThrow() {
        RegisterRequest req = new RegisterRequest();
        req.setUsername("resetuser");
        req.setPhone("13800138020");
        req.setPassword("pass123456");
        userService.register(req);

        SendResetCodeRequest sendReq = new SendResetCodeRequest();
        sendReq.setPhone("13800138020");

        assertDoesNotThrow(() -> userService.sendResetCode(sendReq));
    }

    @Test
    void sendResetCode_nonExistentPhone_shouldThrow() {
        SendResetCodeRequest sendReq = new SendResetCodeRequest();
        sendReq.setPhone("13900000000");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> userService.sendResetCode(sendReq));
        assertEquals("该手机号未注册", ex.getMessage());
    }

    @Test
    void resetPassword_validCode_shouldSucceed() {
        RegisterRequest req = new RegisterRequest();
        req.setUsername("resetok");
        req.setPhone("13800138030");
        req.setPassword("oldPass456");
        userService.register(req);

        String code = codeCache.generate("13800138030");

        ResetPasswordRequest resetReq = new ResetPasswordRequest();
        resetReq.setPhone("13800138030");
        resetReq.setCode(code);
        resetReq.setNewPassword("newPass789");

        LoginResponse response = userService.resetPassword(resetReq);
        assertNotNull(response);
        assertEquals("resetok", response.getUsername());
    }

    @Test
    void resetPassword_wrongCode_shouldThrow() {
        RegisterRequest req = new RegisterRequest();
        req.setUsername("wrongcode");
        req.setPhone("13800138031");
        req.setPassword("oldPass456");
        userService.register(req);

        SendResetCodeRequest sendReq = new SendResetCodeRequest();
        sendReq.setPhone("13800138031");
        userService.sendResetCode(sendReq);

        ResetPasswordRequest resetReq = new ResetPasswordRequest();
        resetReq.setPhone("13800138031");
        resetReq.setCode("000000");
        resetReq.setNewPassword("newPass789");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> userService.resetPassword(resetReq));
        assertEquals("验证码错误", ex.getMessage());
    }
}