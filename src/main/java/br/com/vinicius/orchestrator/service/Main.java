package br.com.vinicius.orchestrator.service;

import br.com.vinicius.orchestrator.persistence.Migration;
import br.com.vinicius.orchestrator.domain.DeterministicPlanner.*;
import com.sun.net.httpserver.HttpServer;
import org.postgresql.ds.PGSimpleDataSource;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Único ponto de entrada: papéis de longa duração e comandos do operador (sem rota pública). */
public final class Main {
    private static final String USAGE="""
        uso: coordinator | worker (com AO_GITHUB_TOKEN, só abre PRs; com AO_CLAUDE_URL, só pergunta ao Claude) | migrate
             delegate <budget> <unidades> <horas>   (credencial em AO_GRANT_CREDENTIAL)
             delegate-pr <budget> <unidades> <horas> <dono/repo>
             delegate-claude <budget> <unidades> <horas>
             ask <objetivo> <budget> <minutos> [objetivo-anterior]   (pergunta na entrada padrão)
             revoke <grant>
             pr <objetivo> <budget> <minutos> <dono/repo> <caminho.md> <titulo>   (texto novo na entrada padrão)
             submit <objetivo> <budget> <minutos> <tarefa[:dep+dep]>...
             plan <objetivo> <budget> <minutos> SIMPLE|OPENSPEC|ADR|OPENSPEC_ADR [objetivo-pai]
             replan <objetivo> <revisão> <sequência> <uuid> CONTRACT_CHANGED|EVIDENCE_REJECTED|NO_PROGRESS <tarefa>
             report <objetivo> <budget> <minutos>   (linhas "nome;AAAA-MM-DD" na entrada padrão)
             status <objetivo> | export <objetivo> | cancel <objetivo>
             pause <objetivo> | resume <objetivo> | budget <budget>
             overview | route <budget>
             propose <objetivo> <budget> <minutos>   (proposta de plano em JSON na entrada padrão)
             review <objetivo> LOW|HIGH <revisor> <achados> <correções>
             analyze <budget>   (pedido em JSON na entrada padrão)
             experience <objetivo> | invalidate <dono/repo> <sha-atual> [revogado]
             integration   (estado do PR em JSON na entrada padrão)
             local-check   (modelo e máquina em JSON na entrada padrão)
             tool-admit <nome> <sha256-do-esquema> | tool-check <nome> <sha256> | tool-revoke <nome>
             recover <salto-de-fence>   (só depois de restaurar backup, com os workers parados)""";

