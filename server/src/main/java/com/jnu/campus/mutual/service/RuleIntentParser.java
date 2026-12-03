package com.jnu.campus.mutual.service;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 本地规则解析（LLM 不可用时的降级路径）。关键词/正则与旧版逐条对齐，
 * 保证"没有 Key 也能完整走通发布流程"。
 */
@Component
public class RuleIntentParser {

    private static final Map<String, String> TASK_KEYWORDS = new LinkedHashMap<>();

    static {
        TASK_KEYWORDS.put("答疑", "学业答疑");
        TASK_KEYWORDS.put("辅导", "学业答疑");
        TASK_KEYWORDS.put("讲题", "学业答疑");
        TASK_KEYWORDS.put("取", "代办跑腿");
        TASK_KEYWORDS.put("带", "代办跑腿");
        TASK_KEYWORDS.put("送", "代办跑腿");
        TASK_KEYWORDS.put("买", "代办跑腿");
        TASK_KEYWORDS.put("修", "设备维修");
        TASK_KEYWORDS.put("装", "设备维修");
        TASK_KEYWORDS.put("搬", "搬运协助");
        TASK_KEYWORDS.put("抬", "搬运协助");
        TASK_KEYWORDS.put("打扫", "教室清扫");
        TASK_KEYWORDS.put("清扫", "教室清扫");
        TASK_KEYWORDS.put("保洁", "教室清扫");
        TASK_KEYWORDS.put("会务", "讲座会务");
        TASK_KEYWORDS.put("讲座", "讲座会务");
        TASK_KEYWORDS.put("签到", "讲座会务");
    }

    private static final Pattern TIME_PATTERN = Pattern.compile(
            "(今天|明天|后天|周[一二三四五六日]|[上下]午|\\d{1,2}[点时:：]\\d{0,2}分?)");
    private static final Pattern LOCATION_PATTERN = Pattern.compile(
            "(教\\d{3}|教学楼[\\d一二三四五六七八九十]*|实验楼[\\d一二三四五六七八九十]*|图书馆|宿舍\\d*|"
                    + "食堂[\\d一二三四五六七八九十]*|\\S{2,8}楼\\s?\\S{0,4}教室)");

    public IntentResult parse(String text) {
        String content = text == null ? "" : text;
        String taskType = "其他";
        boolean hit = false;
        for (Map.Entry<String, String> entry : TASK_KEYWORDS.entrySet()) {
            if (content.contains(entry.getKey())) {
                taskType = entry.getValue();
                hit = true;
                break;
            }
        }

        String urgency = "普通";
        for (String word : new String[]{"马上", "立刻", "尽快", "现在", "急"}) {
            if (content.contains(word)) {
                urgency = "特急";
                break;
            }
        }

        String timeSlot = "";
        Matcher tm = TIME_PATTERN.matcher(content);
        if (tm.find()) {
            timeSlot = tm.group(1);
        }

        String location = "";
        Matcher lm = LOCATION_PATTERN.matcher(content);
        if (lm.find()) {
            location = lm.group(1);
        }

        double confidence = 0.75 + (hit ? 0.10 : 0) + (location.isEmpty() ? 0 : 0.05);
        IntentResult r = new IntentResult();
        r.setTaskType(taskType);
        r.setUrgency(urgency);
        r.setLocation(location);
        r.setTimeSlot(timeSlot);
        r.setDescription(content);
        r.setConfidence(Math.min(round(confidence), 0.95));
        return r;
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
