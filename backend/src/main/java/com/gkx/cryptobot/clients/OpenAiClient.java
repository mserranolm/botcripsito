package com.gkx.cryptobot.clients;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gkx.cryptobot.config.EnvironmentConfig;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Cliente para interactuar con la API de OpenAI.
 * Envía análisis de señales y recibe recomendaciones.
 */
public class OpenAiClient {
    
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    
    private final OkHttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String model;
    private final String apiUrl;
    
    public OpenAiClient() {
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .build();
        this.objectMapper = new ObjectMapper();
        this.apiKey = EnvironmentConfig.getOpenAiApiKey();
        this.model = EnvironmentConfig.getOpenAiModel();
        this.apiUrl = EnvironmentConfig.getOpenAiApiUrl();
    }
    
    /**
     * Analiza una señal de trading usando OpenAI.
     * 
     * @param payload Map con los datos del snapshot, señal, estadísticas del día y configuración de riesgo
     * @return Análisis de OpenAI con señal, riesgo y recomendaciones
     */
    public OpenAiAnalysis analyzeSignal(Map<String, Object> payload) throws Exception {
        // Construir el payload completo para OpenAI
        Map<String, Object> systemMessage = new HashMap<>();
        systemMessage.put("role", "system");
        systemMessage.put("content", "Eres un analista de trading de criptomonedas. Analiza las señales y proporciona recomendaciones. Responde en formato JSON con campos: signal (BUY/SELL/NO_OP), risk (nivel de riesgo), recommendations (texto).");
        
        Map<String, Object> userMessage = new HashMap<>();
        userMessage.put("role", "user");
        userMessage.put("content", objectMapper.writeValueAsString(payload));
        
        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(systemMessage);
        messages.add(userMessage);
        
        Map<String, Object> requestPayload = new HashMap<>();
        requestPayload.put("model", model);
        requestPayload.put("messages", messages);
        
        String jsonPayload = objectMapper.writeValueAsString(requestPayload);
        RequestBody body = RequestBody.create(jsonPayload, JSON);
        
        Request request = new Request.Builder()
                .url(apiUrl)
                .post(body)
                .addHeader("Authorization", "Bearer " + apiKey)
                .addHeader("Content-Type", "application/json")
                .build();
        
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                String errorBody = response.body() != null ? response.body().string() : "";
                throw new Exception("Error en OpenAI API: " + response.code() + " - " + errorBody);
            }
            
            String responseBody = response.body().string();
            JsonNode json = objectMapper.readTree(responseBody);
            
            // Extraer el contenido de la respuesta
            String content = json.get("choices").get(0).get("message").get("content").asText();
            
            // Retornar el análisis completo como texto
            return new OpenAiAnalysis(content);
        }
    }
    
    /**
     * Análisis retornado por OpenAI.
     */
    public record OpenAiAnalysis(String analysis) {}
}

