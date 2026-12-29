package br.com.vinicius.orchestrator.service;

import tools.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;
import java.util.concurrent.TimeUnit;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Consumidor do contrato v1 do Knowledge Engine (POST /api/v1/tarefa/contexto). Só anexa
 * ao PR referências para o revisor: nunca o conteúdo, que não é confiável, e nunca uma ordem.
 * Qualquer falha vira uma frase no PR; não impede nem autoriza nada.
 */
final class KeContext {
    private static final int MAX_BYTES=16_384;
    private static final Set<String> USABLE=Set.of("COMPLETE","INSUFFICIENT_EVIDENCE","BUDGET_EXHAUSTED");
    private static final Set<String> FAILURES=Set.of("DENIED","STALE","UNAVAILABLE","INVALID_REQUEST");
    private static final Pattern SAFE_PATH=Pattern.compile("[A-Za-z0-9._/ -]{1,200}");
    private final URI endpoint;
    private final String token,repository,commit,generation;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).followRedirects(HttpClient.Redirect.NEVER).build();
    private final ObjectMapper json=new ObjectMapper();

    KeContext(String url,String token,String repository,String commit,String generation){
        var base=URI.create(url);
        var host=base.getHost();
        boolean internal=host!=null&&(host.equals("127.0.0.1")||host.endsWith(".svc.cluster.local"));
        if(!"https".equals(base.getScheme())&&!("http".equals(base.getScheme())&&internal))
            throw new IllegalArgumentException("KE exige https, loopback ou servico interno");
        if(host==null||base.getUserInfo()!=null||base.getQuery()!=null||base.getFragment()!=null)
            throw new IllegalArgumentException("URL do KE invalida");
        if(!token.matches("[A-Za-z0-9._~-]{32,256}")||!commit.matches("[0-9a-f]{40}")
                ||!generation.matches("[0-9a-f]{64}")||repository.contains("..")
                ||!repository.matches("[a-z0-9][a-z0-9._-]{0,99}/[a-z0-9][a-z0-9._-]{0,99}"))
            throw new IllegalArgumentException("credencial ou escopo KE v1 invalido");
        this.endpoint=URI.create(url.replaceFirst("/+$","")+"/api/v1/tarefa/contexto");
        this.token=Objects.requireNonNull(token);this.repository=Objects.requireNonNull(repository);
        this.commit=Objects.requireNonNull(commit);this.generation=Objects.requireNonNull(generation);
    }
    /** Desligado sem AO_KE_URL; com URL e configuração incompleta, o processo não sobe. */
    static KeContext fromEnv(Map<String,String> env){
        var url=env.get("AO_KE_URL");
        if(url==null||url.isBlank())return null;
        for(var name:List.of("AO_KE_TOKEN","AO_KE_REPOSITORY","AO_KE_COMMIT","AO_KE_GENERATION"))
            if(env.get(name)==null||env.get(name).isBlank())throw new IllegalStateException("variavel ausente: "+name);
        return new KeContext(url,env.get("AO_KE_TOKEN"),env.get("AO_KE_REPOSITORY"),env.get("AO_KE_COMMIT"),env.get("AO_KE_GENERATION"));
    }
    /** Trecho para o corpo do PR; vazio quando o pedido é de outro repositório. */
    String note(PrRequest r,Supplier<String> baseSha){
        if(!repository.equals(r.repository()))return "";
        var head="\n\nKnowledge Engine (contrato v1): ";
        try{
            if(!commit.equals(baseSha.get()))return head+"sem contexto (STALE).";
            var task=r.goal().length()<=64?r.goal():Wave.sha256(r.goal().getBytes(StandardCharsets.UTF_8));
            var body=json.writeValueAsString(Map.of("schemaVersion",1,
                "tarefaRef",task,"tipo","REVIEW",
                "objetivo",r.title(),"repositorio",repository,"commitSha",commit,"geracao",generation,
                "modo","lexical","maxBytes",MAX_BYTES,"prazoMs",2_000));
            var request=HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(3))
                .header("Authorization","Bearer "+token).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            // No Java 21 o timeout da requisição pode terminar nos cabeçalhos.
            var pending=http.sendAsync(request,info->new LimitedBody(MAX_BYTES));
            HttpResponse<byte[]> response;
            try{response=pending.get(3,TimeUnit.SECONDS);}
            finally{if(!pending.isDone())pending.cancel(true);}
            var pack=json.readTree(response.body());
            var status=pack.path("status").asString("");
            if(response.statusCode()!=200)return head+"sem contexto ("+(FAILURES.contains(status)?status:"UNAVAILABLE")+").";
            // Resposta de outra revisão não é evidência deste escopo.
            if(!USABLE.contains(status)||!pack.path("schemaVersion").isInt()||pack.path("schemaVersion").asInt()!=1
                    ||!repository.equals(pack.path("repositorio").asString(""))
                    ||!task.equals(pack.path("tarefaRef").asString(""))||!pack.path("evidencias").isArray()
                    ||!commit.equals(pack.path("commitSha").asString(""))
                    ||!generation.equals(pack.path("geracao").asString("")))return head+"sem contexto (resposta fora do contrato).";
            var out=new StringBuilder(head).append(status).append(" na revisão `").append(commit,0,Math.min(12,commit.length()))
                .append("`. Referências não confiáveis, para conferir:");
            int listed=0;
            for(var e:pack.path("evidencias")){
                if(listed==10)break;
                var path=e.path("caminho").asString("");
                var start=e.path("linhaInicio");
                var end=e.path("linhaFim");
                if(!e.path("caminho").isString()||!SAFE_PATH.matcher(path).matches()
                        ||Arrays.stream(path.split("/",-1)).anyMatch(part->part.isBlank()||part.equals(".")
                            ||part.equals("..")||part.equalsIgnoreCase(".git"))
                        ||!start.isInt()||!end.isInt()||start.asInt()<1||end.asInt()<start.asInt())continue;
                out.append("\n- `").append(path).append(':').append(start.asInt()).append('-').append(end.asInt()).append('`');
                listed++;
            }
            if(listed==0)out.append(" nenhuma.");
            return out.toString();
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException("interrompido",e);}
        catch(Exception e){if(Thread.currentThread().isInterrupted())throw new IllegalStateException("interrompido",e);return head+"sem contexto (UNAVAILABLE).";}
    }
}
