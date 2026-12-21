package cn.com.css;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "cn.com.css")
@MapperScan({"cn.com.css.system.mapper", "cn.com.css.biz.mapper", "cn.com.css.open.mapper"})
public class DebtAiAuditApplication {

    public static void main(String[] args) {
        SpringApplication.run(DebtAiAuditApplication.class, args);
    }
}
