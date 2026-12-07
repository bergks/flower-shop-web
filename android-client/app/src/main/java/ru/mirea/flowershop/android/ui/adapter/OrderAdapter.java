package ru.mirea.flowershop.android.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import ru.mirea.flowershop.android.R;
import ru.mirea.flowershop.android.model.Orders.Order;
import ru.mirea.flowershop.android.util.OrderFormatter;

public final class OrderAdapter extends RecyclerView.Adapter<OrderAdapter.Holder> {
    private final List<Order> orders;
    private final Consumer<Order> open;
    private final Consumer<Order> select;
    private final Set<UUID> selected;

    public OrderAdapter(List<Order> orders, Consumer<Order> open, Consumer<Order> select, Set<UUID> selected) {
        this.orders = orders;
        this.open = open;
        this.select = select;
        this.selected = selected;
    }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        return new Holder((TextView) LayoutInflater.from(parent.getContext()).inflate(R.layout.item_order, parent, false));
    }

    @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
        Order order = orders.get(position);
        String summary = OrderFormatter.summary(order);
        holder.text.setText(selected.contains(order.id())
                ? holder.text.getContext().getString(R.string.order_row_selected, summary)
                : summary);
        holder.text.setOnClickListener(view -> open.accept(order));
        holder.text.setOnLongClickListener(select == null ? null : view -> {
            select.accept(order);
            return true;
        });
    }

    @Override public int getItemCount() { return orders.size(); }

    public void selectionChanged(UUID id) {
        for (int position = 0; position < orders.size(); position++) {
            if (orders.get(position).id().equals(id)) {
                notifyItemChanged(position);
                return;
            }
        }
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView text;
        Holder(TextView text) {
            super(text);
            this.text = text;
        }
    }
}
