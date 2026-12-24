package br.com.vinicius.orchestrator.service;

import tools.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** Pedido de PR: um arquivo Markdown na raiz ou em docs/. Regras fixas, iguais no envio e na execução. */
record PrRequest(String goal,String repository,String path,String title,String content){
    private static final Pattern GOAL=Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,95}");
    private static final Pattern REPOSITORY=Pattern.compile("[a-z0-9][a-z0-9_.-]{0,99}/[a-z0-9][a-z0-9_.-]{0,99}");
    private static final Pattern PATH=Pattern.compile("(docs/([A-Za-z0-9_-][A-Za-z0-9._-]*/)*)?[A-Za-z0-9_-][A-Za-z0-9._-]*\\.md");
    private static final ObjectMapper JSON=new ObjectMapper();
    PrRequest {
        if(goal==null||!GOAL.matcher(goal).matches())throw new IllegalArgumentException("objetivo invalido");
        if(repository==null||!REPOSITORY.matcher(repository).matches())throw new IllegalArgumentException("repositorio invalido");
        if(path==null||path.length()>200||!PATH.matcher(path).matches())throw new IllegalArgumentException("caminho fora da lista: .md na raiz ou em docs/");
        if(title==null||title.isBlank()||title.length()>120||title.contains("\n"))throw new IllegalArgumentException("titulo invalido");
        if(content==null||content.isEmpty())throw new IllegalArgumentException("conteudo vazio");
    }
    String body(){
        var body=JSON.writeValueAsString(this);
        if(body.getBytes(StandardCharsets.UTF_8).length>4096)throw new IllegalArgumentException("pedido acima de 4096 bytes");
        return body;
    }
    static PrRequest parse(String body){return JSON.readValue(body,PrRequest.class);}
}
