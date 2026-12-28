package io.jguardrails.examples;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.ToolCallback;
import reactor.core.publisher.Flux;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic local model so the example and its smoke test run without keys or network.
 */
public class LocalFakeChatModel implements ChatModel {

    private static final Pattern WEATHER_CITY = Pattern.compile("(?i)weather in\\s+([\\p{L}\\p{N} _-]+?)\\??$");
    private static final Pattern NAME = Pattern.compile("(?i)my name is\\s+([\\p{L}\\p{N} _-]+)");

    private final ToolCallingManager toolCallingManager;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public LocalFakeChatModel(ToolCallingManager toolCallingManager) {
        this.toolCallingManager = toolCallingManager;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        List<Message> messages = prompt.getInstructions();
        Message last = messages.get(messages.size() - 1);

        if (last instanceof ToolResponseMessage toolResponse && !toolResponse.getResponses().isEmpty()) {
            return textResponse("Tool result: " + toolResponse.getResponses().get(0).responseData());
        }

        String current = last.getText() == null ? "" : last.getText();
        if (current.toLowerCase().contains("weather")
                && prompt.getOptions() instanceof ToolCallingChatOptions options) {
            String toolName = toolName(options);
            if (toolName != null) {
                return callTool(prompt, current, toolName);
            }
        }

        if (current.toLowerCase().contains("what is my name")) {
            Matcher name = NAME.matcher(historyText(messages));
            if (name.find()) {
                return textResponse("Your name is " + name.group(1).trim() + ".");
            }
        }

        return textResponse("Fake model received: " + current);
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        String text = call(prompt).getResult().getOutput().getText();
        int middle = text.length() / 2;
        if (middle == 0) {
            return Flux.just(textResponse(text));
        }
        return Flux.just(textResponse(text.substring(0, middle)), textResponse(text.substring(middle)));
    }

    private ChatResponse callTool(Prompt prompt, String userText, String toolName) {
        String city = "Berlin";
        Matcher matcher = WEATHER_CITY.matcher(userText.trim());
        if (matcher.find()) {
            city = matcher.group(1).trim();
        }

        String arguments = jsonMapper.writeValueAsString(Map.of("city", city));
        AssistantMessage assistant = AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(new AssistantMessage.ToolCall("call-1", "function", toolName, arguments)))
                .build();
        ChatResponse toolCallResponse = new ChatResponse(List.of(new Generation(assistant)));

        ToolExecutionResult result = toolCallingManager.executeToolCalls(prompt, toolCallResponse);
        if (result.returnDirect()) {
            return new ChatResponse(ToolExecutionResult.buildGenerations(result));
        }
        return call(new Prompt(result.conversationHistory(), prompt.getOptions()));
    }

    private String toolName(ToolCallingChatOptions options) {
        for (ToolCallback callback : options.getToolCallbacks()) {
            if ("getWeather".equals(callback.getToolDefinition().name())) {
                return callback.getToolDefinition().name();
            }
        }
        return null;
    }

    private String historyText(List<Message> messages) {
        StringBuilder text = new StringBuilder();
        for (Message message : messages) {
            if (message instanceof UserMessage && message.getText() != null) {
                if (text.length() > 0) {
                    text.append('\n');
                }
                text.append(message.getText());
            }
        }
        return text.toString();
    }

    private ChatResponse textResponse(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }
}
