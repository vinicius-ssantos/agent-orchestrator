# Executor Claude. O pacote do SDK traz o binário do Claude Code da mesma versão.
FROM python:3.12-slim@sha256:df5f432ededef71dda688441d1e57f631b2427541ac6cce5cf65da41745d3f76
LABEL org.opencontainers.image.source="https://github.com/vinicius-ssantos/agent-orchestrator"
RUN apt-get update && apt-get upgrade -y && rm -rf /var/lib/apt/lists/* \
 && pip install --no-cache-dir claude-agent-sdk==0.2.205 \
 && groupadd -g 10001 ao && useradd -u 10001 -g 10001 -M -s /usr/sbin/nologin ao
COPY runner.py /app/runner.py
ENV PYTHONDONTWRITEBYTECODE=1
USER 10001:10001
ENTRYPOINT ["python","-I","/app/runner.py"]
