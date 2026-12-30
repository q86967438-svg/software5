package com.eldercare.message.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.common.PageResult;
import com.eldercare.message.dto.MessageDtos.ContactVO;
import com.eldercare.message.dto.MessageDtos.MessageSendRequest;
import com.eldercare.message.dto.MessageDtos.MessageVO;
import com.eldercare.message.dto.MessageDtos.ReadResultVO;
import com.eldercare.message.dto.MessageDtos.UnreadCountVO;
import com.eldercare.message.service.ChatService;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUserContext;
import com.eldercare.user.security.RequireRole;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/message")
@RequireRole({Role.ELDER, Role.FAMILY, Role.DOCTOR})
public class ChatController {
    private final ChatService service;

    public ChatController(ChatService service) {
        this.service = service;
    }

    @GetMapping("/contacts")
    public ApiResponse<List<ContactVO>> contacts() {
        return ApiResponse.ok(service.contacts(CurrentUserContext.get()));
    }

    @GetMapping("/conversations/{peerId}/messages")
    public ApiResponse<PageResult<MessageVO>> messages(@PathVariable Long peerId,
                                                       @RequestParam(defaultValue = "1") int page,
                                                       @RequestParam(defaultValue = "10") int size,
                                                       @RequestParam(required = false) Long beforeId,
                                                       @RequestParam(required = false) Long afterId,
                                                       @RequestParam(defaultValue = "false") boolean latest) {
        return ApiResponse.ok(service.messages(CurrentUserContext.get(), peerId, page, size, beforeId, afterId, latest));
    }

    @PostMapping("/conversations/{peerId}/messages")
    public ApiResponse<MessageVO> send(@PathVariable Long peerId, @RequestBody MessageSendRequest request) {
        return ApiResponse.ok(service.send(CurrentUserContext.get(), peerId, request));
    }

    @GetMapping("/conversations/{peerId}/receipts")
    public ApiResponse<List<Long>> receipts(@PathVariable Long peerId, @RequestParam List<Long> ids) {
        return ApiResponse.ok(service.receipts(CurrentUserContext.get(), peerId, ids));
    }

    @PostMapping("/conversations/{peerId}/read")
    public ApiResponse<ReadResultVO> markRead(@PathVariable Long peerId, @RequestBody List<Long> ids) {
        return ApiResponse.ok(service.markRead(CurrentUserContext.get(), peerId, ids));
    }

    @GetMapping("/unread-count")
    public ApiResponse<UnreadCountVO> unreadCount() {
        return ApiResponse.ok(service.unreadCount(CurrentUserContext.get()));
    }
}
