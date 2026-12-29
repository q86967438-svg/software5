package com.eldercare.user.security;

import com.eldercare.user.enums.Role;

public record CurrentUser(Long id, String username, String realName, Role role, boolean mustChangePassword) {
}