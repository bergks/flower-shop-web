package ru.mirea.flowershop.android;

import android.app.Application;
import ru.mirea.flowershop.android.net.ApiClient;

public final class FlowerShopApplication extends Application {
    private ApiClient client;

    @Override public void onCreate() {
        super.onCreate();
        client = new ApiClient(this);
    }

    public ApiClient client() { return client; }
}
