package br.com.vinicius.orchestrator.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * AO-12: checkout descartável de um SHA exato, a partir de um repositório local. Sem hooks, sem configuração
 * do usuário, sem rede; recusa symlink e submódulo antes de materializar. Isola arquivos, não processos:
 * rede e recursos continuam a cargo do container. Nenhum executor usa esta classe ainda.
 */
public final class Workspace implements AutoCloseable {
    private final Path home,tree;
    private Workspace(Path home){this.home=home;this.tree=home.resolve("tree");}

    public static Workspace materialize(Path root,Path repository,String sha){
        if(sha==null||!sha.matches("[0-9a-f]{40}"))throw new IllegalArgumentException("SHA inválido");
        if(!Files.isDirectory(repository))throw new IllegalArgumentException("só repositório local");
        Workspace w;
        try{w=new Workspace(Files.createTempDirectory(root,"ao-ws-"));}
        catch(IOException e){throw new IllegalStateException("workspace não criado");}
        try{
            Files.createDirectory(w.tree);
            w.git("init","--quiet","--template=");
            w.git("fetch","--quiet","--no-tags","--depth=1",repository.toAbsolutePath().toUri().toString(),sha);
            for(var entry:w.git("ls-tree","-r","-z",sha).split("\0"))
                if(entry.startsWith("120000")||entry.startsWith("160000"))throw new IllegalStateException("symlink ou submódulo recusado");
            w.git("checkout","--quiet","--detach",sha);
            if(!w.git("rev-parse","HEAD").strip().equals(sha))throw new IllegalStateException("SHA divergente");
            return w;
        }catch(IOException e){w.close();throw new IllegalStateException("workspace não criado");}
        catch(RuntimeException e){w.close();throw e;}
    }
    /** Caminho dentro do checkout; recusa saída por caminho absoluto, ".." ou o diretório do Git. */
    public Path resolve(String relative){
        var path=tree.resolve(relative).normalize();
        if(!path.startsWith(tree)||path.equals(tree)||path.startsWith(tree.resolve(".git")))
            throw new IllegalArgumentException("fora do workspace");
        for(var p=path;!p.equals(tree);p=p.getParent())
            if(Files.isSymbolicLink(p))throw new IllegalArgumentException("fora do workspace");
        return path;
    }
    private String git(String... args){
        var command=new ArrayList<>(List.of("git","-c","core.hooksPath=/dev/null","-c","protocol.allow=never",
            "-c","protocol.file.allow=always","-c","uploadpack.allowAnySHA1InWant=true","-c","core.symlinks=false"));
        command.addAll(List.of(args));
        var builder=new ProcessBuilder(command).directory(tree.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD);
        var env=builder.environment();
        var path=env.get("PATH");
        env.clear();
        if(path!=null)env.put("PATH",path);
        env.put("HOME",home.toString());env.put("GIT_CONFIG_NOSYSTEM","1");env.put("GIT_CONFIG_GLOBAL","/dev/null");
        env.put("GIT_TERMINAL_PROMPT","0");
        try{
            var output=home.resolve("git.out");
            var process=builder.redirectOutput(output.toFile()).start();
            if(!process.waitFor(30,TimeUnit.SECONDS)){process.destroyForcibly();throw new IllegalStateException("git excedeu o prazo");}
            if(process.exitValue()!=0)throw new IllegalStateException("git falhou: "+args[0]);
            if(Files.size(output)>1_000_000)throw new IllegalStateException("repositório grande demais");
            return Files.readString(output,StandardCharsets.UTF_8);
        }catch(IOException e){throw new IllegalStateException("git indisponível");}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException("interrompido");}
    }
    /** Apaga somente o diretório criado por esta instância, sem seguir links. */
    @Override public void close(){
        if(!Files.exists(home))return;
        try(var walk=Files.walk(home)){
            for(var p:walk.sorted(Comparator.reverseOrder()).toList()){
                p.toFile().setWritable(true);
                Files.delete(p);
            }
        }catch(IOException e){throw new IllegalStateException("limpeza do workspace incompleta");}
    }
}
