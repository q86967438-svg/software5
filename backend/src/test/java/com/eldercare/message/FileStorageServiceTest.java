package com.eldercare.message;

import com.eldercare.common.BizException;
import com.eldercare.message.mapper.ChatMessageMapper;
import com.eldercare.message.mapper.FileAssetMapper;
import com.eldercare.message.service.FileStorageService;
import com.eldercare.message.service.RelationQueryGateway;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUser;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FileStorageServiceTest {
    @Test
    void acceptsExactlyTwentyMiBAndRejectsOneMoreByte(@TempDir Path directory) {
        var service = new FileStorageService(mock(FileAssetMapper.class), mock(ChatMessageMapper.class),
                mock(RelationQueryGateway.class), directory.toString());
        var user = new CurrentUser(8L, "demo", "测试", Role.ELDER, false);
        int limit = 20 * 1024 * 1024;
        var file = new MockMultipartFile("file", "audio.wav", "audio/wav", new byte[limit]);
        assertEquals((long) limit, service.upload(user, file).sizeBytes());
        var larger = new MockMultipartFile("file", "audio.wav", "audio/wav", new byte[limit + 1]);
        assertEquals(400, assertThrows(BizException.class, () -> service.upload(user, larger)).getStatus());
    }
}
