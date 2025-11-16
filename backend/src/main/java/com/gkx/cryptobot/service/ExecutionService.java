package com.gkx.cryptobot.service;

import com.gkx.cryptobot.clients.BinanceClient;
import com.gkx.cryptobot.clients.DynamoDbClient;
import com.gkx.cryptobot.config.EnvironmentConfig;
import com.gkx.cryptobot.domain.SignalType;
import com.gkx.cryptobot.domain.Trade;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * Servicio que ejecuta las órdenes de trading en el exchange.
 */
public class ExecutionService {
    
    private final BinanceClient binanceClient;
    private final DynamoDbClient dynamoDbClient;
    
    public ExecutionService(BinanceClient binanceClient, DynamoDbClient dynamoDbClient) {
        this.binanceClient = binanceClient;
        this.dynamoDbClient = dynamoDbClient;
    }
    
    /**
     * Ejecuta una orden de compra (BUY).
     * 
     * @param symbol Símbolo del par
     * @param quoteAmount Monto en USDT a gastar
     * @return Trade ejecutado
     */
    public Trade executeBuy(String symbol, double quoteAmount) throws Exception {
        // Ejecutar orden en Binance
        BinanceClient.OrderResult orderResult = binanceClient.placeMarketBuyOrder(symbol, quoteAmount);
        
        // Obtener posición base anterior
        Trade lastTrade = dynamoDbClient.getLastTradeForSymbol(symbol);
        double previousPositionBase = (lastTrade != null) ? lastTrade.positionBaseAfterTrade() : 0.0;
        
        // Calcular nueva posición base
        double newPositionBase = previousPositionBase + orderResult.executedQty();
        
        // Crear trade
        long timestamp = System.currentTimeMillis();
        String tradeId = UUID.randomUUID().toString();
        String day = formatDay(timestamp);
        
        Trade trade = new Trade(
            tradeId,
            symbol,
            "BUY",
            orderResult.cummulativeQuoteQty(),
            orderResult.executedQty(),
            orderResult.price(),
            timestamp,
            day,
            newPositionBase,
            null, // No hay P&L realizado en compras
            null
        );
        
        // Guardar en DynamoDB
        dynamoDbClient.saveTrade(trade);
        
        return trade;
    }
    
    /**
     * Ejecuta una orden de venta (SELL).
     * 
     * @param symbol Símbolo del par
     * @return Trade ejecutado
     */
    public Trade executeSell(String symbol) throws Exception {
        // Obtener último trade para conocer la posición base actual
        Trade lastTrade = dynamoDbClient.getLastTradeForSymbol(symbol);
        
        if (lastTrade == null || lastTrade.positionBaseAfterTrade() <= 0) {
            throw new Exception("No hay posición base disponible para vender");
        }
        
        double currentPositionBase = lastTrade.positionBaseAfterTrade();
        
        // Aplicar límite máximo de venta si está configurado
        Double maxSellBaseAmount = EnvironmentConfig.getMaxSellBaseAmount();
        double sellBaseAmount = currentPositionBase;
        
        if (maxSellBaseAmount != null && maxSellBaseAmount > 0) {
            sellBaseAmount = Math.min(currentPositionBase, maxSellBaseAmount);
        }
        
        // Ejecutar orden en Binance
        BinanceClient.OrderResult orderResult = binanceClient.placeMarketSellOrder(symbol, sellBaseAmount);
        
        // Calcular nueva posición base
        double newPositionBase = currentPositionBase - orderResult.executedQty();
        
        // Calcular P&L realizado
        // Necesitamos el precio promedio de compra
        double avgBuyPrice = calculateAverageBuyPrice(symbol);
        double realizedPnlPct = 0.0;
        
        if (avgBuyPrice > 0) {
            // P&L = ((precio_venta - precio_compra) / precio_compra) * 100
            realizedPnlPct = ((orderResult.price() - avgBuyPrice) / avgBuyPrice) * 100;
        }
        
        // Crear trade
        long timestamp = System.currentTimeMillis();
        String tradeId = UUID.randomUUID().toString();
        String day = formatDay(timestamp);
        
        Trade trade = new Trade(
            tradeId,
            symbol,
            "SELL",
            orderResult.cummulativeQuoteQty(),
            orderResult.executedQty(),
            orderResult.price(),
            timestamp,
            day,
            newPositionBase,
            realizedPnlPct,
            null
        );
        
        // Guardar en DynamoDB
        dynamoDbClient.saveTrade(trade);
        
        return trade;
    }
    
    /**
     * Calcula el precio promedio de compra para un símbolo.
     * Suma todas las compras y divide por la cantidad total comprada.
     */
    private double calculateAverageBuyPrice(String symbol) {
        // Obtener todos los trades BUY del día actual
        // Por simplicidad, calculamos desde el último trade BUY
        // En producción, podrías querer calcular desde el inicio del día o posición
        
        Trade lastTrade = dynamoDbClient.getLastTradeForSymbol(symbol);
        if (lastTrade == null || !"BUY".equals(lastTrade.side())) {
            // Buscar el último BUY en el historial
            var trades = dynamoDbClient.getLastTrades(symbol, 100);
            for (Trade t : trades) {
                if ("BUY".equals(t.side())) {
                    return t.price(); // Usar el precio del último BUY como aproximación
                }
            }
            return 0.0;
        }
        
        // Si el último trade es un BUY, usar su precio
        // En una implementación más sofisticada, calcularías el promedio ponderado
        return lastTrade.price();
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
}

