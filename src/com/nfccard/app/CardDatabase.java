package com.nfccard.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

/**
 * SQLite databáze pro ukládání načtených karet.
 */
public class CardDatabase extends SQLiteOpenHelper {

    private static final String DB_NAME = "nfccards.db";
    private static final int DB_VERSION = 2;
    private static final String TABLE = "cards";

    private static final String COL_ID = "_id";
    private static final String COL_NAME = "name";
    private static final String COL_UID = "uid";
    private static final String COL_TECH = "technology";
    private static final String COL_ATQA = "atqa";
    private static final String COL_SAK = "sak";
    private static final String COL_DATA = "data";
    private static final String COL_SECTORS = "sector_count";
    private static final String COL_BLOCKS = "block_count";
    private static final String COL_SIZE = "size";
    private static final String COL_NDEF = "ndef_message";
    private static final String COL_CREATED = "created_at";

    private static CardDatabase instance;

    public static synchronized CardDatabase getInstance(Context context) {
        if (instance == null) {
            instance = new CardDatabase(context.getApplicationContext());
        }
        return instance;
    }

    private CardDatabase(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String sql = "CREATE TABLE " + TABLE + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_NAME + " TEXT, "
                + COL_UID + " TEXT NOT NULL, "
                + COL_TECH + " TEXT, "
                + COL_ATQA + " TEXT, "
                + COL_SAK + " TEXT, "
                + COL_DATA + " BLOB, "
                + COL_SECTORS + " INTEGER DEFAULT 0, "
                + COL_BLOCKS + " INTEGER DEFAULT 0, "
                + COL_SIZE + " INTEGER DEFAULT 0, "
                + COL_NDEF + " TEXT, "
                + COL_CREATED + " INTEGER DEFAULT 0"
                + ")";
        db.execSQL(sql);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE);
        onCreate(db);
    }

    /** Uložení nové karty */
    public long saveCard(Card card) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(COL_NAME, card.name != null ? card.name : "Karta " + card.uid.substring(0, Math.min(8, card.uid.length())));
        cv.put(COL_UID, card.uid);
        cv.put(COL_TECH, card.technology);
        cv.put(COL_ATQA, card.atqa != null ? Card.bytesToHex(card.atqa) : null);
        cv.put(COL_SAK, card.sak != null ? Card.bytesToHex(card.sak) : null);
        cv.put(COL_DATA, card.data);
        cv.put(COL_SECTORS, card.sectorCount);
        cv.put(COL_BLOCKS, card.blockCount);
        cv.put(COL_SIZE, card.size);
        cv.put(COL_NDEF, card.ndefMessage);
        cv.put(COL_CREATED, card.createdAt);
        return db.insertWithOnConflict(TABLE, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** Aktualizace karty */
    public int updateCard(Card card) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(COL_NAME, card.name);
        cv.put(COL_DATA, card.data);
        cv.put(COL_NDEF, card.ndefMessage);
        return db.update(TABLE, cv, COL_ID + "=?", new String[]{String.valueOf(card.id)});
    }

    /** Smazání karty */
    public void deleteCard(long cardId) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete(TABLE, COL_ID + "=?", new String[]{String.valueOf(cardId)});
    }

    /** Smazání všech karet */
    public void deleteAll() {
        SQLiteDatabase db = getWritableDatabase();
        db.delete(TABLE, null, null);
    }

    /** Načtení všech karet */
    public List<Card> getAllCards() {
        List<Card> cards = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(TABLE, null, null, null, null, null, COL_CREATED + " DESC");
        while (c.moveToNext()) {
            cards.add(cursorToCard(c));
        }
        c.close();
        return cards;
    }

    /** Načtení karty podle ID */
    public Card getCard(long cardId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(TABLE, null, COL_ID + "=?", new String[]{String.valueOf(cardId)}, null, null, null);
        Card card = null;
        if (c.moveToFirst()) {
            card = cursorToCard(c);
        }
        c.close();
        return card;
    }

    /** Načtení karty podle UID */
    public Card getCardByUid(String uid) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(TABLE, null, COL_UID + "=?", new String[]{uid}, null, null, null);
        Card card = null;
        if (c.moveToFirst()) {
            card = cursorToCard(c);
        }
        c.close();
        return card;
    }

    private Card cursorToCard(Cursor c) {
        Card card = new Card();
        card.id = c.getLong(c.getColumnIndexOrThrow(COL_ID));
        card.name = c.getString(c.getColumnIndexOrThrow(COL_NAME));
        card.uid = c.getString(c.getColumnIndexOrThrow(COL_UID));
        card.technology = c.getString(c.getColumnIndexOrThrow(COL_TECH));
        String atqaStr = c.getString(c.getColumnIndexOrThrow(COL_ATQA));
        if (atqaStr != null) card.atqa = Card.hexToBytes(atqaStr);
        String sakStr = c.getString(c.getColumnIndexOrThrow(COL_SAK));
        if (sakStr != null) card.sak = Card.hexToBytes(sakStr);
        card.data = c.getBlob(c.getColumnIndexOrThrow(COL_DATA));
        card.sectorCount = c.getInt(c.getColumnIndexOrThrow(COL_SECTORS));
        card.blockCount = c.getInt(c.getColumnIndexOrThrow(COL_BLOCKS));
        card.size = c.getInt(c.getColumnIndexOrThrow(COL_SIZE));
        card.ndefMessage = c.getString(c.getColumnIndexOrThrow(COL_NDEF));
        card.createdAt = c.getLong(c.getColumnIndexOrThrow(COL_CREATED));
        return card;
    }
}