package com.example.webhookprocessor

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

@EnableScheduling
@SpringBootApplication
class WebhookApplication

fun main(args: Array<String>) {
    runApplication<WebhookApplication>(*args)
}
