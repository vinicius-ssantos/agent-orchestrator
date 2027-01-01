package br.com.vinicius.orchestrator.service;

import br.com.vinicius.orchestrator.persistence.LocalHashExecutor.HashRunner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/**
 * AO-12: runner local somente de leitura. A entrada são três linhas (SHA, caminho, SHA-256 esperado).
 * O repositório e a raiz são escolhidos pelo processo, nunca pelo pedido. Só devolve o hash da entrada
 * depois de conferir o arquivo no checkout isolado; divergência falha e o executor registra UNKNOWN.
 */
public final class WorkspaceCheck implements HashRunner {
    private static final int MAX_FILE=1_000_000;
    private final Path root,repository;
    public WorkspaceCheck(Path root,Path repository){this.root=root;this.repository=repository;}

    @Override public String hash(byte[] input){
        var lines=new String(input,StandardCharsets.UTF_8).split("\n",-1);
        if(lines.length!=3||!lines[2].matches("[0-9a-f]{64}"))throw new IllegalArgumentException("pedido inválido");
        try(var workspace=Workspace.materialize(root,repository,lines[0])){
            var file=workspace.resolve(lines[1]);
            if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>MAX_FILE
                ||!Wave.sha256(Files.readAllBytes(file)).equals(lines[2]))throw new IllegalStateException("conteúdo divergente");
            return Wave.sha256(input);
        }catch(IOException e){throw new IllegalStateException("leitura falhou");}
    }
}
