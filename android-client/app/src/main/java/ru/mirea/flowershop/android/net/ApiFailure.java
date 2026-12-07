package ru.mirea.flowershop.android.net;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import java.io.IOException;
import okhttp3.ResponseBody;
import retrofit2.Response;

public final class ApiFailure extends IOException {
    public final int status;
    public final String code;
    public final String correlationId;
    public final JsonElement fieldErrors;

    private ApiFailure(int status, Details details) {
        super(details == null || details.message == null ? "HTTP " + status : details.message);
        this.status = status;
        code = details == null ? null : details.code;
        correlationId = details == null ? null : details.correlationId;
        fieldErrors = details == null ? null : details.fieldErrors;
    }

    public static <T> T requireSuccess(Response<T> response) throws IOException {
        if (response.isSuccessful()) return response.body();
        Details details = null;
        try (ResponseBody error = response.errorBody()) {
            if (error != null) details = new Gson().fromJson(error.charStream(), Details.class);
        } catch (RuntimeException ignored) {
            // HTTP status remains available for non-JSON responses.
        }
        throw new ApiFailure(response.code(), details);
    }

    private record Details(String code, String message, String correlationId, JsonElement fieldErrors) {}
}
