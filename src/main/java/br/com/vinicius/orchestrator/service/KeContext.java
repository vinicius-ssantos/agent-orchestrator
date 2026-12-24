package br.com.vinicius.orchestrator.service;

import tools.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Consumidor do contrato v1 do Knowledge Engine (POST /api/v1/tarefa/contexto). Só anexa
 * ao PR referências para o revisor: nunca o conteúdo, que não é confiável, e nunca uma ordem.
 * Qualquer falha vira uma frase no PR; não impede nem autoriza nada.
 */
final class KeContext {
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
        this.endpoint=URI.create(url+"/api/v1/tarefa/contexto");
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
    String note(PrRequest r){
        if(!repository.equals(r.repository()))return "";
        var head="\n\nKnowledge Engine (contrato v1): ";
        try{
            var body=json.writeValueAsString(Map.of("schemaVersion",1,
                "tarefaRef",r.goal().substring(0,Math.min(64,r.goal().length())),"tipo","REVIEW",
                "objetivo",r.title(),"repositorio",repository,"commitSha",commit,"geracao",generation,
                "modo","lexical","maxBytes",16_384,"prazoMs",2_000));
            var request=HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(3))
                .header("Authorization","Bearer "+token).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            var response=http.send(request,HttpResponse.BodyHandlers.ofString());
            var pack=json.readTree(response.body());
            var status=pack.path("status").asString("");
            if(response.statusCode()!=200)return head+"sem contexto ("+(FAILURES.contains(status)?status:"UNAVAILABLE")+").";
            // Resposta de outra revisão não é evidência deste escopo.
            if(!USABLE.contains(status)||!commit.equals(pack.path("commitSha").asString(""))
                    ||!generation.equals(pack.path("geracao").asString("")))return head+"sem contexto (resposta fora do contrato).";
            var out=new StringBuilder(head).append(status).append(" na revisão `").append(commit,0,Math.min(12,commit.length()))
                .append("`. Referências não confiáveis, para conferir:");
            int listed=0;
            for(var e:pack.path("evidencias")){
                var path=e.path("caminho").asString("");
                if(listed==10||!SAFE_PATH.matcher(path).matches())continue;
                out.append("\n- `").append(path).append(':').append(e.path("linhaInicio").asInt()).append('-').append(e.path("linhaFim").asInt()).append('`');
                listed++;
            }
            if(listed==0)out.append(" nenhuma.");
            return out.toString();
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException("interrompido",e);}
        catch(Exception e){return head+"sem contexto (UNAVAILABLE).";}
    }
}
