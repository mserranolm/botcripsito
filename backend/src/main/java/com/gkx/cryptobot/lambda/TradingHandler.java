package com.gkx.cryptobot.lambda;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.gkx.cryptobot.clients.BinanceClient;
import com.gkx.cryptobot.clients.DynamoDbClient;
import com.gkx.cryptobot.clients.OpenAiClient;
import com.gkx.cryptobot.config.EnvironmentConfig;
import com.gkx.cryptobot.domain.MarketSnapshot;
import com.gkx.cryptobot.domain.Signal;
import com.gkx.cryptobot.domain.SignalType;
import com.gkx.cryptobot.service.ExecutionService;
import com.gkx.cryptobot.service.RiskGuard;
import com.gkx.cryptobot.service.StrategyService;

import java.util.List;
import java.util.Map;

/**
 * Handler principal de AWS Lambda para el bot de trading.
 * Se ejecuta cada minuto vía EventBridge y procesa señales de trading.
 */
public class TradingHandler implements RequestHandler<Map<String, String>, String> {
    
    private final BinanceClient binanceClient;
    private final DynamoDbClient dynamoDbClient;
    private final OpenAiClient openAiClient;
    private final StrategyService strategyService;
    private final RiskGuard riskGuard;
    private final ExecutionService executionService;
    
    public TradingHandler() {
        this.binanceClient = new BinanceClient();
        this.dynamoDbClient = new DynamoDbClient();
        this.openAiClient = new OpenAiClient();
        this.strategyService = new StrategyService(binanceClient);
        this.riskGuard = new RiskGuard(dynamoDbClient, openAiClient);
        this.executionService = new ExecutionService(binanceClient, dynamoDbClient);
    }
    
    @Override
    public String handleRequest(Map<String, String> input, Context context) {
        context.getLogger().log("Iniciando ejecución del trading bot");
        
        try {
            // 1. Leer símbolo de variable de entorno
            String symbol = EnvironmentConfig.getSymbol();
            context.getLogger().log("Símbolo configurado: " + symbol);
            
            // 2. Obtener snapshot del mercado
            context.getLogger().log("Obteniendo datos del mercado para " + symbol);
            double currentPrice = binanceClient.getCurrentPrice(symbol);
            
            // Obtener candlesticks para el snapshot
            List<double[]> candlesticks = binanceClient.getCandlesticks(symbol, "1m", 1);
            double[] latestCandle = candlesticks.isEmpty() ? null : candlesticks.get(0);
            
            double open = latestCandle != null ? latestCandle[1] : currentPrice;
            double close = latestCandle != null ? latestCandle[4] : currentPrice;
            double volume = latestCandle != null ? latestCandle[5] : 0.0;
            long timestamp = System.currentTimeMillis();
            
            MarketSnapshot snapshot = new MarketSnapshot(
                symbol,
                currentPrice,
                open,
                close,
                volume,
                timestamp
            );
            
            context.getLogger().log(String.format("Snapshot: precio=%.2f, open=%.2f, close=%.2f", 
                currentPrice, open, close));
            
            // 3. Calcular señal usando StrategyService
            context.getLogger().log("Calculando señal de trading");
            Signal signal = strategyService.calculateSignal(snapshot);
            context.getLogger().log("Señal calculada: " + signal.type() + " (confianza: " + signal.confidence() + ")");
            
            // 4. Validar riesgo y analizar con OpenAI
            context.getLogger().log("Validando reglas de riesgo");
            
            // Necesitamos las medias móviles para el payload de OpenAI
            // Las calculamos nuevamente aquí (podríamos optimizar esto)
            double maFast = 0.0, maSlow = 0.0;
            try {
                List<double[]> allCandlesticks = binanceClient.getCandlesticks(symbol, "1m", 25);
                if (allCandlesticks.size() >= 25) {
                    maFast = calculateMA(allCandlesticks, 7);
                    maSlow = calculateMA(allCandlesticks, 25);
                }
            } catch (Exception e) {
                context.getLogger().log("Error calculando MAs para RiskGuard: " + e.getMessage());
            }
            
            RiskGuard.RiskValidationResult riskResult = riskGuard.validateAndAnalyze(
                signal, snapshot, maFast, maSlow);
            
            if (!riskResult.isValid()) {
                context.getLogger().log("Validación de riesgo fallida: " + riskResult.message());
                // Guardar señal de todas formas
                saveSignal(signal, snapshot, maFast, maSlow, riskResult.openAiAnalysis());
                return "Validación de riesgo fallida: " + riskResult.message();
            }
            
            context.getLogger().log("Validación de riesgo exitosa");
            if (riskResult.openAiAnalysis() != null) {
                context.getLogger().log("Análisis OpenAI: " + riskResult.openAiAnalysis());
            }
            
            // 5. Si la señal es válida y no es NO_OP, ejecutar trade
            if (signal.type() != SignalType.NO_OP && riskResult.isValid()) {
                context.getLogger().log("Ejecutando trade: " + signal.type());
                
                try {
                    if (signal.type() == SignalType.BUY) {
                        double quoteAmount = EnvironmentConfig.getTradeQuoteAmount();
                        executionService.executeBuy(symbol, quoteAmount);
                        context.getLogger().log("Orden BUY ejecutada exitosamente");
                    } else if (signal.type() == SignalType.SELL) {
                        executionService.executeSell(symbol);
                        context.getLogger().log("Orden SELL ejecutada exitosamente");
                    }
                } catch (Exception e) {
                    context.getLogger().log("Error ejecutando trade: " + e.getMessage());
                    e.printStackTrace();
                    // Continuar para guardar la señal de todas formas
                }
            } else {
                context.getLogger().log("No se ejecuta trade (señal: " + signal.type() + ")");
            }
            
            // 6. Guardar señal en DynamoDB (siempre)
            saveSignal(signal, snapshot, maFast, maSlow, riskResult.openAiAnalysis());
            
            context.getLogger().log("Ejecución completada exitosamente");
            return "Ejecución completada: señal=" + signal.type() + ", validación=" + riskResult.isValid();
            
        } catch (Exception e) {
            context.getLogger().log("Error en handler: " + e.getMessage());
            e.printStackTrace();
            return "Error: " + e.getMessage();
        }
    }
    
    /**
     * Guarda una señal en DynamoDB.
     */
    private void saveSignal(Signal signal, MarketSnapshot snapshot, double maFast, double maSlow, 
                           String openAiAnalysis) {
        try {
            // Calcular volatilidad aproximada
            double volatility = ((snapshot.close() - snapshot.open()) / snapshot.open()) * 100;
            
            dynamoDbClient.saveSignal(
                signal,
                snapshot.symbol(),
                snapshot.price(),
                maFast,
                maSlow,
                volatility,
                openAiAnalysis
            );
        } catch (Exception e) {
            // Log error pero no fallar el handler
            System.err.println("Error guardando señal: " + e.getMessage());
        }
    }
    
    /**
     * Calcula la media móvil simple.
     */
    private double calculateMA(List<double[]> candlesticks, int periods) {
        if (candlesticks.size() < periods) {
            return 0.0;
        }
        
        double sum = 0.0;
        int startIndex = candlesticks.size() - periods;
        for (int i = startIndex; i < candlesticks.size(); i++) {
            sum += candlesticks.get(i)[4]; // Precio de cierre
        }
        return sum / periods;
    }
}

