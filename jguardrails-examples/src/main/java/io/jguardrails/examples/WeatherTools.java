package io.jguardrails.examples;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

public class WeatherTools {

    @Tool(name = "getWeather", description = "Get current weather for a city")
    public String getWeather(@ToolParam(description = "City name") String city) {
        return "Sunny, 22C in " + city;
    }
}
