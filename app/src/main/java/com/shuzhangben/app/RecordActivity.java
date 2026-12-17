package com.shuzhangben.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import com.shuzhangben.app.core.Money;
import com.shuzhangben.app.core.Parser;
import com.shuzhangben.app.core.Spoken;
import com.shuzhangben.app.data.Db;
import com.shuzhangben.app.voice.Asr;
import com.shuzhangben.app.voice.Sherpa;

/** 记一笔：说一句（或打字）→ 自动认成「谁 / 赊还是还 / 多少钱 / 买什么」→ 改一改 → 记上。 */
public class RecordActivity extends Activity {

    public static final String EXTRA_NAME = "name";
    public static final String EXTRA_TYPE = "type";
    public static final String EXTRA_LAUNCH_VOICE = "launch_voice";
    public static final String EXTRA_ANNOUNCE = "announce";

    private static final int REQ_MIC = 3;

    private Db db;
    private EditText etText;
    private EditText etName;
    private EditText etAmount;
    private EditText etItem;
    private Button btnType;
    private TextView tvHint;
    private TextView tvSub;

    private int type = Parser.TYPE_CREDIT;
    private boolean applying = false;
    private boolean launchDone = false;
    private boolean lockedName = false;
    private boolean lockedType = false;

    // 说一句的弹窗
    private AlertDialog listenDialog;
    private Asr asr;
    private TextView dlText;
    private TextView dlState;
    private Button dlDone;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_record);

        db = new Db(this);

        etText = findViewById(R.id.et_text);
        etName = findViewById(R.id.et_name);
        etAmount = findViewById(R.id.et_amount);
        etItem = findViewById(R.id.et_item);
        btnType = findViewById(R.id.btn_type);
        tvHint = findViewById(R.id.tv_hint);
        tvSub = findViewById(R.id.tv_sub);

        String preName = getIntent().getStringExtra(EXTRA_NAME);
        if (preName != null && !preName.isEmpty()) {
            etName.setText(preName);
            // 从客户页进来的：名字已经定了，说话时不用再报名字，识别也不用猜名字
            lockedName = true;
            tvSub.setText("说一句，比如：两条烟 四十五块");
        }
        if (getIntent().hasExtra(EXTRA_TYPE)) {
            // 从客户页的「记赊账 / 记还款」进来：赊还是还已经定了，说话时不用再说「赊 / 还」
            lockedType = true;
        }
        setType(getIntent().getIntExtra(EXTRA_TYPE, Parser.TYPE_CREDIT));

        etText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                onSentence(s.toString());
            }
        });

        btnType.setOnClickListener(v -> setType(type == Parser.TYPE_CREDIT ? Parser.TYPE_REPAY : Parser.TYPE_CREDIT));
        findViewById(R.id.btn_mic).setOnClickListener(v -> startVoice());
        findViewById(R.id.btn_save).setOnClickListener(v -> save());
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());

        boolean wantVoice = getIntent().getBooleanExtra(EXTRA_LAUNCH_VOICE, true);
        if (wantVoice) {
            etText.postDelayed(() -> {
                if (!isFinishing() && !launchDone) {
                    launchDone = true;
                    startVoice();
                }
            }, 350);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        dismissListen();
    }

    private void setType(int t) {
        type = t;
        if (t == Parser.TYPE_CREDIT) {
            btnType.setText("赊账 · 他欠我钱");
            btnType.setBackgroundResource(R.drawable.bg_btn_red);
        } else {
            btnType.setText("还款 · 他给了我钱");
            btnType.setBackgroundResource(R.drawable.bg_btn_green);
        }
    }

    /** 句子里听出什么就填什么；没听出来的不乱清，让人自己补。 */
    private void onSentence(String text) {
        if (applying) return;
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) return;
        Parser.Result r = Parser.parse(t, db.knownNames());
        applying = true;
        if (!lockedName && r.name != null && !r.name.isEmpty()) etName.setText(r.name);
        if (r.amountCents >= 0) {
            etAmount.setText(Money.fmt(r.amountCents));
            hideHint();
        } else {
            etAmount.setText("");
            showHint("没听出多少钱，在「多少钱」那里填一下");
        }
        if (!lockedType) setType(r.type);
        etItem.setText(r.item == null ? "" : r.item);
        applying = false;
    }

    // ---------- 应用内离线听写（不用系统语音识别） ----------

    private void startVoice() {
        launchDone = true;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        showListenDialog();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode != REQ_MIC) return;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            showListenDialog();
        } else {
            showHint("没给麦克风权限，就在下面打字吧");
            etText.requestFocus();
        }
    }

    private void showListenDialog() {
        if (isFinishing()) return;
        if (listenDialog != null && listenDialog.isShowing()) return;

        View v = LayoutInflater.from(this).inflate(R.layout.dialog_listen, null);
        dlText = v.findViewById(R.id.tv_listen_text);
        dlState = v.findViewById(R.id.tv_listen_state);
        dlDone = v.findViewById(R.id.btn_listen_done);
        TextView dlHint = v.findViewById(R.id.tv_listen_hint);
        dlHint.setText(lockedName ? "比如：两条烟 四十五块" : "比如：老张拿两条烟 四十五块");
        dlText.setText("…");
        dlState.setText("正在准备语音…");
        dlDone.setEnabled(false);
        dlDone.setAlpha(0.5f);

        listenDialog = new AlertDialog.Builder(this).setView(v).setCancelable(false).create();
        listenDialog.show();

        final Asr.Listener l = new Asr.Listener() {
            @Override
            public void onPartial(String text) {
                if (dlText != null) dlText.setText(text == null || text.isEmpty() ? "…" : text);
            }

            @Override
            public void onFinal(String text) {
                dismissListen();
                if (text == null || text.isEmpty()) {
                    showHint("没听清。再按一次说，或者直接在下面打字");
                } else {
                    etText.setText(text);
                    etText.setSelection(etText.getText().length());
                }
            }

            @Override
            public void onError(String message) {
                dismissListen();
                showHint(message);
            }
        };

        Sherpa.get(this).ensureAsr(ok -> {
            if (!ok) {
                dismissListen();
                showHint("离线语音引擎没起来，用下面打字吧");
                return;
            }
            if (listenDialog == null || !listenDialog.isShowing()) return;
            dlState.setText("在听你说… 说完停一下，或者点下面「说完了」");
            dlDone.setEnabled(true);
            dlDone.setAlpha(1f);
            asr = new Asr(this, l);
            asr.start();
        });

        dlDone.setOnClickListener(x -> {
            if (asr != null) asr.stop();
        });
        v.findViewById(R.id.btn_listen_cancel).setOnClickListener(x -> {
            dismissListen();
            showHint("好，在下面打字也一样");
        });
    }

    private void dismissListen() {
        if (asr != null) {
            asr.cancel();
            asr = null;
        }
        if (listenDialog != null) {
            if (listenDialog.isShowing()) listenDialog.dismiss();
            listenDialog = null;
        }
        dlText = null;
        dlState = null;
        dlDone = null;
    }

    // ---------- 存 ----------

    private void save() {
        String name = etName.getText().toString().trim();
        if (name.isEmpty()) {
            showHint("还没写是谁——在上面「谁」那里填个名字");
            etName.requestFocus();
            return;
        }
        long cents = Money.parseYuan(etAmount.getText().toString());
        if (cents <= 0) {
            showHint("多少钱没填对，在「多少钱」那里填个数字，比如 45");
            etAmount.requestFocus();
            return;
        }
        String item = etItem.getText().toString().trim();
        if (item.isEmpty()) item = (type == Parser.TYPE_CREDIT ? "赊账" : "还款");

        long cid = db.ensureCustomer(name);
        if (cid <= 0) {
            showHint("没存上，再点一次试试");
            return;
        }
        db.addEntry(cid, type, cents, item, etText.getText().toString().trim());
        long bal = db.balanceOf(cid);

        // 回读的话全部写成汉字（离线朗读模型的词典里没有阿拉伯数字）
        String announce;
        if (type == Parser.TYPE_CREDIT) {
            announce = name + "，赊了" + Spoken.money(cents) + (item.equals("赊账") ? "" : "，" + item)
                    + "，现在一共欠" + Spoken.money(bal) + "。";
        } else {
            announce = name + "，还账" + Spoken.money(cents)
                    + (bal > 0 ? "，还剩" + Spoken.money(bal) + "。" : "，还清了。");
        }

        Intent out = new Intent();
        out.putExtra(EXTRA_ANNOUNCE, announce);
        setResult(RESULT_OK, out);
        finish();
    }

    private void showHint(String msg) {
        tvHint.setText(msg);
        tvHint.setVisibility(View.VISIBLE);
    }

    private void hideHint() {
        tvHint.setVisibility(View.GONE);
    }
}
