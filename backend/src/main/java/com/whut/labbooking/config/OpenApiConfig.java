package com.whut.labbooking.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.Components;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 接口文档元信息：标题、版本、鉴权方式。
 * 学生与管理员共用 JWT（Bearer）鉴权，swagger-ui 上可点 Authorize 粘贴 token 联调。
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI labBookingOpenAPI() {
        final String scheme = "bearerAuth";
        return new OpenAPI()
                .info(new Info()
                        .title("实验室共享设备预约系统 API")
                        .description("课程项目 v1.3.0：学生端（设备发现/预约/通知）+ 管理台（审批/设备/策略/用户/审计）")
                        .version("1.3.0")
                        .contact(new Contact().name("WHUT SE Lab Team"))
                        .license(new License().name("MIT")))
                .addSecurityItem(new SecurityRequirement().addList(scheme))
                .components(new Components().addSecuritySchemes(scheme,
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")));
    }
}
