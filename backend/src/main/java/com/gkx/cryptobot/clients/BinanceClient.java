package com.gkx.cryptobot.clients;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gkx.cryptobot.config.EnvironmentConfig;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Cliente para interactuar con la API de Binance.
 * Maneja autenticación HMAC-SHA256 y operaciones de trading.
 */
public class BinanceClient {
    
    private static final String BINANCE_BASE_URL = "https://api.binance.com";
    private static final String API_V3 = "/api/v3";
    
    private final OkHttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String apiSecret;
    
    public BinanceClient() {
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build();
        this.objectMapper = new ObjectMapper();
        this.apiKey = EnvironmentConfig.getBinanceApiKey();
        this.apiSecret = EnvironmentConfig.getBinanceApiSecret();
    }
    
    /**
     * Obtiene el precio actual de un símbolo.
     */
    public double getCurrentPrice(String symbol) throws Exception {
        String url = BINANCE_BASE_URL + API_V3 + "/ticker/price?symbol=" + symbol;
        
        Request request = new Request.Builder()
                .url(url)
                .get()
                .build();
        
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new Exception("Error obteniendo precio: " + response.code() + " - " + response.message());
            }
            
            String body = response.body().string();
            JsonNode json = objectMapper.readTree(body);
            return json.get("price").asDouble();
        }
    }
    
    /**
     * Obtiene candlesticks (velas) para un símbolo.
     * 
     * @param symbol Símbolo del par
     * @param interval Intervalo (ej: "1m", "5m", "1h")
     * @param limit Número de velas a obtener
     * @return Lista de arrays donde cada array contiene [openTime, open, high, low, close, volume, ...]
     */
    public List<double[]> getCandlesticks(String symbol, String interval, int limit) throws Exception {
        String url = BINANCE_BASE_URL + API_V3 + "/klines?symbol=" + symbol 
                + "&interval=" + interval + "&limit=" + limit;
        
        Request request = new Request.Builder()
                .url(url)
                .get()
                .build();
        
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new Exception("Error obteniendo candlesticks: " + response.code() + " - " + response.message());
            }
            
            String body = response.body().string();
            JsonNode jsonArray = objectMapper.readTree(body);
            
            List<double[]> candlesticks = new ArrayList<>();
            for (JsonNode candle : jsonArray) {
                double[] candleData = new double[6];
                candleData[0] = candle.get(0).asDouble(); // openTime
                candleData[1] = Double.parseDouble(candle.get(1).asText()); // open
                candleData[2] = Double.parseDouble(candle.get(2).asText()); // high
                candleData[3] = Double.parseDouble(candle.get(3).asText()); // low
                candleData[4] = Double.parseDouble(candle.get(4).asText()); // close
                candleData[5] = Double.parseDouble(candle.get(5).asText()); // volume
                candlesticks.add(candleData);
            }
            
            return candlesticks;
        }
    }
    
    /**
     * Coloca una orden de compra MARKET.
     * 
     * @param symbol Símbolo del par
     * @param quoteAmount Monto en USDT a gastar
     * @return Información de la orden ejecutada
     */
    public OrderResult placeMarketBuyOrder(String symbol, double quoteAmount) throws Exception {
        long timestamp = System.currentTimeMillis();
        String queryString = String.format("symbol=%s&side=BUY&type=MARKET&quoteOrderQty=%.8f&timestamp=%d",
                symbol, quoteAmount, timestamp);
        
        String signature = generateSignature(queryString);
        String url = BINANCE_BASE_URL + API_V3 + "/order?" + queryString + "&signature=" + signature;
        
        Request request = new Request.Builder()
                .url(url)
                .post(RequestBody.create("", okhttp3.MediaType.get("application/json")))
                .addHeader("X-MBX-APIKEY", apiKey)
                .build();
        
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                String errorBody = response.body() != null ? response.body().string() : "";
                throw new Exception("Error en orden BUY: " + response.code() + " - " + errorBody);
            }
            
            String body = response.body().string();
            JsonNode json = objectMapper.readTree(body);
            
            return new OrderResult(
                    json.get("orderId").asLong(),
                    Double.parseDouble(json.get("executedQty").asText()),
                    Double.parseDouble(json.get("cummulativeQuoteQty").asText()),
                    Double.parseDouble(json.get("fills").get(0).get("price").asText())
            );
        }
    }
    
    /**
     * Coloca una orden de venta MARKET.
     * 
     * @param symbol Símbolo del par
     * @param baseAmount Monto en base asset a vender
     * @return Información de la orden ejecutada
     */
    public OrderResult placeMarketSellOrder(String symbol, double baseAmount) throws Exception {
        long timestamp = System.currentTimeMillis();
        String queryString = String.format("symbol=%s&side=SELL&type=MARKET&quantity=%.8f&timestamp=%d",
                symbol, baseAmount, timestamp);
        
        String signature = generateSignature(queryString);
        String url = BINANCE_BASE_URL + API_V3 + "/order?" + queryString + "&signature=" + signature;
        
        Request request = new Request.Builder()
                .url(url)
                .post(RequestBody.create("", okhttp3.MediaType.get("application/json")))
                .addHeader("X-MBX-APIKEY", apiKey)
                .build();
        
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                String errorBody = response.body() != null ? response.body().string() : "";
                throw new Exception("Error en orden SELL: " + response.code() + " - " + errorBody);
            }
            
            String body = response.body().string();
            JsonNode json = objectMapper.readTree(body);
            
            return new OrderResult(
                    json.get("orderId").asLong(),
                    Double.parseDouble(json.get("executedQty").asText()),
                    Double.parseDouble(json.get("cummulativeQuoteQty").asText()),
                    Double.parseDouble(json.get("fills").get(0).get("price").asText())
            );
        }
    }
    
    /**
     * Genera la firma HMAC-SHA256 para autenticación.
     */
    private String generateSignature(String queryString) throws NoSuchAlgorithmException, InvalidKeyException {
        Mac mac = Mac.getInstance("HmacSHA256");
        SecretKeySpec secretKeySpec = new SecretKeySpec(apiSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        mac.init(secretKeySpec);
        byte[] hash = mac.doFinal(queryString.getBytes(StandardCharsets.UTF_8));
        
        StringBuilder hexString = new StringBuilder();
        for (byte b : hash) {
            String hex = Integer.toHexString(0xff & b);
            if (hex.length() == 1) {
                hexString.append('0');
            }
            hexString.append(hex);
        }
        return hexString.toString();
    }
    
    /**
     * Resultado de una orden ejecutada.
     */
    public record OrderResult(
        long orderId,
        double executedQty,
        double cummulativeQuoteQty,
        double price
    ) {}
}

