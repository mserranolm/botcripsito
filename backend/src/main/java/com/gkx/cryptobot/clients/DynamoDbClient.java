package com.gkx.cryptobot.clients;

import com.gkx.cryptobot.config.EnvironmentConfig;
import com.gkx.cryptobot.domain.Signal;
import com.gkx.cryptobot.domain.Trade;
import software.amazon.awssdk.services.dynamodb.model.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Cliente para interactuar con DynamoDB.
 * Maneja operaciones de lectura y escritura para trades y signals.
 */
public class DynamoDbClient {
    
    private static final String GSI_TRADES_BY_DAY = "gsi_trades_by_day";
    
    private final software.amazon.awssdk.services.dynamodb.DynamoDbClient dynamoDb;
    private final String tableTrades;
    private final String tableSignals;
    
    public DynamoDbClient() {
        this.dynamoDb = software.amazon.awssdk.services.dynamodb.DynamoDbClient.builder().build();
        this.tableTrades = EnvironmentConfig.getDynamoDbTableTrades();
        this.tableSignals = EnvironmentConfig.getDynamoDbTableSignals();
    }
    
    /**
     * Guarda un trade en DynamoDB.
     */
    public void saveTrade(Trade trade) {
        Map<String, AttributeValue> item = new HashMap<>();
        item.put("symbol", AttributeValue.builder().s(trade.symbol()).build());
        item.put("timestamp", AttributeValue.builder().n(String.valueOf(trade.timestamp())).build());
        item.put("tradeId", AttributeValue.builder().s(trade.tradeId()).build());
        item.put("side", AttributeValue.builder().s(trade.side()).build());
        item.put("price", AttributeValue.builder().n(String.valueOf(trade.price())).build());
        item.put("amountQuote", AttributeValue.builder().n(String.valueOf(trade.amountQuote())).build());
        item.put("amountBase", AttributeValue.builder().n(String.valueOf(trade.amountBase())).build());
        item.put("day", AttributeValue.builder().s(trade.day()).build());
        item.put("positionBaseAfterTrade", AttributeValue.builder().n(String.valueOf(trade.positionBaseAfterTrade())).build());
        
        if (trade.realizedPnlPct() != null) {
            item.put("realizedPnlPct", AttributeValue.builder().n(String.valueOf(trade.realizedPnlPct())).build());
        }
        
        if (trade.note() != null && !trade.note().isEmpty()) {
            item.put("note", AttributeValue.builder().s(trade.note()).build());
        }
        
        PutItemRequest request = PutItemRequest.builder()
                .tableName(tableTrades)
                .item(item)
                .build();
        
        dynamoDb.putItem(request);
    }
    
    /**
     * Guarda una señal en DynamoDB.
     */
    public void saveSignal(Signal signal, String symbol, double price, double maFast, double maSlow, 
                          double volatilityPct24h, String openAiAnalysis) {
        long timestamp = System.currentTimeMillis();
        String day = formatDay(timestamp);
        
        Map<String, AttributeValue> item = new HashMap<>();
        item.put("day", AttributeValue.builder().s(day).build());
        item.put("timestamp", AttributeValue.builder().n(String.valueOf(timestamp)).build());
        item.put("symbol", AttributeValue.builder().s(symbol).build());
        item.put("type", AttributeValue.builder().s(signal.type().name()).build());
        item.put("confidence", AttributeValue.builder().n(String.valueOf(signal.confidence())).build());
        item.put("comment", AttributeValue.builder().s(signal.comment()).build());
        item.put("price", AttributeValue.builder().n(String.valueOf(price)).build());
        item.put("maFast", AttributeValue.builder().n(String.valueOf(maFast)).build());
        item.put("maSlow", AttributeValue.builder().n(String.valueOf(maSlow)).build());
        item.put("volatilityPct24h", AttributeValue.builder().n(String.valueOf(volatilityPct24h)).build());
        
        if (openAiAnalysis != null && !openAiAnalysis.isEmpty()) {
            item.put("openAiAnalysis", AttributeValue.builder().s(openAiAnalysis).build());
        }
        
        PutItemRequest request = PutItemRequest.builder()
                .tableName(tableSignals)
                .item(item)
                .build();
        
        dynamoDb.putItem(request);
    }
    
