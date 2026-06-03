package com.geojmodelbuilder.server;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurationSupport;

/**
 * WebMvcConfig 是一个配置类，用于自定义 Spring MVC 的资源处理规则。
 * 该类继承 WebMvcConfigurationSupport，通过重写方法来配置静态资源路径。
 * <p>
 * 被 @Configuration 注解标识为配置类，会在 Spring 启动时加载。
 */
@Configuration
public class WebMvcConfig extends WebMvcConfigurationSupport {

    /**
     * 重写 addResourceHandlers 方法，用于注册静态资源路径映射规则。
     * 当用户访问指定路径时，Spring 会从对应的 classpath 路径下查找并返回资源文件。
     *
     * @param registry ResourceHandlerRegistry 对象，用于注册资源处理器
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // 将所有请求路径（/**）映射到 classpath:/static/ 目录下，用于加载静态资源如 HTML、JS、CSS 等
        registry.addResourceHandler("/**").addResourceLocations("classpath:/static/");

        // 将对 swagger-ui.html 的请求映射到 classpath:/META-INF/resources/ 路径下，支持 Swagger UI 页面访问
        registry.addResourceHandler("swagger-ui.html").addResourceLocations("classpath:/META-INF/resources/");

        // 将 /webjars/** 请求映射到 classpath:/META-INF/resources/webjars/ 路径，用于支持 WebJars 资源访问
        registry.addResourceHandler("/webjars/**").addResourceLocations("classpath:/META-INF/resources/webjars/");

        // 调用父类的 addResourceHandlers 方法，保留原有默认配置
        super.addResourceHandlers(registry);
    }
}
