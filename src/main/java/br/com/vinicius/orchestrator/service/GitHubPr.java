package br.com.vinicius.orchestrator.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

/**
 * Abre um PR com um arquivo. Idempotente: a branch deriva do pedido e tudo é consultado
 * antes de criar. Não há chamada de merge, exclusão ou push na branch principal.
 */
final class GitHubPr {
    private final String api,token;
    private final HttpClient http;
    private final ObjectMapper json=new ObjectMapper();
    GitHubPr(String api,String token,String proxy){
        var uri=URI.create(api);
        if(!"https".equals(uri.getScheme())&&!("http".equals(uri.getScheme())&&"127.0.0.1".equals(uri.getHost())))
            throw new IllegalArgumentException("API do GitHub exige https");
        this.api=api;this.token=Objects.requireNonNull(token);
        var builder=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER);
        if(proxy!=null&&!proxy.isBlank()){
            var p=proxy.split(":",2);
            builder.proxy(ProxySelector.of(new InetSocketAddress(p[0],Integer.parseInt(p[1]))));
        }
        this.http=builder.build();
    }
    /** Retorna a URL do PR. Lança se não conseguir confirmar. */
    String open(PrRequest r,String digest,KeContext ke){
        var repo="/repos/"+r.repository();
        var branch="ao/"+digest.substring(0,16);
        var existing=find(r,repo,branch);
        if(existing!=null)return existing;
        var base=ok(get(repo)).get("default_branch").asString();
        if(get(repo+"/git/ref/heads/"+branch).status==404){
            var sha=ok(get(repo+"/git/ref/heads/"+base)).get("object").get("sha").asString();
            // 422: outra tentativa criou a branch entre a consulta e a criação.
            var created=send("POST",repo+"/git/refs",Map.of("ref","refs/heads/"+branch,"sha",sha));
            if(created.status!=201&&created.status!=422)throw failure(created);
        }
        var file=repo+"/contents/"+r.path();
        var current=get(file+"?ref="+branch);
        var encoded=Base64.getEncoder().encodeToString(r.content().getBytes(StandardCharsets.UTF_8));
        if(current.status!=200&&current.status!=404)throw failure(current);
        boolean same=current.status==200&&current.body.get("content").asString().replace("\n","").equals(encoded);
        if(!same){
            var put=new LinkedHashMap<String,Object>(Map.of("message",r.title(),"content",encoded,"branch",branch));
            if(current.status==200)put.put("sha",current.body.get("sha").asString());
            var written=send("PUT",file,put);
            if(written.status!=200&&written.status!=201)throw failure(written);
        }
        // Reconsultar a base também ao retomar uma branch existente.
        var context=ke==null?"":ke.note(r,()->ok(get(repo+"/git/ref/heads/"+base))
            .path("object").path("sha").asString(""));
        var pull=send("POST",repo+"/pulls",Map.of("title",r.title(),"head",branch,"base",base,
            "body","Aberto pelo Agent Orchestrator, objetivo `"+r.goal()+"`. Regras "+PrPolicy.VERSION+" aplicadas. Revisar antes do merge."+context));
        if(pull.status==201)return pull.body.get("html_url").asString();
        var again=find(r,repo,branch);
        if(again!=null)return again;
        throw failure(pull);
    }
    private String find(PrRequest r,String repo,String branch){
        var owner=r.repository().substring(0,r.repository().indexOf('/'));
        var list=ok(get(repo+"/pulls?state=all&head="+owner+":"+branch));
        return list.isEmpty()?null:list.get(0).get("html_url").asString();
    }
    private record Reply(int status,JsonNode body){}
    private static IllegalStateException failure(Reply r){return new IllegalStateException("github respondeu "+r.status);}
    private static JsonNode ok(Reply r){if(r.status!=200)throw failure(r);return r.body;}
    private Reply get(String path){return send("GET",path,null);}
    private Reply send(String method,String path,Object body){
        var request=HttpRequest.newBuilder(URI.create(api+path)).timeout(Duration.ofSeconds(5))
            .header("Authorization","Bearer "+token).header("Accept","application/vnd.github+json")
            .header("User-Agent","agent-orchestrator")
            .method(method,body==null?HttpRequest.BodyPublishers.noBody()
                :HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
        try{
            var response=http.send(request,HttpResponse.BodyHandlers.ofString());
            var text=response.body();
            return new Reply(response.statusCode(),text.isBlank()?null:json.readTree(text));
        }catch(IOException e){throw new IllegalStateException("github inacessivel",e);}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException("interrompido",e);}
    }
}
