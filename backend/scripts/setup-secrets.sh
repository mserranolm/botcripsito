#!/bin/bash

# Script para configurar secretos en AWS Systems Manager Parameter Store
# Uso: ./scripts/setup-secrets.sh

set -e

echo "Configurando secretos en AWS Parameter Store..."
echo ""

# Leer valores
read -sp "Binance API Key: " BINANCE_KEY
echo ""
read -sp "Binance API Secret: " BINANCE_SECRET
echo ""
read -sp "OpenAI API Key: " OPENAI_KEY
echo ""

# Crear parámetros
echo "Creando parámetros en Parameter Store..."

aws ssm put-parameter \
  --name "/gkx-crypto-bot/binance-api-key" \
  --value "$BINANCE_KEY" \
  --type "SecureString" \
  --overwrite \
  --description "Binance API Key para GKX Crypto Bot"

aws ssm put-parameter \
  --name "/gkx-crypto-bot/binance-api-secret" \
  --value "$BINANCE_SECRET" \
  --type "SecureString" \
  --overwrite \
  --description "Binance API Secret para GKX Crypto Bot"

aws ssm put-parameter \
  --name "/gkx-crypto-bot/openai-api-key" \
  --value "$OPENAI_KEY" \
  --type "SecureString" \
  --overwrite \
  --description "OpenAI API Key para GKX Crypto Bot"

echo ""
echo "✅ Secretos configurados exitosamente en Parameter Store"
echo ""
echo "Para usar estos secretos en el template, actualiza template.yaml con:"
echo "  BINANCE_API_KEY: !Sub '{{resolve:ssm:/gkx-crypto-bot/binance-api-key}}'"
echo "  BINANCE_API_SECRET: !Sub '{{resolve:ssm:/gkx-crypto-bot/binance-api-secret}}'"
echo "  OPENAI_API_KEY: !Sub '{{resolve:ssm:/gkx-crypto-bot/openai-api-key}}'"

