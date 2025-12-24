package com.example.webhookprocessor.config

import com.example.webhookprocessor.security.WebhookSignatureInterceptor
import org.springframework.context.annotation.Configuration
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

@Configuration
class WebConfig(
    private val webhookSignatureInterceptor: WebhookSignatureInterceptor
) : WebMvcConfigurer {
    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(webhookSignatureInterceptor)
            .addPathPatterns("/webhooks/**")
    }
}
