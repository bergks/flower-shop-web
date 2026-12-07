package ru.mirea.flowershop.android.ui;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.net.Uri;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import com.google.android.material.materialswitch.MaterialSwitch;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import java.io.IOException;
import java.math.BigDecimal;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import retrofit2.Call;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import ru.mirea.flowershop.android.FlowerShopApplication;
import ru.mirea.flowershop.android.R;
import ru.mirea.flowershop.android.model.Admin.Account;
import ru.mirea.flowershop.android.model.Admin.CreateUser;
import ru.mirea.flowershop.android.model.Admin.Event;
import ru.mirea.flowershop.android.model.Admin.ResetPassword;
import ru.mirea.flowershop.android.model.Admin.UpdateUser;
import ru.mirea.flowershop.android.model.AuthModels.ChangePassword;
import ru.mirea.flowershop.android.model.AuthModels.Role;
import ru.mirea.flowershop.android.model.Catalog.Bouquet;
import ru.mirea.flowershop.android.model.Catalog.BouquetRequest;
import ru.mirea.flowershop.android.model.Catalog.Customer;
import ru.mirea.flowershop.android.model.Catalog.CustomerRequest;
import ru.mirea.flowershop.android.model.CsvImport.Mode;
import ru.mirea.flowershop.android.model.CsvImport.Result;
import ru.mirea.flowershop.android.model.Orders.ChangeTag;
import ru.mirea.flowershop.android.model.Orders.BulkItem;
import ru.mirea.flowershop.android.model.Orders.BulkRequest;
import ru.mirea.flowershop.android.model.Orders.Operation;
import ru.mirea.flowershop.android.model.Orders.Create;
import ru.mirea.flowershop.android.model.Orders.Order;
import ru.mirea.flowershop.android.model.Orders.Status;
import ru.mirea.flowershop.android.model.Orders.Update;
import ru.mirea.flowershop.android.model.Orders.WriteNote;
import ru.mirea.flowershop.android.net.ApiClient;
import ru.mirea.flowershop.android.net.ApiFailure;
import ru.mirea.flowershop.android.ui.adapter.AuditAdapter;
import ru.mirea.flowershop.android.ui.adapter.OrderAdapter;
import ru.mirea.flowershop.android.util.OrderFormatter;
import ru.mirea.flowershop.android.util.PasswordValidator;

