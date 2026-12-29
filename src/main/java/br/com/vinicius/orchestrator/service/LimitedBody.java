package br.com.vinicius.orchestrator.service;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;

/** Limita os bytes antes de acumulá-los, inclusive em respostas sem Content-Length. */
final class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {
    private final HttpResponse.BodySubscriber<byte[]> delegate=HttpResponse.BodySubscribers.ofByteArray();
    private Flow.Subscription subscription;
    private int remaining;

    LimitedBody(int limit){remaining=limit;}

    @Override public CompletionStage<byte[]> getBody(){return delegate.getBody();}
    @Override public void onSubscribe(Flow.Subscription subscription){
        this.subscription=subscription;
        delegate.onSubscribe(subscription);
    }
    @Override public void onNext(List<ByteBuffer> buffers){
        for(var buffer:buffers){
            if(buffer.remaining()>remaining){
                subscription.cancel();
                delegate.onError(new IOException("resposta HTTP acima do limite"));
                return;
            }
            remaining-=buffer.remaining();
        }
        delegate.onNext(buffers);
    }
    @Override public void onError(Throwable error){delegate.onError(error);}
    @Override public void onComplete(){delegate.onComplete();}
}
