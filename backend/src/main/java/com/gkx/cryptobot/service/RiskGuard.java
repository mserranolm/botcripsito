package com.gkx.cryptobot.service;

import com.gkx.cryptobot.clients.DynamoDbClient;
import com.gkx.cryptobot.clients.OpenAiClient;
import com.gkx.cryptobot.config.EnvironmentConfig;
import com.gkx.cryptobot.domain.MarketSnapshot;
import com.gkx.cryptobot.domain.Signal;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

/**
 * Servicio que valida reglas de riesgo y consulta OpenAI para análisis adicional.
 */
public class RiskGuard {
    
    private final DynamoDbClient dynamoDbClient;
    private final OpenAiClient openAiClient;
    
    public RiskGuard(DynamoDbClient dynamoDbClient, OpenAiClient openAiClient) {
        this.dynamoDbClient = dynamoDbClient;
        this.openAiClient = openAiClient;
    }
    
    /**
     * Valida las reglas de riesgo y analiza la señal con OpenAI si pasa las validaciones.
     * 
     * @param signal Señal calculada
     * @param snapshot Snapshot del mercado
     * @param maFast Media móvil rápida (MA7)
     * @param maSlow Media móvil lenta (MA25)
     * @return Resultado de la validación con análisis de OpenAI si aplica
     */
    public RiskValidationResult validateAndAnalyze(Signal signal, MarketSnapshot snapshot, 
                                                   double maFast, double maSlow) {
        String symbol = snapshot.symbol();
        String today = formatDay(System.currentTimeMillis());
        
        // Validación 1: Máximo de trades por día
        int tradesToday = dynamoDbClient.getTradesCountToday(symbol);
        int maxTradesPerDay = EnvironmentConfig.getMaxTradesPerDay();
        
        if (tradesToday >= maxTradesPerDay) {
            return new RiskValidationResult(false, 
                String.format("Límite de trades diarios alcanzado: %d/%d", tradesToday, maxTradesPerDay), 
                null);
        }
        
        // Validación 2: Máximo de pérdida diaria
        double dailyLoss = dynamoDbClient.getDailyLoss(symbol, today);
        double maxDailyLossPct = EnvironmentConfig.getMaxDailyLossPct();
        
        if (dailyLoss <= -maxDailyLossPct) {
            return new RiskValidationResult(false, 
                String.format("Pérdida diaria excedida: %.2f%% (límite: %.2f%%)", dailyLoss, maxDailyLossPct), 
                null);
        }
        
        // Si pasa las validaciones, construir payload para OpenAI
        try {
            Map<String, Object> payload = buildOpenAiPayload(signal, snapshot, maFast, maSlow, 
                                                            tradesToday, dailyLoss, today);
            
            // Llamar a OpenAI
            OpenAiClient.OpenAiAnalysis analysis = openAiClient.analyzeSignal(payload);
            
            return new RiskValidationResult(true, "Validación exitosa", analysis.analysis());
            
        } catch (Exception e) {
            // Si falla OpenAI, permitir la operación pero registrar el error
            return new RiskValidationResult(true, 
                "Validación exitosa pero error en OpenAI: " + e.getMessage(), null);
        }
    }
    
    /**
     * Construye el payload para enviar a OpenAI.
     */
    private Map<String, Object> buildOpenAiPayload(Signal signal, MarketSnapshot snapshot, 
                                                   double maFast, double maSlow,
                                                   int tradesToday, double dailyLoss, String date) {
        Map<String, Object> payload = new HashMap<>();
        
        // Datos básicos
        payload.put("symbol", snapshot.symbol());
        payload.put("price", snapshot.price());
        payload.put("timestamp", snapshot.timestamp());
        
        // Señal
        Map<String, Object> signalMap = new HashMap<>();
        signalMap.put("type", signal.type().name());
        signalMap.put("confidence", signal.confidence());
        signalMap.put("comment", signal.comment());
        payload.put("signal", signalMap);
        
        // Datos de mercado
        Map<String, Object> marketMap = new HashMap<>();
        marketMap.put("ma_fast", maFast);
        marketMap.put("ma_slow", maSlow);
        // Calcular volatilidad aproximada (diferencia entre high y low del snapshot)
        double volatility = ((snapshot.close() - snapshot.open()) / snapshot.open()) * 100;
        marketMap.put("volatility_pct_24h", volatility);
        marketMap.put("trend", maFast > maSlow ? "UP" : "DOWN");
        payload.put("market", marketMap);
        
        // Estadísticas del día
        Map<String, Object> dayStatsMap = new HashMap<>();
        dayStatsMap.put("date", date);
        dayStatsMap.put("tradesToday", tradesToday);
        dayStatsMap.put("realizedPnlPctToday", dailyLoss);
        // Para maxDrawdown, usar el mismo valor que dailyLoss por simplicidad
        dayStatsMap.put("maxDrawdownPctToday", Math.min(0, dailyLoss));
        payload.put("dayStats", dayStatsMap);
        
        // Configuración de riesgo
        Map<String, Object> riskConfigMap = new HashMap<>();
        riskConfigMap.put("maxDailyLossPct", EnvironmentConfig.getMaxDailyLossPct());
        riskConfigMap.put("maxTradesPerDay", EnvironmentConfig.getMaxTradesPerDay());
        riskConfigMap.put("tradeQuoteAmount", EnvironmentConfig.getTradeQuoteAmount());
        payload.put("riskConfig", riskConfigMap);
        
        return payload;
    }
    
    /**
     * Formatea un timestamp a formato YYYY-MM-DD.
     */
    private String formatDay(long timestamp) {
        LocalDate date = Instant.ofEpochMilli(timestamp)
                .atZone(ZoneId.of("UTC"))
                .toLocalDate();
        return date.format(DateTimeFormatter.ISO_LOCAL_DATE);
    }
    
    /**
     * Resultado de la validación de riesgo.
     */
    public record RiskValidationResult(
        boolean isValid,
        String message,
        String openAiAnalysis
    ) {}
}

