package com.eldercare.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eldercare.common.BizException;
import com.eldercare.common.PageResult;
import com.eldercare.common.TimeUtil;
import com.eldercare.user.dto.UserDtos.AccountCreateRequest;
import com.eldercare.user.dto.UserDtos.AccountUpdateRequest;
import com.eldercare.user.dto.UserDtos.DoctorVO;
import com.eldercare.user.dto.UserDtos.StatusResultVO;
import com.eldercare.user.dto.UserDtos.UserVO;
import com.eldercare.user.entity.UserAccount;
import com.eldercare.user.enums.AccountStatus;
import com.eldercare.user.enums.Role;
import com.eldercare.user.mapper.UserAccountMapper;
import com.eldercare.user.security.CurrentUser;
import com.eldercare.user.security.PasswordHasher;
import com.eldercare.user.security.TokenService;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserAdminService {
    private final UserAccountMapper accountMapper;
    private final PasswordHasher passwordHasher;
    private final TokenService tokenService;

    public UserAdminService(UserAccountMapper accountMapper, PasswordHasher passwordHasher, TokenService tokenService) {
        this.accountMapper = accountMapper;
        this.passwordHasher = passwordHasher;
        this.tokenService = tokenService;
    }

    public PageResult<UserVO> listUsers(String role, String keyword, String status, int page, int size) {
        int p = normalizePage(page);
        int s = normalizeSize(size);
        List<UserAccount> all = accountMapper.selectList(new LambdaQueryWrapper<UserAccount>()
                .in(UserAccount::getRole, Role.ELDER.name(), Role.FAMILY.name()));
        List<UserAccount> filtered = all.stream()
                .filter(a -> role == null || role.isBlank() || role.equalsIgnoreCase(a.getRole()))
                .filter(a -> status == null || status.isBlank() || status.equalsIgnoreCase(a.getStatus()))
                .filter(a -> keyword == null || keyword.isBlank()
                        || contains(a.getUsername(), keyword) || contains(a.getRealName(), keyword)
                        || contains(a.getPhone(), keyword))
                .sorted(Comparator.comparing(UserAccount::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(UserAccount::getId, Comparator.reverseOrder()))
                .toList();
        List<UserVO> records = slice(filtered, p, s).stream().map(this::toUserVO).toList();
        return new PageResult<>(records, filtered.size(), p, s);
    }

    public PageResult<DoctorVO> listDoctors(String keyword, String status, int page, int size) {
        int p = normalizePage(page);
        int s = normalizeSize(size);
        List<UserAccount> all = accountMapper.selectList(new LambdaQueryWrapper<UserAccount>()
                .eq(UserAccount::getRole, Role.DOCTOR.name()));
        List<UserAccount> filtered = all.stream()
                .filter(a -> status == null || status.isBlank() || status.equalsIgnoreCase(a.getStatus()))
                .filter(a -> keyword == null || keyword.isBlank()
                        || contains(a.getUsername(), keyword) || contains(a.getRealName(), keyword)
                        || contains(a.getPhone(), keyword))
                .sorted(Comparator.comparing(UserAccount::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(UserAccount::getId, Comparator.reverseOrder()))
                .toList();
        List<DoctorVO> records = slice(filtered, p, s).stream().map(this::toDoctorVO).toList();
        return new PageResult<>(records, filtered.size(), p, s);
    }

    @Transactional
    public UserVO createUser(AccountCreateRequest request) {
        if (request == null) {
            throw BizException.badRequest("请填写账号信息");
        }
        String role = request.role() == null ? "" : request.role().trim().toUpperCase(Locale.ROOT);
        if (!Role.ELDER.name().equals(role) && !Role.FAMILY.name().equals(role)) {
            throw BizException.badRequest("仅支持新增老人或家属账号");
        }
        UserAccount account = buildAccount(request.username(), request.password(), request.realName(),
                request.phone(), role);
        return toUserVO(account);
    }

    @Transactional
    public DoctorVO createDoctor(AccountCreateRequest request) {
        if (request == null) {
            throw BizException.badRequest("请填写医生信息");
        }
        UserAccount account = buildAccount(request.username(), request.password(), request.realName(),
                request.phone(), Role.DOCTOR.name());
        return toDoctorVO(account);
    }

    private UserAccount buildAccount(String rawUsername, String rawPassword, String rawRealName, String rawPhone,
                                     String role) {
        String username = Validation.requireUsername(rawUsername);
        String password = Validation.requirePassword(rawPassword);
        String realName = Validation.requireText(rawRealName, "姓名", 32);
        String phone = Validation.requirePhone(rawPhone);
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
        return account;
    }

    public UserVO updateUser(Long id, AccountUpdateRequest request) {
        UserAccount account = requireTarget(id, Role.ELDER, Role.FAMILY);
        if (request == null) {
            throw BizException.badRequest("请填写账号信息");
        }
        String realName = Validation.requireText(request.realName(), "姓名", 32);
        String phone = Validation.requirePhone(request.phone());
        accountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                .eq(UserAccount::getId, id)
                .set(UserAccount::getRealName, realName)
                .set(UserAccount::getPhone, phone)
                .set(UserAccount::getUpdatedAt, TimeUtil.now()));
        return toUserVO(accountMapper.selectById(id));
    }

    public DoctorVO updateDoctor(Long id, AccountUpdateRequest request) {
        requireTarget(id, Role.DOCTOR);
        if (request == null) {
            throw BizException.badRequest("请填写医生信息");
        }
        String realName = Validation.requireText(request.realName(), "姓名", 32);
        String phone = Validation.requirePhone(request.phone());
        accountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                .eq(UserAccount::getId, id)
                .set(UserAccount::getRealName, realName)
                .set(UserAccount::getPhone, phone)
                .set(UserAccount::getUpdatedAt, TimeUtil.now()));
        return toDoctorVO(accountMapper.selectById(id));
    }

    @Transactional
    public StatusResultVO updateStatus(CurrentUser operator, Long id, String status, Role... allowedRoles) {
        requireTarget(id, allowedRoles);
        String target = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!AccountStatus.ENABLED.name().equals(target) && !AccountStatus.DISABLED.name().equals(target)) {
            throw BizException.badRequest("账号状态不合法");
        }
        if (operator.id().equals(id) && AccountStatus.DISABLED.name().equals(target)) {
            throw BizException.badRequest("不能禁用当前登录账号");
        }
        accountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                .eq(UserAccount::getId, id)
                .set(UserAccount::getStatus, target)
                .set(UserAccount::getUpdatedAt, TimeUtil.now()));
        if (AccountStatus.DISABLED.name().equals(target)) {
            tokenService.revokeAll(id);
        }
        return new StatusResultVO(id, target);
    }

    @Transactional
    public void resetPassword(Long id, Role... allowedRoles) {
        requireTarget(id, allowedRoles);
        accountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                .eq(UserAccount::getId, id)
                .set(UserAccount::getPasswordHash, passwordHasher.hash("123456"))
                .set(UserAccount::getMustChangePassword, true)
                .set(UserAccount::getUpdatedAt, TimeUtil.now()));
        tokenService.revokeAll(id);
    }

    public UserVO requireUser(Long id) {
        UserAccount account = accountMapper.selectById(id);
        if (account == null) {
            throw BizException.notFound("账号不存在");
        }
        return toUserVO(account);
    }

    private UserAccount requireTarget(Long id, Role... allowedRoles) {
        UserAccount account = accountMapper.selectById(id);
        if (account == null) {
            throw BizException.notFound("账号不存在");
        }
        boolean ok = false;
        for (Role role : allowedRoles) {
            if (role.name().equals(account.getRole())) {
                ok = true;
                break;
            }
        }
        if (!ok) {
            throw BizException.notFound("账号不存在");
        }
        return account;
    }

    private UserVO toUserVO(UserAccount account) {
        return new UserVO(account.getId(), account.getUsername(), account.getRealName(),
                Validation.maskPhone(account.getPhone()), account.getRole(), account.getStatus(),
                Boolean.TRUE.equals(account.getMustChangePassword()), account.getCreatedAt());
    }

    private DoctorVO toDoctorVO(UserAccount account) {
        return new DoctorVO(account.getId(), account.getUsername(), account.getRealName(),
                Validation.maskPhone(account.getPhone()), account.getStatus(),
                Boolean.TRUE.equals(account.getMustChangePassword()), account.getCreatedAt());
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(keyword.trim().toLowerCase(Locale.ROOT));
    }

    private int normalizePage(int page) {
        return Math.max(page, 1);
    }

    private int normalizeSize(int size) {
        if (size <= 0) {
            return 10;
        }
        return Math.min(size, 100);
    }

    private <T> List<T> slice(List<T> list, int page, int size) {
        int from = Math.min((page - 1) * size, list.size());
        int to = Math.min(from + size, list.size());
        return list.subList(from, to);
    }
}