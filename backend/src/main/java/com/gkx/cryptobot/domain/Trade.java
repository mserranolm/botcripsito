package com.gkx.cryptobot.domain;

/**
 * Trade ejecutado en el exchange.
 * 
 * @param tradeId Identificador único del trade (UUID)
 * @param symbol Símbolo del par (ej: BTCUSDT)
 * @param side Lado de la operación (BUY o SELL)
 * @param amountQuote Monto en USDT (quote currency)
 * @param amountBase Monto en el activo base (BTC, ETH, etc.)
 * @param price Precio de ejecución
 * @param timestamp Timestamp en epoch milliseconds
 * @param day Fecha en formato YYYY-MM-DD
 * @param positionBaseAfterTrade Posición neta en base asset después de este trade
 * @param realizedPnlPct P&L realizado en porcentaje (0 para BUY, calculado para SELL)
 * @param note Nota adicional opcional
 */
public record Trade(
    String tradeId,
    String symbol,
    String side,
    double amountQuote,
    double amountBase,
    double price,
    long timestamp,
    String day,
    double positionBaseAfterTrade,
    Double realizedPnlPct,
    String note
) {}

