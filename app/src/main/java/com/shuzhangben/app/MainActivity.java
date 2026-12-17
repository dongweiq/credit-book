package com.shuzhangben.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;

import com.shuzhangben.app.core.Fmt;
import com.shuzhangben.app.core.Money;
import com.shuzhangben.app.core.Spoken;
import com.shuzhangben.app.data.Db;
import com.shuzhangben.app.voice.Sherpa;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private static final int REQ_RECORD = 100;

    private Db db;
    private Speaker speaker;
    private TextView tvTotal;
    private TextView tvTotalSub;
    private TextView tvEmpty;
    private ListView lv;

    private final List<Db.Customer> data = new ArrayList<>();
    private CustomerAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        db = new Db(this);
        speaker = new Speaker(this);
        // 后台把离线朗读引擎热起来（不挡界面），第一次点「念一遍」就不用等
        Sherpa.get(this).warmTts();

        tvTotal = findViewById(R.id.tv_total);
        tvTotalSub = findViewById(R.id.tv_total_sub);
        tvEmpty = findViewById(R.id.tv_empty);
        lv = findViewById(R.id.lv);

        adapter = new CustomerAdapter();
        lv.setAdapter(adapter);
        lv.setEmptyView(tvEmpty);
        lv.setOnItemClickListener((parent, view, position, id) -> {
            Db.Customer c = data.get(position);
            Intent i = new Intent(this, CustomerActivity.class);
            i.putExtra(CustomerActivity.EXTRA_ID, c.id);
            startActivity(i);
        });

        findViewById(R.id.btn_record).setOnClickListener(v -> {
            startActivityForResult(new Intent(this, RecordActivity.class), REQ_RECORD);
        });

        findViewById(R.id.btn_speak).setOnClickListener(v -> speakSummary());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_RECORD && resultCode == RESULT_OK && data != null) {
            refresh();
            String a = data.getStringExtra(RecordActivity.EXTRA_ANNOUNCE);
            if (a != null) say(a);
        }
    }

    @Override
    protected void onDestroy() {
        if (speaker != null) speaker.shutdown();
        super.onDestroy();
    }

    private void refresh() {
        data.clear();
        data.addAll(db.customersWithDebt());
        long total = 0;
        for (Db.Customer c : data) total += c.balance;
        tvTotal.setText(Money.display(total));
        if (data.isEmpty()) tvTotalSub.setText("现在没人欠账");
        else tvTotalSub.setText("共 " + data.size() + " 个人还欠着");
        adapter.notifyDataSetChanged();
    }

    private void speakSummary() {
        if (data.isEmpty()) {
            say("现在没人欠账。");
            return;
        }
        long total = 0;
        for (Db.Customer c : data) total += c.balance;
        // 念出来的话全用汉字数字（离线朗读模型的词典里没有阿拉伯数字）
        StringBuilder sb = new StringBuilder();
        sb.append("现在有").append(Spoken.intZh(data.size())).append("个人欠你钱，一共")
                .append(Spoken.money(total)).append("。");
        int n = Math.min(6, data.size());
        for (int i = 0; i < n; i++) {
            Db.Customer c = data.get(i);
            sb.append(c.name).append("欠").append(Spoken.money(c.balance)).append("。");
        }
        if (data.size() > 6) sb.append("还有").append(Spoken.intZh(data.size() - 6)).append("个人，你看屏幕。");
        say(sb.toString());
    }

    private void say(String text) {
        speaker.speak(text);
    }

    private class CustomerAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return data.size();
        }

        @Override
        public Object getItem(int position) {
            return data.get(position);
        }

        @Override
        public long getItemId(int position) {
            return data.get(position).id;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            if (convertView == null) {
                convertView = LayoutInflater.from(MainActivity.this)
                        .inflate(R.layout.item_customer, parent, false);
            }
            Db.Customer c = data.get(position);
            TextView name = convertView.findViewById(R.id.tv_name);
            TextView meta = convertView.findViewById(R.id.tv_meta);
            TextView bal = convertView.findViewById(R.id.tv_balance);
            name.setText(c.name);
            bal.setText(Money.display(c.balance));
            meta.setText(c.lastAt > 0 ? "最近：" + Fmt.md(c.lastAt) : "");
            return convertView;
        }
    }
}
