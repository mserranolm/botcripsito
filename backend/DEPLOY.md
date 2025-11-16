# Guía de Despliegue - GKX Crypto Bot

## Configuración de SnapStart y ARM64

Este proyecto está configurado para usar:
- **Arquitectura ARM64** (Graviton2) - ~20% más barato y mejor rendimiento
- **SnapStart** - Reduce cold starts hasta 10x

### SnapStart

SnapStart está habilitado en el template. Esto significa:

1. **Primera publicación**: La primera vez que publiques una versión, AWS creará un snapshot del estado inicializado de la función
2. **Invocaciones subsecuentes**: Las invocaciones usarán el snapshot, reduciendo el tiempo de inicio de ~6-10 segundos a ~200ms
3. **Versiones**: Solo las versiones publicadas tienen snapshots. Las versiones $LATEST no usan SnapStart

### ARM64 (Graviton2)

- **Costo**: ~20% más barato que x86_64
- **Rendimiento**: Mejor para cargas de trabajo Java
- **Compatibilidad**: Todas las dependencias deben ser compatibles con ARM64

## Pasos de Despliegue

### 1. Prerrequisitos

```bash
# Verificar AWS CLI
aws --version

# Verificar SAM CLI
sam --version  # Debe ser >= 1.80.0 para soporte de SnapStart

# Verificar Java 21
java -version

# Verificar Maven
mvn --version
```

### 2. Configurar Secretos

**Opción A: Parameter Store (Recomendado)**

```bash
# Ejecutar script interactivo
./scripts/setup-secrets.sh

# O manualmente:
aws ssm put-parameter \
  --name "/gkx-crypto-bot/binance-api-key" \
  --value "TU_API_KEY" \
  --type "SecureString"

aws ssm put-parameter \
  --name "/gkx-crypto-bot/binance-api-secret" \
  --value "TU_API_SECRET" \
  --type "SecureString"

aws ssm put-parameter \
  --name "/gkx-crypto-bot/openai-api-key" \
  --value "TU_OPENAI_KEY" \
  --type "SecureString"
```

Luego actualiza `template.yaml` para usar Parameter Store (ver sección siguiente).

**Opción B: Secrets Manager**

```bash
aws secretsmanager create-secret \
  --name gkx-crypto-bot/secrets \
  --secret-string '{
    "BINANCE_API_KEY":"tu_key",
    "BINANCE_API_SECRET":"tu_secret",
    "OPENAI_API_KEY":"tu_openai_key"
  }'
```

### 3. Actualizar Template para Parameter Store (Opcional)

Si usas Parameter Store, actualiza las variables de entorno en `template.yaml`:

```yaml
Environment:
  Variables:
    BINANCE_API_KEY: !Sub '{{resolve:ssm:/gkx-crypto-bot/binance-api-key}}'
    BINANCE_API_SECRET: !Sub '{{resolve:ssm:/gkx-crypto-bot/binance-api-secret}}'
    OPENAI_API_KEY: !Sub '{{resolve:ssm:/gkx-crypto-bot/openai-api-key}}'
```

### 4. Compilar y Desplegar

```bash
# Opción 1: Usar Makefile
make deploy-guided

# Opción 2: Manual
mvn clean package
sam build
sam deploy --guided
```

### 5. Verificar Despliegue

```bash
# Ver logs
make logs

# O directamente
sam logs -n TradingHandlerFunction --stack-name gkx-crypto-bot --tail

# Verificar función en consola
aws lambda get-function --function-name gkx-crypto-bot-trading-handler
```

## Verificación de SnapStart

Para verificar que SnapStart está activo:

```bash
# Obtener información de la función
aws lambda get-function \
  --function-name gkx-crypto-bot-trading-handler \
  --query 'Configuration.SnapStart'

# Debe mostrar:
# {
#   "ApplyOn": "PublishedVersions",
#   "OptimizationStatus": "Optimized"
# }
```

**Nota**: El estado "Optimized" solo aparece después de publicar una versión y que AWS cree el snapshot (puede tomar unos minutos).

## Publicar Versión para SnapStart

Para activar SnapStart, necesitas publicar una versión:

```bash
# Publicar versión
aws lambda publish-version \
  --function-name gkx-crypto-bot-trading-handler

# O usar alias
aws lambda create-alias \
  --function-name gkx-crypto-bot-trading-handler \
  --name PROD \
  --function-version 1
```

## Troubleshooting

### Error: "SnapStart is not supported"

- Verifica que el runtime sea `java21`
- Verifica que la arquitectura sea `arm64`
- Asegúrate de usar SAM CLI >= 1.80.0

### Error: "Architecture arm64 is not supported"

- Verifica que estés en una región que soporte ARM64 (todas las regiones principales lo soportan)
- Verifica que todas las dependencias sean compatibles con ARM64

### Cold Start sigue siendo lento

- Asegúrate de haber publicado una versión (no uses $LATEST)
- Espera unos minutos después de publicar para que se cree el snapshot
- Verifica el estado de optimización con el comando anterior

### Error de permisos

```bash
# Asegúrate de tener estos permisos:
# - lambda:CreateFunction
# - lambda:UpdateFunctionConfiguration
# - lambda:PublishVersion
# - iam:CreateRole
# - iam:AttachRolePolicy
# - dynamodb:CreateTable
# - events:PutRule
```

## Actualizar Código

```bash
# 1. Hacer cambios en el código
# 2. Compilar
make build

# 3. Re-desplegar
make deploy

# 4. Publicar nueva versión para SnapStart
aws lambda publish-version --function-name gkx-crypto-bot-trading-handler
```

## Monitoreo

### CloudWatch Metrics

- `Duration`: Tiempo de ejecución
- `Invocations`: Número de invocaciones
- `Errors`: Errores
- `Throttles`: Throttling

### Logs

```bash
# Ver logs en tiempo real
make logs

# Buscar errores
sam logs -n TradingHandlerFunction --stack-name gkx-crypto-bot | grep ERROR
```

## Costos Estimados

Con ARM64 y SnapStart:

- **Lambda**: ~$0.0000016667 por 1GB-segundo (ARM64 es ~20% más barato)
- **DynamoDB**: Pay-per-request (on-demand)
- **EventBridge**: Primer millón gratis, luego $1.00/millón
- **CloudWatch Logs**: Primeros 5GB gratis

Ejemplo mensual (ejecutando cada minuto):
- Lambda: ~$0.50-1.00
- DynamoDB: ~$0.10-0.50
- EventBridge: Gratis (dentro del límite)
- **Total**: ~$1-2/mes

