package ru.mirea.flowershop.android.net;

import android.content.Context;
import java.util.UUID;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import ru.mirea.flowershop.android.BuildConfig;
import ru.mirea.flowershop.android.security.SecureTokenStorage;
import ru.mirea.flowershop.android.security.SessionManager;

public final class ApiClient {
    public final FlowerShopApi api;
    public final SessionManager sessions;

    public ApiClient(Context context) {
        OkHttpClient transport = new OkHttpClient.Builder()
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
                .addInterceptor(chain -> chain.proceed(chain.request().newBuilder()
                        .header("X-Correlation-ID", UUID.randomUUID().toString()).build()))
                .build();
        sessions = new SessionManager(new SecureTokenStorage(context), create(transport));
        api = create(transport.newBuilder()
                .addInterceptor(chain -> {
                    var access = sessions.access();
                    Request request = chain.request();
                    if (access != null) request = withToken(request.newBuilder()
                            .tag(SessionManager.Access.class, access).build(), access.token());
                    return chain.proceed(request);
                })
                .authenticator((route, response) -> {
                    var sent = response.request().tag(SessionManager.Access.class);
                    if (response.priorResponse() != null) {
                        if (!response.request().url().encodedPath().endsWith("/auth/change-password")) {
                            sessions.clearRejected(sent);
                        }
                        return null;
                    }
                    String token = sessions.refreshRejected(sent);
                    if (token == null) return null;
                    Request retry = response.request().newBuilder().tag(SessionManager.Access.class,
                            new SessionManager.Access(sent.generation(), token)).build();
                    return withToken(retry, token);
                }).build());
    }

    private static Request withToken(Request request, String token) {
        return request.newBuilder().header("Authorization", "Bearer " + token).build();
    }

    private static FlowerShopApi create(OkHttpClient client) {
        return new Retrofit.Builder().baseUrl(BuildConfig.API_BASE_URL).client(client)
                .addConverterFactory(GsonConverterFactory.create()).build().create(FlowerShopApi.class);
    }
}
