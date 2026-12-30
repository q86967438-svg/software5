package com.eldercare.user.dto;

import com.eldercare.user.enums.Role;

public record UserBrief(Long id, String realName, Role role) {
}