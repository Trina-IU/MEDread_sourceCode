package com.example.med_sample;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class HistoryRecyclerAdapter extends RecyclerView.Adapter<HistoryRecyclerAdapter.VH> {

    public interface OnHistoryActionListener {
        void onDelete(HistoryItem item, int position);
    }

    private final Context ctx;
    private final List<HistoryItem> items;
    private final OnHistoryActionListener listener;

    public HistoryRecyclerAdapter(Context ctx, List<HistoryItem> items, OnHistoryActionListener listener) {
        this.ctx = ctx;
        this.items = items;
        this.listener = listener;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(ctx).inflate(R.layout.item_history_card, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        HistoryItem item = items.get(position);
        holder.email.setText(item.text != null ? item.text : "—");
        
        // * Hide delete button when item is "no_active" (No medications should be taken)
        if (item.id != null && item.id.equals("no_active")) {
            holder.btnDelete.setVisibility(View.GONE);
        } else {
            holder.btnDelete.setVisibility(View.VISIBLE);
            holder.btnDelete.setOnClickListener(v -> {
                if (listener != null) listener.onDelete(item, position);
            });
        }
    }

    @Override
    public int getItemCount() { return items.size(); }

    static class VH extends RecyclerView.ViewHolder {
        TextView email;
        Button btnDelete;
        VH(@NonNull View itemView) {
            super(itemView);
            email = itemView.findViewById(R.id.text_email);
            btnDelete = itemView.findViewById(R.id.btn_delete);
        }
    }
}
