package com.grassroots.config;

import com.cloudinary.Cloudinary;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CloudinaryConfig {

    @Value("${cloudinary.url:}")
    private String cloudinaryUrl;

    @Bean
    public Cloudinary cloudinary() {
        if (cloudinaryUrl != null 
                && !cloudinaryUrl.isBlank() 
                && !cloudinaryUrl.contains("api_key:api_secret")
                && !cloudinaryUrl.contains("cloud_name")) {
            return new Cloudinary(cloudinaryUrl);
        }
        return null;
    }
}
