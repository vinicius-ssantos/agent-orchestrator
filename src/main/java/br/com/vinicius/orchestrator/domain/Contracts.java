package br.com.vinicius.orchestrator.domain;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Pattern;

/** Contratos v1: dados solicitados nunca concedem autoridade. */
public final class Contracts {
    private Contracts() {}
    public static final int VERSION = 1;
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,95}");
    private static final Pattern REPO = Pattern.compile("[a-z0-9][a-z0-9_.-]{0,99}/[a-z0-9][a-z0-9_.-]{0,99}");
    private static final Pattern SHA = Pattern.compile("[0-9a-f]{40}");
    private static final Pattern HASH = Pattern.compile("[0-9a-f]{64}");

    static String id(String s) { return match(ID,s); }
    private static String match(Pattern p, String s) {
        if(s == null || !p.matcher(s).matches()) throw new IllegalArgumentException("identificador invalido");
        return s;
    }
    private static void schema(int v) { if(v != VERSION) throw new IllegalArgumentException("versao nao suportada"); }
    private static String bounded(String s, int max) {
        if(s == null || s.isBlank() || s.length() > max || s.indexOf(0) >= 0) throw new IllegalArgumentException("texto invalido");
        return s;
    }
    public enum Capability { READ, EDIT_WORKSPACE, RUN_TESTS }
    public enum GoalState { PLANNED, ACTIVE, PAUSED, CANCELLING, CANCELLED, COMPLETED, BLOCKED, FAILED }
    public enum TaskState { PLANNED, READY, ADMITTED, RUNNING, RECONCILING, VERIFYING, QUALIFIED, COMPLETED, BLOCKED, CANCELLING, CANCELLED, FAILED }
    public enum AttemptState { RUNNING, RECONCILING, VERIFYING, CANCELLED, FAILED, SETTLED }
    public record Source(String repository, String commitSha) {
        public Source { match(REPO, repository); match(SHA, commitSha); }
    }
    public record Goal(int schemaVersion, String goalId, String parentGoalId, String objective,
                       List<Source> sources, Set<Capability> requestedCapabilities,
                       List<String> acceptanceCriteria, String policyRef, String budgetRef, Instant deadline) {
        public Goal {
            schema(schemaVersion); id(goalId);
            if(parentGoalId != null) { id(parentGoalId); if(parentGoalId.equals(goalId)) throw new IllegalArgumentException("autoparent"); }
            bounded(objective,4096); id(policyRef); id(budgetRef); Objects.requireNonNull(deadline);
            sources = List.copyOf(sources); requestedCapabilities = Set.copyOf(requestedCapabilities);
            acceptanceCriteria = List.copyOf(acceptanceCriteria);
            if(sources.isEmpty() || sources.size()>32 || Set.copyOf(sources).size()!=sources.size()
                || requestedCapabilities.isEmpty() || acceptanceCriteria.isEmpty() || acceptanceCriteria.size()>32)
                throw new IllegalArgumentException("escopo/criterios invalidos");
            acceptanceCriteria.forEach(s -> bounded(s,512));
        }
    }
    public record Task(int schemaVersion, String taskId, Source source, String resourceId,
                       Set<String> dependencies, int priority, int maxAttempts) {
        public Task {
            schema(schemaVersion); id(taskId); id(resourceId); Objects.requireNonNull(source);
            dependencies = Collections.unmodifiableSet(new TreeSet<>(dependencies)); dependencies.forEach(Contracts::id);
            if(dependencies.contains(taskId) || dependencies.size()>32 || priority<0 || priority>100 || maxAttempts<1 || maxAttempts>5)
                throw new IllegalArgumentException("limites da tarefa");
        }
    }
    public record Plan(int schemaVersion, String goalId, long revision, List<Task> tasks) {
        public Plan {
            schema(schemaVersion); id(goalId); tasks = List.copyOf(tasks);
            if(revision<1 || tasks.isEmpty() || tasks.size()>256 || tasks.stream().map(Task::taskId).distinct().count()!=tasks.size())
                throw new IllegalArgumentException("plano invalido");
        }
    }
    public record Attempt(int schemaVersion, UUID attemptId, String goalId, String taskId, String workerId,
                          long fence, long version, AttemptState state, Instant leaseUntil) {
        public Attempt {
            schema(schemaVersion); Objects.requireNonNull(attemptId); id(goalId); id(taskId); id(workerId);
            if(fence<1 || version<0) throw new IllegalArgumentException("versao/fence");
            Objects.requireNonNull(state); Objects.requireNonNull(leaseUntil);
        }
    }
    /** Referência candidata, não aprovação de integração. */
    public record Evidence(int schemaVersion, UUID evidenceId, String taskId, Source source, String digest,
                           String verifierRef, boolean qualified) {
        public Evidence {
            schema(schemaVersion); Objects.requireNonNull(evidenceId); id(taskId); Objects.requireNonNull(source);
            match(HASH,digest); id(verifierRef);
        }
    }
    public record JournalEvent(int schemaVersion, UUID eventId, String goalId, long version,
                               GoalState previous, GoalState next, Instant occurredAt) {
        public JournalEvent {
            schema(schemaVersion); Objects.requireNonNull(eventId); id(goalId);
            if(version<1) throw new IllegalArgumentException("versao do evento");
            Objects.requireNonNull(previous); Objects.requireNonNull(next); Objects.requireNonNull(occurredAt);
        }
    }
}
