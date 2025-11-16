package com.gkx.cryptobot.domain;

/**
 * Snapshot del mercado en un momento dado.
 * 
 * @param symbol Símbolo del par (ej: BTCUSDT)
 * @param price Precio actual
 * @param open Precio de apertura del período
 * @param close Precio de cierre del período
 * @param volume Volumen transado
 * @param timestamp Timestamp en epoch milliseconds
 */
public record MarketSnapshot(
    String symbol,
    double price,
    double open,
    double close,
    double volume,
    long timestamp
) {}

