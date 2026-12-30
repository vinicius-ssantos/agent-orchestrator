"""Executor Claude: Claude Agent SDK autenticado só pela assinatura (CLAUDE_CODE_OAUTH_TOKEN).

Escuta em loopback. POST /run {"prompt", "session_id"?} devolve NDJSON com os eventos.
GET /ready diz se pode receber trabalho. Nunca usa chave de API nem consumo excedente.
"""
import asyncio, json, os, re, sys, threading, time
from contextlib import aclosing
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from claude_agent_sdk import (AssistantMessage, ClaudeAgentOptions, RateLimitEvent, ResultMessage,
                              StreamEvent, SystemMessage, query)

# Qualquer uma destas trocaria a assinatura por outra forma de cobrança ou outro destino.
FORBIDDEN = ("ANTHROPIC_API_KEY", "ANTHROPIC_AUTH_TOKEN", "ANTHROPIC_BASE_URL", "CLAUDE_CODE_USE_BEDROCK",
             "CLAUDE_CODE_USE_VERTEX", "CLAUDE_CODE_USE_FOUNDRY", "ANTHROPIC_FOUNDRY_API_KEY")


def unique_fields(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError("campo duplicado")
        result[key] = value
    return result


def mcp_policy(path):
    """A lista é de ferramentas MCP exatas. Nunca aceitar regras do shell ou curingas."""
    def valid_name(name):
        return isinstance(name, str) and "__" not in name and re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9_-]{0,127}", name)

    try:
        with open(path, encoding="utf-8") as f:
            policy = json.load(f, object_pairs_hook=unique_fields)
        if not isinstance(policy, dict) or policy.keys() != {"servers", "allowedTools"}:
            raise ValueError
        servers, tools = policy["servers"], policy["allowedTools"]
        if not isinstance(servers, dict) or not isinstance(tools, list):
            raise ValueError
        if any(not valid_name(k) or not isinstance(v, dict) or not v for k, v in servers.items()):
            raise ValueError
        referenced = set()
        for tool in tools:
            if not isinstance(tool, str):
                raise ValueError
            prefix, server, name = tool.split("__")
            if prefix != "mcp" or server not in servers or not valid_name(name):
                raise ValueError
            referenced.add(server)
        if referenced != servers.keys() or len(set(tools)) != len(tools):
            raise ValueError
        return policy if tools else {}
    except (OSError, ValueError, RecursionError):
        raise SystemExit("política MCP inválida") from None


def config(env, test_base_url=None):
    bad = [name for name in FORBIDDEN if env.get(name)]
    if bad:
        raise SystemExit("modalidade de cobrança não permitida: " + ", ".join(bad))
    if not env.get("CLAUDE_CODE_OAUTH_TOKEN"):
        raise SystemExit("CLAUDE_CODE_OAUTH_TOKEN ausente (gere com: claude setup-token)")
    mcp = {}
    if env.get("AO_CLAUDE_MCP"):
        mcp = mcp_policy(env["AO_CLAUDE_MCP"])
    home = env.get("AO_CLAUDE_HOME", "/tmp/claude-home")
    os.makedirs(home, exist_ok=True)
    child = {"HOME": home, "CLAUDE_CODE_DISABLE_NONESSENTIAL_TRAFFIC": "1"}
    if test_base_url:
        child["ANTHROPIC_BASE_URL"] = test_base_url
    return {"env": child, "home": home, "mcp": mcp, "model": env.get("AO_CLAUDE_MODEL") or None,
            "timeout": float(env.get("AO_CLAUDE_TIMEOUT", "100")),
            "slots": int(env.get("AO_CLAUDE_CONCURRENCY", "1"))}


