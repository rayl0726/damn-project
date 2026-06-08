package meet.login.service;

import meet.login.model.*;

public interface UserService {

    LoginResponse register(RegisterRequest request);

    LoginResponse login(LoginRequest request);

    LoginResponse changePassword(ChangePasswordRequest request);

    void sendResetCode(SendResetCodeRequest request);

    LoginResponse resetPassword(ResetPasswordRequest request);
}
