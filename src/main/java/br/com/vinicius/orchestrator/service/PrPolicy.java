package br.com.vinicius.orchestrator.service;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Regras locais antes de abrir um PR. Substituem o AES enquanto ele não publica regras
 * executáveis; não são integração com ele. A mensagem nunca repete o texto recusado.
 */
final class PrPolicy {
    static final String VERSION="pr-regras-v1";
    /** Arquivos que mandam em agentes ou em segurança: só mudam por mão humana. */
    private static final Set<String> PROTECTED=Set.of("agents.md","claude.md","security.md");
    private static final List<Pattern> SECRETS=List.of(
        Pattern.compile("github_pat_[A-Za-z0-9_]{20,}"),
        Pattern.compile("gh[pousr]_[A-Za-z0-9]{30,}"),
        Pattern.compile("(?<![A-Za-z0-9])sk-[A-Za-z0-9_-]{20,}"),
        Pattern.compile("(?<![A-Z0-9])AKIA[0-9A-Z]{16}(?![A-Z0-9])"),
        Pattern.compile("xox[abprs]-[A-Za-z0-9-]{10,}"),
        Pattern.compile("-----BEGIN [A-Z ]*PRIVATE KEY( BLOCK)?-----"),
        Pattern.compile("eyJ[A-Za-z0-9_-]{10,}\\.eyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}"));
    private PrPolicy(){}
    static void refuseSecrets(String text){
        if(SECRETS.stream().anyMatch(p->p.matcher(text).find()))
            throw new IllegalArgumentException("regra "+VERSION+": parece conter segredo");
    }
    static void check(PrRequest r){
        var name=r.path().substring(r.path().lastIndexOf('/')+1).toLowerCase(Locale.ROOT);
        if(PROTECTED.contains(name))throw new IllegalArgumentException("regra "+VERSION+": arquivo protegido");
        for(var text:List.of(r.title(),r.content(),r.path(),r.goal()))refuseSecrets(text);
    }
}
