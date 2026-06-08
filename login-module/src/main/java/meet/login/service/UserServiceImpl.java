package meet.login.service;

import meet.login.dao.UserDao;
import meet.login.model.*;
import meet.login.util.PasswordUtil;
import meet.login.util.UserIdUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserServiceImpl implements UserService {

    private final UserDao userDao;
    private final VerificationCodeCache codeCache;

    public UserServiceImpl(UserDao userDao, VerificationCodeCache codeCache) {
        this.userDao = userDao;
        this.codeCache = codeCache;
    }

    @Override
    @Transactional
    public LoginResponse register(RegisterRequest request) {
        String username = request.getUsername().trim();
        String phone = request.getPhone().trim();
        String password = request.getPassword().trim();

        if (userDao.findByUsername(username).isPresent()) {
            throw new IllegalArgumentException("用户名已存在");
        }
        if (userDao.findByPhone(phone).isPresent()) {
            throw new IllegalArgumentException("手机号已存在");
        }

        User user = new User();
        user.setUserId(UserIdUtil.nextUserId());
        user.setUsername(username);
        user.setPhone(phone);
        user.setPassword(PasswordUtil.encode(password));
        userDao.save(user);
        return new LoginResponse(user.getUserId(), user.getUsername(), user.getPhone());
    }

    @Override
    public LoginResponse login(LoginRequest request) {
        String account = request.getAccount().trim();
        String password = request.getPassword().trim();

        User user = userDao.findByAccount(account)
                .orElseThrow(() -> new IllegalArgumentException("用户不存在"));

        if (!PasswordUtil.matches(password, user.getPassword())) {
            throw new IllegalArgumentException("用户名或密码错误");
        }

        return new LoginResponse(user.getUserId(), user.getUsername(), user.getPhone());
    }

    @Override
    @Transactional
    public LoginResponse changePassword(ChangePasswordRequest request) {
        Long userId = request.getUserId();
        String oldPassword = request.getOldPassword().trim();
        String newPassword = request.getNewPassword().trim();

        User user = userDao.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("用户不存在"));

        if (!PasswordUtil.matches(oldPassword, user.getPassword())) {
            throw new IllegalArgumentException("密码已变更");
        }
        if (PasswordUtil.matches(newPassword, user.getPassword())) {
            throw new IllegalArgumentException("新密码不能与旧密码相同");
        }

        userDao.updatePassword(user.getUserId(), PasswordUtil.encode(newPassword));
        return new LoginResponse(user.getUserId(), user.getUsername(), user.getPhone());
    }

    @Override
    public void sendResetCode(SendResetCodeRequest request) {
        String phone = request.getPhone().trim();

        if (!userDao.findByPhone(phone).isPresent()) {
            throw new IllegalArgumentException("该手机号未注册");
        }

        codeCache.generate(phone);
    }

    @Override
    @Transactional
    public LoginResponse resetPassword(ResetPasswordRequest request) {
        String phone = request.getPhone().trim();
        String code = request.getCode().trim();
        String newPassword = request.getNewPassword().trim();

        User user = userDao.findByPhone(phone)
                .orElseThrow(() -> new IllegalArgumentException("该手机号未注册"));

        codeCache.verify(phone, code);

        if (PasswordUtil.matches(newPassword, user.getPassword())) {
            throw new IllegalArgumentException("新密码不能与旧密码相同");
        }

        userDao.updatePassword(user.getUserId(), PasswordUtil.encode(newPassword));
        codeCache.remove(phone);
        return new LoginResponse(user.getUserId(), user.getUsername(), user.getPhone());
    }
}
