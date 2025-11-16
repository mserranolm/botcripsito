package com.gkx.cryptobot.domain;

/**
 * Señal de trading generada por la estrategia.
 * 
 * @param type Tipo de señal (BUY, SELL, NO_OP)
 * @param confidence Nivel de confianza (0.0 a 1.0)
 * @param comment Comentario descriptivo de la señal
 */
public record Signal(
    SignalType type,
    double confidence,
    String comment
) {}

