package com.eldercare.message;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:eldercare_c_regression;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "app.bootstrap.admin-username=admin_c",
        "app.bootstrap.admin-password=AdminC123456",
        "app.upload-dir=target/test-uploads-c"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class MessageRegressionTest {
    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper mapper;

    private static Map<String, Object> obj(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return map;
    }

    private JsonNode call(MockHttpServletRequestBuilder builder, String token, int expectedStatus) throws Exception {
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        MvcResult result = mvc.perform(builder).andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertEquals(expectedStatus, result.getResponse().getStatus(), "response body: " + body);
        if (body == null || body.isBlank()) {
            return null;
        }
        return mapper.readTree(body);
    }

    private JsonNode post(String path, String token, Object body, int status) throws Exception {
        MockHttpServletRequestBuilder builder = MockMvcRequestBuilders.post(path);
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
        }
        return call(builder, token, status);
    }

    private JsonNode put(String path, String token, Object body, int status) throws Exception {
        MockHttpServletRequestBuilder builder = MockMvcRequestBuilders.put(path);
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
        }
        return call(builder, token, status);
    }

    private JsonNode get(String path, String token, int status) throws Exception {
        return call(MockMvcRequestBuilders.get(path), token, status);
    }

    private JsonNode login(String username, String password) throws Exception {
        return post("/api/user/auth/login", null, obj("username", username, "password", password), 200)
                .get("data");
    }

    private JsonNode findReport(String token, long reportId) throws Exception {
        JsonNode items = get("/api/analysis/reports?page=1&size=20", token, 200).at("/data/items");
        for (JsonNode item : items) {
            if (item.get("reportId").asLong() == reportId) {
                return item;
            }
        }
        throw new AssertionError("未找到报告 " + reportId);
    }

    private JsonNode findPush(String token, long reportId, long receiverId) throws Exception {
        JsonNode items = get("/api/analysis/reports/" + reportId + "/pushes", token, 200).get("data");
        for (JsonNode item : items) {
            if (item.get("receiverId").asLong() == receiverId) {
                return item;
            }
        }
        throw new AssertionError("未找到接收人 " + receiverId + " 的推送记录");
    }

    private List<Long> ids(JsonNode items) {
        List<Long> result = new ArrayList<>();
        for (JsonNode item : items) {
            result.add(item.get("id").asLong());
        }
        return result;
    }

    private byte[] silentWav() {
        int dataLen = 8000;
        byte[] wav = new byte[44 + dataLen];
        ByteBuffer buffer = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
        buffer.put(0, (byte) 'R').put(1, (byte) 'I').put(2, (byte) 'F').put(3, (byte) 'F');
        buffer.putInt(4, 36 + dataLen);
        buffer.put(8, (byte) 'W').put(9, (byte) 'A').put(10, (byte) 'V').put(11, (byte) 'E');
        buffer.put(12, (byte) 'f').put(13, (byte) 'm').put(14, (byte) 't').put(15, (byte) ' ');
        buffer.putInt(16, 16);
        buffer.putShort(20, (short) 1);
        buffer.putShort(22, (short) 1);
        buffer.putInt(24, 8000);
        buffer.putInt(28, 16000);
        buffer.putShort(32, (short) 2);
        buffer.putShort(34, (short) 16);
        buffer.put(36, (byte) 'd').put(37, (byte) 'a').put(38, (byte) 't').put(39, (byte) 'a');
        buffer.putInt(40, dataLen);
        return wav;
    }

    @Test
    void multimediaAndUnreadRegression() throws Exception {
        // ---------- 虚构账号与关系 ----------
        String adminToken = login("admin_c", "AdminC123456").get("accessToken").asText();
        long doctorId = post("/api/user/admin/doctors", adminToken,
                obj("username", "drc_c_reg", "password", "Doctor123", "realName", "测试医生",
                        "phone", "13900000001"), 200).at("/data/id").asLong();
        long outsiderId = post("/api/user/admin/doctors", adminToken,
                obj("username", "drc_c_outsider", "password", "Doctor123", "realName", "无关医生",
                        "phone", "13900000002"), 200).at("/data/id").asLong();
        long elderId = post("/api/user/auth/register", null,
                obj("username", "elder_c_reg", "password", "Elder1234", "confirmPassword", "Elder1234",
                        "realName", "测试老人", "phone", "13900000003", "role", "ELDER"), 200)
                .at("/data/id").asLong();
        long familyId = post("/api/user/auth/register", null,
                obj("username", "family_c_reg", "password", "Family1234", "confirmPassword", "Family1234",
                        "realName", "测试家属", "phone", "13900000004", "role", "FAMILY"), 200)
                .at("/data/id").asLong();
        post("/api/user/admin/relations", adminToken, obj("doctorId", doctorId, "elderlyId", elderId), 200);
        post("/api/user/admin/family-relations", adminToken, obj("familyId", familyId, "elderlyId", elderId), 200);

        String doctorToken = login("drc_c_reg", "Doctor123").get("accessToken").asText();
        String outsiderToken = login("drc_c_outsider", "Doctor123").get("accessToken").asText();
        String elderToken = login("elder_c_reg", "Elder1234").get("accessToken").asText();
        String familyToken = login("family_c_reg", "Family1234").get("accessToken").asText();

        // 角色与关系拒绝
        get("/api/message/contacts", adminToken, 403);
        get("/api/message/conversations/" + elderId + "/messages", outsiderToken, 403);
        post("/api/message/conversations/" + elderId + "/messages", outsiderToken,
                obj("msgType", "TEXT", "content", "越权消息"), 403);
        post("/api/message/conversations/" + familyId + "/messages", elderToken,
                obj("msgType", "TEXT", "content", "老人与家属不可直接聊天"), 403);
        post("/api/message/conversations/" + doctorId + "/messages", doctorToken,
                obj("msgType", "TEXT", "content", "不能给自己发消息"), 400);

        // ---------- 文字换行与多页未读状态 ----------
        String newline = "复查提醒：\n请按时测量血压";
        JsonNode first = post("/api/message/conversations/" + elderId + "/messages", doctorToken,
                obj("msgType", "TEXT", "content", newline), 200);
        assertEquals(newline, first.at("/data/content").asText());
        assertEquals(0, first.at("/data/readStatus").asInt());
        for (int i = 1; i <= 11; i++) {
            post("/api/message/conversations/" + elderId + "/messages", doctorToken,
                    obj("msgType", "TEXT", "content", "消息-" + i), 200);
        }

        JsonNode elderContacts = get("/api/message/contacts", elderToken, 200).get("data");
        assertEquals(1, elderContacts.size());
        assertEquals(doctorId, elderContacts.get(0).get("userId").asLong());
        assertEquals(12, elderContacts.get(0).get("unreadCount").asInt());
        assertEquals("消息-11", elderContacts.get(0).get("lastMessagePreview").asText());

        JsonNode page1 = get("/api/message/conversations/" + doctorId
                + "/messages?latest=true&size=5", elderToken, 200).get("data");
        assertEquals(5, page1.get("items").size());
        assertEquals(12, page1.get("total").asInt());
        assertEquals("消息-11", page1.at("/items/4/content").asText());
        long page1First = page1.at("/items/0/id").asLong();
        long page1Last = page1.at("/items/4/id").asLong();
        assertEquals(12, get("/api/message/unread-count", elderToken, 200)
                .at("/data/unreadCount").asInt());

        String chatPath = "/api/message/conversations/" + doctorId;
        assertEquals(5, post(chatPath + "/read", elderToken, ids(page1.get("items")), 200)
                .at("/data/updatedCount").asInt());
        assertEquals(7, get("/api/message/unread-count", elderToken, 200).at("/data/unreadCount").asInt());
        assertEquals(7, get("/api/message/contacts", elderToken, 200)
                .at("/data/0/unreadCount").asInt());
        assertEquals(0, post(chatPath + "/read", elderToken, ids(page1.get("items")), 200)
                .at("/data/updatedCount").asInt(), "重复标记同一页已读应保持幂等");

        JsonNode page2 = get(chatPath + "/messages?beforeId=" + page1First + "&size=5", elderToken, 200)
                .get("data");
        assertEquals(5, page2.get("items").size());
        assertEquals(7, page2.get("total").asInt());
        long page2First = page2.at("/items/0/id").asLong();
        long page2Last = page2.at("/items/4/id").asLong();
        assertTrue(page2Last < page1First, "上一页游标应严格小于当前页首条消息");
        assertEquals(5, post(chatPath + "/read", elderToken, ids(page2.get("items")), 200)
                .at("/data/updatedCount").asInt());
        assertEquals(2, get("/api/message/unread-count", elderToken, 200).at("/data/unreadCount").asInt());

        JsonNode page3 = get(chatPath + "/messages?beforeId=" + page2First + "&size=5", elderToken, 200)
                .get("data");
        assertEquals(2, page3.get("items").size());
        assertEquals(2, page3.get("total").asInt());
        assertEquals(2, post(chatPath + "/read", elderToken, ids(page3.get("items")), 200)
                .at("/data/updatedCount").asInt());
        assertEquals(0, get("/api/message/unread-count", elderToken, 200).at("/data/unreadCount").asInt());
        assertEquals(0, get("/api/message/contacts", elderToken, 200)
                .at("/data/0/unreadCount").asInt());
        assertEquals(2, get("/api/message/conversations/" + elderId + "/receipts?ids="
                + page1Last + "," + page2Last, doctorToken, 200).get("data").size());

        // ---------- 切换联系人：未读相互独立 ----------
        post("/api/message/conversations/" + familyId + "/messages", doctorToken,
                obj("msgType", "TEXT", "content", "给家属的提醒"), 200);
        JsonNode doctorContacts = get("/api/message/contacts", doctorToken, 200).get("data");
        assertEquals(2, doctorContacts.size(), "医生应同时看到负责老人与绑定家属");
        JsonNode familyContact = null;
        JsonNode elderContact = null;
        for (JsonNode contact : doctorContacts) {
            if (contact.get("userId").asLong() == familyId) {
                familyContact = contact;
            } else if (contact.get("userId").asLong() == elderId) {
                elderContact = contact;
            }
        }
        assertNotNull(familyContact);
        assertNotNull(elderContact);
        assertEquals(1, get("/api/message/contacts", familyToken, 200).at("/data/0/unreadCount").asInt());
        assertEquals(0, get("/api/message/contacts", elderToken, 200).at("/data/0/unreadCount").asInt());
        assertEquals("给家属的提醒", familyContact.get("lastMessagePreview").asText());

        post("/api/message/conversations/" + doctorId + "/messages", familyToken,
                obj("msgType", "TEXT", "content", "收到，会按时复诊"), 200);
        assertEquals(1, get("/api/message/unread-count", doctorToken, 200).at("/data/unreadCount").asInt());
        JsonNode doctorFamilyMessages = get("/api/message/conversations/" + familyId
                + "/messages?latest=true&size=5", doctorToken, 200).get("data");
        assertEquals(1, post("/api/message/conversations/" + familyId + "/read", doctorToken,
                ids(doctorFamilyMessages.get("items")), 200).at("/data/updatedCount").asInt());
        assertEquals(0, get("/api/message/unread-count", doctorToken, 200).at("/data/unreadCount").asInt());

        // ---------- 图片、语音与附件权限 ----------
        MockMultipartFile image = new MockMultipartFile("file", "synthetic-note.png", "image/png",
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});
        JsonNode imageUpload = call(MockMvcRequestBuilders.multipart("/api/message/files").file(image),
                doctorToken, 200);
        assertEquals("IMAGE", imageUpload.at("/data/mediaType").asText());
        long imageId = imageUpload.at("/data/fileId").asLong();
        JsonNode imageMessage = post("/api/message/conversations/" + elderId + "/messages", doctorToken,
                obj("msgType", "IMAGE", "content", "synthetic-note.png", "fileId", imageId,
                        "fileUrl", "/api/message/files/" + imageId), 200);
        assertEquals("IMAGE", imageMessage.at("/data/msgType").asText());
        assertEquals(imageId, imageMessage.at("/data/fileId").asLong());
        MvcResult elderImage = mvc.perform(MockMvcRequestBuilders.get("/api/message/files/" + imageId)
                .header("Authorization", "Bearer " + elderToken)).andReturn();
        assertEquals(200, elderImage.getResponse().getStatus());
        assertEquals("image/png", elderImage.getResponse().getContentType());
        assertEquals(403, mvc.perform(MockMvcRequestBuilders.get("/api/message/files/" + imageId)
                .header("Authorization", "Bearer " + outsiderToken)).andReturn().getResponse().getStatus());
        assertEquals(403, mvc.perform(MockMvcRequestBuilders.get("/api/message/files/" + imageId)
                .header("Authorization", "Bearer " + familyToken)).andReturn().getResponse().getStatus());
        assertEquals(403, mvc.perform(MockMvcRequestBuilders.get("/api/message/files/" + imageId)
                .header("Authorization", "Bearer " + adminToken)).andReturn().getResponse().getStatus());

        MockMultipartFile voice = new MockMultipartFile("file", "synthetic-voice.wav", "audio/wav",
                silentWav());
        JsonNode voiceUpload = call(MockMvcRequestBuilders.multipart("/api/message/files").file(voice),
                doctorToken, 200);
        assertEquals("VOICE", voiceUpload.at("/data/mediaType").asText());
        long voiceId = voiceUpload.at("/data/fileId").asLong();
        JsonNode voiceMessage = post("/api/message/conversations/" + elderId + "/messages", doctorToken,
                obj("msgType", "VOICE", "fileId", voiceId, "duration", 1), 200);
        assertEquals("VOICE", voiceMessage.at("/data/msgType").asText());
        assertEquals(1, voiceMessage.at("/data/duration").asInt());
        assertEquals(400, post("/api/message/conversations/" + elderId + "/messages", doctorToken,
                obj("msgType", "VOICE", "fileId", voiceId, "duration", 0), 400)
                .get("code").asInt());
        assertEquals(400, post("/api/message/conversations/" + elderId + "/messages", doctorToken,
                obj("msgType", "VOICE", "fileId", voiceId, "duration", 301), 400)
                .get("code").asInt());
        assertEquals(400, post("/api/message/conversations/" + elderId + "/messages", doctorToken,
                obj("msgType", "VOICE", "fileId", imageId, "duration", 1), 400)
                .get("code").asInt());
        assertEquals(400, post("/api/message/conversations/" + elderId + "/messages", doctorToken,
                obj("msgType", "IMAGE", "fileId", voiceId), 400).get("code").asInt());
        MvcResult elderVoice = mvc.perform(MockMvcRequestBuilders.get("/api/message/files/" + voiceId)
                .header("Authorization", "Bearer " + elderToken)).andReturn();
        assertEquals(200, elderVoice.getResponse().getStatus());
        assertEquals("audio/wav", elderVoice.getResponse().getContentType());

        MockMultipartFile exe = new MockMultipartFile("file", "bad.exe", "application/octet-stream",
                new byte[]{1, 2, 3});
        call(MockMvcRequestBuilders.multipart("/api/message/files").file(exe), doctorToken, 400);
        MockMultipartFile mismatch = new MockMultipartFile("file", "wrong-mime.wav", "image/png",
                silentWav());
        call(MockMvcRequestBuilders.multipart("/api/message/files").file(mismatch), doctorToken, 400);
        MockMultipartFile empty = new MockMultipartFile("file", "empty.wav", "audio/wav", new byte[0]);
        call(MockMvcRequestBuilders.multipart("/api/message/files").file(empty), doctorToken, 400);

        JsonNode elderImageUpload = call(MockMvcRequestBuilders.multipart("/api/message/files").file(image),
                elderToken, 200);
        long elderImageId = elderImageUpload.at("/data/fileId").asLong();
        post("/api/message/conversations/" + elderId + "/messages", doctorToken,
                obj("msgType", "IMAGE", "fileId", elderImageId), 403);

        // ---------- 通知已读与报告首次阅读相互独立 ----------
        post("/api/health/elders/" + elderId + "/records", elderToken,
                obj("indicatorType", "HEART_RATE", "valueNum", 72, "measuredAt", "2026-12-29T08:00:00"), 200);
        long reportId = post("/api/analysis/reports", doctorToken,
                obj("elderlyId", elderId, "periodStart", "2026-12-28", "periodEnd", "2026-12-29",
                        "indicatorTypes", List.of("HEART_RATE")), 200).at("/data/reportId").asLong();
        String reportPath = "/api/analysis/reports/" + reportId;
        put(reportPath, doctorToken, obj("advice", "规律监测心率。", "version", 0), 200);
        post(reportPath + "/publish", doctorToken, obj("version", 1), 200);
        assertEquals(1, post(reportPath + "/push", doctorToken,
                obj("receiverIds", List.of(elderId)), 200).at("/data/successCount").asInt());

        JsonNode notices = get("/api/message/notices?page=1&size=10", elderToken, 200).at("/data/items");
        JsonNode notice = null;
        for (JsonNode item : notices) {
            if (item.get("reportId").asLong() == reportId) {
                notice = item;
            }
        }
        assertNotNull(notice);
        long noticeId = notice.get("noticeId").asLong();
        assertEquals(0, notice.get("readStatus").asInt());
        assertEquals(1, get("/api/message/notices/unread-count", elderToken, 200)
                .at("/data/unreadCount").asInt());
        assertTrue(findReport(elderToken, reportId).get("reportReadAt").isNull(),
                "仅推送通知不应产生报告首次阅读时间");
        assertTrue(findPush(doctorToken, reportId, elderId).get("reportReadAt").isNull());

        JsonNode readNotice = put("/api/message/notices/" + noticeId + "/read", elderToken, null, 200)
                .get("data");
        assertEquals(1, readNotice.get("readStatus").asInt());
        assertFalse(readNotice.get("readAt").isNull());
        String noticeReadAt = readNotice.get("readAt").asText();
        assertEquals(noticeReadAt, put("/api/message/notices/" + noticeId + "/read", elderToken, null, 200)
                .at("/data/readAt").asText(), "重复查看通知应保留首次通知已读时间");
        assertEquals(0, get("/api/message/notices/unread-count", elderToken, 200)
                .at("/data/unreadCount").asInt());
        assertTrue(findReport(elderToken, reportId).get("reportReadAt").isNull(),
                "只查看通知后，报告首次阅读时间应保持为空");
        assertTrue(findPush(doctorToken, reportId, elderId).get("reportReadAt").isNull());

        JsonNode openedReport = get(reportPath, elderToken, 200).get("data");
        assertFalse(openedReport.get("myReadAt").isNull());
        String firstReportReadAt = openedReport.get("myReadAt").asText();
        assertEquals(firstReportReadAt, findReport(elderToken, reportId).get("reportReadAt").asText());
        assertEquals(firstReportReadAt, findPush(doctorToken, reportId, elderId)
                .get("reportReadAt").asText());
        Thread.sleep(30);
        assertEquals(firstReportReadAt, get(reportPath, elderToken, 200)
                .at("/data/myReadAt").asText(), "再次打开报告应保留首次阅读时间");
        assertEquals(noticeReadAt, get("/api/message/notices?page=1&size=10", elderToken, 200)
                .at("/data/items/0/readAt").asText(), "打开报告不应改写通知已读时间");
    }
}