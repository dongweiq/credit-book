package com.shuzhangben.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.shuzhangben.app.core.Fmt;
import com.shuzhangben.app.core.Money;
import com.shuzhangben.app.core.Parser;
import com.shuzhangben.app.core.Spoken;
import com.shuzhangben.app.data.Db;

import java.util.ArrayList;
import java.util.List;

public class CustomerActivity extends Activity {

    public static final String EXTRA_ID = "customer_id";
    private static final int REQ_RECORD = 101;

    private Db db;
    private Speaker speaker;
    private long cid;
    private String name;
    private TextView tvName;
    private TextView tvBal;
    private TextView tvEmpty;
    private ListView lv;

    private final List<Db.Entry> entries = new ArrayList<>();
    private EntryAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_customer);

        cid = getIntent().getLongExtra(EXTRA_ID, -1);
        db = new Db(this);
        name = cid > 0 ? db.customerName(cid) : null;
        if (name == null) {
            finish();
            return;
        }
        speaker = new Speaker(this);

        tvName = findViewById(R.id.tv_name);
        tvBal = findViewById(R.id.tv_bal);
        tvEmpty = findViewById(R.id.tv_empty);
        lv = findViewById(R.id.lv);
        tvName.setText(name);

        adapter = new EntryAdapter();
        lv.setAdapter(adapter);
        lv.setEmptyView(tvEmpty);
        lv.setOnItemLongClickListener((parent, view, position, id) -> {
            askDelete(entries.get(position));
            return true;
        });

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());

        findViewById(R.id.btn_credit).setOnClickListener(v -> {
            Intent i = new Intent(this, RecordActivity.class);
            i.putExtra(RecordActivity.EXTRA_NAME, name);
            i.putExtra(RecordActivity.EXTRA_TYPE, Parser.TYPE_CREDIT);
            i.putExtra(RecordActivity.EXTRA_LAUNCH_VOICE, true);
            startActivityForResult(i, REQ_RECORD);
        });

        findViewById(R.id.btn_repay).setOnClickListener(v -> {
            Intent i = new Intent(this, RecordActivity.class);
            i.putExtra(RecordActivity.EXTRA_NAME, name);
            i.putExtra(RecordActivity.EXTRA_TYPE, Parser.TYPE_REPAY);
            i.putExtra(RecordActivity.EXTRA_LAUNCH_VOICE, true);
            startActivityForResult(i, REQ_RECORD);
        });

        findViewById(R.id.btn_read).setOnClickListener(v -> {
            if (entries.isEmpty()) {
                say("还没有记录。");
            } else {
                say(buildSpeechText());
            }
        });

        findViewById(R.id.btn_share).setOnClickListener(v -> share(buildText()));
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
        entries.clear();
        entries.addAll(db.entriesOf(cid));
        long bal = db.balanceOf(cid);
        if (bal > 0) tvBal.setText("还欠 " + Money.display(bal));
        else tvBal.setText("已结清");
        adapter.notifyDataSetChanged();
    }

    private void askDelete(final Db.Entry e) {
        new AlertDialog.Builder(this)
                .setTitle("删掉这条？")
                .setMessage((e.type == 0 ? "赊账 " : "还款 ") + Money.display(e.amount)
                        + "\n" + e.item + "\n" + Fmt.when(e.at))
                .setPositiveButton("删掉", (d, w) -> {
                    db.deleteEntry(e.id);
                    refresh();
                })
                .setNegativeButton("算了", null)
                .show();
    }

    /** 念给他听 / 发微信 共用的那段话。 */
    private String buildText() {
        long bal = db.balanceOf(cid);
        if (entries.isEmpty()) return name + " 的账还没有记录。";
        long sumCredit = 0;
        long sumRepay = 0;
        int cntCredit = 0;
        for (Db.Entry e : entries) {
            if (e.type == 0) {
                sumCredit += e.amount;
                cntCredit++;
            } else {
                sumRepay += e.amount;
            }
        }
        String first = Fmt.md(entries.get(entries.size() - 1).at);
        String last = Fmt.md(entries.get(0).at);
        StringBuilder sb = new StringBuilder();
        sb.append(name).append("，从 ").append(first).append(" 到 ").append(last)
                .append("，你在我这赊了 ").append(cntCredit).append(" 次，一共 ")
                .append(Money.fmt(sumCredit)).append(" 块");
        if (sumRepay > 0) sb.append("，已还 ").append(Money.fmt(sumRepay)).append(" 块");
        if (bal > 0) {
            sb.append("，还差 ").append(Money.fmt(bal)).append(" 块。方便的时候结一下，谢谢。");
        } else {
            sb.append("，已经结清了。");
        }
        return sb.toString();
    }

    /** 念给他听的那段话：全部写成汉字，离线朗读模型才念得出来。 */
    private String buildSpeechText() {
        long bal = db.balanceOf(cid);
        if (entries.isEmpty()) return name + "的账还没有记录。";
        long sumCredit = 0;
        long sumRepay = 0;
        int cntCredit = 0;
        for (Db.Entry e : entries) {
            if (e.type == 0) {
                sumCredit += e.amount;
                cntCredit++;
            } else {
                sumRepay += e.amount;
            }
        }
        String first = Spoken.md(entries.get(entries.size() - 1).at);
        String last = Spoken.md(entries.get(0).at);
        StringBuilder sb = new StringBuilder();
        sb.append(name).append("，从").append(first).append("到").append(last)
                .append("，你在我这赊了").append(Spoken.intZh(cntCredit)).append("次，一共")
                .append(Spoken.money(sumCredit));
        if (sumRepay > 0) sb.append("，已经还账").append(Spoken.money(sumRepay));
        if (bal > 0) {
            sb.append("，还差").append(Spoken.money(bal)).append("。方便的时候结一下，谢谢。");
        } else {
            sb.append("，已经结清了。");
        }
        return sb.toString();
    }

    private void share(String text) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_TEXT, text);
            startActivity(Intent.createChooser(i, "发给谁？"));
        } catch (Exception e) {
            Toast.makeText(this, "没找到可以分享的地方", Toast.LENGTH_SHORT).show();
        }
    }

    private void say(String text) {
        speaker.speak(text);
    }

    private class EntryAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return entries.size();
        }

        @Override
        public Object getItem(int position) {
            return entries.get(position);
        }

        @Override
        public long getItemId(int position) {
            return entries.get(position).id;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            if (convertView == null) {
                convertView = LayoutInflater.from(CustomerActivity.this)
                        .inflate(R.layout.item_entry, parent, false);
            }
            Db.Entry e = entries.get(position);
            TextView item = convertView.findViewById(R.id.tv_item);
            TextView date = convertView.findViewById(R.id.tv_date);
            TextView amount = convertView.findViewById(R.id.tv_amount);

            String it = e.item == null || e.item.isEmpty() ? (e.type == 0 ? "赊账" : "还款") : e.item;
            item.setText(it);
            date.setText(Fmt.when(e.at));
            if (e.type == 0) {
                amount.setText("+" + Money.fmt(e.amount));
                amount.setTextColor(getColor(R.color.accent));
            } else {
                amount.setText("-" + Money.fmt(e.amount));
                amount.setTextColor(getColor(R.color.green));
            }
            return convertView;
        }
    }
}
