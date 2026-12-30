package com.eldercare.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eldercare.common.BizException;
import com.eldercare.common.TimeUtil;
import com.eldercare.user.dto.UserDtos.CurrentUserVO;
import com.eldercare.user.dto.UserDtos.LoginRequest;
import com.eldercare.user.dto.UserDtos.LoginResultVO;
import com.eldercare.user.dto.UserDtos.LoginUserVO;
import com.eldercare.user.dto.UserDtos.PasswordChangeRequest;
import com.eldercare.user.dto.UserDtos.ProfileUpdateRequest;
import com.eldercare.user.dto.UserDtos.RegisterRequest;
import com.eldercare.user.dto.UserDtos.UserVO;
import com.eldercare.user.entity.UserAccount;
import com.eldercare.user.enums.AccountStatus;
import com.eldercare.user.enums.Role;
import com.eldercare.user.mapper.UserAccountMapper;
import com.eldercare.user.security.CurrentUser;
import com.eldercare.user.security.PasswordHasher;
import com.eldercare.user.security.TokenService;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final UserAccountMapper accountMapper;
    private final PasswordHasher passwordHasher;
    private final TokenService tokenService;

    public AuthService(UserAccountMapper accountMapper, PasswordHasher passwordHasher, TokenService tokenService) {
        this.accountMapper = accountMapper;
        this.passwordHasher = passwordHasher;
        this.tokenService = tokenService;
    }

    @Transactional
    public UserVO register(RegisterRequest request) {
        if (request == null) {
            throw BizException.badRequest("请填写注册信息");
        }
        String username = Validation.requireUsername(request.username());
        String password = Validation.requirePassword(request.password());
        if (request.confirmPassword() == null || !password.equals(request.confirmPassword())) {
            throw BizException.badRequest("两次输入的密码不一致");
        }
        String realName = Validation.requireText(request.realName(), "姓名", 32);
        String phone = Validation.requirePhone(request.phone());
        String role = request.role() == null ? "" : request.role().trim().toUpperCase(Locale.ROOT);
        if (!Role.ELDER.name().equals(role) && !Role.FAMILY.name().equals(role)) {
            throw BizException.badRequest("仅支持注册老人或家属账号");
        }
        Long count = accountMapper.selectCount(new LambdaQueryWrapper<UserAccount>()
                .eq(UserAccount::getUsername, username));
        if (count > 0) {
            throw BizException.conflict("用户名已存在");
        }
        UserAccount account = new UserAccount();
        account.setUsername(username);
        account.setPasswordHash(passwordHasher.hash(password));
        account.setRealName(realName);
        account.setPhone(phone);
        account.setRole(role);
        account.setStatus(AccountStatus.ENABLED.name());
        account.setMustChangePassword(false);
        account.setCreatedAt(TimeUtil.now());
        account.setUpdatedAt(TimeUtil.now());
        try {
            accountMapper.insert(account);
        } catch (DuplicateKeyException ex) {
            throw BizException.conflict("用户名已存在");
        }
        return toVO(account);
    }

    public LoginResultVO login(LoginRequest request) {
        if (request == null || request.username() == null || request.password() == null) {
            throw BizException.unauthorized("用户名或密码错误");
        }
        UserAccount account = accountMapper.selectOne(new LambdaQueryWrapper<UserAccount>()
                .eq(UserAccount::getUsername, request.username().trim()));
        if (account == null || !AccountStatus.ENABLED.name().equals(account.getStatus())
                || !passwordHasher.matches(request.password(), account.getPasswordHash())) {
            throw BizException.unauthorized("用户名或密码错误");
        }
        TokenService.TokenPair pair = tokenService.issue(account.getId());
        return loginResult(pair, account);
    }

    public LoginResultVO refresh(String refreshToken) {
        TokenService.Rotation rotation = tokenService.rotateRefresh(refreshToken);
        UserAccount account = accountMapper.selectById(rotation.userId());
        if (account == null) {
            throw BizException.unauthorized("登录已失效，请重新登录");
        }
        return new LoginResultVO(rotation.accessToken(), rotation.refreshToken(), "Bearer", rotation.expiresIn(),
                Boolean.TRUE.equals(account.getMustChangePassword()), new LoginUserVO(account.getId(),
                account.getUsername(), account.getRealName(), account.getRole()));
    }

    public CurrentUserVO me(CurrentUser current) {
        UserAccount account = accountMapper.selectById(current.id());
        if (account == null) {
            throw BizException.notFound("账号不存在");
        }
        return new CurrentUserVO(account.getId(), account.getUsername(), account.getRealName(), account.getPhone(),
                account.getRole(), Boolean.TRUE.equals(account.getMustChangePassword()));
    }

    public CurrentUserVO updateProfile(CurrentUser current, ProfileUpdateRequest request) {
        if (request == null) {
            throw BizException.badRequest("请填写资料");
        }
        String realName = Validation.requireText(request.realName(), "姓名", 32);
        String phone = Validation.requirePhone(request.phone());
        accountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                .eq(UserAccount::getId, current.id())
                .set(UserAccount::getRealName, realName)
                .set(UserAccount::getPhone, phone)
                .set(UserAccount::getUpdatedAt, TimeUtil.now()));
        return me(new CurrentUser(current.id(), current.username(), realName, current.role(),
                current.mustChangePassword()));
    }

    @Transactional
    public void changePassword(CurrentUser current, PasswordChangeRequest request) {
        if (request == null) {
            throw BizException.badRequest("请填写密码信息");
        }
        UserAccount account = accountMapper.selectById(current.id());
        if (account == null) {
            throw BizException.notFound("账号不存在");
        }
        if (!passwordHasher.matches(request.oldPassword(), account.getPasswordHash())) {
            throw BizException.badRequest("原密码错误");
        }
        String newPassword = Validation.requirePassword(request.newPassword());
        if (request.confirmPassword() == null || !newPassword.equals(request.confirmPassword())) {
            throw BizException.badRequest("两次输入的新密码不一致");
        }
        if (passwordHasher.matches(newPassword, account.getPasswordHash())) {
            throw BizException.badRequest("新密码不能与原密码相同");
        }
        accountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                .eq(UserAccount::getId, account.getId())
                .set(UserAccount::getPasswordHash, passwordHasher.hash(newPassword))
                .set(UserAccount::getMustChangePassword, false)
                .set(UserAccount::getUpdatedAt, TimeUtil.now()));
        tokenService.revokeAll(account.getId());
    }

    private LoginResultVO loginResult(TokenService.TokenPair pair, UserAccount account) {
        return new LoginResultVO(pair.accessToken(), pair.refreshToken(), "Bearer", pair.expiresIn(),
                Boolean.TRUE.equals(account.getMustChangePassword()), new LoginUserVO(account.getId(),
                account.getUsername(), account.getRealName(), account.getRole()));
    }

    private UserVO toVO(UserAccount account) {
        return new UserVO(account.getId(), account.getUsername(), account.getRealName(), account.getPhone(),
                account.getRole(), account.getStatus(), Boolean.TRUE.equals(account.getMustChangePassword()),
                account.getCreatedAt());
    }
}