class Runner:
    def __init__(self, cfg):
        self.cfg = cfg
        self.slots = threading.BoundedSemaphore(cfg["slots"])
        self.paused_until = 0.0
        self.blocked = None  # "auth" ou "billing": só sai reiniciando com a causa corrigida
        self.counters = {}

    def state(self):
        if self.blocked:
            return self.blocked
        return "limit" if time.time() < self.paused_until else "ready"

    def count(self, outcome):
        self.counters[outcome] = self.counters.get(outcome, 0) + 1

    def options(self, session_id):
        mcp = self.cfg["mcp"]
        return ClaudeAgentOptions(
            env=self.cfg["env"], cwd=self.cfg["home"], setting_sources=[], tools=[],
            mcp_servers=mcp.get("servers", {}), strict_mcp_config=True,
            allowed_tools=mcp.get("allowedTools", []), permission_mode="dontAsk",
            max_turns=8 if mcp else 1, model=self.cfg["model"], resume=session_id,
            include_partial_messages=True)

    async def execute(self, prompt, session_id, emit):
        async with aclosing(query(prompt=prompt, options=self.options(session_id))) as stream:
            async for message in stream:
                if isinstance(message, SystemMessage) and message.subtype == "init":
                    source = message.data.get("apiKeySource")
                    if source != "none":
                        self.blocked = "billing"
                        return {"type": "error", "kind": "billing", "detail": "apiKeySource=" + str(source)}
                    emit({"type": "start", "auth": "subscription", "model": message.data.get("model")})
                elif isinstance(message, RateLimitEvent):
                    info = message.rate_limit_info
                    if info.raw.get("isUsingOverage"):
                        self.blocked = "billing"
                        return {"type": "error", "kind": "billing", "detail": "consumo excedente ativo"}
                    if info.status == "rejected":
                        self.paused_until = float(info.resets_at or time.time() + 3600)
                        return {"type": "error", "kind": "limit", "resets_at": int(self.paused_until)}
                    emit({"type": "quota", "status": info.status, "window": info.rate_limit_type,
                          "utilization": info.utilization})
                elif isinstance(message, StreamEvent):
                    delta = message.event.get("delta", {})
                    if delta.get("type") == "text_delta":
                        emit({"type": "text", "text": delta["text"]})
                elif isinstance(message, AssistantMessage) and message.error:
                    if message.error == "rate_limit":
                        self.paused_until = max(self.paused_until, time.time() + 300)
                        return {"type": "error", "kind": "limit", "resets_at": int(self.paused_until)}
                    if message.error in ("authentication_failed", "billing_error"):
                        self.blocked = "auth" if message.error == "authentication_failed" else "billing"
                        return {"type": "error", "kind": self.blocked}
                elif isinstance(message, ResultMessage):
                    if message.is_error:
                        return {"type": "error", "kind": "failed", "detail": message.subtype}
                    return {"type": "result", "text": message.result or "", "session_id": message.session_id,
                            "turns": message.num_turns, "usage": {k: (message.usage or {}).get(k)
                                                                  for k in ("input_tokens", "output_tokens")}}
        return {"type": "error", "kind": "failed", "detail": "sem resultado"}

    def run(self, prompt, session_id, emit):
        started = time.time()
        try:
            final = asyncio.run(asyncio.wait_for(self.execute(prompt, session_id, emit), self.cfg["timeout"]))
        except (asyncio.TimeoutError, TimeoutError):
            final = {"type": "error", "kind": "timeout"}
        except Exception as e:  # o detalhe do SDK pode conter entrada ou credencial: só o tipo sai
            final = {"type": "error", "kind": "failed", "detail": type(e).__name__}
        outcome = final.get("kind", "ok")
        self.count(outcome)
        print(f"run outcome={outcome} segundos={time.time() - started:.1f}", file=sys.stderr, flush=True)
        emit(final)


def serve(runner, port):
    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *args):
            pass

        def reply(self, code, body):
            data = body.encode()
            self.send_response(code)
            self.send_header("content-length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def do_GET(self):
            if self.path == "/ready":
                state = runner.state()
                self.reply(200 if state == "ready" else 503, state)
            elif self.path == "/metrics":
                self.reply(200, "".join(f'ao_claude_runs_total{{outcome="{k}"}} {v}\n' for k, v in runner.counters.items()))
            else:
                self.reply(404, "")

        def do_POST(self):
            try:
                size = int(self.headers["content-length"])
                if self.path != "/run" or not 0 < size <= 16384 or self.headers.get("transfer-encoding"):
                    return self.reply(400, "")
                body = json.loads(self.rfile.read(size), object_pairs_hook=unique_fields)
                if not isinstance(body, dict) or set(body) - {"prompt", "session_id"}:
                    return self.reply(400, "")
                prompt, session = body["prompt"], body.get("session_id")
                if not isinstance(prompt, str) or not prompt.strip():
                    return self.reply(400, "")
                if "session_id" in body and not (isinstance(session, str) and re.fullmatch(r"[A-Za-z0-9_-]{1,64}", session)):
                    return self.reply(400, "")
            except Exception:
                return self.reply(400, "")
            if runner.state() != "ready":
                return self.reply(503, runner.state())
            if not runner.slots.acquire(blocking=False):
                return self.reply(429, "ocupado")
            try:
                self.send_response(200)
                self.send_header("content-type", "application/x-ndjson")
                self.end_headers()
                gone = []

                def emit(event):
                    if not gone:
                        try:
                            self.wfile.write((json.dumps(event) + "\n").encode())
                            self.wfile.flush()
                        except OSError:
                            gone.append(True)

                runner.run(prompt, session, emit)
            finally:
                runner.slots.release()

    return ThreadingHTTPServer(("127.0.0.1", port), Handler)


if __name__ == "__main__":
    serve(Runner(config(os.environ)), int(os.environ.get("AO_CLAUDE_PORT", "8090"))).serve_forever()
