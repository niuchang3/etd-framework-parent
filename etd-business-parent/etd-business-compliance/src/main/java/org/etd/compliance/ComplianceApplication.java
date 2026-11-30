package org.etd.compliance;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 合规扫描发动机业务应用入口，承载 SDK 指纹识别、4 大支柱规则校验、在线探测及交付物合成能力。 */
@SpringBootApplication
@MapperScan("org.etd.compliance.**.mapper")
public class ComplianceApplication {

    /**
     * 启动独立的合规预检发动机服务。
     *
     * @param args Spring Boot 启动参数
     */
    public static void main(String[] args) {
        SpringApplication.run(ComplianceApplication.class, args);
    }
}
