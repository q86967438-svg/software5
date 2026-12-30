package com.eldercare.message.dto;

import java.time.LocalDateTime;

public final class MessageDtos {
    private MessageDtos() {
    }

    public record AnnouncementRequest(String title, String category, String content) {
    }

    public record AnnouncementVO(Long id, String title, String category, String categoryName, String content,
                                 String status, String statusName, Long authorId, String authorName,
                                 Integer viewCount, LocalDateTime publishTime, LocalDateTime createdAt,
                                 LocalDateTime updatedAt) {
    }

    public record AnnouncementSummaryVO(Long id, String title, String category, String categoryName,
                                        String status, String statusName, Long authorId, String authorName,
                                        Integer viewCount, LocalDateTime publishTime, LocalDateTime updatedAt) {
    }

    public record FileVO(Long fileId, String originalName, String ext, String mediaType, Long sizeBytes,
                         String url, LocalDateTime createdAt) {
    }

    public record MessageSendRequest(String msgType, String content, Long fileId, String fileUrl, Integer duration) {
    }

    public record MessageVO(Long id, Long sessionId, Long senderId, Long receiverId, String msgType,
                            String content, Long fileId, String fileUrl, Integer duration, int readStatus,
                            LocalDateTime readAt, LocalDateTime createdAt) {
    }

    public record ContactVO(Long userId, String name, String role, Long sessionId, String lastMessagePreview,
                            LocalDateTime lastMessageAt, long unreadCount) {
    }

    public record ReadResultVO(int updatedCount) {
    }

    public record UnreadCountVO(long unreadCount) {
    }

    public record ReportNoticeCommand(Long reportId, Long elderlyId, Long receiverId, Long pushRecordId,
                                      String title, String summary) {
    }

    public record ReportNoticeResult(Long noticeId, String sendStatus, String failReason) {
    }

    public record ReportNoticeVO(Long noticeId, String noticeType, Long reportId, Long pushRecordId,
                                 Long elderlyId, Long receiverId, String title, String summary,
                                 String sendStatus, String failReason, int readStatus, LocalDateTime readAt,
                                 int retryCount, LocalDateTime sentAt, LocalDateTime createdAt) {
    }

    public record NoticeUnreadVO(long unreadCount) {
    }
}