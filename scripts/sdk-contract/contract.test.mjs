import test from "node:test";
import assert from "node:assert/strict";
import {execFileSync} from "node:child_process";
import {mkdtempSync, readFileSync, rmSync} from "node:fs";
import {tmpdir} from "node:os";
import {join, resolve} from "node:path";
import {Codex} from "@openai/codex-sdk";

const options = {sandboxMode:"read-only", approvalPolicy:"never", networkAccessEnabled:false, webSearchMode:"disabled"};
function fixture(t) {
  const home = mkdtempSync(join(tmpdir(), "ao-sdk-"));
  t.after(() => rmSync(home, {recursive:true, force:true}));
  const env = {HOME:home, CODEX_HOME:home, PATH:process.env.PATH};
  const sdk = new Codex({env, codexPathOverride:resolve("fixture.mjs")});
  return {home, env, sdk};
}

test("SDK transmite restrições, eventos e a retomada local", async t => {
  const {sdk} = fixture(t);
  const thread = sdk.startThread(options);
  const {events} = await thread.runStreamed("normal");
  const types = [];
  for await (const event of events) types.push(event.type);
  assert.deepEqual(types, ["thread.started","turn.started","item.completed","turn.completed"]);
  assert.equal(thread.id, "ao-fixture");
  const next = await sdk.resumeThread(thread.id, options).run("retomar");
  assert.equal(next.finalResponse, "ok");
  assert.equal(next.usage.input_tokens, 7);
  assert.equal(next.usage.output_tokens, 2);
});

test("EOF sem terminal pode entregar texto sem uso confirmado", async t => {
  const {sdk} = fixture(t);
  const result = await sdk.startThread(options).run("parcial");
  assert.equal(result.finalResponse, "ok");
  assert.equal(result.usage, null);
});

test("falha explícita e JSON inválido rejeitam o turno", async t => {
  const {sdk} = fixture(t);
  await assert.rejects(sdk.startThread(options).run("erro"), /negado/);
  await assert.rejects(sdk.startThread(options).run("invalido"), /parse/i);
});

test("AbortSignal interrompe o filho local após início", {timeout:10000}, async t => {
  const {sdk} = fixture(t);
  const ctrl = new AbortController();
  const {events} = await sdk.startThread(options).runStreamed("aguardar",{signal:ctrl.signal});
  const first = await events.next();
  assert.equal(first.value.type, "thread.started");
  ctrl.abort();
  await assert.rejects(async () => {for await (const e of events) assert.notEqual(e.type,"turn.completed");},
    /abort|SIGTERM/i);
});

test("App Server 0.180.0 publica contratos v2 de objetivo, permissões e interrupção", t => {
  const {env, home} = fixture(t);
  const cli = resolve("node_modules/.bin/codex");
  const run = (...args) => execFileSync(cli,args,{env,cwd:home,timeout:20000,encoding:"utf8"});
  assert.equal(run("--version").trim(),"codex-cli 0.180.0");
  const out = join(home,"schemas");
  run("app-server","generate-json-schema","--out",out);
  const schema = name => JSON.parse(readFileSync(join(out,name+".json"),"utf8"));
  function includes(name, expected) {
    const methods = schema(name).oneOf.flatMap(x=>x.properties.method.enum);
    for(const method of expected) assert.ok(methods.includes(method),method);
  }
  includes("ClientRequest",["thread/start","thread/resume","thread/goal/set","thread/goal/get",
    "thread/goal/clear","turn/start","turn/interrupt","account/login/start"]);
  includes("ServerNotification",["thread/tokenUsage/updated","turn/completed","thread/goal/updated"]);
  includes("ServerRequest",["item/commandExecution/requestApproval","item/fileChange/requestApproval"]);
  assert.deepEqual(schema("v2/TurnInterruptParams").required.sort(),["threadId","turnId"]);
  const goal = schema("v2/ThreadGoalSetParams").properties;
  assert.ok(goal.objective && goal.tokenBudget);
  const turn = schema("v2/TurnStartParams").properties;
  assert.ok(turn.sandboxPolicy && turn.approvalPolicy);
});
