package ru.mirea.flowershop.android.net;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import okhttp3.MultipartBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.http.*;
import ru.mirea.flowershop.android.model.Admin.Account;
import ru.mirea.flowershop.android.model.Admin.CreateUser;
import ru.mirea.flowershop.android.model.Admin.Event;
import ru.mirea.flowershop.android.model.Admin.ResetPassword;
import ru.mirea.flowershop.android.model.Admin.UpdateUser;
import ru.mirea.flowershop.android.model.Analytics.Summary;
import ru.mirea.flowershop.android.model.AuthModels.*;
import ru.mirea.flowershop.android.model.Catalog.*;
import ru.mirea.flowershop.android.model.CsvImport.Mode;
import ru.mirea.flowershop.android.model.CsvImport.Result;
import ru.mirea.flowershop.android.model.Orders.*;

public interface FlowerShopApi {
    @Headers("X-Client-Type: NATIVE")
    @POST("auth/native/login")
    Call<Tokens> login(@Body Login body);

    @Headers("X-Client-Type: NATIVE")
    @POST("auth/native/refresh")
    Call<Tokens> refresh(@Body Refresh body);

    @Headers("X-Client-Type: NATIVE")
    @POST("auth/native/logout")
    Call<Void> logout(@Body Refresh body);

    @GET("auth/me")
    Call<User> me();

    @POST("auth/change-password")
    Call<Void> changePassword(@Body ChangePassword body);

    @GET("orders")
    Call<Page<Order>> orders(@QueryMap Map<String, String> filters);

    @GET("orders/{id}")
    Call<Order> order(@Path("id") UUID id);

    @POST("orders")
    Call<Order> createOrder(@Body Create body);

    @PUT("orders/{id}")
    Call<Order> updateOrder(@Path("id") UUID id, @Body Update body);

    @DELETE("orders/{id}")
    Call<Order> archive(@Path("id") UUID id, @Query("version") long version);

    @POST("orders/{id}/restore")
    Call<Order> restore(@Path("id") UUID id, @Query("version") long version);

    @DELETE("orders/{id}/permanent")
    Call<Void> deleteOrder(@Path("id") UUID id, @Query("version") long version);

    @GET("orders/{id}/notes")
    Call<List<Note>> notes(@Path("id") UUID id);

    @POST("orders/{id}/notes")
    Call<Note> createNote(@Path("id") UUID id, @Body WriteNote body);

    @PUT("orders/{id}/notes/{noteId}")
    Call<Note> updateNote(@Path("id") UUID id, @Path("noteId") UUID noteId, @Body WriteNote body);

    @DELETE("orders/{id}/notes/{noteId}")
    Call<Void> deleteNote(@Path("id") UUID id, @Path("noteId") UUID noteId);

    @GET("orders/{id}/tags")
    Call<Tags> tags(@Path("id") UUID id);

    @POST("orders/{id}/tags")
    Call<Tags> addTag(@Path("id") UUID id, @Body ChangeTag body);

    @DELETE("orders/{id}/tags")
    Call<Tags> removeTag(@Path("id") UUID id, @Query("tag") String tag, @Query("version") long version);

    @POST("orders/bulk")
    Call<BulkResult> bulk(@Body BulkRequest body);

    @Streaming
    @GET("orders/export")
    Call<ResponseBody> exportOrders(@QueryMap Map<String, String> filters);

    @Multipart
    @POST("orders/import/preview")
    Call<Result> preview(@Part MultipartBody.Part file, @Query("mode") Mode mode);

    @Multipart
    @POST("orders/import/apply")
    Call<Result> apply(@Part MultipartBody.Part file, @Query("mode") Mode mode);

    @GET("customers")
    Call<List<Customer>> customers();

    @GET("customers/{id}")
    Call<Customer> customer(@Path("id") UUID id);

    @POST("customers")
    Call<Customer> createCustomer(@Body CustomerRequest body);

    @PUT("customers/{id}")
    Call<Customer> updateCustomer(@Path("id") UUID id, @Body CustomerRequest body);

    @POST("customers/{id}/{action}")
    Call<Customer> setCustomerActive(@Path("id") UUID id, @Path("action") String action);

    @GET("bouquets")
    Call<List<Bouquet>> bouquets();

    @GET("bouquets/{id}")
    Call<Bouquet> bouquet(@Path("id") UUID id);

    @POST("bouquets")
    Call<Bouquet> createBouquet(@Body BouquetRequest body);

    @PUT("bouquets/{id}")
    Call<Bouquet> updateBouquet(@Path("id") UUID id, @Body BouquetRequest body);

    @POST("bouquets/{id}/{action}")
    Call<Bouquet> setBouquetActive(@Path("id") UUID id, @Path("action") String action);

    @GET("analytics/summary")
    Call<Summary> analytics();

    @GET("admin/users")
    Call<Page<Account>> users(@QueryMap Map<String, String> filters);

    @GET("admin/users/{id}")
    Call<Account> user(@Path("id") UUID id);

    @POST("admin/users")
    Call<Account> createUser(@Body CreateUser body);

    @PUT("admin/users/{id}")
    Call<Account> updateUser(@Path("id") UUID id, @Body UpdateUser body);

    @POST("admin/users/{id}/reset-password")
    Call<Void> resetPassword(@Path("id") UUID id, @Body ResetPassword body);

    @GET("admin/audit")
    Call<Page<Event>> audit(@QueryMap Map<String, String> filters);
}
