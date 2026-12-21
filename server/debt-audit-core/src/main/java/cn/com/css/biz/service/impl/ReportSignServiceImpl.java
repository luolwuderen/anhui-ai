package cn.com.css.biz.service.impl;

import cn.com.css.biz.config.ReportPdfProperties;
import cn.com.css.biz.service.ReportSignService;
import cn.com.css.common.exception.BizException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * {@link ReportSignService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class ReportSignServiceImpl implements ReportSignService {


    private static final Logger log = LoggerFactory.getLogger(ReportSignService.class);
    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ReportPdfProperties properties;
    private final ObjectMapper objectMapper;

    @Override
    public SignResult sign(String reportNo, String contentSm3, String operator, LocalDateTime signedAt) {
        String url = properties.getSignUrl();
        if (url == null || url.isBlank()) {
            return new SignResult(MODE_HASH, null, null, signedAt, contentSm3, null);
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("reportNo", reportNo);
        payload.put("sm3", contentSm3);
        payload.put("operator", operator);
        payload.put("signedAt", ISO.format(signedAt));
        HttpResponse<String> response;
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofMillis(properties.getSignTimeoutMs()))
                    .build();
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofMillis(properties.getSignTimeoutMs()))
                    .header("Content-Type", "application/json; charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8));
            if (properties.getSignKey() != null && !properties.getSignKey().isBlank()) {
                request.header("Authorization", "Bearer " + properties.getSignKey().trim());
            }
            response = client.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException("电子签章服务调用被中断，请稍后重试");
        } catch (Exception e) {
            log.warn("电子签章服务调用失败：{}", e.getMessage());
            throw new BizException("电子签章服务调用失败：" + e.getMessage());
        }
        if (response.statusCode() != 200) {
            throw new BizException("电子签章服务返回异常（HTTP " + response.statusCode() + "），终稿未生成");
        }
        return parse(response.body(), contentSm3, signedAt);
    }

    private SignResult parse(String body, String contentSm3, LocalDateTime signedAt) {
        try {
            JsonNode node = objectMapper.readTree(body);
            String signNo = text(node, "signNo");
            if (signNo == null || signNo.isBlank()) {
                throw new BizException("电子签章服务未返回签章流水号，终稿未生成");
            }
            String signOrg = text(node, "signOrg");
            String seal = text(node, "sealImage");
            byte[] sealImage = seal == null || seal.isBlank() ? null : Base64.getDecoder().decode(seal);
            LocalDateTime signTime = signedAt;
            String time = text(node, "signTime");
            if (time != null && !time.isBlank()) {
                try {
                    signTime = LocalDateTime.parse(time, ISO);
                } catch (Exception ignored) {
                    signTime = signedAt;
                }
            }
            return new SignResult(MODE_CA, signNo.trim(), signOrg, signTime, contentSm3, sealImage);
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException("电子签章服务响应解析失败：" + e.getMessage());
        }
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

}
