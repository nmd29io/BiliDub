package io.nmd29.wvttsbridge;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Claim a key once while work is in flight; followers share the result, never the owner lifecycle. */
final class SingleFlight<K,V> {
    static final class Claim<V> {
        final CompletableFuture<V> result;final boolean owner;
        Claim(CompletableFuture<V> result,boolean owner){this.result=result;this.owner=owner;}
    }
    private final Map<K,CompletableFuture<V>> pending=new HashMap<>();
    synchronized Claim<V> claim(K key){
        CompletableFuture<V> hit=pending.get(key);if(hit!=null)return new Claim<>(hit,false);
        CompletableFuture<V> fresh=new CompletableFuture<>();pending.put(key,fresh);return new Claim<>(fresh,true);
    }
    synchronized void finish(K key,Claim<V> claim,V value,Throwable error){
        if(!claim.owner||pending.get(key)!=claim.result)return;
        pending.remove(key);
        if(error==null)claim.result.complete(value);else claim.result.completeExceptionally(error);
    }
}
