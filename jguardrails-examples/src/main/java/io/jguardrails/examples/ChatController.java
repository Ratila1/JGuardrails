package io.jguardrails.examples;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api")
public class ChatController {

    private final ChatClient chatClient;
    private final WeatherTools weatherTools;

    public ChatController(ChatClient.Builder builder, WeatherTools weatherTools) {
        this.chatClient = builder.build();
        this.weatherTools = weatherTools;
    }

    @PostMapping("/chat")
    public ChatReply chat(@RequestBody ChatRequest request) {
        ChatResponse response = chatClient.prompt()
                .messages(messages(request))
                .tools(weatherTools)
                .call()
                .chatResponse();
        AssistantMessage output = response.getResult().getOutput();
        boolean blocked = output.getMetadata() != null
                && Boolean.TRUE.equals(output.getMetadata().get("jguardrails.blocked"));
        return new ChatReply(output.getText(), blocked);
    }

    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> stream(@RequestBody ChatRequest request) {
        return chatClient.prompt()
                .messages(messages(request))
                .tools(weatherTools)
                .stream()
                .content();
    }

    private List<Message> messages(ChatRequest request) {
        List<Message> messages = new ArrayList<>();
        if (request.history() != null) {
            for (HistoryMessage historyMessage : request.history()) {
                if ("assistant".equalsIgnoreCase(historyMessage.role())) {
                    messages.add(new AssistantMessage(historyMessage.content()));
                } else {
                    messages.add(new UserMessage(historyMessage.content()));
                }
            }
        }
        messages.add(new UserMessage(request.message()));
        return messages;
    }

    public record ChatRequest(String message, List<HistoryMessage> history) {
    }

    public record HistoryMessage(String role, String content) {
    }

    public record ChatReply(String reply, boolean blocked) {
    }
}
