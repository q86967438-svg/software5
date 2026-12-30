package com.eldercare;

import com.eldercare.user.security.TokenService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:eldercare_it;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "app.bootstrap.admin-username=admin",
        "app.bootstrap.admin-password=Admin123456",
        "app.upload-dir=target/test-uploads"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class PlatformIntegrationTest {
    @DynamicPropertySource
    static void localMySql(DynamicPropertyRegistry config) {
        String schema = System.getenv("LAB_TEST_SCHEMA");
        if (schema == null) return;
        if (!schema.matches("eldercare_lab_it[0-9]*")) {
            throw new IllegalArgumentException("Only use a new local eldercare_lab_it schema");
        }
        int port = Integer.parseInt(System.getenv("DB_PORT"));
        config.add("spring.datasource.url", () -> "jdbc:mysql://127.0.0.1:" + port + "/" + schema
                + "?connectionTimeZone=Asia/Shanghai&characterEncoding=UTF-8");
        config.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        config.add("spring.datasource.username", () -> System.getenv("DB_USER"));
        config.add("spring.datasource.password", () -> System.getenv("DB_PASSWORD"));
        config.add("spring.sql.init.mode", () -> "never");
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper mapper;
    @Autowired
    JdbcTemplate jdbcTemplate;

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

    private JsonNode delete(String path, String token, int status) throws Exception {
        return call(MockMvcRequestBuilders.delete(path), token, status);
    }

    private JsonNode login(String username, String password) throws Exception {
        JsonNode res = post("/api/user/auth/login", null, obj("username", username, "password", password), 200);
        return res.get("data");
    }

    private boolean any(JsonNode array, java.util.function.Predicate<JsonNode> predicate) {
        for (JsonNode node : array) {
            if (predicate.test(node)) {
                return true;
            }
        }
        return false;
    }

    private boolean all(JsonNode array, java.util.function.Predicate<JsonNode> predicate) {
        for (JsonNode node : array) {
            if (!predicate.test(node)) {
                return false;
            }
        }
        return true;
    }

    @Test
    void fullPlatformWorkflow() throws Exception {
        // ---------- A. 账号、认证与关系 ----------
        String adminToken = login("admin", "Admin123456").get("accessToken").asText();

        JsonNode doctorCreated = post("/api/user/admin/doctors", adminToken,
                obj("username", "drc_it", "password", "Doctor123", "realName", "李医生", "phone", "13800000001"), 200);
        long doctorId = doctorCreated.get("data").get("id").asLong();

        JsonNode elderCreated = post("/api/user/auth/register", null,
                obj("username", "elder_it", "password", "Elder1234", "confirmPassword", "Elder1234",
                        "realName", "张奶奶", "phone", "13800000002", "role", "ELDER"), 200);
        long elderId = elderCreated.get("data").get("id").asLong();

        JsonNode familyCreated = post("/api/user/auth/register", null,
                obj("username", "family_it", "password", "Family1234", "confirmPassword", "Family1234",
                        "realName", "张女士", "phone", "13800000003", "role", "FAMILY"), 200);
        long familyId = familyCreated.get("data").get("id").asLong();

        post("/api/user/auth/register", null,
                obj("username", "bad_it", "password", "Bad12345", "confirmPassword", "Bad12345",
                        "realName", "测试", "phone", "13800000004", "role", "ADMIN"), 400);
        post("/api/user/auth/register", null,
                obj("username", "elder_it", "password", "Elder1234", "confirmPassword", "Elder1234",
                        "realName", "重复", "phone", "13800000005", "role", "ELDER"), 409);

        String doctorToken = login("drc_it", "Doctor123").get("accessToken").asText();
        String elderToken = login("elder_it", "Elder1234").get("accessToken").asText();
        String familyToken = login("family_it", "Family1234").get("accessToken").asText();

        // 管理员列表手机号掩码
        JsonNode userList = get("/api/user/admin/users?role=ELDER&keyword=elder_it", adminToken, 200);
        JsonNode firstUser = userList.get("data").get("items").get(0);
        assertEquals("138****0002", firstUser.get("phone").asText());
        assertTrue(get("/api/user/admin/users", elderToken, 403).get("code").asInt() == 403);
        assertTrue(get("/api/user/auth/me", null, 401).get("code").asInt() == 401);

        JsonNode renamed = put("/api/user/admin/users/" + elderId, adminToken, obj("realName", "张奶奶改名"), 200);
        assertEquals("138****0002", renamed.at("/data/phone").asText());
        assertEquals("张奶奶改名", renamed.at("/data/realName").asText());

        // 绑定医患、家属关系，重复绑定冲突
        post("/api/user/admin/relations", adminToken, obj("doctorId", doctorId, "elderlyId", elderId), 200);
        post("/api/user/admin/relations", adminToken, obj("doctorId", doctorId, "elderlyId", elderId), 409);
        post("/api/user/admin/family-relations", adminToken, obj("familyId", familyId, "elderlyId", elderId), 200);
        post("/api/user/admin/family-relations", adminToken, obj("familyId", familyId, "elderlyId", elderId), 409);
        assertEquals(1, get("/api/user/admin/relations?doctorId=" + doctorId, adminToken, 200)
                .get("data").get("total").asInt());
        assertEquals(1, get("/api/user/admin/family-relations?familyId=" + familyId, adminToken, 200)
                .get("data").get("total").asInt());
        assertTrue(get("/api/user/doctor/elders?size=100", doctorToken, 200).get("data").get("total").asInt() >= 1);
        assertEquals(1, get("/api/health/family/elders", familyToken, 200).get("data").size());
        assertEquals(1, get("/api/user/admin/doctors?keyword=drc_it", adminToken, 200).get("data").get("total").asInt());

        // 管理员不得进入健康数据与消息会话
        get("/api/health/elders/" + elderId + "/records", adminToken, 403);
        get("/api/health/elders/" + elderId + "/profile", adminToken, 403);
        get("/api/message/contacts", adminToken, 403);
        get("/api/analysis/reports", adminToken, 403);

        // ---------- B. 健康档案、阈值、记录、预警、设备 ----------
        JsonNode profile = get("/api/health/elders/" + elderId + "/profile", elderToken, 200);
        assertEquals(0, profile.get("data").get("version").asInt());
        JsonNode profileUpdated = put("/api/health/elders/" + elderId + "/profile", doctorToken,
                obj("gender", "FEMALE", "birthDate", "1950-05-01", "medicalHistory", "高血压",
                        "allergy", "无", "emergencyContactName", "张女士",
                        "emergencyContactPhone", "13800000003", "version", 0), 200);
        assertEquals(1, profileUpdated.get("data").get("version").asInt());
        assertEquals("13800000003", profileUpdated.get("data").get("emergencyContactPhone").asText());
        put("/api/health/elders/" + elderId + "/profile", doctorToken,
                obj("gender", "FEMALE", "version", 0), 409);
        put("/api/health/elders/" + elderId + "/profile", elderToken, obj("gender", "FEMALE"), 403);

        JsonNode thresholds = get("/api/health/elders/" + elderId + "/thresholds", doctorToken, 200);
        assertTrue(thresholds.get("data").size() >= 6);
        JsonNode savedThresholds = put("/api/health/elders/" + elderId + "/thresholds/BLOOD_PRESSURE", doctorToken,
                obj("items", List.of(
                        obj("component", "SYSTOLIC", "lowerLimit", 90, "upperLimit", 140),
                        obj("component", "DIASTOLIC", "lowerLimit", 60, "upperLimit", 90))), 200);
        assertTrue(any(savedThresholds.get("data"), n -> !n.get("isDefault").asBoolean()));
        JsonNode restored = delete("/api/health/elders/" + elderId + "/thresholds/BLOOD_PRESSURE", doctorToken, 200);
        assertTrue(any(restored.get("data"), n -> !n.get("isDefault").asBoolean()) == false);
        assertTrue(all(restored.get("data"), n -> n.get("isDefault").asBoolean()));

        // 异常血压记录 -> 生成预警
        JsonNode abnormalRecord = post("/api/health/elders/" + elderId + "/records", elderToken,
                obj("indicatorType", "BLOOD_PRESSURE", "systolic", 150, "diastolic", 95,
                        "measuredAt", "2026-12-28T08:00:00"), 200);
        JsonNode abnormalData = abnormalRecord.get("data");
        assertTrue(abnormalData.get("isAbnormal").asBoolean());
        assertEquals(2, abnormalData.get("abnormalComponents").size());
        assertTrue(abnormalData.get("alertId").asLong() > 0);
        long alert1 = abnormalData.get("alertId").asLong();
        long record1 = abnormalData.get("id").asLong();

        // 边界值等于上限视为正常
        JsonNode boundaryRecord = post("/api/health/elders/" + elderId + "/records", familyToken,
                obj("indicatorType", "BLOOD_PRESSURE", "systolic", 140, "diastolic", 90,
                        "measuredAt", "2026-12-28T08:30:00"), 200);
        assertFalse(boundaryRecord.get("data").get("isAbnormal").asBoolean());
        // 单一分量越界整条异常
        JsonNode singleAbnormal = post("/api/health/elders/" + elderId + "/records", doctorToken,
                obj("indicatorType", "BLOOD_PRESSURE", "systolic", 120, "diastolic", 95,
                        "measuredAt", "2026-12-28T09:00:00"), 200);
        assertTrue(singleAbnormal.get("data").get("isAbnormal").asBoolean());
        assertEquals(1, singleAbnormal.get("data").get("abnormalComponents").size());
        long alert2 = singleAbnormal.get("data").get("alertId").asLong();
        post("/api/health/elders/" + elderId + "/records", elderToken,
                obj("indicatorType", "BLOOD_PRESSURE", "systolic", 300, "diastolic", 50,
                        "measuredAt", "2026-12-28T09:10:00"), 400);
        for (var pair : List.of(List.of(59, 40), List.of(261, 90), List.of(120, 29),
                List.of(180, 161), List.of(90, 90), List.of(120.5, 80))) {
            post("/api/health/elders/" + elderId + "/records", elderToken,
                    obj("indicatorType", "BLOOD_PRESSURE", "systolic", pair.get(0), "diastolic", pair.get(1),
                            "measuredAt", "2026-12-28T09:10:00"), 400);
        }
        // 未核实 -> 医生核实
        assertFalse(get("/api/health/elders/" + elderId + "/records?page=1&size=10", doctorToken, 200)
                .get("data").get("items").get(0).get("verified").asBoolean());
        assertTrue(post("/api/health/records/" + record1 + "/verify", doctorToken, null, 200)
                .get("data").get("verified").asBoolean());
        post("/api/health/records/" + record1 + "/verify", elderToken, null, 403);

        // 预警流转：必须查看后才能处理；终态不可回退
        post("/api/health/alerts/" + alert1 + "/handle", doctorToken, obj("note", "直接处理"), 409);
        JsonNode viewed = post("/api/health/alerts/" + alert1 + "/view", doctorToken, null, 200);
        assertEquals("VIEWED", viewed.get("data").get("alert").get("status").asText());
        post("/api/health/alerts/" + alert1 + "/handle", doctorToken, obj("note", ""), 400);
        JsonNode handled = post("/api/health/alerts/" + alert1 + "/handle", doctorToken, obj("note", "已联系家属复测"), 200);
        assertEquals("HANDLED", handled.get("data").get("alert").get("status").asText());
        post("/api/health/alerts/" + alert1 + "/ignore", doctorToken, obj("note", "试图回退"), 409);
        post("/api/health/alerts/" + alert2 + "/view", doctorToken, null, 200);
        JsonNode ignored = post("/api/health/alerts/" + alert2 + "/ignore", doctorToken, obj("note", "单次测量误差"), 200);
        assertEquals("IGNORED", ignored.get("data").get("alert").get("status").asText());
        assertEquals(0, get("/api/health/alerts?status=PENDING", doctorToken, 200).get("data").get("total").asInt());
        get("/api/health/doctor/workbench", doctorToken, 200);
        try {
            get("/api/health/doctor/workbench", elderToken, 403);
        } catch (Exception ex) {
            throw ex;
        }

        String healthPath = "/api/health/elders/" + elderId;
        put(healthPath + "/thresholds/BLOOD_PRESSURE", doctorToken, obj("items", List.of(
                obj("component", "SYSTOLIC", "lowerLimit", 90, "upperLimit", 160),
                obj("component", "DIASTOLIC", "lowerLimit", 60, "upperLimit", 100))), 200);
        JsonNode prior = get(healthPath + "/records", doctorToken, 200).at("/data/items/0");
        assertTrue(prior.at("/abnormalDetails/0").asText().contains("偏高"));
        JsonNode nowNormal = post(healthPath + "/records", familyToken,
                obj("indicatorType", "BLOOD_PRESSURE", "systolic", 150, "diastolic", 95,
                        "measuredAt", "2026-12-28T09:30:00"), 200);
        assertFalse(nowNormal.at("/data/isAbnormal").asBoolean());
        delete(healthPath + "/thresholds/BLOOD_PRESSURE", doctorToken, 200);

        // 设备上报与幂等去重
        for (var pair : List.of(List.of(60, 30), List.of(260, 160))) {
            post(healthPath + "/records", elderToken, obj("indicatorType", "BLOOD_PRESSURE",
                    "systolic", pair.get(0), "diastolic", pair.get(1), "measuredAt", "2026-12-28T10:00:00"), 200);
        }
        jdbcTemplate.update("INSERT INTO health_device (device_id, elderly_id, token_hash, status) VALUES (?, ?, ?, 'ENABLED')",
                "dev-it-1", elderId, TokenService.sha256("device-secret"));
        JsonNode deviceFirst = post("/api/health/device/reports", null,
                obj("deviceId", "dev-it-1", "deviceToken", "device-secret", "elderlyId", elderId,
                        "indicatorType", "HEART_RATE", "valueNum", 130, "measuredAt", "2026-12-28T11:00:00"), 200);
        assertFalse(deviceFirst.get("data").get("duplicate").asBoolean());
        assertTrue(deviceFirst.get("data").get("isAbnormal").asBoolean());
        assertNotNull(deviceFirst.get("data").get("alertId"));
        JsonNode deviceAgain = post("/api/health/device/reports", null,
                obj("deviceId", "dev-it-1", "deviceToken", "device-secret", "elderlyId", elderId,
                        "indicatorType", "HEART_RATE", "valueNum", 130, "measuredAt", "2026-12-28T11:00:00"), 200);
        assertTrue(deviceAgain.get("data").get("duplicate").asBoolean());
        assertEquals(deviceFirst.get("data").get("recordId").asLong(), deviceAgain.get("data").get("recordId").asLong());
        post("/api/health/device/reports", null,
                obj("deviceId", "dev-it-1", "deviceToken", "wrong", "elderlyId", elderId,
                        "indicatorType", "HEART_RATE", "valueNum", 80, "measuredAt", "2026-12-28T12:00:00"), 401);

        // ---------- D. 趋势分析、报告生命周期与推送 ----------
        JsonNode trends = get("/api/analysis/trends?elderlyId=" + elderId
                + "&startDate=2026-12-01&endDate=2026-12-29&indicatorTypes=BLOOD_PRESSURE,HEART_RATE&granularity=DAY&page=1&size=10",
                doctorToken, 200);
        assertTrue(trends.get("data").get("statistics").size() >= 3);
        assertTrue(trends.get("data").get("trends").size() >= 1);
        assertTrue(trends.get("data").get("abnormalDistribution").size() >= 1);
        get("/api/analysis/trends?elderlyId=" + elderId + "&period=30", elderToken, 403);

        JsonNode reportCreated = post("/api/analysis/reports", doctorToken,
                obj("elderlyId", elderId, "periodStart", "2026-12-01", "periodEnd", "2026-12-29",
                        "indicatorTypes", List.of("BLOOD_PRESSURE", "HEART_RATE")), 200);
        JsonNode report = reportCreated.get("data");
        long reportId = report.get("reportId").asLong();
        assertEquals("DRAFT", report.get("status").asText());
        assertEquals(0, report.get("version").asInt());

        put("/api/analysis/reports/" + reportId, doctorToken, obj("advice", "缺少版本"), 400);
        post("/api/analysis/reports/" + reportId + "/publish", doctorToken, obj(), 400);
        put("/api/analysis/reports/" + reportId, doctorToken, obj("advice", "低盐饮食，规律监测血压。", "version", 0), 200);
        put("/api/analysis/reports/" + reportId, doctorToken, obj("advice", "并发覆盖", "version", 0), 409);
        JsonNode published = post("/api/analysis/reports/" + reportId + "/publish", doctorToken,
                obj("version", 1), 200);
        assertEquals("低盐饮食，规律监测血压。", published.at("/data/advice").asText());
        assertEquals("PUBLISHED", published.get("data").get("status").asText());
        post("/api/analysis/reports/" + reportId + "/publish", doctorToken, obj("version", 2), 409);
        put("/api/analysis/reports/" + reportId, doctorToken, obj("advice", "已发布不可改", "version", 2), 409);

        // 已发布老人可见自己的报告；家属在未推送前不可见
        get("/api/analysis/reports/" + reportId, elderToken, 200);
        get("/api/analysis/reports/" + reportId, familyToken, 403);

        JsonNode candidates = get("/api/analysis/elders/" + elderId + "/report-candidates", doctorToken, 200);
        assertEquals(2, candidates.get("data").size());
        long otherFamily = post("/api/user/auth/register", null, obj("username", "family_two",
                "password", "Family5678", "confirmPassword", "Family5678", "role", "FAMILY",
                "phone", "13800000012", "realName", "张先生"), 200).at("/data/id").asLong();
        String otherToken = login("family_two", "Family5678").get("accessToken").asText();
        post("/api/user/admin/family-relations", adminToken, obj("familyId", otherFamily, "elderlyId", elderId), 200);
        // Simulate a database delivery failure for only the middle recipient.
        jdbcTemplate.execute("ALTER TABLE report_notice ADD CONSTRAINT test_delivery CHECK(receiver_id <> " + otherFamily + ")");
        String reportPath = "/api/analysis/reports/" + reportId;
        JsonNode push1;
        try {
            push1 = post(reportPath + "/push", doctorToken, obj("receiverIds", List.of(elderId, otherFamily, familyId)), 200);
            assertEquals(2, push1.at("/data/successCount").asInt());
            assertEquals(1, push1.at("/data/failedCount").asInt());
            get(reportPath, otherToken, 403);
        } finally {
            jdbcTemplate.execute("ALTER TABLE report_notice DROP CONSTRAINT test_delivery");
        }
        JsonNode retry = post(reportPath + "/retry", doctorToken, obj("receiverIds", List.of(otherFamily)), 200);
        assertEquals(1, retry.at("/data/successCount").asInt());
        assertEquals(2, retry.at("/data/items/0/attempts").asInt());
        assertEquals(0, post(reportPath + "/retry", doctorToken, obj("receiverIds", List.of(otherFamily)), 200)
                .at("/data/items").size());
        assertEquals(3, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM report_notice WHERE report_id=?",
                Integer.class, reportId));
        get(reportPath, otherToken, 200);
        JsonNode push2 = post("/api/analysis/reports/" + reportId + "/push", doctorToken,
                obj("receiverIds", List.of(elderId, familyId)), 200);
        assertEquals(push1.get("data").get("items").get(0).get("noticeId").asLong(),
                push2.get("data").get("items").get(0).get("noticeId").asLong());
        JsonNode pushes = get("/api/analysis/reports/" + reportId + "/pushes", doctorToken, 200);
        assertEquals(3, pushes.get("data").size());
        post("/api/analysis/reports/" + reportId + "/push", doctorToken,
                obj("receiverIds", List.of(999999L)), 200);

        // 老人通知、报告阅读，家属查看报告
        JsonNode notices = get("/api/message/notices?page=1&size=10", elderToken, 200);
        assertTrue(notices.get("data").get("total").asInt() >= 1);
        JsonNode notice = notices.get("data").get("items").get(0);
        long noticeId = notice.get("noticeId").asLong();
        assertEquals(reportId, notice.get("reportId").asLong());
        assertTrue(get("/api/message/notices/unread-count", elderToken, 200).get("data").get("unreadCount").asInt() >= 1);
        JsonNode readNotice = put("/api/message/notices/" + noticeId + "/read", elderToken, null, 200);
        assertEquals(1, readNotice.get("data").get("readStatus").asInt());
        put("/api/message/notices/" + noticeId + "/read", familyToken, null, 403);
        // 重复标记已读幂等
        put("/api/message/notices/" + noticeId + "/read", elderToken, null, 200);

        JsonNode elderReport = get("/api/analysis/reports/" + reportId, elderToken, 200);
        assertNotNull(elderReport.get("data").get("myReadAt"));
        assertEquals("PUBLISHED", elderReport.get("data").get("status").asText());
        JsonNode familyReport = get("/api/analysis/reports/" + reportId, familyToken, 200);
        assertNotNull(familyReport.get("data").get("myReadAt"));
        get("/api/analysis/reports?page=1&size=10", elderToken, 200);
        get("/api/analysis/reports?page=1&size=10", familyToken, 200);
        get("/api/analysis/reports?page=1&size=10", doctorToken, 200);
        get("/api/analysis/reports/" + reportId, doctorToken, 200);

        // ---------- C. 公告、附件、聊天 ----------
        JsonNode draft = post("/api/message/admin/announcements", adminToken,
                obj("title", "冬季慢病管理提示", "category", "KNOWLEDGE", "content", "注意保暖并规律测量血压。"), 200);
        long announcementId = draft.get("data").get("id").asLong();
        assertEquals("DRAFT", draft.get("data").get("status").asText());
        get("/api/message/announcements/" + announcementId, elderToken, 403);
        put("/api/message/admin/announcements/" + announcementId, adminToken,
                obj("title", "冬季慢病管理提示（更新）", "category", "KNOWLEDGE", "content", "正文已更新。"), 200);
        post("/api/message/admin/announcements/" + announcementId + "/publish", adminToken, null, 200);
        post("/api/message/admin/announcements/" + announcementId + "/publish", adminToken, null, 400);
        assertEquals(1, get("/api/message/announcements?category=KNOWLEDGE&keyword=冬季", elderToken, 200)
                .get("data").get("total").asInt());
        JsonNode announcementDetail = get("/api/message/announcements/" + announcementId, elderToken, 200);
        assertEquals(1, announcementDetail.get("data").get("viewCount").asInt());
        get("/api/message/admin/announcements", elderToken, 403);
        assertTrue(get("/api/message/admin/announcements?page=1&size=10", adminToken, 200)
                .get("data").get("total").asInt() >= 1);
        delete("/api/message/admin/announcements/" + announcementId, adminToken, 200);
        get("/api/message/announcements/" + announcementId, elderToken, 404);

        // 上传图片并聊天
        MockMultipartFile image = new MockMultipartFile("file", "note.png", "image/png", new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47});
        JsonNode upload = call(MockMvcRequestBuilders.multipart("/api/message/files").file(image), doctorToken, 200);
        long fileId = upload.get("data").get("fileId").asLong();
        assertEquals("IMAGE", upload.get("data").get("mediaType").asText());
        // 不支持的类型
        MockMultipartFile badFile = new MockMultipartFile("file", "bad.exe", "application/octet-stream", new byte[]{1, 2});
        call(MockMvcRequestBuilders.multipart("/api/message/files").file(badFile), doctorToken, 400);

        JsonNode imageMsg = post("/api/message/conversations/" + elderId + "/messages", doctorToken,
                obj("msgType", "IMAGE", "content", "note.png", "fileId", fileId, "fileUrl", "/api/message/files/" + fileId), 200);
        assertEquals("IMAGE", imageMsg.get("data").get("msgType").asText());
        post("/api/message/conversations/" + elderId + "/messages", doctorToken,
                obj("msgType", "TEXT", "content", "请按时测量血压"), 200);
        post("/api/message/conversations/" + elderId + "/messages", doctorToken,
                obj("msgType", "TEXT", "content", "   "), 400);
        post("/api/message/conversations/" + familyId + "/messages", doctorToken,
                obj("msgType", "TEXT", "content", "家属您好，报告已生成"), 200);
        post("/api/message/conversations/" + familyId + "/messages", elderToken,
                obj("msgType", "TEXT", "content", "老人与家属不可直接聊天"), 403);
        post("/api/message/conversations/" + doctorId + "/messages", elderToken,
                obj("msgType", "VOICE", "content", "voice", "fileId", fileId, "duration", 3), 403);

        JsonNode elderContacts = get("/api/message/contacts", elderToken, 200);
        assertEquals(1, elderContacts.get("data").size());
        assertEquals(doctorId, elderContacts.get("data").get(0).get("userId").asLong());
        assertEquals(2, elderContacts.get("data").get(0).get("unreadCount").asInt());
        JsonNode elderMessages = get("/api/message/conversations/" + doctorId + "/messages?page=1&size=100", elderToken, 200);
        assertEquals(2, elderMessages.get("data").get("total").asInt());
        String chatPath = "/api/message/conversations/" + doctorId;
        long first = elderMessages.at("/data/items/0/id").asLong();
        long second = elderMessages.at("/data/items/1/id").asLong();
        assertEquals(1, post(chatPath + "/read", elderToken, List.of(first), 200).at("/data/updatedCount").asInt());
        assertEquals(1, get("/api/message/unread-count", elderToken, 200).at("/data/unreadCount").asInt());
        assertEquals(1, post(chatPath + "/read", elderToken, List.of(first, second), 200).at("/data/updatedCount").asInt());
        assertEquals(0, get("/api/message/unread-count", elderToken, 200).get("data").get("unreadCount").asInt());
        assertEquals(0, get("/api/message/contacts", elderToken, 200).get("data").get(0).get("unreadCount").asInt());
        long sessionId = elderMessages.at("/data/items/0/sessionId").asLong();
        jdbcTemplate.batchUpdate("INSERT INTO chat_message(session_id,sender_id,receiver_id,msg_type,content) "
                + "VALUES (?,?,?,'TEXT',?)", java.util.stream.IntStream.rangeClosed(1, 5001)
                .mapToObj(i -> new Object[]{sessionId, doctorId, elderId, String.valueOf(i)}).toList());
        JsonNode latest = get(chatPath + "/messages?latest=true", elderToken, 200).at("/data/items");
        assertEquals(10, latest.size());
        assertEquals("5001", latest.get(9).get("content").asText());
        long cursor = latest.get(0).get("id").asLong();
        assertEquals("4991", get(chatPath + "/messages?beforeId=" + cursor, elderToken, 200)
                .at("/data/items/9/content").asText());
        assertEquals(9, get(chatPath + "/messages?afterId=" + cursor, elderToken, 200).at("/data/items").size());
        post(chatPath + "/read", elderToken, List.of(latest.get(9).get("id").asLong()), 200);
        assertEquals(1, get("/api/message/conversations/" + elderId + "/receipts?ids=" + latest.get(9).get("id")
                + "," + cursor, doctorToken, 200).get("data").size());
        assertEquals(5000, get("/api/message/unread-count", elderToken, 200).at("/data/unreadCount").asInt());

        MockMultipartFile voice = new MockMultipartFile("file", "voice.webm", "audio/webm", new byte[]{1, 2, 3});
        long voiceId = call(MockMvcRequestBuilders.multipart("/api/message/files").file(voice), doctorToken, 200)
                .at("/data/fileId").asLong();
        JsonNode sentVoice = post("/api/message/conversations/" + elderId + "/messages", doctorToken,
                obj("msgType", "VOICE", "fileId", voiceId, "duration", 3), 200);
        assertEquals(3, sentVoice.at("/data/duration").asInt());
        assertEquals(200, mvc.perform(MockMvcRequestBuilders.get("/api/message/files/" + voiceId)
                .header("Authorization", "Bearer " + elderToken)).andReturn().getResponse().getStatus());

        // 附件读取鉴权
        MvcResult fileResult = mvc.perform(MockMvcRequestBuilders.get("/api/message/files/" + fileId)
                .header("Authorization", "Bearer " + elderToken)).andReturn();
        assertEquals(200, fileResult.getResponse().getStatus());
        assertEquals("image/png", fileResult.getResponse().getContentType());
        mvc.perform(MockMvcRequestBuilders.get("/api/message/files/" + fileId)
                .header("Authorization", "Bearer " + adminToken));
        assertEquals(403, mvc.perform(MockMvcRequestBuilders.get("/api/message/files/" + fileId)
                .header("Authorization", "Bearer " + adminToken)).andReturn().getResponse().getStatus());

        // ---------- 关系解除后的权限收回 ----------
        delete("/api/user/admin/relations?doctorId=" + doctorId + "&elderlyId=" + elderId, adminToken, 200);
        delete("/api/user/admin/relations?doctorId=" + doctorId + "&elderlyId=" + elderId, adminToken, 404);
        get("/api/analysis/reports/" + reportId, doctorToken, 403);
        assertEquals(0, get("/api/health/alerts", doctorToken, 200).get("data").get("total").asInt());
        get("/api/message/conversations/" + elderId + "/messages", doctorToken, 403);
        assertEquals(403, mvc.perform(MockMvcRequestBuilders.get("/api/message/files/" + fileId)
                .header("Authorization", "Bearer " + doctorToken)).andReturn().getResponse().getStatus());
        assertEquals(403, mvc.perform(MockMvcRequestBuilders.get("/api/message/files/" + fileId)
                .header("Authorization", "Bearer " + elderToken)).andReturn().getResponse().getStatus());
        get("/api/health/elders/" + elderId + "/records", doctorToken, 403);

        delete("/api/user/admin/family-relations?familyId=" + familyId + "&elderlyId=" + elderId, adminToken, 200);
        delete("/api/user/admin/family-relations?familyId=" + familyId + "&elderlyId=" + elderId, adminToken, 404);
        get("/api/analysis/reports/" + reportId, familyToken, 403);
        get("/api/health/elders/" + elderId + "/profile", familyToken, 403);
        assertTrue(get("/api/health/family/elders", familyToken, 200).get("data").isEmpty());

        assertEquals(2, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM relation_history WHERE elderly_id=? "
                + "AND unbound_at IS NOT NULL", Integer.class, elderId));
        post("/api/user/admin/relations", adminToken, obj("doctorId", doctorId, "elderlyId", elderId), 200);
        get(healthPath + "/records", doctorToken, 200);

        // ---------- A. 禁用、重置密码、首次改密与刷新轮换 ----------
        JsonNode refreshed = post("/api/user/auth/refresh", null,
                obj("refreshToken", login("elder_it", "Elder1234").get("refreshToken").asText()), 200);
        String rotatedAccess = refreshed.get("data").get("accessToken").asText();
        String rotatedRefresh = refreshed.get("data").get("refreshToken").asText();
        String otherSession = login("elder_it", "Elder1234").get("accessToken").asText();
        post("/api/user/auth/refresh", null, obj("refreshToken", rotatedRefresh), 200);
        post("/api/user/auth/refresh", null, obj("refreshToken", rotatedRefresh), 401);
        get("/api/user/auth/me", otherSession, 200);
        post("/api/user/auth/refresh", null, obj("refreshToken", "not-a-token"), 401);
        get("/api/user/auth/me", rotatedAccess, 401);

        put("/api/user/admin/doctors/" + doctorId + "/status", adminToken, obj("status", "DISABLED"), 200);
        get("/api/user/auth/me", doctorToken, 401);
        post("/api/user/auth/login", null, obj("username", "drc_it", "password", "Doctor123"), 401);
        put("/api/user/admin/doctors/" + doctorId + "/status", adminToken, obj("status", "ENABLED"), 200);
        assertEquals("DOCTOR", login("drc_it", "Doctor123").get("user").get("role").asText());

        put("/api/user/admin/users/" + elderId + "/password", adminToken, null, 200);
        post("/api/user/auth/login", null, obj("username", "elder_it", "password", "Elder1234"), 401);
        JsonNode resetLogin = login("elder_it", "123456");
        assertTrue(resetLogin.get("mustChangePassword").asBoolean());
        String resetToken = resetLogin.get("accessToken").asText();
        get("/api/health/elders/" + elderId + "/records", resetToken, 403);
        put("/api/user/profile", resetToken, obj("realName", "试图跳过改密", "phone", "13800000002"), 403);
        get("/api/user/auth/me", resetToken, 200);
        put("/api/user/password", resetToken, obj("oldPassword", "123456", "newPassword", "ElderNew123",
                "confirmPassword", "ElderNew123"), 200);
        get("/api/user/auth/me", resetToken, 401);
        JsonNode finalLogin = login("elder_it", "ElderNew123");
        assertFalse(finalLogin.get("mustChangePassword").asBoolean());
        get("/api/health/elders/" + elderId + "/records", finalLogin.get("accessToken").asText(), 200);

        // 登出使当前访问令牌失效
        String logoutToken = finalLogin.get("accessToken").asText();
        post("/api/user/auth/logout", logoutToken, null, 200);
        get("/api/user/auth/me", logoutToken, 401);

        // 管理端用户更新与医生重置密码入口
        put("/api/user/admin/users/" + elderId, adminToken, obj("realName", "张奶奶", "phone", "13800000009"), 200);
        put("/api/user/admin/doctors/" + doctorId, adminToken, obj("realName", "李医生", "phone", "13800000008"), 200);
        put("/api/user/admin/doctors/" + doctorId + "/password", adminToken, null, 200);
        assertTrue(login("drc_it", "123456").get("mustChangePassword").asBoolean());
    }
}
