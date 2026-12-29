package com.eldercare.message.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eldercare.common.BizException;
import com.eldercare.common.TimeUtil;
import com.eldercare.message.dto.MessageDtos.FileVO;
import com.eldercare.message.entity.ChatMessage;
import com.eldercare.message.entity.FileAsset;
import com.eldercare.message.mapper.ChatMessageMapper;
import com.eldercare.message.mapper.FileAssetMapper;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FileStorageService {
    public static final long MAX_SIZE = 20L * 1024 * 1024;
    private static final Set<String> IMAGE_EXT = Set.of("png", "jpg", "jpeg", "gif", "webp");
    private static final Set<String> VOICE_EXT = Set.of("mp3", "wav", "m4a", "webm", "ogg", "amr");

    private final FileAssetMapper fileAssetMapper;
    private final ChatMessageMapper chatMessageMapper;
    private final RelationQueryGateway relationGateway;
    private final Path baseDir;

    public FileStorageService(FileAssetMapper fileAssetMapper, ChatMessageMapper chatMessageMapper,
                              RelationQueryGateway relationGateway,
                              @Value("${app.upload-dir:uploads/message}") String uploadDir) {
        this.fileAssetMapper = fileAssetMapper;
        this.chatMessageMapper = chatMessageMapper;
        this.relationGateway = relationGateway;
        this.baseDir = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    public FileVO upload(CurrentUser user, MultipartFile file) {
        if (user == null || user.role() == Role.ADMIN) {
            throw BizException.forbidden("管理员不可上传会话附件");
        }
        if (file == null || file.isEmpty()) {
            throw BizException.badRequest("请选择文件");
        }
        if (file.getSize() > MAX_SIZE) {
            throw BizException.badRequest("附件大小不能超过20MB");
        }
        String originalName = file.getOriginalFilename() == null ? "unknown" : file.getOriginalFilename();
        String ext = extension(originalName);
        String mediaType;
        if (IMAGE_EXT.contains(ext)) {
            mediaType = "IMAGE";
        } else if (VOICE_EXT.contains(ext)) {
            mediaType = "VOICE";
        } else {
            throw BizException.badRequest("不支持的附件类型");
        }
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!contentType.isBlank() && !contentType.equals("application/octet-stream")) {
            boolean mimeOk = "IMAGE".equals(mediaType) ? contentType.startsWith("image/")
                    : contentType.startsWith("audio/") || contentType.equals("application/ogg");
            if (!mimeOk) {
                throw BizException.badRequest("附件类型与文件内容不匹配");
            }
        }
        String storageName = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        try {
            Files.createDirectories(baseDir);
            Path target = baseDir.resolve(storageName).normalize();
            if (!target.startsWith(baseDir)) {
                throw BizException.badRequest("附件文件名不合法");
            }
            try (var in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new BizException(500, "附件保存失败");
        }
        FileAsset asset = new FileAsset();
        asset.setStorageName(storageName);
        asset.setOriginalName(originalName.length() > 255 ? originalName.substring(0, 255) : originalName);
        asset.setExt(ext);
        asset.setMediaType(mediaType);
        asset.setSizeBytes(file.getSize());
        asset.setUploaderId(user.id());
        asset.setCreatedAt(TimeUtil.now());
        fileAssetMapper.insert(asset);
        return new FileVO(asset.getId(), asset.getOriginalName(), asset.getExt(), asset.getMediaType(),
                asset.getSizeBytes(), "/api/message/files/" + asset.getId(), asset.getCreatedAt());
    }

    public FileAsset checkReadable(CurrentUser user, Long fileId) {
        if (user == null) {
            throw BizException.unauthorized("请先登录");
        }
        if (user.role() == Role.ADMIN) {
            throw BizException.forbidden("无权访问会话附件");
        }
        FileAsset asset = fileAssetMapper.selectById(fileId);
        if (asset == null) {
            throw BizException.notFound("附件不存在");
        }
        List<ChatMessage> messages = chatMessageMapper.selectList(new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getFileId, fileId).orderByAsc(ChatMessage::getId));
        if (messages.isEmpty()) {
            if (asset.getUploaderId().equals(user.id())) {
                return asset;
            }
            throw BizException.forbidden("无权访问该附件");
        }
        for (ChatMessage message : messages) {
            if (!message.getSenderId().equals(user.id()) && !message.getReceiverId().equals(user.id())) {
                continue;
            }
            if (relationGateway.canChat(message.getSenderId(), message.getReceiverId())) {
                return asset;
            }
            throw BizException.forbidden("会话关系已解除或无权访问该附件");
        }
        throw BizException.forbidden("无权访问该附件");
    }

    public Resource loadResource(FileAsset asset) {
        Path path = baseDir.resolve(asset.getStorageName()).normalize();
        if (!path.startsWith(baseDir) || !Files.exists(path)) {
            throw BizException.notFound("附件文件不存在");
        }
        return new FileSystemResource(path);
    }

    public String contentType(FileAsset asset) {
        return switch (asset.getExt()) {
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            case "gif" -> "image/gif";
            case "webp" -> "image/webp";
            case "mp3" -> "audio/mpeg";
            case "wav" -> "audio/wav";
            case "m4a" -> "audio/mp4";
            case "webm" -> "audio/webm";
            case "ogg" -> "audio/ogg";
            case "amr" -> "audio/amr";
            default -> "application/octet-stream";
        };
    }

    private String extension(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            throw BizException.badRequest("附件缺少扩展名");
        }
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}