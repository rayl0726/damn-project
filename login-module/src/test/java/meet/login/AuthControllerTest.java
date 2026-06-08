package meet.login;

import com.fasterxml.jackson.databind.ObjectMapper;
import meet.login.model.*;
import meet.login.service.VerificationCodeCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private VerificationCodeCache codeCache;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM `user`");
    }

    @Test
    void register_validRequest_shouldReturnSuccess() throws Exception {
        RegisterRequest request = new RegisterRequest();
        request.setUsername("controlleruser");
        request.setPhone("13800138100");
        request.setPassword("123456");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.username").value("controlleruser"));
    }

    @Test
    void register_blankUsername_shouldReturnFailure() throws Exception {
        RegisterRequest request = new RegisterRequest();
        request.setUsername("");
        request.setPhone("13800138101");
        request.setPassword("123456");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1));
    }

    @Test
    void login_validCredentials_shouldReturnSuccess() throws Exception {
        RegisterRequest registerRequest = new RegisterRequest();
        registerRequest.setUsername("loginctrl");
        registerRequest.setPhone("13800138102");
        registerRequest.setPassword("123456");

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(registerRequest)));

        LoginRequest loginRequest = new LoginRequest();
        loginRequest.setAccount("loginctrl");
        loginRequest.setPassword("123456");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.username").value("loginctrl"));
    }

    @Test
    void login_wrongPassword_shouldReturnFailure() throws Exception {
        RegisterRequest registerRequest = new RegisterRequest();
        registerRequest.setUsername("wrongpw");
        registerRequest.setPhone("13800138103");
        registerRequest.setPassword("rightPass");

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(registerRequest)));

        LoginRequest loginRequest = new LoginRequest();
        loginRequest.setAccount("wrongpw");
        loginRequest.setPassword("wrongPass");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1));
    }

    @Test
    void changePassword_correctOldPassword_shouldReturnSuccess() throws Exception {
        RegisterRequest registerReq = new RegisterRequest();
        registerReq.setUsername("cpuser");
        registerReq.setPhone("13800138200");
        registerReq.setPassword("oldPass123");

        String registerJson = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerReq)))
                .andReturn().getResponse().getContentAsString();
        LoginResponse loginResp = objectMapper.readValue(
                objectMapper.readTree(registerJson).get("data").toString(), LoginResponse.class);

        ChangePasswordRequest changeReq = new ChangePasswordRequest();
        changeReq.setUserId(loginResp.getUserId());
        changeReq.setOldPassword("oldPass123");
        changeReq.setNewPassword("newPass456");

        mockMvc.perform(post("/api/auth/change-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(changeReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.message").value("密码修改成功"));
    }

    @Test
    void changePassword_wrongOldPassword_shouldReturnFailure() throws Exception {
        RegisterRequest registerReq = new RegisterRequest();
        registerReq.setUsername("wrongcp");
        registerReq.setPhone("13800138201");
        registerReq.setPassword("rightPass");

        String registerJson = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerReq)))
                .andReturn().getResponse().getContentAsString();
        LoginResponse loginResp = objectMapper.readValue(
                objectMapper.readTree(registerJson).get("data").toString(), LoginResponse.class);

        ChangePasswordRequest changeReq = new ChangePasswordRequest();
        changeReq.setUserId(loginResp.getUserId());
        changeReq.setOldPassword("wrongPass");
        changeReq.setNewPassword("newPass123");

        mockMvc.perform(post("/api/auth/change-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(changeReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.message").value("密码已变更"));
    }

    @Test
    void sendResetCode_existingPhone_shouldReturnSuccess() throws Exception {
        RegisterRequest registerReq = new RegisterRequest();
        registerReq.setUsername("sendcode");
        registerReq.setPhone("13800138210");
        registerReq.setPassword("pass123456");
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(registerReq)));

        SendResetCodeRequest sendReq = new SendResetCodeRequest();
        sendReq.setPhone("13800138210");

        mockMvc.perform(post("/api/auth/send-reset-code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sendReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.message").value("验证码已发送"));
    }

    @Test
    void sendResetCode_nonExistentPhone_shouldReturnFailure() throws Exception {
        SendResetCodeRequest sendReq = new SendResetCodeRequest();
        sendReq.setPhone("13900000000");

        mockMvc.perform(post("/api/auth/send-reset-code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sendReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.message").value("该手机号未注册"));
    }

    @Test
    void resetPassword_validCode_shouldReturnSuccess() throws Exception {
        RegisterRequest registerReq = new RegisterRequest();
        registerReq.setUsername("resetctr");
        registerReq.setPhone("13800138220");
        registerReq.setPassword("oldPass456");
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(registerReq)));

        String code = codeCache.generate("13800138220");

        ResetPasswordRequest resetReq = new ResetPasswordRequest();
        resetReq.setPhone("13800138220");
        resetReq.setCode(code);
        resetReq.setNewPassword("newPass999");

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(resetReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.message").value("密码重置成功"));
    }

    @Test
    void resetPassword_wrongCode_shouldReturnFailure() throws Exception {
        RegisterRequest registerReq = new RegisterRequest();
        registerReq.setUsername("wrongcr");
        registerReq.setPhone("13800138221");
        registerReq.setPassword("oldPass456");
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(registerReq)));

        codeCache.generate("13800138221");

        ResetPasswordRequest resetReq = new ResetPasswordRequest();
        resetReq.setPhone("13800138221");
        resetReq.setCode("000000");
        resetReq.setNewPassword("newPass999");

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(resetReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.message").value("验证码错误"));
    }
}