    public static void main(String[] args) throws Exception {
        if(args.length==0){System.err.println(USAGE);System.exit(2);}
        var env=System.getenv();
        var ds=new PGSimpleDataSource();
        ds.setURL(required(env,"AO_DB_URL"));ds.setUser(required(env,"AO_DB_USER"));
        ds.setPassword(required(env,"AO_DB_PASSWORD"));ds.setConnectTimeout(5);ds.setSocketTimeout(20);
        var wave=new Wave(ds);
        var cap=CapIdentity.fromEnv(env);
        cap.ifPresent(c->wave.grantTo(c.subject()));
        var json=new ObjectMapper();
        switch(args[0]){
            case "migrate"->Migration.apply(ds);
            case "coordinator"->serve(new Loop(ds,"coordinator",null,Duration.ZERO),env,wave);
            case "worker"->{
                long delay=Long.parseLong(env.getOrDefault("AO_STEP_DELAY_MS","0"));
                if(delay<0||delay>120_000)throw new IllegalArgumentException("AO_STEP_DELAY_MS 0..120000");
                var claudeUrl=env.get("AO_CLAUDE_URL");
                if(claudeUrl!=null&&!claudeUrl.isBlank()){
                    serve(identified(Loop.forClaude(ds,required(env,"AO_WORKER_ID"),required(env,"AO_GRANT_CREDENTIAL"),Duration.ofMillis(delay),new ClaudeClient(claudeUrl)).limit(maxRunning(env)),cap),env,wave);
                    return;
                }
                var token=env.get("AO_GITHUB_TOKEN");
                var github=token==null||token.isBlank()?null
                    :new GitHubPr(env.getOrDefault("AO_GITHUB_API","https://api.github.com"),token,env.get("AO_GITHUB_PROXY"));
                serve(identified(new Loop(ds,required(env,"AO_WORKER_ID"),required(env,"AO_GRANT_CREDENTIAL"),Duration.ofMillis(delay),github,github==null?null:KeContext.fromEnv(env)).limit(maxRunning(env)),cap),env,wave);
            }
            case "delegate"->System.out.println(wave.delegate(args[1],Long.parseLong(args[2]),
                Duration.ofHours(Long.parseLong(args[3])),required(env,"AO_GRANT_CREDENTIAL")));
            case "delegate-pr"->System.out.println(wave.delegatePr(args[1],Long.parseLong(args[2]),
                Duration.ofHours(Long.parseLong(args[3])),required(env,"AO_GRANT_CREDENTIAL"),args[4]));
            case "delegate-claude"->System.out.println(wave.delegateClaude(args[1],Long.parseLong(args[2]),
                Duration.ofHours(Long.parseLong(args[3])),required(env,"AO_GRANT_CREDENTIAL")));
            case "ask"->wave.ask(args[1],args[2],Duration.ofMinutes(Long.parseLong(args[3])),
                new String(System.in.readNBytes(8192),StandardCharsets.UTF_8),args.length>4?args[4]:"");
            case "pr"->wave.pr(args[1],args[2],Duration.ofMinutes(Long.parseLong(args[3])),args[4],args[5],args[6],
                new String(System.in.readNBytes(8192),StandardCharsets.UTF_8));
            case "revoke"->wave.revoke(UUID.fromString(args[1]));
            case "submit"->wave.submit(args[1],args[2],Duration.ofMinutes(Long.parseLong(args[3])),
                List.of(args).subList(4,args.length));
            case "plan"->{
                if(args.length!=5&&args.length!=6)throw new IllegalArgumentException(USAGE);
                wave.plan(args[1],args[2],Duration.ofMinutes(Long.parseLong(args[3])),
                    Template.valueOf(args[4]),args.length==6?args[5]:null);
            }
            case "replan"->{
                if(args.length!=7)throw new IllegalArgumentException(USAGE);
                var change=new Change(UUID.fromString(args[4]),Long.parseLong(args[2]),Long.parseLong(args[3]),
                    Cause.valueOf(args[5]),args[6]);
                System.out.println(json.writeValueAsString(wave.replan(args[1],change)));
            }
            case "report"->wave.report(args[1],args[2],Duration.ofMinutes(Long.parseLong(args[3])),LocalDate.now(ZoneOffset.UTC),
                new String(System.in.readNBytes(8192),StandardCharsets.UTF_8).lines().toList());
            case "status"->System.out.println(json.writeValueAsString(wave.status(args[1])));
            case "export"->System.out.println(json.writeValueAsString(wave.export(args[1])));
            case "cancel"->wave.cancel(args[1]);
            case "propose"->wave.propose(args[1],args[2],Duration.ofMinutes(Long.parseLong(args[3])),input());
            case "review"->System.out.println(json.writeValueAsString(wave.review(args[1],
                br.com.vinicius.orchestrator.domain.ReviewPolicy.Risk.valueOf(args[2]),args[3],Integer.parseInt(args[4]),Integer.parseInt(args[5]))));
            case "analyze"->System.out.println(wave.analyze(args[1],Wave.analysisRequest(input())).map(Enum::name).orElse("ADMITTED"));
            case "experience"->System.out.println(json.writeValueAsString(wave.experience(args[1])));
            case "invalidate"->{
                if(args.length!=3&&!(args.length==4&&args[3].equals("revogado")))throw new IllegalArgumentException(USAGE);
                System.out.println(wave.invalidateExperience(args[1],args[2],args.length==4));
            }
            case "tool-admit"->System.out.println(wave.admitTool(args[1],args[2]));
            case "tool-revoke"->wave.revokeTool(args[1]);
            case "tool-check"->System.out.println(wave.checkTool(args[1],args[2]).map(Enum::name).orElse("ADMITTED"));
            case "local-check"->System.out.println(json.writeValueAsString(Wave.localPreflight(input())));
            case "integration"->System.out.println(json.writeValueAsString(Wave.integrationBlockers(input())));
            case "overview"->System.out.println(json.writeValueAsString(wave.overview()));
            case "route"->System.out.println(json.writeValueAsString(wave.route(args[1])));
            case "recover"->System.out.println(wave.recover(Long.parseLong(args[1])));
            case "pause"->System.out.println(wave.pause(args[1]));
            case "resume"->System.out.println(wave.resume(args[1]));
            case "budget"->System.out.println(json.writeValueAsString(wave.budget(args[1])));
            default->{System.err.println(USAGE);System.exit(2);}
        }
    }
    private static String input() throws IOException {
        return new String(System.in.readNBytes(16_385),StandardCharsets.UTF_8);
    }
    private static String required(Map<String,String> env,String name){
        var v=env.get(name);
        if(v==null||v.isBlank())throw new IllegalStateException("variavel ausente: "+name);
        return v;
    }
    private static Loop identified(Loop loop,Optional<CapIdentity.Settings> cap){
        return cap.map(c->loop.identity(new CapIdentity(c))).orElse(loop);
    }
    private static int maxRunning(Map<String,String> env){
        return Integer.parseInt(env.getOrDefault("AO_MAX_RUNNING","0"));
    }
    private static void serve(Loop loop,Map<String,String> env,Wave wave) throws IOException, InterruptedException {
        var stop=new CountDownLatch(1);
        var done=new CountDownLatch(1);
        var lastPass=new long[]{0};
        var http=HttpServer.create(new InetSocketAddress(Integer.parseInt(env.getOrDefault("AO_PORT","8080"))),16);
        http.createContext("/healthz",x->{
            boolean ok;
            synchronized(lastPass){ok=lastPass[0]!=0&&System.nanoTime()-lastPass[0]<Duration.ofSeconds(150).toNanos();}
            respond(x,ok?200:503,ok?"ok\n":"sem passada recente\n");
        });
        http.createContext("/metrics",x->{
            var out=new StringBuilder("# TYPE ao_ticks_total counter\n");
            loop.ticks.forEach((k,v)->out.append("ao_ticks_total{outcome=\"").append(k).append("\"} ").append(v.sum()).append('\n'));
            out.append("# TYPE ao_errors_total counter\nao_errors_total ").append(loop.errors.sum()).append('\n');
            var o=wave.overview();
            out.append("# TYPE ao_goals gauge\n");
            o.goals().forEach((k,v)->out.append("ao_goals{state=\"").append(k).append("\"} ").append(v).append('\n'));
            out.append("# TYPE ao_tasks gauge\n");
            o.tasks().forEach((k,v)->out.append("ao_tasks{state=\"").append(k).append("\"} ").append(v).append('\n'));
            out.append("# TYPE ao_budget_units gauge\n");
            out.append("ao_budget_units{kind=\"limit\"} ").append(o.limitUnits()).append('\n');
            out.append("ao_budget_units{kind=\"reserved\"} ").append(o.reservedUnits()).append('\n');
            out.append("ao_budget_units{kind=\"spent\"} ").append(o.spentUnits()).append('\n');
            respond(x,200,out.toString());
        });
        http.start();
        // SIGTERM: termina a passada corrente antes de sair; o que sobrar é recuperado pelo lease.
        Runtime.getRuntime().addShutdownHook(new Thread(()->{
            stop.countDown();
            try{done.await(25,TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}
        }));
        try{
            do{
                boolean progressed=false;
                try{
                    progressed=loop.once();
                    synchronized(lastPass){lastPass[0]=System.nanoTime();}
                }catch(IllegalStateException e){
                    loop.errors.increment();
                    System.err.println("passada erro="+e.getMessage());
                }
                if(stop.await(progressed?0:1,TimeUnit.SECONDS))break;
            }while(true);
        }finally{http.stop(0);done.countDown();}
    }
    private static void respond(com.sun.net.httpserver.HttpExchange x,int code,String body) throws IOException {
        var bytes=body.getBytes(StandardCharsets.UTF_8);
        x.sendResponseHeaders(code,bytes.length);
        try(var out=x.getResponseBody()){out.write(bytes);}
    }
}
