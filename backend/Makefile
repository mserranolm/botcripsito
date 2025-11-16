.PHONY: build deploy clean test package sam-build sam-deploy logs invoke-local delete

# Variables
STACK_NAME = gkx-crypto-bot
REGION = us-east-1

# Compilar con Maven
build:
	@echo "Compilando proyecto con Maven..."
	mvn clean package

# Construir con SAM (compila Maven y prepara para deploy)
sam-build: build
	@echo "Construyendo aplicación SAM..."
	sam build

# Desplegar (requiere sam-build primero)
deploy: sam-build
	@echo "Desplegando a AWS..."
	sam deploy --stack-name $(STACK_NAME) --region $(REGION) --capabilities CAPABILITY_IAM --resolve-s3

# Desplegar guiado (primera vez)
deploy-guided: sam-build
	@echo "Despliegue guiado (primera vez)..."
	sam deploy --guided

# Ver logs en tiempo real
logs:
	@echo "Mostrando logs de Lambda..."
	sam logs -n TradingHandlerFunction --stack-name $(STACK_NAME) --tail --region $(REGION)

# Invocar localmente (requiere crear events/event.json)
invoke-local:
	@echo "Ejecutando función localmente..."
	sam local invoke TradingHandlerFunction --event events/event.json

# Limpiar archivos generados
clean:
	@echo "Limpiando archivos..."
	mvn clean
	rm -rf .aws-sam
	rm -rf target

# Package para CI/CD
package: build
	@echo "Empaquetando para despliegue..."
	sam package --output-template-file packaged.yaml --s3-bucket $(BUCKET_NAME)

# Eliminar stack completo
delete:
	@echo "Eliminando stack $(STACK_NAME)..."
	sam delete --stack-name $(STACK_NAME) --region $(REGION)

# Validar template
validate:
	@echo "Validando template SAM..."
	sam validate

# Test local con Docker
test-local:
	@echo "Ejecutando tests locales..."
	sam local start-api
