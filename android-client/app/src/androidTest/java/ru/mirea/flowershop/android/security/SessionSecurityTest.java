package ru.mirea.flowershop.android.security;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.security.NetworkSecurityPolicy;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.UUID;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.ResponseBody;
import org.junit.Test;
import org.junit.Assume;
import org.junit.runner.RunWith;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import ru.mirea.flowershop.android.net.FlowerShopApi;
import ru.mirea.flowershop.android.BuildConfig;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class SessionSecurityTest {
    @Test
    public void runningBackendIsReachableAndProtectsOrders() throws Exception {
        Assume.assumeTrue("Run with -Pandroid.testInstrumentationRunnerArguments.liveBackend=true",
                "true".equals(InstrumentationRegistry.getArguments().getString("liveBackend")));
        var client = new OkHttpClient();
        var apiUrl = okhttp3.HttpUrl.get(BuildConfig.API_BASE_URL);
        var request = new okhttp3.Request.Builder().url(apiUrl.resolve("/actuator/health")).build();
        try (var response = client.newCall(request).execute()) {
            assertEquals(200, response.code());
            assertEquals("UP", new org.json.JSONObject(response.body().string()).getString("status"));
        }
        var api = new Retrofit.Builder().baseUrl(apiUrl).client(client)
                .addConverterFactory(GsonConverterFactory.create()).build().create(FlowerShopApi.class);
        var orders = api.orders(java.util.Collections.emptyMap()).execute();
        try (var error = orders.errorBody()) {
            assertEquals(401, orders.code());
        }
    }

    @Test
    public void debugCleartextIsLimitedToExactDevelopmentHosts() {
        var policy = NetworkSecurityPolicy.getInstance();
        assertTrue(policy.isCleartextTrafficPermitted("10.0.2.2"));
        assertTrue(policy.isCleartextTrafficPermitted("127.0.0.1"));
        assertFalse(policy.isCleartextTrafficPermitted("example.test"));
        assertFalse(policy.isCleartextTrafficPermitted("sub.10.0.2.2"));
    }

    @Test
    public void refreshRotatesOnceAndLogoutClearsEncryptedStorage() throws Exception {
        Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String file = "session-security-test-" + UUID.randomUUID();
        SharedPreferences prefs = target.getSharedPreferences(file, Context.MODE_PRIVATE);
        var storage = new SecureTokenStorage(new ContextWrapper(target) {
            @Override public SharedPreferences getSharedPreferences(String name, int mode) {
                return prefs;
            }
        });
        var refreshes = new java.util.concurrent.atomic.AtomicInteger();
        var client = new OkHttpClient.Builder().addInterceptor(chain -> {
            String operation = chain.request().url().pathSegments().get(3);
            int revision = operation.equals("refresh") ? refreshes.incrementAndGet() : 0;
            String body = operation.equals("logout") ? "" : """
                    {"accessToken":"fake-access-%d","refreshToken":"fake-refresh-%d",
                    "user":{"id":"00000000-0000-0000-0000-000000000001","roles":["ADMIN"]}}
                    """.formatted(revision, revision);
            return new okhttp3.Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(operation.equals("logout") ? 204 : 200).message("OK")
                    .body(ResponseBody.create(body, MediaType.get("application/json"))).build();
        }).build();
        var api = new Retrofit.Builder().baseUrl("http://127.0.0.1/api/").client(client)
                .addConverterFactory(GsonConverterFactory.create()).build().create(FlowerShopApi.class);
        var session = new SessionManager(storage, api);
        var workers = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            session.login("synthetic@example.test", "synthetic-password");
            assertEquals("fake-refresh-0", storage.read());
            assertEquals(1, prefs.getAll().size());
            assertFalse(prefs.getAll().toString().contains("fake-"));
            var stale = session.access();
            var first = workers.submit(() -> session.refreshRejected(stale));
            var second = workers.submit(() -> session.refreshRejected(stale));
            assertEquals("fake-access-1", first.get(10, java.util.concurrent.TimeUnit.SECONDS));
            assertEquals("fake-access-1", second.get(10, java.util.concurrent.TimeUnit.SECONDS));
            assertEquals(1, refreshes.get());
            var restored = new SessionManager(storage, api);
            assertNotNull(restored.restore());
            assertEquals(2, refreshes.get());
            restored.logout();
            assertNull(restored.access());
            assertNull(storage.read());
            assertTrue(prefs.getAll().isEmpty());
        } finally {
            workers.shutdownNow();
            target.deleteSharedPreferences(file);
        }
    }
}
