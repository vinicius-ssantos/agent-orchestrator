"""Testa o executor com o SDK real contra uma API simulada local. Sem credencial real e sem custo."""
import json, os, tempfile, threading, time, unittest, urllib.error, urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import runner as R

MODE = {"m": "ok", "headers": {}}
SEEN = []


class Api(BaseHTTPRequestHandler):
    def log_message(self, *a):
        pass

    def do_HEAD(self):
        self.send_response(200)
        self.end_headers()

    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers["content-length"])))
        SEEN.append((self.headers.get("authorization"), self.headers.get("x-api-key"), body))
        m = MODE["m"]
        if m == "hang":
            time.sleep(20)
            return
        if m in ("limit", "401"):
            data = json.dumps({"type": "error", "error": {"type": "rate_limit_error" if m == "limit" else "authentication_error", "message": "simulado"}}).encode()
            self.send_response(429 if m == "limit" else 401)
            self.send_header("x-should-retry", "false")
        else:
            events = [("message_start", {"message": {"id": "m1", "type": "message", "role": "assistant", "model": body["model"], "content": [], "stop_reason": None, "usage": {"input_tokens": 7, "output_tokens": 1}}}),
                      ("content_block_start", {"index": 0, "content_block": {"type": "text", "text": ""}}),
                      ("content_block_delta", {"index": 0, "delta": {"type": "text_delta", "text": "resposta"}}),
                      ("content_block_stop", {"index": 0}),
                      ("message_delta", {"delta": {"stop_reason": "end_turn"}, "usage": {"output_tokens": 3}}),
                      ("message_stop", {})]
            data = "".join(f"event: {t}\ndata: {json.dumps({'type': t, **d})}\n\n" for t, d in events).encode()
            self.send_response(200)
            self.send_header("content-type", "text/event-stream")
        for k, v in MODE["headers"].items():
            self.send_header(k, v)
        self.send_header("content-length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)


def start(server):
    threading.Thread(target=server.serve_forever, daemon=True).start()
    return f"http://127.0.0.1:{server.server_port}"


class RunnerTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        os.environ.update(NO_PROXY="127.0.0.1", no_proxy="127.0.0.1", CLAUDE_CODE_MAX_RETRIES="0")
        for name in ("HTTPS_PROXY", "HTTP_PROXY", "https_proxy", "http_proxy"):
            os.environ.pop(name, None)
        cls.api = start(ThreadingHTTPServer(("127.0.0.1", 0), Api))

    def runner(self, timeout="60"):
        MODE.update(m="ok", headers={})
        SEEN.clear()
        env = {"CLAUDE_CODE_OAUTH_TOKEN": "sk-ant-oat01-falso", "AO_CLAUDE_HOME": tempfile.mkdtemp(), "AO_CLAUDE_TIMEOUT": timeout}
        os.environ["CLAUDE_CODE_OAUTH_TOKEN"] = env["CLAUDE_CODE_OAUTH_TOKEN"]
        for name in R.FORBIDDEN:
            os.environ.pop(name, None)
        return R.Runner(R.config(env, test_base_url=self.api))

    def run_once(self, runner, session=None):
        events = []
        runner.run("diga algo", session, events.append)
        return events

    def test_mcp_only_accepts_exact_tools_of_declared_servers(self):
        with tempfile.TemporaryDirectory() as home:
            path = os.path.join(home, "mcp.json")
            env = {"AO_CLAUDE_HOME": home, "CLAUDE_CODE_OAUTH_TOKEN": "fake", "AO_CLAUDE_MCP": path}
            def configure(tools):
                with open(path, "w", encoding="utf-8") as f:
                    json.dump({"servers": {"ke": {"type": "http", "url": "https://example.invalid"}},
                               "allowedTools": tools}, f)
                return R.Runner(R.config(env)).options(None)
            allowed = ["mcp__ke__get_task_context"]
            opts = configure(allowed)
            self.assertEqual(allowed, opts.allowed_tools)
            self.assertEqual([], opts.tools)
            self.assertEqual("dontAsk", opts.permission_mode)
            self.assertTrue(opts.strict_mcp_config)
            for tools in ([], allowed * 2, ["Write"], ["Bash(*)"], ["mcp__ke__*"],
                          ["mcp__other__read"], ["mcp__ke"], ["mcp__ke__read,Write"], "mcp__ke__read"):
                with self.subTest(tools=tools), self.assertRaises(SystemExit):
                    configure(tools)
            with open(path, "w", encoding="utf-8") as f:
                f.write('{"servers":{},"allowedTools":["Write"],"allowedTools":[]}')
            with self.assertRaises(SystemExit):
                R.config(env)

    def test_request_cannot_override_policy_or_select_a_session_path(self):
        runner = self.runner()
        server = R.serve(runner, 0)
        self.addCleanup(server.server_close)
        self.addCleanup(server.shutdown)
        url = start(server)
        for path, data in (("/other", b'{"prompt":"x"}'), ("/run", b'{"prompt":"x","tools":["Write"]}'),
                           ("/run", b'{"prompt":"x","session_id":"../session"}'),
                           ("/run", b'{"prompt":"x","prompt":"y"}'), ("/run", b'{"prompt":" "}')):
            with self.assertRaises(urllib.error.HTTPError) as err:
                urllib.request.urlopen(urllib.request.Request(url + path, data=data), timeout=3)
            self.assertEqual(400, err.exception.code)
        self.assertEqual([], SEEN)
        self.assertEqual({}, runner.counters)

    def test_refuses_other_billing_modes(self):
        for name in R.FORBIDDEN:
            with self.assertRaises(SystemExit):
                R.config({"CLAUDE_CODE_OAUTH_TOKEN": "t", name: "1"})
        with self.assertRaises(SystemExit):
            R.config({})

    def test_streams_and_resumes_with_the_subscription_token(self):
        runner = self.runner()
        events = self.run_once(runner)
        self.assertEqual("start", events[0]["type"])
        self.assertIn({"type": "text", "text": "resposta"}, events)
        self.assertEqual(("result", "resposta"), (events[-1]["type"], events[-1]["text"]))
        self.assertEqual(("Bearer sk-ant-oat01-falso", None), SEEN[0][:2])
        again = self.run_once(runner, events[-1]["session_id"])
        self.assertEqual(events[-1]["session_id"], again[-1]["session_id"])
        self.assertGreater(len(SEEN[-1][2]["messages"]), 1)

    def test_exhausted_quota_pauses_until_reset(self):
        runner = self.runner()
        MODE.update(m="limit", headers={"anthropic-ratelimit-unified-status": "rejected",
                                        "anthropic-ratelimit-unified-reset": str(int(time.time()) + 3600),
                                        "anthropic-ratelimit-unified-representative-claim": "five_hour"})
        self.assertEqual("limit", self.run_once(runner)[-1]["kind"])
        self.assertEqual("limit", runner.state())
        url = start(R.serve(runner, 0))
        calls = len(SEEN)
        for request in (url + "/ready", urllib.request.Request(url + "/run", data=b'{"prompt":"x"}')):
            with self.assertRaises(urllib.error.HTTPError) as refused:
                urllib.request.urlopen(request)
            self.assertEqual(503, refused.exception.code)
        self.assertEqual(calls, len(SEEN))

    def test_timeout_is_reported(self):
        runner = self.runner(timeout="5")
        MODE["m"] = "hang"
        self.assertEqual("timeout", self.run_once(runner)[-1]["kind"])

    def test_sdk_process_crash_during_turn_is_not_success(self):
        # Interrompe apenas o filho que este teste criou, após a primeira
        # requisição chegar à API local. Nenhuma busca ou sinal por nome/PID.
        import asyncio
        import anyio
        from unittest.mock import patch
        runner = self.runner(timeout="20")
        MODE["m"] = "hang"
        spawn = anyio.open_process
        children = []
        events = []

        async def capture(*args, **kwargs):
            child = await spawn(*args, **kwargs)
            children.append(child)
            return child

        async def exercise():
            with patch.object(anyio, "open_process", capture):
                task = asyncio.create_task(runner.execute("pergunta de teste", None, events.append))
                try:
                    async with asyncio.timeout(10):
                        while not SEEN and not task.done():
                            await asyncio.sleep(0.05)
                    self.assertEqual(1, len(SEEN))
                    self.assertEqual(1, len(children))
                    child = children[0]
                    self.assertIsNone(child.returncode)
                    child.kill()
                    await asyncio.wait_for(child.wait(), 5)
                    self.assertNotEqual(0, child.returncode)
                    done, _ = await asyncio.wait({task}, timeout=10)
                    self.assertIn(task, done)
                    if task.exception() is None:
                        self.assertEqual("error", task.result()["type"])
                    self.assertFalse(any(e["type"] == "result" for e in events))
                    self.assertEqual(1, len(SEEN))
                finally:
                    if not task.done():
                        task.cancel()
                    await asyncio.gather(task, return_exceptions=True)
        asyncio.run(exercise())

    def test_bad_credential_never_succeeds(self):
        runner = self.runner(timeout="15")
        MODE["m"] = "401"
        self.assertEqual("error", self.run_once(runner)[-1]["type"])


if __name__ == "__main__":
    unittest.main()