    /**
     * Calcula la pérdida diaria para un símbolo en un día específico.
     * Retorna el porcentaje de pérdida (negativo si hay pérdida, positivo si hay ganancia).
     */
    public double getDailyLoss(String symbol, String day) {
        Map<String, AttributeValue> expressionAttributeValues = new HashMap<>();
        expressionAttributeValues.put(":day", AttributeValue.builder().s(day).build());
        expressionAttributeValues.put(":symbol", AttributeValue.builder().s(symbol).build());
        
        QueryRequest request = QueryRequest.builder()
                .tableName(tableTrades)
                .indexName(GSI_TRADES_BY_DAY)
                .keyConditionExpression("day = :day")
                .filterExpression("symbol = :symbol")
                .expressionAttributeValues(expressionAttributeValues)
                .build();
        
        QueryResponse response = dynamoDb.query(request);
        
        double totalPnl = 0.0;
        for (Map<String, AttributeValue> item : response.items()) {
            if (item.containsKey("realizedPnlPct")) {
                double pnl = Double.parseDouble(item.get("realizedPnlPct").n());
                totalPnl += pnl;
            }
        }
        
        return totalPnl;
    }
    
    /**
     * Obtiene los últimos trades para un símbolo.
     */
    public List<Trade> getLastTrades(String symbol, int limit) {
        Map<String, AttributeValue> expressionAttributeValues = new HashMap<>();
        expressionAttributeValues.put(":symbol", AttributeValue.builder().s(symbol).build());
        
        QueryRequest request = QueryRequest.builder()
                .tableName(tableTrades)
                .keyConditionExpression("symbol = :symbol")
                .expressionAttributeValues(expressionAttributeValues)
                .scanIndexForward(false) // Orden descendente
                .limit(limit)
                .build();
        
        QueryResponse response = dynamoDb.query(request);
        
        List<Trade> trades = new ArrayList<>();
        for (Map<String, AttributeValue> item : response.items()) {
            trades.add(mapToTrade(item));
        }
        
        return trades;
    }
    
    /**
     * Obtiene el último trade para un símbolo (para calcular posición base).
     */
    public Trade getLastTradeForSymbol(String symbol) {
        List<Trade> trades = getLastTrades(symbol, 1);
        return trades.isEmpty() ? null : trades.get(0);
    }
    
    /**
     * Obtiene las señales de un día específico.
     */
    public List<Map<String, AttributeValue>> getSignalsByDate(String day) {
        Map<String, AttributeValue> expressionAttributeValues = new HashMap<>();
        expressionAttributeValues.put(":day", AttributeValue.builder().s(day).build());
        
        QueryRequest request = QueryRequest.builder()
                .tableName(tableSignals)
                .keyConditionExpression("day = :day")
                .expressionAttributeValues(expressionAttributeValues)
                .build();
        
        QueryResponse response = dynamoDb.query(request);
        return response.items();
    }
    
    /**
     * Cuenta los trades del día para un símbolo.
     */
    public int getTradesCountToday(String symbol) {
        String today = formatDay(System.currentTimeMillis());
        Map<String, AttributeValue> expressionAttributeValues = new HashMap<>();
        expressionAttributeValues.put(":day", AttributeValue.builder().s(today).build());
        expressionAttributeValues.put(":symbol", AttributeValue.builder().s(symbol).build());
        
        QueryRequest request = QueryRequest.builder()
                .tableName(tableTrades)
                .indexName(GSI_TRADES_BY_DAY)
                .keyConditionExpression("day = :day")
                .filterExpression("symbol = :symbol")
                .expressionAttributeValues(expressionAttributeValues)
                .build();
        
        QueryResponse response = dynamoDb.query(request);
        return response.count();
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
     * Convierte un item de DynamoDB a un Trade.
     */
    private Trade mapToTrade(Map<String, AttributeValue> item) {
        String tradeId = item.get("tradeId").s();
        String symbol = item.get("symbol").s();
        String side = item.get("side").s();
        double amountQuote = Double.parseDouble(item.get("amountQuote").n());
        double amountBase = Double.parseDouble(item.get("amountBase").n());
        double price = Double.parseDouble(item.get("price").n());
        long timestamp = Long.parseLong(item.get("timestamp").n());
        String day = item.get("day").s();
        double positionBaseAfterTrade = Double.parseDouble(item.get("positionBaseAfterTrade").n());
        
        Double realizedPnlPct = null;
        if (item.containsKey("realizedPnlPct")) {
            realizedPnlPct = Double.parseDouble(item.get("realizedPnlPct").n());
        }
        
        String note = null;
        if (item.containsKey("note")) {
            note = item.get("note").s();
        }
        
        return new Trade(tradeId, symbol, side, amountQuote, amountBase, price, 
                        timestamp, day, positionBaseAfterTrade, realizedPnlPct, note);
    }
    
    /**
     * Cierra el cliente DynamoDB.
     */
    public void close() {
        dynamoDb.close();
    }
}

