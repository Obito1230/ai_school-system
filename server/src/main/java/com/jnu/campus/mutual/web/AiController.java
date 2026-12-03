package com.jnu.campus.mutual.web;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import com.jnu.campus.mutual.common.ApiException;
import com.jnu.campus.mutual.common.AuthContext;
import com.jnu.campus.mutual.service.AiService;
import com.jnu.campus.mutual.service.IntentResult;
import com.jnu.campus.mutual.service.RiskService;
import lombok.Data;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/ai")
public class AiController {

    private final AiService ai;
    private final RiskService risk;

    public AiController(AiService ai, RiskService risk) {
        this.ai = ai;
        this.risk = risk;
    }

    @PostMapping("/asr")
    public Map<String, Object> asr(@RequestBody AsrIn body) {
        return ai.asr(body.getText(), body.getAudioB64());
    }

    @PostMapping("/parse")
    public Map<String, Object> parse(@RequestBody ParseIn body) {
        AuthContext.CurrentUser me = AuthContext.require();
        AiService.ParseOutcome outcome = ai.parse(body.getText() == null ? "" : body.getText(), me.getUsername());
        IntentResult r = outcome.getIntent();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("task_type", r.getTaskType());
        out.put("urgency", r.getUrgency());
        out.put("location", r.getLocation());
        out.put("time_slot", r.getTimeSlot());
        out.put("description", r.getDescription());
        out.put("confidence", r.getConfidence());
        out.put("ai", outcome.getMeta().toMap());
        return out;
    }

    @PostMapping("/risk")
    public Map<String, Object> riskLevel(@RequestBody RiskIn body) {
        RiskService.RiskDecision decision = risk.decide(body.getTaskType(), body.getUrgency(),
                body.getScope() == null || body.getScope().isEmpty() ? "校内" : body.getScope());
        return ai.riskLevel(decision);
    }

    @PostMapping("/vision")
    public Map<String, Object> vision(@RequestBody VisionIn body) {
        AuthContext.CurrentUser me = AuthContext.require();
        if (body.getImageB64() == null || body.getImageB64().isEmpty()) {
            throw ApiException.badRequest("image_b64 不能为空");
        }
        byte[] raw;
        try {
            raw = Base64.getMimeDecoder().decode(body.getImageB64());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("image_b64 不是合法的 base64");
        }
        if (raw.length < 100) {
            throw ApiException.badRequest("图片内容过小");
        }
        return ai.vision(body.getImageB64(), body.getNote(), me.getUsername());
    }

    @PostMapping("/ask")
    public Map<String, Object> ask(@RequestBody AskIn body) {
        return ai.ask(body.getQuestion() == null ? "" : body.getQuestion(),
                AuthContext.require().getUsername());
    }

    @PostMapping(value = "/ask/stream", produces = "text/event-stream;charset=UTF-8")
    public ResponseEntity<SseEmitter> askStream(@RequestBody AskIn body) {
        SseEmitter emitter = ai.askStream(body.getQuestion() == null ? "" : body.getQuestion(),
                AuthContext.require().getUsername());
        return ResponseEntity.ok()
                .header("Cache-Control", "no-cache")
                .header("X-Accel-Buffering", "no")
                .contentType(MediaType.parseMediaType("text/event-stream;charset=UTF-8"))
                .body(emitter);
    }

    @GetMapping("/tools/list")
    public Map<String, Object> tools() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tools", ai.toolList());
        return out;
    }

    @PostMapping("/tools/call")
    public Map<String, Object> toolsCall(@RequestBody AskIn body) {
        return ai.callTool(body.getQuestion() == null ? "" : body.getQuestion(),
                AuthContext.require().getUsername());
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class AsrIn {
        private String text;
        private String audioB64;
        private String filename;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ParseIn {
        private String text;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class RiskIn {
        private String taskType = "";
        private String urgency = "";
        private String scope = "校内";
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class VisionIn {
        private String imageB64;
        private String note = "";
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AskIn {
        private String question;
    }
}
