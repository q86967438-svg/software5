package com.eldercare.user.dto;

import java.time.LocalDateTime;
import java.util.List;

public final class UserDtos {
    private UserDtos() {
    }

    public record RegisterRequest(String username, String password, String confirmPassword,
                                  String realName, String phone, String role) {
    }

    public record LoginRequest(String username, String password) {
    }

    public record RefreshRequest(String refreshToken) {
    }

    public record ProfileUpdateRequest(String realName, String phone) {
    }

    public record PasswordChangeRequest(String oldPassword, String newPassword, String confirmPassword) {
    }

    public record AccountCreateRequest(String username, String password, String realName, String phone, String role) {
    }

    public record AccountUpdateRequest(String realName, String phone) {
    }

    public record StatusUpdateRequest(String status) {
    }

    public record UserVO(Long id, String username, String realName, String phone, String role, String status,
                         boolean mustChangePassword, LocalDateTime createdAt) {
    }

    public record DoctorVO(Long id, String username, String realName, String phone, String status,
                           boolean mustChangePassword, LocalDateTime createdAt) {
    }

    public record CurrentUserVO(Long id, String username, String realName, String phone, String role,
                                boolean mustChangePassword) {
    }

    public record LoginUserVO(Long id, String username, String realName, String role) {
    }

    public record LoginResultVO(String accessToken, String refreshToken, String tokenType, long expiresIn,
                                boolean mustChangePassword, LoginUserVO user) {
    }

    public record StatusResultVO(Long id, String status) {
    }

    public record RelationBindRequest(Long doctorId, Long familyId, Long elderId, Long elderlyId) {
        public Long resolvedElderId() {
            return elderlyId != null ? elderlyId : elderId;
        }
    }

    public record FamilyBindRequest(Long familyId, Long elderId, Long elderlyId) {
        public Long resolvedElderId() {
            return elderlyId != null ? elderlyId : elderId;
        }
    }

    public record RelationVO(Long id, Long doctorId, String doctorName, Long elderlyId, String elderName,
                             Long createdBy, LocalDateTime createdAt) {
    }

    public record FamilyRelationVO(Long id, Long familyId, String familyName, Long elderlyId, String elderName,
                                   Long createdBy, LocalDateTime createdAt) {
    }

    public record DoctorElderVO(Long elderlyId, Long elderId, String username, String elderName, String phone,
                                LocalDateTime boundAt) {
    }

    public record RelatedElderVO(Long elderlyId, String name) {
    }

    public record BindResultVO(Long id, Long doctorId, Long familyId, Long elderlyId, LocalDateTime createdAt) {
    }

    public record CandidateVO(Long receiverId, String realName, String role) {
    }

    public record UserList(List<UserVO> items) {
    }
}