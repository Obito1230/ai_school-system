package com.jnu.campus.mutual.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.jnu.campus.mutual.common.JsonUtil;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 校园知识库 + 轻量检索器（RAG 的 R）。
 *
 * <p>语料放在 resources/kb-docs.json，检索为 TF 余弦 + 中文 2-gram，
 * 零外部向量库依赖；后续换 embedding/向量库时 recall() 签名不变。</p>
 */
@Component
public class KnowledgeBase {

    private static final Pattern SPLIT = Pattern.compile("[^\\w\\u4e00-\\u9fff]+");
    private static final Pattern HAS_CHINESE = Pattern.compile("[\\u4e00-\\u9fff]");
    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
            "的", "了", "和", "与", "及", "或", "是", "在", "到", "被", "把", "从", "对", "向", "着",
            "于", "为", "以", "之", "跟", "同", "给", "让", "去", "来", "上", "下", "里", "外", "中",
            "我", "你", "他", "她", "它", "们", "这", "那", "什么", "怎么", "如何", "多少", "可以",
            "能否", "需要", "是否", "请问", "一下", "有", "没", "吗", "呢", "啊", "呀", "吧"));

    private List<KbDoc> docs = Collections.emptyList();

    @PostConstruct
    public void load() {
        try (InputStream in = new ClassPathResource("kb-docs.json").getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            String json = new String(out.toByteArray(), StandardCharsets.UTF_8);
            if (json.startsWith("\uFEFF")) {
                json = json.substring(1);
            }
            JsonNode root = JsonUtil.MAPPER.readTree(json);
            List<KbDoc> list = new ArrayList<>();
            for (JsonNode node : root) {
                KbDoc doc = new KbDoc();
                doc.id = node.path("id").asInt();
                doc.title = node.path("title").asText();
                doc.content = node.path("content").asText();
                List<String> tags = new ArrayList<>();
                for (JsonNode t : node.path("tags")) {
                    tags.add(t.asText());
                }
                doc.tags = tags;
                list.add(doc);
            }
            this.docs = list;
        } catch (Exception e) {
            this.docs = Collections.emptyList();
        }
    }

    public List<Map<String, Object>> recall(String query, int k) {
        Map<String, Integer> q = tokens(query);
        if (q.isEmpty()) {
            return Collections.emptyList();
        }
        double qSum = q.values().stream().mapToInt(Integer::intValue).sum();
        List<Map<String, Object>> scored = new ArrayList<>();
        for (KbDoc doc : docs) {
            Map<String, Integer> d = tokens(doc.title + " " + doc.content + " " + String.join(" ", doc.tags));
            double dot = 0;
            for (Map.Entry<String, Integer> e : q.entrySet()) {
                Integer c = d.get(e.getKey());
                if (c != null) {
                    dot += e.getValue() * c;
                }
            }
            if (dot <= 0) {
                continue;
            }
            double dSum = d.values().stream().mapToInt(Integer::intValue).sum();
            double score = dot / Math.sqrt(qSum * dSum);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", doc.id);
            item.put("title", doc.title);
            item.put("content", doc.content);
            item.put("tags", doc.tags);
            item.put("score", Math.round(score * 1000.0) / 1000.0);
            scored.add(item);
        }
        scored.sort((a, b) -> Double.compare((double) b.get("score"), (double) a.get("score")));
        return scored.subList(0, Math.min(k, scored.size()));
    }

    private static Map<String, Integer> tokens(String text) {
        Map<String, Integer> map = new HashMap<>();
        if (text == null) {
            return map;
        }
        String[] words = SPLIT.split(text.toLowerCase());
        for (String word : words) {
            if (word == null || word.length() < 2) {
                continue;
            }
            if (word.length() <= 4) {
                add(map, word);
            }
            if (HAS_CHINESE.matcher(word).find()) {
                for (int i = 0; i < word.length() - 1; i++) {
                    add(map, word.substring(i, i + 2));
                }
            } else if (word.length() > 4) {
                add(map, word);
            }
        }
        return map;
    }

    private static void add(Map<String, Integer> map, String token) {
        if (token.length() < 2 || STOP.contains(token)) {
            return;
        }
        map.merge(token, 1, Integer::sum);
    }

    private static class KbDoc {
        int id;
        String title;
        String content;
        List<String> tags;
    }
}
