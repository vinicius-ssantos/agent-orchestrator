package br.com.vinicius.orchestrator.persistence;

/**
 * Quem é o worker, segundo uma autoridade externa (ADR 0012). Não autoriza nada:
 * só restringe os grants do AO ao principal verificado. Qualquer falha nega.
 */
@FunctionalInterface
public interface WorkerIdentity {
    /** Verifica agora e devolve o principal; lança exceção ou devolve null se não puder comprovar. */
    String verify();
}
