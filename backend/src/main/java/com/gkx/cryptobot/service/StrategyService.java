package com.gkx.cryptobot.service;

import com.gkx.cryptobot.clients.BinanceClient;
import com.gkx.cryptobot.domain.MarketSnapshot;
import com.gkx.cryptobot.domain.Signal;
import com.gkx.cryptobot.domain.SignalType;

import java.util.List;

/**
 * Servicio que calcula señales de trading basadas en indicadores técnicos.
 * Utiliza medias móviles simples (MA7 y MA25) para generar señales.
 */
public class StrategyService {
    
    private final BinanceClient binanceClient;
    
    public StrategyService(BinanceClient binanceClient) {
        this.binanceClient = binanceClient;
    }
    
    /**
     * Calcula una señal de trading basada en el snapshot del mercado.
     * 
     * @param snapshot Snapshot del mercado actual
     * @return Señal calculada (BUY, SELL o NO_OP)
     */
    public Signal calculateSignal(MarketSnapshot snapshot) {
        try {
            // Obtener candlesticks para calcular medias móviles
            // Usamos intervalo de 1 minuto y necesitamos al menos 25 velas para MA25
            List<double[]> candlesticks = binanceClient.getCandlesticks(snapshot.symbol(), "1m", 25);
            
            if (candlesticks.size() < 25) {
                return new Signal(SignalType.NO_OP, 0.0, 
                    "No hay suficientes datos históricos para calcular indicadores");
            }
            
            // Calcular MA7 (media móvil rápida) - últimos 7 períodos
            double ma7 = calculateMovingAverage(candlesticks, 7);
            
            // Calcular MA25 (media móvil lenta) - últimos 25 períodos
            double ma25 = calculateMovingAverage(candlesticks, 25);
            
            // Aplicar regla de trading
            SignalType signalType;
            double confidence;
            String comment;
            
            if (ma7 > ma25) {
                signalType = SignalType.BUY;
                // Calcular confianza basada en la diferencia entre las medias
                double diff = ((ma7 - ma25) / ma25) * 100;
                confidence = Math.min(0.9, 0.5 + (diff / 10.0)); // Máximo 0.9
                comment = String.format("MA7 (%.2f) crossed above MA25 (%.2f)", ma7, ma25);
            } else if (ma7 < ma25) {
                signalType = SignalType.SELL;
                // Calcular confianza basada en la diferencia entre las medias
                double diff = ((ma25 - ma7) / ma25) * 100;
                confidence = Math.min(0.9, 0.5 + (diff / 10.0)); // Máximo 0.9
                comment = String.format("MA7 (%.2f) crossed below MA25 (%.2f)", ma7, ma25);
            } else {
                signalType = SignalType.NO_OP;
                confidence = 0.0;
                comment = String.format("MA7 (%.2f) equals MA25 (%.2f) - no signal", ma7, ma25);
            }
            
            return new Signal(signalType, confidence, comment);
            
        } catch (Exception e) {
            return new Signal(SignalType.NO_OP, 0.0, 
                "Error calculando señal: " + e.getMessage());
        }
    }
    
    /**
     * Calcula la media móvil simple para los últimos N períodos.
     * 
     * @param candlesticks Lista de candlesticks (cada uno es [openTime, open, high, low, close, volume])
     * @param periods Número de períodos para la media móvil
     * @return Media móvil calculada
     */
    private double calculateMovingAverage(List<double[]> candlesticks, int periods) {
        if (candlesticks.size() < periods) {
            throw new IllegalArgumentException("No hay suficientes candlesticks para calcular MA" + periods);
        }
        
        // Tomar los últimos N períodos
        double sum = 0.0;
        int startIndex = candlesticks.size() - periods;
        
        for (int i = startIndex; i < candlesticks.size(); i++) {
            // Usar el precio de cierre (índice 4)
            sum += candlesticks.get(i)[4];
        }
        
        return sum / periods;
    }
}

