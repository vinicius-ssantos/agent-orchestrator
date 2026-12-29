# O jar vem de `mvnw verify` (testes contra PostgreSQL real); a imagem só o empacota.
FROM eclipse-temurin:21-jre-alpine@sha256:5d7689f47d670aca766b9503a70bccc2d73b4eb9221ae8f714ae958313c4ce70
LABEL org.opencontainers.image.source="https://github.com/vinicius-ssantos/agent-orchestrator"
# Correções de segurança publicadas depois do digest da base; o deploy fixa o digest final.
RUN apk upgrade --no-cache
RUN addgroup -S -g 10001 ao && adduser -S -D -H -u 10001 -G ao ao
COPY target/agent-orchestrator.jar /app/agent-orchestrator.jar
RUN chmod 755 /app && chmod 644 /app/agent-orchestrator.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java","-XX:MaxRAMPercentage=60","-jar","/app/agent-orchestrator.jar"]
