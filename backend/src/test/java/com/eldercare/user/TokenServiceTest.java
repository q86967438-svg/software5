package com.eldercare.user;

import com.eldercare.common.BizException;
import com.eldercare.user.entity.UserAccount;
import com.eldercare.user.entity.UserAuthToken;
import com.eldercare.user.mapper.UserAccountMapper;
import com.eldercare.user.mapper.UserAuthTokenMapper;
import com.eldercare.user.security.TokenService;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TokenServiceTest {
    @Test
    void concurrentRotationLoserCannotReturnUnstoredTokens() {
        var tokens = mock(UserAuthTokenMapper.class);
        var accounts = mock(UserAccountMapper.class);
        var session = new UserAuthToken();
        session.setId(2L);
        session.setUserId(7L);
        session.setRefreshExpiresAt(LocalDateTime.now().plusDays(2));
        var account = new UserAccount();
        account.setStatus("ENABLED");
        when(tokens.selectOne(any())).thenReturn(session);
        when(accounts.selectById(7L)).thenReturn(account);
        when(tokens.update(isNull(), any())).thenReturn(0);
        var service = new TokenService(tokens, accounts);
        assertEquals(401, assertThrows(BizException.class, () -> service.rotateRefresh("old")).getStatus());
        verify(tokens).update(isNull(), any());
    }
}
