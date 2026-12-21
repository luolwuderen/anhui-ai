package cn.com.css.system.service.impl;

import cn.com.css.system.dto.CaptchaVO;
import cn.com.css.system.service.CaptchaService;

import org.springframework.stereotype.Service;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;

/**
 * {@link CaptchaService} 的默认实现。
 */
@Service
public class CaptchaServiceImpl implements CaptchaService {

    private static final String CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final long TTL_MILLIS = 120_000L;
    private static final int WIDTH = 120;
    private static final int HEIGHT = 40;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Entry> store = new ConcurrentHashMap<>();

    @Override
    public CaptchaVO generate() {
        long now = System.currentTimeMillis();
        store.entrySet().removeIf(entry -> entry.getValue().expireAt() < now);
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            code.append(CHARS.charAt(random.nextInt(CHARS.length())));
        }
        String key = UUID.randomUUID().toString().replace("-", "");
        store.put(key, new Entry(code.toString(), now + TTL_MILLIS));
        CaptchaVO vo = new CaptchaVO();
        vo.setKey(key);
        vo.setImage("data:image/png;base64," + render(code.toString()));
        return vo;
    }

    @Override
    public boolean validate(String key, String code) {
        if (key == null || code == null) {
            return false;
        }
        Entry entry = store.remove(key);
        if (entry == null || entry.expireAt() < System.currentTimeMillis()) {
            return false;
        }
        return entry.code().equalsIgnoreCase(code.trim());
    }

    private String render(String code) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(235, 243, 251));
        g.fillRect(0, 0, WIDTH, HEIGHT);
        g.setStroke(new BasicStroke(1.2f));
        for (int i = 0; i < 6; i++) {
            g.setColor(new Color(150 + random.nextInt(70), 180 + random.nextInt(60), 210 + random.nextInt(40)));
            g.drawLine(random.nextInt(WIDTH), random.nextInt(HEIGHT),
                    random.nextInt(WIDTH), random.nextInt(HEIGHT));
        }
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 27));
        for (int i = 0; i < code.length(); i++) {
            g.setColor(new Color(20 + random.nextInt(80), 70 + random.nextInt(70), 110 + random.nextInt(70)));
            double angle = (random.nextDouble() - 0.5) * 0.5;
            g.rotate(angle, 18 + i * 27, 26);
            g.drawString(String.valueOf(code.charAt(i)), 12 + i * 27, 30);
            g.rotate(-angle, 18 + i * 27, 26);
        }
        g.dispose();
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (Exception e) {
            throw new IllegalStateException("验证码生成失败", e);
        }
    }

    record Entry(String code, long expireAt) {
    }
}
