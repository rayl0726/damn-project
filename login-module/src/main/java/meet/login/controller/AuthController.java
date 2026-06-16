package meet.login.controller;

import meet.login.model.ApiResponse;
import meet.login.model.ChangePasswordRequest;
import meet.login.model.LoginRequest;
import meet.login.model.LoginResponse;
import meet.login.model.RegisterRequest;
import meet.login.model.ResetPasswordRequest;
import meet.login.model.SendResetCodeRequest;
import meet.login.service.UserService;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/register")
    public ApiResponse<LoginResponse> register(@Valid @RequestBody RegisterRequest request, BindingResult bindingResult) {
        if (bindingResult.hasErrors()) {
            return ApiResponse.failure(bindingResult.getFieldError().getDefaultMessage());
        }
        try {
            LoginResponse response = userService.register(request);
            return ApiResponse.success("注册成功", response);
        } catch (IllegalArgumentException ex) {
            return ApiResponse.failure(ex.getMessage());
        }
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request, BindingResult bindingResult) {
        if (bindingResult.hasErrors()) {
            return ApiResponse.failure(bindingResult.getFieldError().getDefaultMessage());
        }
        try {
            LoginResponse response = userService.login(request);
            return ApiResponse.success("登录成功", response);
        } catch (IllegalArgumentException ex) {
            return ApiResponse.failure(ex.getMessage());
        }
    }

    @PostMapping("/change-password")
    public ApiResponse<LoginResponse> changePassword(@Valid @RequestBody ChangePasswordRequest request, BindingResult bindingResult) {
        if (bindingResult.hasErrors()) {
            return ApiResponse.failure(bindingResult.getFieldError().getDefaultMessage());
        }
        try {
            LoginResponse response = userService.changePassword(request);
            return ApiResponse.success("密码修改成功", response);
        } catch (IllegalArgumentException ex) {
            return ApiResponse.failure(ex.getMessage());
        }
    }

    @PostMapping("/send-reset-code")
    public ApiResponse<Void> sendResetCode(@Valid @RequestBody SendResetCodeRequest request, BindingResult bindingResult) {
        if (bindingResult.hasErrors()) {
            return ApiResponse.failure(bindingResult.getFieldError().getDefaultMessage());
        }
        try {
            userService.sendResetCode(request);
            return ApiResponse.success("验证码已发送", null);
        } catch (IllegalArgumentException ex) {
            return ApiResponse.failure(ex.getMessage());
        }
    }

    @PostMapping("/reset-password")
    public ApiResponse<LoginResponse> resetPassword(@Valid @RequestBody ResetPasswordRequest request, BindingResult bindingResult) {
        if (bindingResult.hasErrors()) {
            return ApiResponse.failure(bindingResult.getFieldError().getDefaultMessage());
        }
        try {
            LoginResponse response = userService.resetPassword(request);
            return ApiResponse.success("密码重置成功", response);
        } catch (IllegalArgumentException ex) {
            return ApiResponse.failure(ex.getMessage());
        }
    }
}
