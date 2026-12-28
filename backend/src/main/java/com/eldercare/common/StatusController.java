package com.eldercare.common;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class StatusController {
    private final StatusMapper mapper;

    public StatusController(StatusMapper mapper) {
        this.mapper = mapper;
    }

    @GetMapping("/api/system/status")
    public ResponseEntity<ApiResponse<?>> status() {
        try {
            if (mapper.ping() == 1) {
                return ResponseEntity.ok(ApiResponse.ok(Map.of("database", "UP")));
            }
        } catch (org.springframework.dao.DataAccessException ex) {
            // Keep database connection details out of the public response.
        }
        return ResponseEntity.status(503).body(ApiResponse.error(503, "数据库不可用"));
    }
}
