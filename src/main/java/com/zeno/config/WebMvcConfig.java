package com.zeno.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.File;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Value("${project.upload-dir}")
    private String uploadDir;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String uploadPath = new File(uploadDir).getAbsolutePath();
        if (!uploadPath.endsWith(File.separator)) {
            uploadPath += File.separator;
        }
        
        // On Windows, paths like C:\path need to be file:///C:/path/
        String resourceLocation = "file:///" + uploadPath.replace("\\", "/");

        registry.addResourceHandler("/preview/**")
                .addResourceLocations(resourceLocation)
                .setCachePeriod(3600);
    }
}
