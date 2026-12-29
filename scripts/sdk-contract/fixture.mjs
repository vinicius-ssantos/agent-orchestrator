#!/usr/bin/env node
// Substitui só o binário exec. Não abre conexão, não lê arquivos do projeto.
import assert from "node:assert/strict";
const args = process.argv.slice(2);
assert.equal(args[0],"exec");
assert.ok(args.includes("--experimental-json"));
assert.equal(args[args.indexOf("--sandbox")+1],"read-only");
for(const option of ['approval_policy="never"','web_search="disabled"','sandbox_workspace_write.network_access=false'])
  assert.ok(args.includes(option),option);
for(const name of ["CODEX_API_KEY","OPENAI_API_KEY","GITHUB_TOKEN"]) assert.ok(!process.env[name]);
let input="";
for await(const chunk of process.stdin) input+=chunk;
const mode=input.trim();
if(mode==="retomar") assert.deepEqual(args.slice(-3),["resume","--","ao-fixture"]);
const emit = event=>console.log(JSON.stringify(event));
emit({type:"thread.started",thread_id:"ao-fixture"});
if(mode==="aguardar") setTimeout(()=>process.exit(2),5000);
else if(mode==="invalido") console.log("{");
else if(mode==="erro") emit({type:"turn.failed",error:{message:"negado"}});
else {
  emit({type:"turn.started"});
  emit({type:"item.completed",item:{id:"i",type:"agent_message",text:"ok"}});
  if(mode!=="parcial") emit({type:"turn.completed",usage:{input_tokens:7,cached_input_tokens:0,output_tokens:2,reasoning_output_tokens:0}});
}
