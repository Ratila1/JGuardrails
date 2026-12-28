package io.jguardrails.examples;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class SpringBootExampleApplication {

    public static void main(String[] args) {
        SpringApplication.run(SpringBootExampleApplication.class, args);
    }

    @Bean
    ChatModel localFakeChatModel(ToolCallingManager toolCallingManager) {
        return new LocalFakeChatModel(toolCallingManager);
    }

    @Bean
    WeatherTools weatherTools() {
        return new WeatherTools();
    }
}
