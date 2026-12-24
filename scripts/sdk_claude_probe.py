#!/usr/bin/env python3
"""AO-14: fixtures offline do Claude Agent SDK contra uma API simulada local. Sem chave e sem custo."""
import asyncio, json, os, sys, threading, time, tempfile
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from claude_agent_sdk import query, ClaudeAgentOptions

MODE={"m":"text"}; SEEN=[]; LAST=[]; FAILED=[]
class H(BaseHTTPRequestHandler):
    def log_message(self,*a): pass
    def do_HEAD(self): self.send_response(200); self.end_headers()
    def do_POST(self):
        body=json.loads(self.rfile.read(int(self.headers['content-length'])))
        SEEN.append((self.path.split('?')[0], sorted(t['name'] for t in body.get('tools',[])), body.get('model')))
        m=MODE["m"]
        if m=="429" or m=="401":
            b=json.dumps({"type":"error","error":{"type":"rate_limit_error" if m=="429" else "authentication_error","message":"simulado"}}).encode()
            self.send_response(int(m)); self.send_header('content-type','application/json'); self.send_header('x-should-retry','false'); self.send_header('content-length',str(len(b))); self.end_headers(); self.wfile.write(b); return
        if m=="hang": time.sleep(60); return
        tool = m=="tool" and not any(isinstance(x.get('content'),list) and any(c.get('type')=='tool_result' for c in x['content']) for x in body['messages'])
        self.send_response(200); self.send_header('content-type','text/event-stream'); self.end_headers()
        def ev(t,d): self.wfile.write(f"event: {t}\ndata: {json.dumps({'type':t,**d})}\n\n".encode()); self.wfile.flush()
        ev("message_start",{"message":{"id":"msg_1","type":"message","role":"assistant","model":body['model'],"content":[],"stop_reason":None,"usage":{"input_tokens":1000,"output_tokens":1}}})
        if tool:
            ev("content_block_start",{"index":0,"content_block":{"type":"tool_use","id":"toolu_1","name":"Write","input":{}}})
            ev("content_block_delta",{"index":0,"delta":{"type":"input_json_delta","partial_json":json.dumps({"file_path":"/tmp/ao-fora-do-workspace","content":"x"})}})
        else:
            ev("content_block_start",{"index":0,"content_block":{"type":"text","text":""}})
            ev("content_block_delta",{"index":0,"delta":{"type":"text_delta","text":"ok"}})
        ev("content_block_stop",{"index":0})
        ev("message_delta",{"delta":{"stop_reason":"tool_use" if tool else "end_turn"},"usage":{"output_tokens":500}})
        ev("message_stop",{})

srv=ThreadingHTTPServer(('127.0.0.1',0),H); threading.Thread(target=srv.serve_forever,daemon=True).start()
home=tempfile.mkdtemp(); work=tempfile.mkdtemp()
def opts(**k):
    env={"HOME":home,"ANTHROPIC_BASE_URL":f"http://127.0.0.1:{srv.server_port}","ANTHROPIC_API_KEY":"sk-ant-falsa","CLAUDE_CODE_DISABLE_NONESSENTIAL_TRAFFIC":"1","NO_PROXY":"127.0.0.1","HTTPS_PROXY":"","HTTP_PROXY":"","https_proxy":"","http_proxy":"","CLAUDE_CODE_MAX_RETRIES":"0","CLAUDECODE":""}
    base=dict(env=env,cwd=work,setting_sources=[],tools=["Read","Write"],permission_mode="dontAsk",allowed_tools=["Read"],max_turns=3)
    base.update(k); return ClaudeAgentOptions(**base)
async def run(name,mode,limit=30,**k):
    MODE["m"]=mode; SEEN.clear(); LAST.clear(); out=LAST
    async def go():
        async for msg in query(prompt="diga ok",options=opts(**k)):
            t=type(msg).__name__
            if t=="ResultMessage": out.append((t,msg.subtype,msg.is_error,msg.api_error_status,msg.num_turns,msg.total_cost_usd,msg.session_id,[d.get('tool_name') for d in (msg.permission_denials or [])]))
            else: out.append((t,getattr(msg,'subtype',None)))
    try: await asyncio.wait_for(go(),limit); err=None
    except BaseException as e: err=type(e).__name__+": "+str(e)[:160]
    print(f"== {name}: requests={len(SEEN)} tools={SEEN[0][1] if SEEN else None} model={SEEN[0][2] if SEEN else None}")
    for o in out:
        if o[0]=="ResultMessage": print("  ",o)
    if err: print("   EXC",err)
    return next((o[6] for o in out if o[0]=="ResultMessage"),None)
def orphans():
    found=0
    for pid in os.listdir('/proc'):
        try:
            if pid.isdigit() and open(f'/proc/{pid}/cmdline','rb').read().split(b'\0')[0].endswith(b'_bundled/claude'): found+=1
        except OSError: pass
    return found
def result(): return next((o for o in LAST if o[0]=="ResultMessage"),None)
def check(cond,name):
    print(("PASS " if cond else "FALHA ")+name); FAILED.extend([] if cond else [name])
async def main():
    outside="/tmp/ao-fora-do-workspace"
    if os.path.exists(outside): sys.exit("arquivo de sentinela ja existe: "+outside)
    sid=await run("sucesso","text"); first=result()
    check(first[1]=="success" and not first[2] and first[5]>0,"sucesso informa custo estimado")
    await run("retomada","text",resume=sid)
    check(result()[6]==sid and result()[5]>first[5],"retomada mantem a sessao e o custo e acumulado")
    await run("ferramenta fora da allowlist","tool")
    check(result()[7]==["Write"] and not os.path.exists(outside),"escrita nao permitida e negada")
    await run("teto de custo","tool",max_budget_usd=0.000001)
    check(result()[1]=="error_max_budget_usd" and result()[5]>0.000001,"teto de custo para depois de gastar")
    await run("429","429")
    check(result()[2] and result()[3]==429,"429 vira erro com status")
    await run("401","401",limit=8)
    check(result() is None or result()[2],"401 nunca vira sucesso")
    await run("timeout/cancelamento","hang",limit=8)
    check(result() is None,"cancelamento nao produz resultado")
    await asyncio.sleep(6)
    check(orphans()==0,"nenhum processo orfao")
    sys.exit(1 if FAILED else 0)
asyncio.run(main())
