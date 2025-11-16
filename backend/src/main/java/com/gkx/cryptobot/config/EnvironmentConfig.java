package com.gkx.cryptobot.config;

/**
 * Utilidad para leer variables de entorno con valores por defecto.
 */
public class EnvironmentConfig {
    
    private EnvironmentConfig() {
        // Utility class
    }
    
    /**
     * Lee una variable de entorno o retorna el valor por defecto.
     */
    private static String getEnv(String key, String defaultValue) {
        String value = System.getenv(key);
        return value != null && !value.isEmpty() ? value : defaultValue;
    }
    
    /**
     * Lee una variable de entorno como double o retorna el valor por defecto.
     */
    private static double getEnvDouble(String key, double defaultValue) {
        String value = System.getenv(key);
        if (value != null && !value.isEmpty()) {
            try {
                return Double.parseDouble(value);
            } catch (NumberFormatException e) {
                return defaultValue;
            }
        }
        return defaultValue;
    }
    
    /**
     * Lee una variable de entorno como int o retorna el valor por defecto.
     */
    private static int getEnvInt(String key, int defaultValue) {
        String value = System.getenv(key);
        if (value != null && !value.isEmpty()) {
            try {
                return Integer.parseInt(value);
            } catch (NumberFormatException e) {
                return defaultValue;
            }
        }
        return defaultValue;
    }
    
    // Binance
    public static String getBinanceApiKey() {
        return getEnv("BINANCE_API_KEY", "");
    }
    
    public static String getBinanceApiSecret() {
        return getEnv("BINANCE_API_SECRET", "");
    }
    
    // Trading
    public static String getSymbol() {
        return getEnv("SYMBOL", "BTCUSDT");
    }
    
    public static double getTradeQuoteAmount() {
        return getEnvDouble("TRADE_QUOTE_AMOUNT", 5.0);
    }
    
    // OpenAI
    public static String getOpenAiApiKey() {
        return getEnv("OPENAI_API_KEY", "");
    }
    
    public static String getOpenAiModel() {
        return getEnv("OPENAI_MODEL", "gpt-4.1-mini");
    }
    
    public static String getOpenAiApiUrl() {
        return getEnv("OPENAI_API_URL", "https://api.openai.com/v1/responses");
    }
    
    // DynamoDB
    public static String getDynamoDbTableTrades() {
        return getEnv("DYNAMODB_TABLE_TRADES", "gkx_crypto_trades");
    }
    
    public static String getDynamoDbTableSignals() {
        return getEnv("DYNAMODB_TABLE_SIGNALS", "gkx_crypto_signals");
    }
    
    // Risk Management
    public static double getMaxDailyLossPct() {
        return getEnvDouble("MAX_DAILY_LOSS_PCT", 2.0);
    }
    
    public static int getMaxTradesPerDay() {
        return getEnvInt("MAX_TRADES_PER_DAY", 3);
    }
    
    public static Double getMaxSellBaseAmount() {
        String value = System.getenv("MAX_SELL_BASE_AMOUNT");
        if (value != null && !value.isEmpty()) {
            try {
                return Double.parseDouble(value);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }
}

