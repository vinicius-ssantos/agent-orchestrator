package br.com.vinicius.orchestrator.service;

import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class WorkspaceTest {
    @TempDir Path temp;
    private Path repository;

    private String git(String... args) throws Exception{
        var command=new ArrayList<>(List.of("git","-c","user.name=AO Fixture","-c","user.email=ao-fixture@example.invalid",
            "-c","commit.gpgSign=false"));
        command.addAll(List.of(args));
        var process=new ProcessBuilder(command).directory(repository.toFile()).start();
        var out=new String(process.getInputStream().readAllBytes());
        assertEquals(0,process.waitFor(),String.join(" ",args));
        return out.strip();
    }
    private String commit() throws Exception{
        repository=Files.createDirectory(temp.resolve("repo"));
        git("init","--quiet","--template=");
        Files.writeString(repository.resolve("a.txt"),"fixture");
        git("add","a.txt");git("commit","--quiet","-m","fixture");
        return git("rev-parse","HEAD");
    }
    @Test void materializesTheExactShaRefusesEscapesAndCleansOnlyItsOwnDirectory() throws Exception{
        var sha=commit();
        var root=Files.createDirectory(temp.resolve("root"));
        var keep=Files.writeString(root.resolve("keep"),"x");
        try(var w=Workspace.materialize(root,repository,sha)){
            assertEquals("fixture",Files.readString(w.resolve("a.txt")));
            for(var bad:List.of("../keep","/etc/passwd",".git/config","."))
                assertThrows(IllegalArgumentException.class,()->w.resolve(bad),bad);
        }
        try(var left=Files.list(root)){assertEquals(List.of(keep),left.toList());}
    }
    @Test void checkRunnerOnlyAnswersWhenTheFileMatchesAtThatSha() throws Exception{
        var sha=commit();
        var root=Files.createDirectory(temp.resolve("root"));
        var runner=new WorkspaceCheck(root,repository);
        var ok=(sha+"\na.txt\n"+Wave.sha256("fixture".getBytes())).getBytes();
        assertEquals(Wave.sha256(ok),runner.hash(ok));
        var other=(sha+"\na.txt\n"+"0".repeat(64)).getBytes();
        assertThrows(IllegalStateException.class,()->runner.hash(other));
        assertThrows(IllegalArgumentException.class,()->runner.hash("x".getBytes()));
        try(var left=Files.list(root)){assertEquals(0,left.count());}
    }
    @Test void localCheckCommandParsesStrictlyAndReportsRefusals(){
        var digest="b".repeat(64);
        var json="{\"model\":{\"digest\":\""+digest+"\",\"ramBytes\":10,\"vramBytes\":0,\"qualifiedLevel\":1},"
            +"\"host\":{\"installedDigest\":\""+digest+"\",\"freeRamBytes\":9,\"freeVramBytes\":0},\"requiredLevel\":1}";
        assertEquals(Set.of(br.com.vinicius.orchestrator.domain.LocalPreflight.Refusal.RAM),Wave.localPreflight(json));
        assertThrows(IllegalArgumentException.class,()->Wave.localPreflight(json.replace(":9,",":-1,")));
    }
    @Test void refusesSymlinksUnknownShaAndRemoteSourcesWithoutLeftovers() throws Exception{
        commit();
        var blob=git("hash-object","-w","a.txt");
        git("update-index","--add","--cacheinfo","120000,"+blob+",escape");
        git("commit","--quiet","-m","link");
        var root=Files.createDirectory(temp.resolve("root"));
        var linked=git("rev-parse","HEAD");
        assertThrows(IllegalStateException.class,()->Workspace.materialize(root,repository,linked));
        assertThrows(IllegalStateException.class,()->Workspace.materialize(root,repository,"0".repeat(40)));
        assertThrows(IllegalArgumentException.class,()->Workspace.materialize(root,Path.of("https://example.invalid/r"),linked));
        try(var left=Files.list(root)){assertEquals(0,left.count());}
    }
}