public final class MainActivity extends AppCompatActivity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private ApiClient client;
    private LinearLayout content;
    private MaterialToolbar title;
    private TextView error;
    private View progress;
    private String screen = "menu";
    private String search = "";
    private UUID orderId;
    private int page;
    private int revision;
    private boolean archived;
    private boolean busy;
    private Runnable backAction;
    private Button bulkAction;
    private Button clearSelection;
    private final Map<String, String> orderFilters = new LinkedHashMap<>();
    private final Map<UUID, BulkItem> selectedOrders = new LinkedHashMap<>();
    private Mode importMode = Mode.CREATE_ONLY;
    private String adminSearch = "";
    private int adminPage;
    private final Map<String, String> adminFilters = new LinkedHashMap<>();
    private final androidx.activity.result.ActivityResultLauncher<String[]> importPicker =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null && client.sessions.user() != null && client.sessions.user().canWriteOrders()) previewCsv(uri);
            });
    private final androidx.activity.result.ActivityResultLauncher<String> exportPicker =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("text/csv"), uri -> {
                if (uri != null && client.sessions.user() != null) exportCsv(uri);
            });

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        View root = findViewById(R.id.root);
        int padding = root.getPaddingTop();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            var bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            view.setPadding(padding + bars.left, padding + bars.top, padding + bars.right, padding + bars.bottom);
            return insets;
        });
        client = ((FlowerShopApplication) getApplication()).client();
        title = findViewById(R.id.title);
        error = findViewById(R.id.error);
        content = findViewById(R.id.content);
        progress = findViewById(R.id.progress);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (backAction == null) finish();
                else backAction.run();
            }
        });
        if (state != null) {
            screen = state.getString("screen", "menu");
            search = state.getString("search", "");
            page = state.getInt("page");
            archived = state.getBoolean("archived");
            importMode = Mode.valueOf(state.getString("importMode", Mode.CREATE_ONLY.name()));
            adminSearch = state.getString("adminSearch", "");
            adminPage = state.getInt("adminPage");
            Bundle savedFilters = state.getBundle("filters");
            if (savedFilters != null) for (String key : savedFilters.keySet()) orderFilters.put(key, savedFilters.getString(key));
            Bundle savedAdmin = state.getBundle("adminFilters");
            if (savedAdmin != null) for (String key : savedAdmin.keySet()) adminFilters.put(key, savedAdmin.getString(key));
            String id = state.getString("orderId");
            if (id != null) orderId = UUID.fromString(id);
        }
        restore();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("screen", screen);
        state.putString("search", search);
        state.putInt("page", page);
        state.putBoolean("archived", archived);
        state.putString("importMode", importMode.name());
        state.putString("adminSearch", adminSearch);
        state.putInt("adminPage", adminPage);
        Bundle savedFilters = new Bundle();
        orderFilters.forEach(savedFilters::putString);
        state.putBundle("filters", savedFilters);
        Bundle savedAdmin = new Bundle();
        adminFilters.forEach(savedAdmin::putString);
        state.putBundle("adminFilters", savedAdmin);
        if (orderId != null) state.putString("orderId", orderId.toString());
    }

    @Override protected void onDestroy() {
        revision++;
        uiHandler.removeCallbacksAndMessages(null);
        worker.shutdownNow();
        super.onDestroy();
    }

    private void restore() {
        show("Flower Shop CRM");
        run(client.sessions::restore, user -> resumeScreen(), failure -> {
            button(content, getString(R.string.ui_), this::restore);
            button(content, getString(R.string.ui_pereyti_ko_vkhodu), this::login);
            showError(failure);
        });
    }

    private void resumeScreen() {
        var user = client.sessions.user();
        if (user == null) {
            login();
        } else if (user.mustChangePassword()) {
            password(true);
        } else {
            switch (screen) {
                case "orders" -> orders();
                case "order" -> details(orderId);
                case "customers" -> catalog(false);
                case "bouquets" -> catalog(true);
                case "analytics" -> analytics();
                case "users", "audit" -> {
                    if (user.admin()) adminList(screen.equals("audit")); else menu();
                }
                default -> menu();
            }
        }
    }

    private void login() {
        screen = "login";
        selectedOrders.clear();
        orderFilters.clear();
        adminFilters.clear();
        page = 0;
        search = "";
        archived = false;
        show(getString(R.string.title_sign_in));
        View form = getLayoutInflater().inflate(R.layout.view_login, content, false);
        content.addView(form);
        EditText email = form.findViewById(R.id.login_email);
        EditText password = form.findViewById(R.id.login_password);
        TextInputLayout emailField = form.findViewById(R.id.login_email_field);
        TextInputLayout passwordField = form.findViewById(R.id.login_password_field);
        View submit = form.findViewById(R.id.login_submit);
        submit.setOnClickListener(view -> {
            String address = email.getText().toString().trim();
            String value = password.getText().toString();
            boolean emailValid = address.length() <= 150 && android.util.Patterns.EMAIL_ADDRESS.matcher(address).matches();
            emailField.setError(emailValid ? null : getString(R.string.error_invalid_email));
            passwordField.setError(value.isEmpty() ? getString(R.string.error_missing_password) : null);
            if (!emailValid || value.isEmpty()) {
                return;
            }
            run(() -> client.sessions.login(address, value), user -> {
                password.setText("");
                resumeScreen();
            }, this::showError);
        });
        password.setOnEditorActionListener((view, action, event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_DONE) return false;
            submit.performClick();
            return true;
        });
    }

    private void menu() {
        screen = "menu";
        show("Flower Shop CRM");
        LinearLayout links = scroll();
        var user = client.sessions.user();
        label(links, user.fullName() + " · " + user.email());
        label(links, user.roles().stream().map(Role::label).collect(java.util.stream.Collectors.joining(", ")));
        button(links, getString(R.string.ui_zakazy), this::orders);
        button(links, getString(R.string.ui_klienty), () -> catalog(false));
        button(links, getString(R.string.ui_bukety), () -> catalog(true));
        button(links, getString(R.string.ui_analitika), this::analytics);
        if (user.admin()) {
            button(links, getString(R.string.ui_polxzovateli), () -> openAdmin(false));
            button(links, getString(R.string.ui_zhurnal_audita), () -> openAdmin(true));
        }
        button(links, getString(R.string.ui_smenitx_parolx), () -> password(false));
        button(links, getString(R.string.ui_vyyti), this::logout);
    }

    private void password(boolean mandatory) {
        show(mandatory ? getString(R.string.ui_smena_vremennogo_parolya) : getString(R.string.ui_smena_parolya));
        backAction = mandatory ? this::logout : this::menu;
        LinearLayout form = scroll();
        EditText old = secret(form, getString(R.string.ui_tekushchiy_parolx));
        EditText next = secret(form, getString(R.string.ui_novyy_parolx));
        EditText confirm = secret(form, getString(R.string.ui_povtorite_novyy_parolx));
        button(form, getString(R.string.ui_sokhranitx), () -> {
            String previous = old.getText().toString();
            String replacement = next.getText().toString();
            if (previous.isEmpty() || !PasswordValidator.accepts(replacement)
                    || replacement.equals(previous) || !replacement.contentEquals(confirm.getText())) {
                error(getString(R.string.ui_proverxte_tekushchiy_parolx_i_podtverzhdenie_novyy));
                return;
            }
            run(() -> {
                ApiFailure.requireSuccess(client.api.changePassword(new ChangePassword(previous, replacement)).execute());
                client.sessions.clear();
                return null;
            }, ignored -> login(), this::showError);
        });
        button(form, mandatory ? getString(R.string.ui_vyyti) : getString(R.string.ui_nazad), mandatory ? this::logout : this::menu);
    }

    private void logout() {
        run(() -> {
            client.sessions.logout();
            return null;
        }, ignored -> login(), failure -> {
            login();
            showError(failure);
        });
    }

    private void orders() {
        screen = "orders";
        show(archived ? getString(R.string.ui_arkhiv_zakazov) : getString(R.string.ui_zakazy));
        backAction = this::menu;
        button(content, getString(R.string.ui_glavnoe_menyu), this::menu);
        if (!archived && client.sessions.user().canWriteOrders()) button(content, getString(R.string.ui_sozdatx_zakaz), () -> orderForm(null));
        EditText input = field(content, getString(R.string.ui_poisk_zakaza), InputType.TYPE_CLASS_TEXT);
        input.setText(search);
        LinearLayout controls = new LinearLayout(this);
        content.addView(controls);
        button(controls, archived ? getString(R.string.ui_aktivnye) : getString(R.string.ui_arkhiv), () -> {
            archived = !archived;
            selectedOrders.clear();
            page = 0;
            orders();
        });
        LinearLayout tools = new LinearLayout(this);
        content.addView(tools);
        button(tools, orderFilters.isEmpty() ? getString(R.string.ui_filxtry) : getString(R.string.ui_filxtry_2) + orderFilters.size() + ")", this::filters);
        button(tools, getString(R.string.ui_eksport), () -> exportPicker.launch("orders.csv"));
        if (client.sessions.user().canWriteOrders()) {
            button(tools, getString(R.string.ui_import), this::chooseImport);
            LinearLayout bulkControls = new LinearLayout(this);
            content.addView(bulkControls);
            bulkAction = button(bulkControls, "", this::chooseBulk);
            clearSelection = button(bulkControls, getString(R.string.ui_clear_selection), () -> {
                selectedOrders.clear();
                orders();
            });
            refreshSelectionControls();
        }
        SwipeRefreshLayout refresh = new SwipeRefreshLayout(this);
        RecyclerView list = new RecyclerView(this);
        list.setLayoutManager(new LinearLayoutManager(this));
        refresh.addView(list);
        content.addView(refresh, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        content.addView(footer);
        refresh.setOnRefreshListener(() -> loadOrders(list, refresh, footer));
        Runnable queuedSearch = () -> loadOrders(list, refresh, footer);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                search = value.toString().trim();
                page = 0;
                revision++;
                selectedOrders.clear();
                refreshSelectionControls();
                uiHandler.removeCallbacks(queuedSearch);
                uiHandler.postDelayed(queuedSearch, 350);
            }
            @Override public void afterTextChanged(Editable value) {}
        });
        loadOrders(list, refresh, footer);
    }

    private void loadOrders(RecyclerView list, SwipeRefreshLayout refresh, LinearLayout footer) {
        revision++;
        busy = false;
        Map<String, String> filters = currentFilters();
        filters.put("page", Integer.toString(page));
        run(() -> ApiFailure.requireSuccess(client.api.orders(filters).execute()), result -> {
            refresh.setRefreshing(false);
            if (page > 0 && page >= result.totalPages()) {
                page = Math.max(0, result.totalPages() - 1);
                loadOrders(list, refresh, footer);
                return;
            }
            list.setAdapter(new OrderAdapter(result.content(), order -> details(order.id()),
                    client.sessions.user().canWriteOrders() ? order -> toggleSelected(order, list) : null,
                    selectedOrders.keySet()));
            footer.removeAllViews();
            if (result.content().isEmpty()) label(footer, getString(R.string.ui_zakazy_ne_naydeny));
            label(footer, getString(R.string.ui_stranitsa) + (page + 1) + getString(R.string.ui_iz) + Math.max(1, result.totalPages())
                    + getString(R.string.ui_naydeno) + result.totalElements());
            LinearLayout pages = new LinearLayout(this);
            footer.addView(pages);
            if (page > 0) button(pages, getString(R.string.ui_nazad), () -> { page--; loadOrders(list, refresh, footer); });
            if (page + 1 < result.totalPages()) button(pages, getString(R.string.ui_vperyod), () -> { page++; loadOrders(list, refresh, footer); });
        }, failure -> {
            refresh.setRefreshing(false);
            if (client.sessions.user() == null) login();
            showError(failure);
        });
    }

    private Map<String, String> currentFilters() {
        Map<String, String> filters = new LinkedHashMap<>(orderFilters);
        filters.put("archived", Boolean.toString(archived));
        if (!search.isEmpty()) filters.put("search", search);
        return filters;
    }

    private void filters() {
        show(getString(R.string.ui_filxtry_zakazov));
        backAction = this::orders;
        LinearLayout form = scroll();
        button(form, getString(R.string.ui_nazad), this::orders);
        run(() -> new OrderChoices(ApiFailure.requireSuccess(client.api.customers().execute()),
                        ApiFailure.requireSuccess(client.api.bouquets().execute())),
                choices -> renderFilters(form, choices), this::showError);
    }

    private void renderFilters(LinearLayout form, OrderChoices choices) {
        Map<String, String> customers = new LinkedHashMap<>();
        Map<String, String> bouquets = new LinkedHashMap<>();
        customers.put(getString(R.string.ui_vse_klienty), "");
        bouquets.put(getString(R.string.ui_vse_bukety), "");
        choices.customers().forEach(c -> customers.put(c.fullName() + " · " + c.email(), c.id().toString()));
        choices.bouquets().forEach(b -> bouquets.put(b.name(), b.id().toString()));
        Map<String, Selection<String>> selectors = new LinkedHashMap<>();
        selectors.put("customerId", selection(form, getString(R.string.ui_klient), customers, orderFilters.get("customerId")));
        selectors.put("bouquetId", selection(form, getString(R.string.ui_buket), bouquets, orderFilters.get("bouquetId")));
        Map<String, String> statuses = new LinkedHashMap<>();
        statuses.put(getString(R.string.ui_lyuboy_status), "");
        for (Status status : Status.values()) statuses.put(OrderFormatter.status(status), status.name());
        selectors.put("status", selection(form, getString(R.string.ui_status), statuses, orderFilters.get("status")));
        selectors.put("paid", selection(form, getString(R.string.ui_oplata), Map.of(getString(R.string.ui_lyubaya), "", getString(R.string.ui_oplachen), "true",
                getString(R.string.ui_ne_oplachen), "false"), orderFilters.get("paid")));
        selectors.put("amountCategory", selection(form, getString(R.string.ui_tsenovaya_kategoriya),
                Map.of(getString(R.string.ui_lyubaya), "", getString(R.string.ui_nizkaya), "LOW", getString(R.string.ui_srednyaya), "MEDIUM", getString(R.string.ui_vysokaya), "HIGH"),
                orderFilters.get("amountCategory")));
        selectors.put("priceOperator", selection(form, getString(R.string.ui_sravnenie_summy),
                Map.of(getString(R.string.ui_ravno), "EQ", getString(R.string.ui_bolxshe), "GT", getString(R.string.ui_ne_menxshe), "GTE", getString(R.string.ui_menxshe), "LT", getString(R.string.ui_ne_bolxshe), "LTE"),
                orderFilters.get("priceOperator")));
        selectors.put("sort", selection(form, getString(R.string.ui_sortirovka), Map.of(
                getString(R.string.ui_snachala_novye), "orderDate,desc", getString(R.string.ui_snachala_starye), "orderDate,asc",
                getString(R.string.ui_summa_po_vozrastaniyu), "totalPrice,asc", getString(R.string.ui_summa_po_ubyvaniyu), "totalPrice,desc",
                getString(R.string.ui_klient_a_ya), "customerName,asc", getString(R.string.ui_klient_ya_a), "customerName,desc"),
                orderFilters.get("sort")));
        Map<String, EditText> fields = new LinkedHashMap<>();
        fields.put("tag", field(form, getString(R.string.ui_teg), InputType.TYPE_CLASS_TEXT));
        fields.put("priceValue", field(form, getString(R.string.ui_summa), InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL));
        fields.put("dateFrom", dateField(form, getString(R.string.ui_data_s), orderFilters.get("dateFrom")));
        fields.put("dateTo", dateField(form, getString(R.string.ui_data_po), orderFilters.get("dateTo")));
        fields.forEach((key, view) -> view.setText(orderFilters.get(key)));
        button(form, getString(R.string.ui_primenitx), () -> {
            Map<String, String> next = new LinkedHashMap<>();
            selectors.forEach((key, selected) -> {
                if (selected.value != null && !selected.value.isEmpty()) next.put(key, selected.value);
            });
            fields.forEach((key, view) -> { if (!value(view).isEmpty()) next.put(key, value(view)); });
            if (next.containsKey("priceOperator") && !next.containsKey("priceValue")) {
                error(getString(R.string.ui_vvedite_summu_dlya_sravneniya));
                return;
            }
            if (next.containsKey("priceValue")) {
                try {
                    var amount = new BigDecimal(next.get("priceValue").replace(',', '.'));
                    if (amount.signum() < 0 || amount.scale() > 2 || amount.precision() - amount.scale() > 8) {
                        error(getString(R.string.ui_vvedite_polozhitelxnuyu_summu_ili_nolx_do));
                        return;
                    }
                    next.put("priceValue", amount.toPlainString());
                    next.putIfAbsent("priceOperator", "EQ");
                } catch (NumberFormatException invalid) {
                    error(getString(R.string.ui_vvedite_korrektnuyu_summu));
                    return;
                }
            }
            if (next.containsKey("dateFrom") && next.containsKey("dateTo")
                    && next.get("dateFrom").compareTo(next.get("dateTo")) > 0) {
                error(getString(R.string.ui_nachalo_perioda_dolzhno_predshestvovatx_kontsu));
                return;
            }
            orderFilters.clear();
            orderFilters.putAll(next);
            page = 0;
            orders();
        });
        button(form, getString(R.string.ui_sbrositx), () -> { orderFilters.clear(); page = 0; orders(); });
    }

    private void toggleSelected(Order order, RecyclerView list) {
        if (selectedOrders.remove(order.id()) == null) {
            if (selectedOrders.size() == 100) {
                error(getString(R.string.ui_mozhno_vybratx_do_100_zakazov));
                return;
            }
            selectedOrders.put(order.id(), new BulkItem(order.id(), order.version()));
        }
        if (list.getAdapter() instanceof OrderAdapter adapter) adapter.selectionChanged(order.id());
        refreshSelectionControls();
    }

    private void refreshSelectionControls() {
        if (bulkAction != null) bulkAction.setText(getString(R.string.ui_bulk_action_count, selectedOrders.size()));
        if (clearSelection != null) clearSelection.setVisibility(selectedOrders.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void chooseBulk() {
        if (selectedOrders.isEmpty()) {
            error(getString(R.string.ui_uderzhivayte_stroku_zakaza_chtoby_vybratx_eyo));
            return;
        }
        show(getString(R.string.ui_massovaya_operatsiya));
        backAction = this::orders;
        LinearLayout form = scroll();
        button(form, getString(R.string.ui_nazad), this::orders);
        Map<String, Operation> operations = new LinkedHashMap<>();
        operations.put(getString(R.string.ui_arkhivirovatx), Operation.ARCHIVE);
        operations.put(getString(R.string.ui_vosstanovitx), Operation.RESTORE);
        operations.put(getString(R.string.ui_izmenitx_status), Operation.CHANGE_STATUS);
        operations.put(getString(R.string.ui_dobavitx_teg), Operation.ADD_TAG);
        operations.put(getString(R.string.ui_udalitx_teg), Operation.REMOVE_TAG);
        var operation = selection(form, getString(R.string.ui_operatsiya), operations, null);
        Map<String, Status> statuses = new LinkedHashMap<>();
        for (Status status : Status.values()) statuses.put(OrderFormatter.status(status), status);
        var status = selection(form, getString(R.string.ui_novyy_status), statuses, null);
        EditText tag = field(form, getString(R.string.ui_teg), InputType.TYPE_CLASS_TEXT);
        button(form, getString(R.string.ui_vypolnitx), () -> {
            Operation op = operation.value;
            boolean usesTag = op == Operation.ADD_TAG || op == Operation.REMOVE_TAG;
            if (op == null || (op == Operation.CHANGE_STATUS && status.value == null)
                    || (usesTag && (value(tag).isEmpty() || value(tag).length() > 50))) {
                error(getString(R.string.ui_ukazhite_operatsiyu_i_eyo_parametry));
                return;
            }
            var payload = new BulkRequest(op, List.copyOf(selectedOrders.values()),
                    op == Operation.CHANGE_STATUS ? status.value : null, usesTag ? value(tag) : null);
            confirm(getString(R.string.ui_vypolnitx_operatsiyu_dlya) + selectedOrders.size() + getString(R.string.ui_zakazov), () ->
                    request(client.api.bulk(payload), result -> {
                        selectedOrders.clear();
                        show(getString(R.string.ui_rezulxtat_massovoy_operatsii));
                        backAction = this::orders;
                        LinearLayout report = scroll();
                        button(report, getString(R.string.ui_k_zakazam), this::orders);
                        label(report, getString(R.string.ui_bulk_result, result.total(), result.succeeded(), result.failed()));
                        result.results().forEach(row -> {
                            if (!row.success()) label(report, row.id() + " · " + row.message());
                        });
                    }));
        });
    }

    private void chooseImport() {
        new MaterialAlertDialogBuilder(this).setTitle(getString(R.string.ui_rezhim_importa)).setItems(
                new String[]{getString(R.string.ui_tolxko_sozdanie), getString(R.string.ui_sozdanie_i_obnovlenie)}, (dialog, option) -> {
                    importMode = option == 0 ? Mode.CREATE_ONLY : Mode.UPSERT;
                    importPicker.launch(new String[]{"text/*", "application/csv", "application/octet-stream"});
                }).show();
    }

    private void previewCsv(Uri source) {
        final int max = 5 * 1024 * 1024;
        Mode mode = importMode;
        run(() -> {
            try (InputStream stream = getContentResolver().openInputStream(source)) {
                if (stream == null) throw new LocalFailure(getString(R.string.ui_fayl_nedostupen));
                var buffer = new java.io.ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                int count;
                while ((count = stream.read(chunk)) != -1) {
                    if (buffer.size() + count > max) throw new LocalFailure(getString(R.string.ui_fayl_bolxshe_5_mb));
                    buffer.write(chunk, 0, count);
                }
                return MultipartBody.Part.createFormData("file", "orders.csv",
                        RequestBody.create(buffer.toByteArray(), MediaType.get("text/csv")));
            }
        }, file -> request(client.api.preview(file, mode),
                result -> csvReport(result, file, mode)), this::showError);
    }

    private void csvReport(Result result, MultipartBody.Part previewed, Mode mode) {
        show(previewed == null ? getString(R.string.ui_rezulxtat_importa) : getString(R.string.ui_predvaritelxnaya_proverka));
        backAction = this::orders;
        LinearLayout report = scroll();
        button(report, getString(R.string.ui_k_zakazam), this::orders);
        int failures = result.failed();
        int total = result.total();
        label(report, getString(R.string.ui_strok) + total + getString(R.string.ui_korrektnykh) + (total - failures)
                + getString(R.string.ui_sozdanie) + result.created()
                + getString(R.string.ui_obnovlenie) + result.updated() + getString(R.string.ui_oshibok) + failures);
        if (previewed != null && failures > 0) button(report, getString(R.string.ui_vybratx_ispravlennyy_fayl), this::chooseImport);
        if (previewed != null && failures == 0 && total > 0) {
            button(report, getString(R.string.ui_primenitx_import), () -> confirm(getString(R.string.ui_zagruzitx_proverennyy_csv),
                    () -> request(client.api.apply(previewed, mode), applied -> csvReport(applied, null, mode))));
        }
        for (var row : result.rows()) {
            String action = switch (row.action()) {
                case CREATE -> getString(R.string.ui_sozdanie_2);
                case UPDATE -> getString(R.string.ui_obnovlenie_2);
                case ERROR -> getString(R.string.ui_oshibka);
            };
            label(report, getString(R.string.ui_stroka) + row.row() + " · " + action
                    + (row.orderNumber() == null ? "" : " · " + row.orderNumber()));
            for (var issue : row.errors()) {
                label(report, issue.field() + " · " + issue.message());
            }
        }
    }

    private void exportCsv(Uri destination) {
        Map<String, String> filters = currentFilters();
        run(() -> {
            try (var body = ApiFailure.requireSuccess(client.api.exportOrders(filters).execute());
                 OutputStream output = getContentResolver().openOutputStream(destination, "wt")) {
                if (body == null || output == null) throw new LocalFailure(getString(R.string.ui_fayl_nedostupen));
                try (InputStream input = body.byteStream()) {
                    byte[] bytes = new byte[8192];
                    int count;
                    while ((count = input.read(bytes)) != -1) output.write(bytes, 0, count);
                }
            }
            return null;
        }, ignored -> Snackbar.make(content, getString(R.string.ui_csv_sokhranyon), Snackbar.LENGTH_SHORT).show(),
                this::showError);
    }

    private void details(UUID id) {
        screen = "order";
        orderId = id;
        show(getString(R.string.ui_kartochka_zakaza));
        backAction = this::orders;
        LinearLayout body = scroll();
        button(body, getString(R.string.ui_k_spisku_zakazov), this::orders);
        request(client.api.order(id), order -> {
            label(body, OrderFormatter.summary(order));
            label(body, getString(R.string.ui_dostavka) + (order.deliveryDate() == null ? "—" : order.deliveryDate())
                    + getString(R.string.ui_sozdan) + order.createdAt() + getString(R.string.ui_izmenyon) + order.updatedAt());
            if (order.description() != null) label(body, order.description());
            if (client.sessions.user().canWriteOrders()) {
                if (!order.archived() && order.status() != null) button(body, getString(R.string.ui_redaktirovatx), () -> orderForm(order));
                if (order.archived() || finished(order)) button(body, order.archived() ? getString(R.string.ui_vosstanovitx) : getString(R.string.ui_arkhivirovatx), () ->
                        confirm(order.archived() ? getString(R.string.ui_vosstanovitx_zakaz) : getString(R.string.ui_arkhivirovatx_zakaz), () ->
                                request(order.archived() ? client.api.restore(id, order.version())
                                        : client.api.archive(id, order.version()), changed -> orders())));
            }
            if (order.archived() && client.sessions.user().admin()) {
                button(body, getString(R.string.ui_udalitx_okonchatelxno), () -> confirm(getString(R.string.ui_okonchatelxno_udalitx_zakaz),
                        () -> request(client.api.deleteOrder(id, order.version()), ignored -> orders())));
            }
            button(body, getString(R.string.ui_zametki), () -> notes(order));
            button(body, getString(R.string.ui_tegi), () -> tags(order));
        });
    }

    private void orderForm(Order order) {
        show(order == null ? getString(R.string.ui_novyy_zakaz) : getString(R.string.ui_redaktirovanie_zakaza));
        backAction = order == null ? this::orders : () -> details(order.id());
        LinearLayout form = scroll();
        button(form, getString(R.string.ui_nazad), () -> { if (order == null) orders(); else details(order.id()); });
        if (order != null && finished(order)) {
            label(form, getString(R.string.ui_dlya_zavershyonnogo_zakaza_dostupno_izmenenie_oplaty));
            MaterialSwitch paid = toggle(form, getString(R.string.ui_oplachen), order.paid());
            button(form, getString(R.string.ui_sokhranitx), () -> request(client.api.updateOrder(order.id(),
                    new Update(order.customerId(), order.bouquetId(), order.quantity(), order.orderDate(),
                            order.deliveryDate(), order.description(), order.status(), paid.isChecked(), order.version())),
                    saved -> details(saved.id())));
            return;
        }
        run(() -> new OrderChoices(ApiFailure.requireSuccess(client.api.customers().execute()),
                        ApiFailure.requireSuccess(client.api.bouquets().execute())),
                choices -> renderOrderForm(form, order, choices), this::showError);
    }

    private record OrderChoices(List<Customer> customers, List<Bouquet> bouquets) {}

    private void renderOrderForm(LinearLayout form, Order order, OrderChoices choices) {
        Map<String, UUID> customers = new LinkedHashMap<>();
        Map<String, UUID> bouquets = new LinkedHashMap<>();
        for (Customer c : choices.customers()) {
            if (c.active() || (order != null && c.id().equals(order.customerId()))) {
                customers.put(c.fullName() + " · " + c.email(), c.id());
            }
        }
        for (Bouquet b : choices.bouquets()) {
            if (b.active() || (order != null && b.id().equals(order.bouquetId()))) {
                bouquets.put(b.name() + " · " + OrderFormatter.money(b.price()), b.id());
            }
        }
        if (customers.isEmpty() || bouquets.isEmpty()) {
            label(form, getString(R.string.ui_dlya_zakaza_nuzhny_dostupnye_klient_i));
            return;
        }
        var customer = selection(form, getString(R.string.ui_klient), customers, order == null ? null : order.customerId());
        var bouquet = selection(form, getString(R.string.ui_buket), bouquets, order == null ? null : order.bouquetId());
        EditText quantity = field(form, getString(R.string.ui_kolichestvo), InputType.TYPE_CLASS_NUMBER);
        quantity.setText(order == null ? "1" : Integer.toString(order.quantity()));
        EditText date = dateField(form, getString(R.string.ui_data_zakaza), order == null ? LocalDate.now().toString() : order.orderDate());
        EditText delivery = dateField(form, getString(R.string.ui_data_dostavki), order == null ? null : order.deliveryDate());
        button(form, getString(R.string.ui_ubratx_datu_dostavki), () -> delivery.setText(""));
        EditText description = field(form, getString(R.string.ui_opisanie), InputType.TYPE_CLASS_TEXT);
        if (order != null) description.setText(order.description());
        MaterialSwitch paid = toggle(form, getString(R.string.ui_oplachen), order != null && order.paid());
        Selection<Status> status = null;
        if (order != null) {
            Map<String, Status> statuses = new LinkedHashMap<>();
            for (Status value : allowedStatuses(order.status())) statuses.put(OrderFormatter.status(value), value);
            status = selection(form, getString(R.string.ui_status), statuses, order.status());
        }
        Selection<Status> statusSelection = status;
        button(form, getString(R.string.ui_sokhranitx), () -> {
            int count;
            LocalDate placed;
            LocalDate due;
            try {
                count = Integer.parseInt(value(quantity));
                placed = LocalDate.parse(value(date));
                due = value(delivery).isEmpty() ? null : LocalDate.parse(value(delivery));
            } catch (IllegalArgumentException | java.time.DateTimeException invalid) {
                error(getString(R.string.ui_proverxte_kolichestvo_i_format_dat));
                return;
            }
            if (customer.value == null || bouquet.value == null || count < 1 || count > 999
                    || placed.isAfter(LocalDate.now()) || (due != null && due.isBefore(placed))
                    || value(description).length() > 1000) {
                error(getString(R.string.ui_proverxte_spravochniki_kolichestvo_1_999_daty));
                return;
            }
            String dueDate = due == null ? null : due.toString();
            String descriptionText = value(description);
            if (order != null && description.getText().toString().equals(
                    order.description() == null ? "" : order.description())) descriptionText = order.description();
            Call<Order> save = order == null
                    ? client.api.createOrder(new Create(customer.value, bouquet.value, count, placed.toString(),
                            dueDate, descriptionText, paid.isChecked()))
                    : client.api.updateOrder(order.id(), new Update(customer.value, bouquet.value, count,
                            placed.toString(), dueDate, descriptionText, statusSelection.value,
                            paid.isChecked(), order.version()));
            request(save, saved -> details(saved.id()));
        });
    }

    private static boolean finished(Order order) {
        return order.status() == Status.DELIVERED || order.status() == Status.CANCELLED;
    }

    private static List<Status> allowedStatuses(Status status) {
        return switch (status) {
            case NEW -> List.of(status, Status.CONFIRMED, Status.CANCELLED);
            case CONFIRMED -> List.of(status, Status.IN_DELIVERY, Status.CANCELLED);
            case IN_DELIVERY -> List.of(status, Status.DELIVERED, Status.CANCELLED);
            case DELIVERED, CANCELLED -> List.of(status);
        };
    }

    private <T> Selection<T> selection(LinearLayout parent, String title, Map<String, T> choices, T initial) {
        var selected = new Selection<T>();
        selected.value = initial;
        List<String> labels = new ArrayList<>(choices.keySet());
        Button picker = new MaterialButton(this);
        picker.setText(title);
        choices.forEach((name, value) -> { if (value.equals(initial)) picker.setText(name); });
        picker.setOnClickListener(view -> new MaterialAlertDialogBuilder(this).setTitle(title)
                .setItems(labels.toArray(new String[0]), (dialog, index) -> {
                    String name = labels.get(index);
                    selected.value = choices.get(name);
                    picker.setText(name);
                }).show());
        parent.addView(picker);
        return selected;
    }

    private static final class Selection<T> { T value; }

    private static String value(EditText input) { return input.getText().toString().trim(); }

    private MaterialSwitch toggle(LinearLayout parent, String title, boolean checked) {
        MaterialSwitch control = new MaterialSwitch(this);
        control.setText(title);
        control.setChecked(checked);
        parent.addView(control);
        return control;
    }

    private void notes(Order order) {
        show(getString(R.string.ui_zametki_2) + order.orderNumber());
        backAction = () -> details(order.id());
        LinearLayout body = scroll();
        button(body, getString(R.string.ui_k_zakazu), () -> details(order.id()));
        request(client.api.notes(order.id()), notes -> {
            if (notes.isEmpty()) label(body, getString(R.string.ui_zametok_net));
            var user = client.sessions.user();
            boolean writable = user.canWriteOrders() && !order.archived();
            if (writable) button(body, getString(R.string.ui_dobavitx_zametku), () -> noteEditor(order, null, "", false));
            notes.forEach(note -> {
                label(body, (note.pinned() ? getString(R.string.ui_zakreplena) : "")
                        + note.authorName() + " · " + note.createdAt() + "\n" + note.content());
                if (writable && (user.admin() || user.id().equals(note.authorId()))) {
                    button(body, getString(R.string.ui_izmenitx_zametku), () -> noteEditor(order, note.id(), note.content(), note.pinned()));
                    button(body, getString(R.string.ui_udalitx_zametku), () -> confirm(getString(R.string.ui_udalitx_zametku_2),
                            () -> request(client.api.deleteNote(order.id(), note.id()), ignored -> notes(order))));
                }
            });
        });
    }

    private void noteEditor(Order order, UUID noteId, String original, boolean pinned) {
        show(noteId == null ? getString(R.string.ui_novaya_zametka) : getString(R.string.ui_redaktirovanie_zametki));
        backAction = () -> notes(order);
        LinearLayout form = scroll();
        EditText note = field(form, getString(R.string.ui_tekst_zametki), InputType.TYPE_CLASS_TEXT);
        note.setSingleLine(false);
        note.setText(original);
        MaterialSwitch pin = toggle(form, getString(R.string.ui_zakrepitx), pinned);
        button(form, getString(R.string.ui_sokhranitx), () -> {
            if (value(note).isEmpty()) {
                error(getString(R.string.ui_vvedite_tekst_zametki));
                return;
            }
            var change = new WriteNote(value(note), pin.isChecked());
            request(noteId == null ? client.api.createNote(order.id(), change)
                    : client.api.updateNote(order.id(), noteId, change), ignored -> notes(order));
        });
        button(form, getString(R.string.ui_nazad), () -> notes(order));
    }

    private void tags(Order order) {
        show(getString(R.string.ui_tegi_2) + order.orderNumber());
        backAction = () -> details(order.id());
        LinearLayout body = scroll();
        button(body, getString(R.string.ui_k_zakazu), () -> details(order.id()));
        request(client.api.tags(order.id()), result -> {
            if (result.tags().isEmpty()) label(body, getString(R.string.ui_tegov_net));
            boolean writable = client.sessions.user().canWriteOrders() && !order.archived() && !finished(order);
            ChipGroup chips = new ChipGroup(this);
            body.addView(chips);
            result.tags().forEach(tag -> {
                Chip chip = new Chip(this);
                chip.setText(tag);
                if (writable) {
                    chip.setCloseIconVisible(true);
                    chip.setCloseIconContentDescription(getString(R.string.ui_udalitx_teg_2) + tag);
                    chip.setOnCloseIconClickListener(view -> confirm(getString(R.string.ui_udalitx_teg_3) + tag + "»?",
                            () -> request(client.api.removeTag(order.id(), tag, result.version()),
                                    ignored -> tags(order))));
                }
                chips.addView(chip);
            });
            if (writable) {
                EditText tag = field(body, getString(R.string.ui_novyy_teg), InputType.TYPE_CLASS_TEXT);
                button(body, getString(R.string.ui_dobavitx), () -> {
                    String name = value(tag);
                    if (name.isEmpty() || name.length() > 50) {
                        error(getString(R.string.ui_vvedite_teg_dlinoy_do_50_simvolov));
                        return;
                    }
                    request(client.api.addTag(order.id(), new ChangeTag(name, result.version())), ignored -> tags(order));
                });
            }
        });
    }

    private void catalog(boolean bouquets) {
        screen = bouquets ? "bouquets" : "customers";
        show(bouquets ? getString(R.string.ui_bukety) : getString(R.string.ui_klienty));
        backAction = this::menu;
        LinearLayout body = scroll();
        button(body, getString(R.string.ui_glavnoe_menyu), this::menu);
        boolean admin = client.sessions.user().admin();
        if (admin) button(body, bouquets ? getString(R.string.ui_dobavitx_buket) : getString(R.string.ui_dobavitx_klienta), () -> {
            if (bouquets) bouquetEditor(null); else customerEditor(null);
        });
        if (bouquets) {
            request(client.api.bouquets(), rows -> rows.forEach(b -> {
                label(body, b.name() + " · " + OrderFormatter.money(b.price()) + (b.active() ? "" : getString(R.string.ui_neaktiven)));
                if (b.description() != null && !b.description().isEmpty()) label(body, b.description());
                if (admin) {
                    button(body, getString(R.string.ui_redaktirovatx_2) + b.name(), () -> bouquetEditor(b));
                    button(body, b.active() ? getString(R.string.ui_deaktivirovatx) : getString(R.string.ui_aktivirovatx), () ->
                            confirm(getString(R.string.ui_izmenitx_aktivnostx_buketa) + b.name() + "»?", () ->
                                    request(client.api.setBouquetActive(b.id(), b.active() ? "deactivate" : "activate"),
                                            ignored -> catalog(true))));
                }
            }));
        } else {
            request(client.api.customers(), rows -> rows.forEach(c -> {
                label(body, c.fullName() + "\n" + c.phone() + " · " + c.email() + (c.active() ? "" : getString(R.string.ui_neaktiven)));
                if (admin) {
                    button(body, getString(R.string.ui_redaktirovatx_2) + c.fullName(), () -> customerEditor(c));
                    button(body, c.active() ? getString(R.string.ui_deaktivirovatx) : getString(R.string.ui_aktivirovatx), () ->
                            confirm(getString(R.string.ui_izmenitx_aktivnostx_klienta) + c.fullName() + "»?", () ->
                                    request(client.api.setCustomerActive(c.id(), c.active() ? "deactivate" : "activate"),
                                            ignored -> catalog(false))));
                }
            }));
        }
    }

    private void customerEditor(Customer customer) {
        show(customer == null ? getString(R.string.ui_novyy_klient) : getString(R.string.ui_redaktirovanie_klienta));
        backAction = () -> catalog(false);
        LinearLayout form = scroll();
        EditText name = field(form, getString(R.string.ui_imya), InputType.TYPE_CLASS_TEXT);
        EditText phone = field(form, getString(R.string.ui_telefon), InputType.TYPE_CLASS_PHONE);
        EditText email = field(form, getString(R.string.ui_elektronnaya_pochta), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        if (customer != null) {
            name.setText(customer.fullName());
            phone.setText(customer.phone());
            email.setText(customer.email());
        }
        button(form, getString(R.string.ui_sokhranitx), () -> {
            if (value(name).isEmpty() || value(phone).isEmpty() || value(email).isEmpty()) {
                error(getString(R.string.ui_zapolnite_imya_telefon_i_elektronnuyu_pochtu));
                return;
            }
            var data = new CustomerRequest(value(name), value(phone), value(email));
            request(customer == null ? client.api.createCustomer(data) : client.api.updateCustomer(customer.id(), data),
                    ignored -> catalog(false));
        });
        button(form, getString(R.string.ui_nazad), () -> catalog(false));
    }

    private void bouquetEditor(Bouquet bouquet) {
        show(bouquet == null ? getString(R.string.ui_novyy_buket) : getString(R.string.ui_redaktirovanie_buketa));
        backAction = () -> catalog(true);
        LinearLayout form = scroll();
        EditText name = field(form, getString(R.string.ui_nazvanie), InputType.TYPE_CLASS_TEXT);
        EditText description = field(form, getString(R.string.ui_opisanie), InputType.TYPE_CLASS_TEXT);
        EditText price = field(form, getString(R.string.ui_tsena), InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (bouquet != null) {
            name.setText(bouquet.name());
            description.setText(bouquet.description());
            price.setText(bouquet.price().toPlainString());
        }
        button(form, getString(R.string.ui_sokhranitx), () -> {
            BigDecimal amount;
            try {
                amount = new BigDecimal(value(price).replace(',', '.'));
            } catch (NumberFormatException invalid) {
                error(getString(R.string.ui_vvedite_tsenu_v_rublyakh));
                return;
            }
            if (value(name).isEmpty() || amount.signum() <= 0 || amount.scale() > 2) {
                error(getString(R.string.ui_vvedite_nazvanie_i_polozhitelxnuyu_tsenu_s));
                return;
            }
            var data = new BouquetRequest(value(name), value(description), amount);
            request(bouquet == null ? client.api.createBouquet(data) : client.api.updateBouquet(bouquet.id(), data),
                    ignored -> catalog(true));
        });
        button(form, getString(R.string.ui_nazad), () -> catalog(true));
    }

    private void openAdmin(boolean audit) {
        adminSearch = "";
        adminPage = 0;
        adminFilters.clear();
        adminList(audit);
    }

    private void adminList(boolean audit) {
        screen = audit ? "audit" : "users";
        show(audit ? getString(R.string.ui_zhurnal_audita) : getString(R.string.ui_polxzovateli));
        backAction = this::menu;
        LinearLayout body = audit ? content : scroll();
        button(body, getString(R.string.ui_glavnoe_menyu), this::menu);
        EditText query = field(body, getString(R.string.ui_poisk), InputType.TYPE_CLASS_TEXT);
        query.setText(adminSearch);
        button(body, getString(R.string.ui_nayti), () -> { adminSearch = value(query); adminPage = 0; adminList(audit); });
        button(body, adminFilters.isEmpty() ? getString(R.string.ui_filxtry) : getString(R.string.ui_filxtry_2) + adminFilters.size() + ")",
                () -> adminFilters(audit));
        if (!audit) button(body, getString(R.string.ui_sozdatx_polxzovatelya), () -> userEditor(null));
        RecyclerView auditList = new RecyclerView(this);
        if (audit) {
            auditList.setLayoutManager(new LinearLayoutManager(this));
            body.addView(auditList, new LinearLayout.LayoutParams(-1, 0, 1));
            button(body, getString(R.string.ui_obnovitx), () -> adminList(true));
        }
        Map<String, String> filters = new LinkedHashMap<>(adminFilters);
        filters.put("page", Integer.toString(adminPage));
        if (!adminSearch.isEmpty()) filters.put("search", adminSearch);
        if (audit) {
            request(client.api.audit(filters), result -> {
                auditList.setAdapter(new AuditAdapter(result.content(), this::auditDetails));
                adminNavigation(body, true, result.content().isEmpty(), result.totalPages());
            });
        } else {
            request(client.api.users(filters), result -> {
                for (Account account : result.content()) {
                    label(body, account.email() + " · " + roleLabels(account.roles()) +
                            (account.active() ? "" : getString(R.string.ui_neaktiven)));
                    button(body, account.fullName(), () -> request(client.api.user(account.id()), this::userEditor));
                }
                adminNavigation(body, false, result.content().isEmpty(), result.totalPages());
            });
        }
    }

    private void adminNavigation(LinearLayout body, boolean audit, boolean empty, int totalPages) {
        if (empty) label(body, getString(R.string.ui_zapisi_ne_naydeny));
        label(body, getString(R.string.ui_stranitsa) + (adminPage + 1) + getString(R.string.ui_iz) + Math.max(1, totalPages));
        if (adminPage > 0) button(body, getString(R.string.ui_nazad), () -> { adminPage--; adminList(audit); });
        if (adminPage + 1 < totalPages) button(body, getString(R.string.ui_vperyod), () -> { adminPage++; adminList(audit); });
    }

    private void auditDetails(Event item) {
        String details = item.createdAt() + "\n" + item.eventType() + "\n"
                + orDash(item.userFullName()) + " · " + orDash(item.userEmail()) + "\n"
                + orDash(item.entityType()) + " · " + orDash(item.entityId()) + "\n"
                + orDash(item.description()) + "\n" + orDash(item.correlationId());
        new MaterialAlertDialogBuilder(this).setTitle(getString(R.string.ui_sobytie_audita)).setMessage(details)
                .setPositiveButton(getString(R.string.ui_zakrytx), null)
                .setNeutralButton(getString(R.string.ui_kopirovatx), (dialog, button) ->
                        getSystemService(android.content.ClipboardManager.class).setPrimaryClip(
                                android.content.ClipData.newPlainText(getString(R.string.ui_sobytie_audita), details))).show();
    }

    private void adminFilters(boolean audit) {
        show(audit ? getString(R.string.ui_filxtry_audita) : getString(R.string.ui_filxtry_polxzovateley));
        backAction = () -> adminList(audit);
        LinearLayout form = scroll();
        Map<String, EditText> fields = new LinkedHashMap<>();
        Map<String, Selection<String>> selectors = new LinkedHashMap<>();
        if (audit) {
            fields.put("userId", field(form, getString(R.string.ui_uuid_polxzovatelya), InputType.TYPE_CLASS_TEXT));
            fields.put("eventType", field(form, getString(R.string.ui_tip_sobytiya), InputType.TYPE_CLASS_TEXT));
            fields.put("entityType", field(form, getString(R.string.ui_tip_sushchnosti), InputType.TYPE_CLASS_TEXT));
            fields.put("entityId", field(form, getString(R.string.ui_uuid_sushchnosti), InputType.TYPE_CLASS_TEXT));
            fields.put("correlationId", field(form, "Correlation ID", InputType.TYPE_CLASS_TEXT));
            fields.put("dateFrom", field(form, getString(R.string.audit_date_from), InputType.TYPE_CLASS_TEXT));
            fields.put("dateTo", field(form, getString(R.string.ui_po_data_i_vremya_s_chasovym), InputType.TYPE_CLASS_TEXT));
            selectors.put("sort", selection(form, getString(R.string.ui_sortirovka), Map.of(
                    getString(R.string.ui_snachala_novye), "createdAt,desc", getString(R.string.ui_snachala_starye), "createdAt,asc",
                    getString(R.string.ui_tip_sobytiya), "eventType,asc", getString(R.string.ui_tip_sushchnosti), "entityType,asc"), adminFilters.get("sort")));
        } else {
            selectors.put("role", selection(form, getString(R.string.ui_rolx), Map.of(
                    getString(R.string.ui_vse), "", getString(R.string.ui_administrator), "ADMIN", getString(R.string.ui_menedzher), "MANAGER", getString(R.string.ui_chitatelx), "VIEWER"),
                    adminFilters.get("role")));
            selectors.put("active", selection(form, getString(R.string.ui_aktivnostx), Map.of(
                    getString(R.string.ui_lyubaya), "", getString(R.string.ui_aktivnye), "true", getString(R.string.ui_neaktivnye), "false"), adminFilters.get("active")));
            selectors.put("sort", selection(form, getString(R.string.ui_sortirovka), Map.of(
                    getString(R.string.ui_imya_a_ya), "fullName,asc", getString(R.string.ui_pochta_a_ya), "email,asc", getString(R.string.ui_snachala_novye), "createdAt,desc"),
                    adminFilters.get("sort")));
        }
        fields.forEach((key, view) -> view.setText(adminFilters.get(key)));
        button(form, getString(R.string.ui_primenitx), () -> {
            Map<String, String> next = new LinkedHashMap<>();
            fields.forEach((key, view) -> { if (!value(view).isEmpty()) next.put(key, value(view)); });
            selectors.forEach((key, selected) -> {
                if (selected.value != null && !selected.value.isEmpty()) next.put(key, selected.value);
            });
            try {
                if (next.containsKey("userId")) UUID.fromString(next.get("userId"));
                if (next.containsKey("entityId")) UUID.fromString(next.get("entityId"));
                var from = next.containsKey("dateFrom") ? java.time.OffsetDateTime.parse(next.get("dateFrom")) : null;
                var to = next.containsKey("dateTo") ? java.time.OffsetDateTime.parse(next.get("dateTo")) : null;
                if (from != null && to != null && from.isAfter(to)) {
                    error(getString(R.string.ui_nachalo_perioda_dolzhno_predshestvovatx_kontsu));
                    return;
                }
            } catch (IllegalArgumentException | java.time.DateTimeException invalid) {
                error(getString(R.string.ui_proverxte_uuid_i_datu_s_chasovym));
                return;
            }
            adminFilters.clear();
            adminFilters.putAll(next);
            adminPage = 0;
            adminList(audit);
        });
        button(form, getString(R.string.ui_sbrositx), () -> { adminFilters.clear(); adminPage = 0; adminList(audit); });
        button(form, getString(R.string.ui_nazad), () -> adminList(audit));
    }

    private void userEditor(Account original) {
        boolean creating = original == null;
        show(creating ? getString(R.string.ui_novyy_polxzovatelx) : getString(R.string.ui_redaktirovanie_polxzovatelya));
        backAction = () -> adminList(false);
        LinearLayout form = scroll();
        EditText name = field(form, getString(R.string.ui_imya), InputType.TYPE_CLASS_TEXT);
        EditText email = field(form, getString(R.string.ui_elektronnaya_pochta), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        List<Role> existingRoles = creating ? List.of() : original.roles();
        if (!creating) {
            name.setText(original.fullName());
            email.setText(original.email());
            if (original.mustChangePassword()) label(form, getString(R.string.ui_trebuetsya_smena_vremennogo_parolya));
        }
        Map<Role, MaterialSwitch> roles = new LinkedHashMap<>();
        for (Role role : Role.values()) {
            roles.put(role, toggle(form, role.label(), existingRoles.contains(role)));
        }
        MaterialSwitch active = creating ? null : toggle(form, getString(R.string.ui_aktiven), original.active());
        EditText temporary = creating ? secret(form, getString(R.string.ui_vremennyy_parolx)) : null;
        button(form, getString(R.string.ui_sokhranitx), () -> {
            List<Role> selected = new ArrayList<>();
            roles.forEach((role, control) -> { if (control.isChecked()) selected.add(role); });
            if (value(name).isEmpty() || value(email).isEmpty() || selected.isEmpty()) {
                error(getString(R.string.ui_ukazhite_imya_elektronnuyu_pochtu_i_khotya));
                return;
            }
            if (creating) {
                String password = temporary.getText().toString();
                if (!PasswordValidator.accepts(password)) {
                    error(getString(R.string.ui_ukazhite_vremennyy_parolx_ot_12_simvolov));
                    return;
                }
                request(client.api.createUser(new CreateUser(value(name), value(email), selected, password)),
                        ignored -> adminList(false));
            } else {
                request(client.api.updateUser(original.id(), new UpdateUser(value(name), value(email), selected,
                                active.isChecked())),
                        ignored -> adminList(false));
            }
        });
        if (!creating) button(form, getString(R.string.ui_sbrositx_parolx), () -> resetPassword(original));
        button(form, getString(R.string.ui_k_polxzovatelyam), () -> adminList(false));
    }

    private void resetPassword(Account original) {
        show(getString(R.string.ui_sbros_parolya));
        backAction = () -> userEditor(original);
        LinearLayout form = scroll();
        label(form, original.email());
        EditText secret = secret(form, getString(R.string.ui_novyy_vremennyy_parolx));
        button(form, getString(R.string.ui_sokhranitx), () -> {
            String password = secret.getText().toString();
            if (!PasswordValidator.accepts(password)) {
                error(getString(R.string.ui_ukazhite_vremennyy_parolx_ot_12_simvolov));
                return;
            }
            confirm(getString(R.string.ui_sbrositx_parolx_i_zavershitx_sessii_polxzovatelya), () -> {
                request(client.api.resetPassword(original.id(), new ResetPassword(password)),
                        ignored -> adminList(false));
            });
        });
        button(form, getString(R.string.ui_nazad), () -> userEditor(original));
    }

    private static String orDash(Object value) {
        return value == null ? "—" : value.toString();
    }

    private static String roleLabels(List<Role> roles) {
        return roles.stream().map(Role::label).collect(java.util.stream.Collectors.joining(", "));
    }

    private void analytics() {
        screen = "analytics";
        show(getString(R.string.ui_analitika));
        backAction = this::menu;
        LinearLayout body = scroll();
        button(body, getString(R.string.ui_glavnoe_menyu), this::menu);
        button(body, getString(R.string.ui_obnovitx), this::analytics);
        request(client.api.analytics(), result -> {
            var metrics = result.metrics();
            long total = metrics.totalOrders();
            long paid = metrics.paidOrders();
            metric(body, getString(R.string.ui_vsego_zakazov), Long.toString(total));
            metric(body, getString(R.string.ui_aktivnye_arkhivnye), metrics.nonArchivedOrders() + " · " + metrics.archivedOrders());
            metric(body, getString(R.string.ui_oplachennye_neoplachennye), paid + " · " + (total - paid));
            var average = metrics.averageOrderPrice();
            if (average != null) {
                metric(body, getString(R.string.ui_srednyaya_stoimostx), OrderFormatter.money(average));
            }
            metric(body, getString(R.string.ui_vyruchka_po_dostavlennym_zakazam),
                    OrderFormatter.money(metrics.deliveredRevenue()));
            if (total == 0) label(body, getString(R.string.ui_zakazov_poka_net));
            label(body, getString(R.string.ui_po_statusu));
            result.byStatus().forEach(row -> label(body, OrderFormatter.status(row.status()) + " · " + row.count()));
            label(body, getString(R.string.ui_po_summe));
            result.byAmountCategory().forEach(row -> label(body, OrderFormatter.category(row.category()) + " · " + row.count()));
            label(body, getString(R.string.ui_po_klientu));
            result.byCustomer().forEach(row -> label(body, row.name() + " · " + row.count()));
            label(body, getString(R.string.ui_po_buketu));
            result.byBouquet().forEach(row -> label(body, row.name() + " · " + row.count()));
        });
    }

    private void metric(LinearLayout body, String label, String value) {
        MaterialCardView card = new MaterialCardView(this);
        card.setContentPadding(16, 8, 16, 8);
        LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        label(group, label + "\n" + value);
        card.addView(group);
        LinearLayout.LayoutParams placement = new LinearLayout.LayoutParams(-1, -2);
        placement.bottomMargin = 8;
        body.addView(card, placement);
    }

    private void confirm(String message, Runnable action) {
        new MaterialAlertDialogBuilder(this).setMessage(message).setNegativeButton(getString(R.string.ui_otmena), null)
                .setPositiveButton(getString(R.string.ui_podtverditx), (dialog, button) -> action.run()).show();
    }

    private void show(String name) {
        uiHandler.removeCallbacksAndMessages(null);
        revision++;
        busy = false;
        backAction = null;
        bulkAction = null;
        clearSelection = null;
        progress.setVisibility(View.GONE);
        error.setVisibility(View.GONE);
        title.setTitle(name);
        content.removeAllViews();
    }

    private LinearLayout scroll() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(box);
        content.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
        return box;
    }

    private void label(LinearLayout parent, String message) {
        TextView view = new TextView(this);
        view.setText(message);
        view.setTextSize(16);
        view.setPadding(0, 12, 0, 12);
        parent.addView(view);
    }

    private Button button(LinearLayout parent, String label, Runnable action) {
        Button button = new MaterialButton(this);
        button.setText(label);
        button.setOnClickListener(view -> action.run());
        if (parent.getOrientation() == LinearLayout.HORIZONTAL) {
            parent.addView(button, new LinearLayout.LayoutParams(0, -2, 1));
        } else {
            parent.addView(button);
        }
        return button;
    }

    private EditText field(LinearLayout parent, String hint, int inputType) {
        TextInputLayout box = new TextInputLayout(this);
        box.setHint(hint);
        TextInputEditText field = new TextInputEditText(box.getContext());
        field.setSingleLine();
        field.setInputType(inputType);
        box.addView(field, new LinearLayout.LayoutParams(-1, -2));
        parent.addView(box, new LinearLayout.LayoutParams(-1, -2));
        return field;
    }

    private EditText secret(LinearLayout parent, String hint) {
        EditText field = field(parent, hint, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        TextInputLayout box = (TextInputLayout) parent.getChildAt(parent.getChildCount() - 1);
        box.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        field.setSaveEnabled(false);
        return field;
    }

    private EditText dateField(LinearLayout parent, String hint, String initial) {
        EditText input = field(parent, hint, InputType.TYPE_CLASS_DATETIME);
        input.setText(initial);
        input.setFocusable(false);
        input.setOnClickListener(view -> {
            LocalDate current = value(input).isEmpty() ? LocalDate.now() : LocalDate.parse(value(input));
            new android.app.DatePickerDialog(this, (picker, year, month, day) ->
                    input.setText(LocalDate.of(year, month + 1, day).toString()),
                    current.getYear(), current.getMonthValue() - 1, current.getDayOfMonth()).show();
        });
        return input;
    }

    private <T> void request(Call<T> call, Consumer<T> done) {
        run(() -> ApiFailure.requireSuccess(call.execute()), done, failure -> {
            if (client.sessions.user() == null) login();
            showError(failure);
        });
    }

    private <T> void run(Work<T> work, Consumer<T> success, Consumer<IOException> failure) {
        if (busy) return;
        busy = true;
        int request = revision;
        progress.setVisibility(View.VISIBLE);
        error.setVisibility(View.GONE);
        worker.execute(() -> {
            try {
                T result = work.execute();
                runOnUiThread(() -> finishRequest(request, () -> success.accept(result)));
            } catch (IOException problem) {
                runOnUiThread(() -> finishRequest(request, () -> failure.accept(problem)));
            } catch (RuntimeException problem) {
                runOnUiThread(() -> finishRequest(request, () -> failure.accept(new IOException(getString(R.string.ui_nekorrektnyy_otvet_servera)))));
            }
        });
    }

    private void finishRequest(int request, Runnable callback) {
        if (request != revision || isFinishing() || isDestroyed()) return;
        busy = false;
        progress.setVisibility(View.GONE);
        callback.run();
    }

    private void showError(IOException problem) {
        if (problem instanceof ApiFailure api) {
            String message = switch (api.status) {
                case 400 -> api.fieldErrors != null && !api.fieldErrors.isJsonNull()
                        ? getString(R.string.ui_proverxte_vvedyonnye_dannye) : api.getMessage();
                case 401 -> getString(R.string.ui_proverxte_dannye_dlya_vkhoda_ili_voydite);
                case 403 -> getString(R.string.ui_nedostatochno_prav_dlya_operatsii);
                case 404 -> getString(R.string.ui_zapisx_ne_naydena_ili_uzhe_udalena);
                case 409 -> getString(R.string.ui_dannye_izmenilisx_na_servere_otkroyte_zapisx);
                default -> api.status >= 500 ? getString(R.string.ui_server_vremenno_nedostupen_povtorite_pozzhe) : api.getMessage();
            };
            if (api.fieldErrors != null && api.fieldErrors.isJsonObject()) {
                var fields = new StringBuilder(message);
                api.fieldErrors.getAsJsonObject().entrySet().forEach(entry ->
                        fields.append('\n').append(entry.getKey()).append(" · ").append(entry.getValue().getAsString()));
                message = fields.toString();
            }
            error(message + (api.correlationId == null ? "" : getString(R.string.ui_kod_zaprosa) + api.correlationId));
        } else {
            error(problem instanceof LocalFailure ? problem.getMessage()
                    : getString(R.string.ui_ne_udalosx_vypolnitx_zapros_proverxte_podklyuchenie));
        }
    }

    private void error(String message) {
        error.setText(message);
        error.setVisibility(View.VISIBLE);
    }

    private interface Work<T> {
        T execute() throws IOException;
    }

    private static final class LocalFailure extends IOException {
        LocalFailure(String message) { super(message); }
    }
}
