package com.nfccard.app;

import android.nfc.Tag;
import android.nfc.tech.MifareClassic;
import android.nfc.tech.MifareUltralight;
import android.nfc.tech.Ndef;
import android.nfc.tech.NfcA;
import android.nfc.tech.NfcB;
import android.nfc.tech.NfcF;
import android.nfc.tech.NfcV;

/**
 * Data model pro jednu NFC kartu.
 */
public class Card {
    public long id;
    public String name;
    public String uid;
    public String technology;
    public byte[] atqa;
    public byte[] sak;
    public byte[] data;        // raw dump sektorů/bloků
    public int sectorCount;
    public int blockCount;
    public int size;            // velikost v bytech
    public String ndefMessage;  // NDEF text (pokud existuje)
    public long createdAt;

    public Card() {}

    public Card(Tag tag) {
        this.uid = bytesToHex(tag.getId());
        this.createdAt = System.currentTimeMillis();

        // Detekce technologií
        StringBuilder tech = new StringBuilder();
        for (String t : tag.getTechList()) {
            if (tech.length() > 0) tech.append(", ");
            String shortName = t.substring(t.lastIndexOf('.') + 1);
            tech.append(shortName);
        }
        this.technology = tech.toString();

        // ATQA/SAK pro NfcA
        NfcA nfcA = NfcA.get(tag);
        if (nfcA != null) {
            this.atqa = nfcA.getAtqa();
            this.sak = new byte[]{(byte) nfcA.getSak()};
        }

        // Velikost pro Mifare Classic
        MifareClassic mifare = MifareClassic.get(tag);
        if (mifare != null) {
            this.size = mifare.getSize();
            this.sectorCount = mifare.getSectorCount();
            this.blockCount = mifare.getBlockCount();
        }

        // Velikost pro Mifare Ultralight
        MifareUltralight ultralight = MifareUltralight.get(tag);
        if (ultralight != null) {
            this.size = ultralight.getMaxTransceiveLength();
        }
    }

    public String getUidFormatted() {
        if (uid == null) return "N/A";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < uid.length(); i += 2) {
            if (sb.length() > 0) sb.append(":");
            sb.append(uid.substring(i, Math.min(i + 2, uid.length())));
        }
        return sb.toString();
    }

    public static String bytesToHex(byte[] bytes) {
        if (bytes == null) return "";
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02X", b));
        }
        return sb.toString();
    }

    public static byte[] hexToBytes(String hex) {
        int len = hex.length();
        byte[] data = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            data[i / 2] = (byte) ((Character.digit(hex.charAt(i), 16) << 4)
                    + Character.digit(hex.charAt(i + 1), 16));
        }
        return data;
    }
}