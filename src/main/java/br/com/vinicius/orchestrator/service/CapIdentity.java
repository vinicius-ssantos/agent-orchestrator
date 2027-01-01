package br.com.vinicius.orchestrator.service;

import br.com.vinicius.orchestrator.persistence.WorkerIdentity;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.security.cert.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.*;
import java.util.*;
import javax.net.ssl.*;
import tools.jackson.databind.ObjectMapper;

/**
 * Prova a identidade do worker no broker do CAP (ADR 0012): mTLS e asserção EdDSA de uso único,
 * presas ao certificado e ao corpo. Usa {@code identity.verify}, que não lê nada nem consome orçamento
 * e exige uma tarefa que a liste. Só HTTP 200 com o principal esperado comprova. Desligado: nenhum processo do serviço o configura ainda.
 */
public final class CapIdentity implements WorkerIdentity {
    public record Settings(URI broker,Path ca,Path certificate,Path tlsKey,Path signingKey,
                           String issuer,String subject,String audience,String task) {}

    private static final List<String> VARIABLES=List.of("AO_CAP_URL","AO_CAP_CA","AO_CAP_CERT","AO_CAP_TLS_KEY",
        "AO_CAP_SIGNING_KEY","AO_CAP_ISSUER","AO_CAP_SUBJECT","AO_CAP_AUDIENCE","AO_CAP_TASK");
    /** Nenhuma variável: modo de laboratório. Configuração pela metade é erro, nunca desliga a verificação. */
    public static Optional<Settings> fromEnv(Map<String,String> env){
        var missing=VARIABLES.stream().filter(n->env.getOrDefault(n,"").isBlank()).toList();
        if(missing.size()==VARIABLES.size())return Optional.empty();
        if(!missing.isEmpty())throw new IllegalStateException("configuração do CAP incompleta: "+String.join(",",missing));
        return Optional.of(new Settings(URI.create(env.get("AO_CAP_URL")),Path.of(env.get("AO_CAP_CA")),
            Path.of(env.get("AO_CAP_CERT")),Path.of(env.get("AO_CAP_TLS_KEY")),Path.of(env.get("AO_CAP_SIGNING_KEY")),
            env.get("AO_CAP_ISSUER"),env.get("AO_CAP_SUBJECT"),env.get("AO_CAP_AUDIENCE"),env.get("AO_CAP_TASK")));
    }

    private static final ObjectMapper JSON=new ObjectMapper();
    private static final Base64.Encoder B64=Base64.getUrlEncoder().withoutPadding();
    private final Settings settings;
    private final Clock clock;

    public CapIdentity(Settings settings){this(settings,Clock.systemUTC());}
    CapIdentity(Settings settings,Clock clock){
        this.settings=Objects.requireNonNull(settings);this.clock=Objects.requireNonNull(clock);
        if(!"https".equals(settings.broker().getScheme()))throw new IllegalArgumentException("broker exige https");
    }

    @Override public String verify(){
        try{
            byte[] body=JSON.writeValueAsBytes(Map.of("operation","identity.verify"));
            var certificate=certificate(settings.certificate());
            var request=HttpRequest.newBuilder(settings.broker().resolve("/v1/operations")).timeout(Duration.ofSeconds(20))
                .header("Authorization","Bearer "+assertion(body,certificate)).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(body)).build();
            try(var client=HttpClient.newBuilder().sslContext(tls(certificate)).connectTimeout(Duration.ofSeconds(5))
                    .proxy(HttpClient.Builder.NO_PROXY).followRedirects(HttpClient.Redirect.NEVER).build()){
                var response=client.send(request,HttpResponse.BodyHandlers.ofByteArray());
                if(response.statusCode()!=200)
                    throw new IllegalStateException("CAP recusou a identidade: HTTP "+response.statusCode());
                if(!settings.subject().equals(JSON.readTree(response.body()).path("principal").asString("")))
                    throw new IllegalStateException("CAP respondeu outro principal");
            }
            return settings.subject();
        }catch(InterruptedException e){
            Thread.currentThread().interrupt();
            throw new IllegalStateException("identidade não comprovada");
        }catch(java.io.IOException|GeneralSecurityException e){
            // Sem a mensagem da causa: ela pode citar caminhos de chave.
            throw new IllegalStateException("CAP indisponível ou credencial ilegível: "+e.getClass().getSimpleName());
        }
    }

    private String assertion(byte[] body,X509Certificate certificate) throws java.io.IOException,GeneralSecurityException{
        long now=clock.instant().getEpochSecond();
        var claims=new LinkedHashMap<String,Object>();
        claims.put("iss",settings.issuer());claims.put("sub",settings.subject());claims.put("aud",settings.audience());
        claims.put("iat",now);claims.put("exp",now+60);claims.put("jti",UUID.randomUUID().toString());
        claims.put("task",settings.task());claims.put("req",HexFormat.of().formatHex(sha256(body)));
        claims.put("cnf",Map.of("x5t#S256",B64.encodeToString(sha256(certificate.getEncoded()))));
        String input=B64.encodeToString(JSON.writeValueAsBytes(Map.of("alg","EdDSA","typ","cap-workload+jwt")))
            +"."+B64.encodeToString(JSON.writeValueAsBytes(claims));
        var signer=Signature.getInstance("Ed25519");
        signer.initSign(privateKey(settings.signingKey(),"Ed25519"));
        signer.update(input.getBytes(StandardCharsets.US_ASCII));
        return input+"."+B64.encodeToString(signer.sign());
    }

    private SSLContext tls(X509Certificate certificate) throws java.io.IOException,GeneralSecurityException{
        var trusted=KeyStore.getInstance("PKCS12");trusted.load(null,null);
        trusted.setCertificateEntry("cap-ca",certificate(settings.ca()));
        var trust=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());trust.init(trusted);
        var own=KeyStore.getInstance("PKCS12");own.load(null,null);
        // Senha só do keystore em memória, exigida pela API.
        char[] memory="memory".toCharArray();
        own.setKeyEntry("worker",privateKey(settings.tlsKey(),"EC"),memory,new java.security.cert.Certificate[]{certificate});
        var keys=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());keys.init(own,memory);
        var context=SSLContext.getInstance("TLSv1.3");
        context.init(keys.getKeyManagers(),trust.getTrustManagers(),null);
        return context;
    }

    private static byte[] sha256(byte[] data) throws NoSuchAlgorithmException{
        return MessageDigest.getInstance("SHA-256").digest(data);
    }
    private static X509Certificate certificate(Path file) throws java.io.IOException,CertificateException{
        return (X509Certificate)CertificateFactory.getInstance("X.509")
            .generateCertificate(new ByteArrayInputStream(Files.readAllBytes(file)));
    }
    /** PKCS#8 em PEM, sem senha: Ed25519 para a asserção, EC para o mTLS. */
    private static PrivateKey privateKey(Path file,String algorithm) throws java.io.IOException,GeneralSecurityException{
        String base64=Files.readString(file).replaceAll("-----[A-Z ]+-----|\\s","");
        return KeyFactory.getInstance(algorithm).generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
    }
}
