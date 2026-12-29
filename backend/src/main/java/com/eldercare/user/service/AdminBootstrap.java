package com.eldercare.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eldercare.common.TimeUtil;
import com.eldercare.user.entity.UserAccount;
import com.eldercare.user.enums.AccountStatus;
import com.eldercare.user.enums.Role;
import com.eldercare.user.mapper.UserAccountMapper;
import com.eldercare.user.security.PasswordHasher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class AdminBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserAccountMapper accountMapper;
    private final PasswordHasher passwordHasher;
    private final String adminUsername;
    private final String adminPassword;

    public AdminBootstrap(UserAccountMapper accountMapper, PasswordHasher passwordHasher,
                          @Value("${app.bootstrap.admin-username:}") String adminUsername,
                          @Value("${app.bootstrap.admin-password:}") String adminPassword) {
        this.accountMapper = accountMapper;
        this.passwordHasher = passwordHasher;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (adminUsername == null || adminUsername.isBlank() || adminPassword == null || adminPassword.length() < 6) {
            return;
        }
        Long count = accountMapper.selectCount(new LambdaQueryWrapper<UserAccount>()
                .eq(UserAccount::getUsername, adminUsername.trim()));
        if (count > 0) {
            return;
        }
        UserAccount admin = new UserAccount();
        admin.setUsername(adminUsername.trim());
        admin.setPasswordHash(passwordHasher.hash(adminPassword));
        admin.setRealName("系统管理员");
        admin.setPhone("13800000000");
        admin.setRole(Role.ADMIN.name());
        admin.setStatus(AccountStatus.ENABLED.name());
        admin.setMustChangePassword(false);
        admin.setCreatedAt(TimeUtil.now());
        admin.setUpdatedAt(TimeUtil.now());
        accountMapper.insert(admin);
        log.info("已通过环境变量初始化管理员账号: {}", admin.getUsername());
    }
}