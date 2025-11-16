# GKX Crypto Bot - Backend

Backend para trading automatizado de criptomonedas ejecutándose en AWS Lambda con Java 21.

## Arquitectura

- **Runtime**: Java 21
- **Arquitectura**: ARM64 (Graviton2)
- **Optimización**: SnapStart habilitado
- **Trigger**: EventBridge (cada 1 minuto)
- **Storage**: DynamoDB (2 tablas)

## Requisitos Previos

1. AWS CLI configurado
2. SAM CLI instalado (`brew install aws-sam-cli` o ver [instrucciones oficiales](https://docs.aws.amazon.com/serverless-application-model/latest/developerguide/install-sam-cli.html))
3. Maven instalado
4. Java 21 instalado
5. Credenciales de AWS configuradas

## Configuración

### Variables de Entorno Requeridas

Las siguientes variables deben configurarse como parámetros de CloudFormation o en AWS Systems Manager Parameter Store:

- `BINANCE_API_KEY`: API Key de Binance
- `BINANCE_API_SECRET`: API Secret de Binance
- `OPENAI_API_KEY`: API Key de OpenAI

### Opcionales (con valores por defecto)

- `SYMBOL`: Símbolo del par (default: BTCUSDT)
- `TRADE_QUOTE_AMOUNT`: Monto en USDT por operación (default: 5.0)
- `MAX_DAILY_LOSS_PCT`: Pérdida máxima diaria % (default: 2.0)
- `MAX_TRADES_PER_DAY`: Máximo de trades por día (default: 3)
- `OPENAI_MODEL`: Modelo de OpenAI (default: gpt-4.1-mini)
- `OPENAI_API_URL`: URL de OpenAI API (default: https://api.openai.com/v1/chat/completions)

## Compilación

```bash
# Compilar el proyecto
mvn clean package

# El JAR se generará en: target/cryptobot-1.0.0.jar
```

## Despliegue con SAM

### 1. Construir la aplicación

```bash
sam build
```

### 2. Desplegar (primera vez)

```bash
sam deploy --guided
```

Esto te pedirá:
- Stack name: `gkx-crypto-bot`
- AWS Region: `us-east-1` (o la que prefieras)
- Confirm changeset: `Y`
- Allow SAM CLI IAM role creation: `Y`
- Disable rollback: `N`
- Save arguments to configuration file: `Y`

### 3. Desplegar (siguientes veces)

```bash
sam deploy
```

### 4. Configurar parámetros sensibles

Para las API keys, puedes usar AWS Systems Manager Parameter Store o Secrets Manager:

**Opción 1: Parameter Store (recomendado para desarrollo)**

```bash
# Crear parámetros
aws ssm put-parameter --name "/gkx-crypto-bot/binance-api-key" --value "TU_API_KEY" --type "SecureString"
aws ssm put-parameter --name "/gkx-crypto-bot/binance-api-secret" --value "TU_API_SECRET" --type "SecureString"
aws ssm put-parameter --name "/gkx-crypto-bot/openai-api-key" --value "TU_OPENAI_KEY" --type "SecureString"
```

Luego modifica `template.yaml` para leer desde Parameter Store:

```yaml
Environment:
  Variables:
    BINANCE_API_KEY: !Sub '{{resolve:ssm:/gkx-crypto-bot/binance-api-key}}'
    BINANCE_API_SECRET: !Sub '{{resolve:ssm:/gkx-crypto-bot/binance-api-secret}}'
    OPENAI_API_KEY: !Sub '{{resolve:ssm:/gkx-crypto-bot/openai-api-key}}'
```

**Opción 2: Secrets Manager (recomendado para producción)**

```bash
# Crear secret
aws secretsmanager create-secret \
  --name gkx-crypto-bot/secrets \
  --secret-string '{"BINANCE_API_KEY":"tu_key","BINANCE_API_SECRET":"tu_secret","OPENAI_API_KEY":"tu_openai_key"}'
```

## Estructura de Tablas DynamoDB

### gkx_crypto_trades

- **Partition Key**: `symbol` (String)
- **Sort Key**: `timestamp` (Number)
- **GSI**: `gsi_trades_by_day`
  - Partition Key: `day` (String, formato YYYY-MM-DD)
  - Sort Key: `timestamp` (Number)

### gkx_crypto_signals

- **Partition Key**: `day` (String, formato YYYY-MM-DD)
- **Sort Key**: `timestamp` (Number)

## Monitoreo

### Ver logs en tiempo real

```bash
sam logs -n TradingHandlerFunction --stack-name gkx-crypto-bot --tail
```

### Ver métricas en CloudWatch

1. Ve a AWS Console > CloudWatch > Metrics
2. Busca `AWS/Lambda`
3. Filtra por `TradingHandlerFunction`

## SnapStart

SnapStart está habilitado para reducir los cold starts. La primera invocación después de un despliegue puede tomar más tiempo mientras se crea el snapshot, pero las siguientes invocaciones serán mucho más rápidas.

## Costos

- **Lambda**: Pay per request (ARM64 es ~20% más barato que x86_64)
- **DynamoDB**: Pay per request (on-demand)
- **EventBridge**: Primer millón de eventos gratis, luego $1.00 por millón
- **CloudWatch Logs**: Primeros 5GB gratis

## Troubleshooting

### Error: "Cannot find handler"

Verifica que el JAR esté compilado correctamente:
```bash
mvn clean package
```

### Error: "Timeout"

Aumenta el timeout en `template.yaml`:
```yaml
Timeout: 120  # segundos
```

### Error: "Out of memory"

Aumenta la memoria en `template.yaml`:
```yaml
MemorySize: 1024  # MB
```

## Desarrollo Local

Para probar localmente sin desplegar:

```bash
# Ejecutar función localmente
sam local invoke TradingHandlerFunction --event events/event.json
```

Crea `events/event.json`:
```json
{
  "key1": "value1",
  "key2": "value2"
}
```

## Eliminar Stack

```bash
sam delete --stack-name gkx-crypto-bot
```

