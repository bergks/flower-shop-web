package ru.mirea.flowershop.android.net;

import com.google.gson.Gson;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.UUID;
import okhttp3.MediaType;
import okhttp3.ResponseBody;
import okio.Buffer;
import org.junit.Test;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import ru.mirea.flowershop.android.model.AuthModels.Login;
import ru.mirea.flowershop.android.model.Orders.Order;

import static org.junit.Assert.*;
import static ru.mirea.flowershop.android.model.Orders.Category.HIGH;
import static ru.mirea.flowershop.android.model.Orders.Status.IN_DELIVERY;

public class FlowerShopApiTest {
    private final Gson gson = new Gson();
    private final FlowerShopApi api = new Retrofit.Builder().baseUrl("http://127.0.0.1:8080/api/")
            .addConverterFactory(GsonConverterFactory.create(gson)).validateEagerly(true).build()
            .create(FlowerShopApi.class);

    @Test public void nativeLoginUsesAnExplicitClientTypeAndJson() throws IOException {
        var request = api.login(new Login("sample@example.test", "synthetic-password")).request();
        assertEquals("POST", request.method());
        assertEquals("/api/auth/native/login", request.url().encodedPath());
        assertEquals("NATIVE", request.header("X-Client-Type"));
        assertNull(request.header("Cookie"));
        var body = new Buffer();
        request.body().writeTo(body);
        assertEquals("sample@example.test", gson.fromJson(body.readUtf8(), Login.class).email());
    }

    @Test public void keepsOrderMoneyAndSendsTagAndVersionAsDeleteQueryParameters() {
        UUID id = UUID.fromString("00000000-0000-0000-0000-000000000001");
        var order = gson.fromJson("""
                {"id":"00000000-0000-0000-0000-000000000001","status":"IN_DELIVERY",
                 "totalPrice":5000.01,"amountCategory":"HIGH","version":12}
                """, Order.class);
        assertEquals(id, order.id());
        assertEquals(new BigDecimal("5000.01"), order.totalPrice());
        assertEquals(IN_DELIVERY, order.status());
        assertEquals(HIGH, order.amountCategory());
        var request = api.removeTag(id, "срочно", order.version()).request();
        assertEquals("DELETE", request.method());
        assertEquals("/api/orders/" + id + "/tags", request.url().encodedPath());
        assertEquals("срочно", request.url().queryParameter("tag"));
        assertEquals("12", request.url().queryParameter("version"));
        assertNull(request.body());
    }

    @Test public void preservesVersionConflictAndCorrelationId() {
        var response = Response.error(409, ResponseBody.create("""
                {"code":"VERSION_CONFLICT","message":"Order version is stale",
                 "fieldErrors":{},"correlationId":"test-correlation"}
                """, MediaType.get("application/json")));
        var error = assertThrows(ApiFailure.class, () -> ApiFailure.requireSuccess(response));
        assertEquals(409, error.status);
        assertEquals("VERSION_CONFLICT", error.code);
        assertEquals("test-correlation", error.correlationId);
    }
}
