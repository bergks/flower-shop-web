package ru.mirea.flowershop.android.security;

import java.io.IOException;
import java.util.UUID;
import retrofit2.Response;
import ru.mirea.flowershop.android.model.AuthModels.*;
import ru.mirea.flowershop.android.net.ApiFailure;
import ru.mirea.flowershop.android.net.FlowerShopApi;

public final class SessionManager {
    private final SecureTokenStorage storage;
    private final FlowerShopApi auth;
    private volatile Session current;

    public record Access(UUID generation, String token) {
        @Override public String toString() { return "Access[redacted]"; }
    }

    private record Session(UUID generation, Tokens tokens) {}

    public SessionManager(SecureTokenStorage storage, FlowerShopApi auth) {
        this.storage = storage;
        this.auth = auth;
    }

    public Access access() {
        Session snapshot = current;
        return snapshot == null ? null : new Access(snapshot.generation(), snapshot.tokens().accessToken());
    }

    public User user() {
        Session snapshot = current;
        return snapshot == null ? null : snapshot.tokens().user();
    }

    public synchronized User login(String email, String password) throws IOException {
        return install(ApiFailure.requireSuccess(auth.login(new Login(email, password)).execute()), UUID.randomUUID()).user();
    }

    public synchronized User restore() throws IOException {
        if (current == null) refresh(storage.read(), UUID.randomUUID());
        return user();
    }

    public synchronized String refreshRejected(Access rejected) throws IOException {
        if (current == null || rejected == null || !current.generation().equals(rejected.generation())) return null;
        if (!current.tokens().accessToken().equals(rejected.token())) return current.tokens().accessToken();
        Tokens tokens = refresh(current.tokens().refreshToken(), current.generation());
        return tokens == null ? null : tokens.accessToken();
    }

    public synchronized void logout() throws IOException {
        String token = current == null ? storage.read() : current.tokens().refreshToken();
        clear();
        if (token != null) ApiFailure.requireSuccess(auth.logout(new Refresh(token)).execute());
    }

    public synchronized void clear() throws IOException {
        current = null;
        storage.clear();
    }

    public synchronized void clearRejected(Access rejected) throws IOException {
        if (rejected != null && rejected.equals(access())) clear();
    }

    private Tokens refresh(String token, UUID generation) throws IOException {
        if (token == null) return null;
        Response<Tokens> response = auth.refresh(new Refresh(token)).execute();
        if (response.code() == 401) {
            if (response.errorBody() != null) response.errorBody().close();
            clear();
            return null;
        }
        return install(ApiFailure.requireSuccess(response), generation);
    }

    private Tokens install(Tokens tokens, UUID generation) throws IOException {
        if (tokens == null || tokens.accessToken() == null || tokens.refreshToken() == null || tokens.user() == null) {
            throw new IOException("Invalid token response");
        }
        try {
            storage.write(tokens.refreshToken());
        } catch (IOException failure) {
            current = null;
            throw failure;
        }
        current = new Session(generation, tokens);
        return tokens;
    }
}
