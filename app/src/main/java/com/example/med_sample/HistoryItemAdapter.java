package com.example.med_sample;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.TextView;

import java.util.List;

public class HistoryItemAdapter extends BaseAdapter {

    public interface OnHistoryActionListener {
        void onDelete(HistoryItem item, int position);
    }

    private final Context ctx;
    private final List<HistoryItem> items;
    private final OnHistoryActionListener listener;

    public HistoryItemAdapter(Context ctx, List<HistoryItem> items, OnHistoryActionListener listener) {
        this.ctx = ctx;
        this.items = items;
        this.listener = listener;
    }

    @Override
    public int getCount() { return items.size(); }

    @Override
    public Object getItem(int position) { return items.get(position); }

    @Override
    public long getItemId(int position) { return position; }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder vh;
        if (convertView == null) {
            convertView = LayoutInflater.from(ctx).inflate(R.layout.item_history_card, parent, false);
            vh = new ViewHolder();
            vh.email = convertView.findViewById(R.id.text_email);
            vh.btnDelete = convertView.findViewById(R.id.btn_delete);
            convertView.setTag(vh);
        } else {
            vh = (ViewHolder) convertView.getTag();
        }

        HistoryItem item = items.get(position);

        // Bind primary text
        vh.email.setText(item.text != null ? item.text : "—");

        // Button handler (only delete remains)
        vh.btnDelete.setOnClickListener(v -> {
            if (listener != null) listener.onDelete(item, position);
        });

        return convertView;
    }

    static class ViewHolder {
    TextView email;
    Button btnDelete;
    }
}
