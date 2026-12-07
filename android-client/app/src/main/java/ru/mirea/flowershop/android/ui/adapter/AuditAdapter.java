package ru.mirea.flowershop.android.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;
import java.util.function.Consumer;
import ru.mirea.flowershop.android.R;
import ru.mirea.flowershop.android.model.Admin.Event;

public final class AuditAdapter extends RecyclerView.Adapter<AuditAdapter.Holder> {
    private final List<Event> events;
    private final Consumer<Event> open;

    public AuditAdapter(List<Event> events, Consumer<Event> open) {
        this.events = events;
        this.open = open;
    }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        return new Holder((TextView) LayoutInflater.from(parent.getContext()).inflate(R.layout.item_order, parent, false));
    }

    @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
        Event event = events.get(position);
        var context = holder.text.getContext();
        String missingValue = context.getString(R.string.missing_value);
        holder.text.setText(context.getString(R.string.audit_row, event.eventType(),
                event.entityType() == null ? missingValue : event.entityType(), event.createdAt(),
                event.userFullName() == null ? missingValue : event.userFullName()));
        holder.text.setOnClickListener(view -> open.accept(event));
    }

    @Override public int getItemCount() { return events.size(); }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView text;
        Holder(TextView text) {
            super(text);
            this.text = text;
        }
    }
}
