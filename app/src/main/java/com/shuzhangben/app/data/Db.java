package com.shuzhangben.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** 本机 SQLite：只有两张表，客户 + 流水。金额全用「分」存整数。 */
public class Db extends SQLiteOpenHelper {

    public static class Customer {
        public long id;
        public String name;
        public long balance;
        public long lastAt;
    }

    public static class Entry {
        public long id;
        public int type;
        public long amount;
        public String item;
        public long at;
    }

    public Db(Context c) {
        super(c.getApplicationContext(), "creditbook.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE customers(" +
                "_id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "name TEXT NOT NULL," +
                "created_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE entries(" +
                "_id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "customer_id INTEGER NOT NULL," +
                "type INTEGER NOT NULL," +
                "amount INTEGER NOT NULL," +
                "item TEXT NOT NULL DEFAULT ''," +
                "raw TEXT NOT NULL DEFAULT ''," +
                "created_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX idx_entries_customer ON entries(customer_id)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
    }

    public List<String> knownNames() {
        List<String> r = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery("SELECT name FROM customers", null);
        try {
            while (c.moveToNext()) r.add(c.getString(0));
        } finally {
            c.close();
        }
        return r;
    }

    /** 有就返回 id，没有就建一个。 */
    public long ensureCustomer(String name) {
        name = name.trim();
        SQLiteDatabase db = getWritableDatabase();
        long id = -1;
        Cursor c = db.rawQuery("SELECT _id FROM customers WHERE name = ?", new String[]{name});
        try {
            if (c.moveToFirst()) id = c.getLong(0);
        } finally {
            c.close();
        }
        if (id > 0) return id;
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("created_at", System.currentTimeMillis());
        return db.insert("customers", null, v);
    }

    public long addEntry(long customerId, int type, long amountCents, String item, String raw) {
        ContentValues v = new ContentValues();
        v.put("customer_id", customerId);
        v.put("type", type);
        v.put("amount", amountCents);
        v.put("item", item == null ? "" : item);
        v.put("raw", raw == null ? "" : raw);
        v.put("created_at", System.currentTimeMillis());
        return getWritableDatabase().insert("entries", null, v);
    }

    public long balanceOf(long customerId) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COALESCE(SUM(CASE WHEN type=0 THEN amount ELSE -amount END),0) " +
                        "FROM entries WHERE customer_id=?",
                new String[]{String.valueOf(customerId)});
        try {
            return c.moveToFirst() ? c.getLong(0) : 0;
        } finally {
            c.close();
        }
    }

    /** 还欠着钱的人，欠得最多的排最前。 */
    public List<Customer> customersWithDebt() {
        List<Customer> r = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT c._id, c.name, " +
                        "COALESCE(SUM(CASE WHEN e.type=0 THEN e.amount ELSE -e.amount END),0) AS bal, " +
                        "COALESCE(MAX(e.created_at),0) AS last " +
                        "FROM customers c LEFT JOIN entries e ON e.customer_id = c._id " +
                        "GROUP BY c._id HAVING bal > 0 ORDER BY bal DESC, last DESC", null);
        try {
            while (c.moveToNext()) {
                Customer x = new Customer();
                x.id = c.getLong(0);
                x.name = c.getString(1);
                x.balance = c.getLong(2);
                x.lastAt = c.getLong(3);
                r.add(x);
            }
        } finally {
            c.close();
        }
        return r;
    }

    public String customerName(long id) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT name FROM customers WHERE _id=?", new String[]{String.valueOf(id)});
        try {
            return c.moveToFirst() ? c.getString(0) : null;
        } finally {
            c.close();
        }
    }

    public List<Entry> entriesOf(long customerId) {
        List<Entry> r = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT _id, type, amount, item, created_at FROM entries " +
                        "WHERE customer_id=? ORDER BY created_at DESC, _id DESC",
                new String[]{String.valueOf(customerId)});
        try {
            while (c.moveToNext()) {
                Entry e = new Entry();
                e.id = c.getLong(0);
                e.type = c.getInt(1);
                e.amount = c.getLong(2);
                e.item = c.getString(3);
                e.at = c.getLong(4);
                r.add(e);
            }
        } finally {
            c.close();
        }
        return r;
    }

    public void deleteEntry(long id) {
        getWritableDatabase().delete("entries", "_id=?", new String[]{String.valueOf(id)});
    }
}
