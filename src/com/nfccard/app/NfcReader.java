package com.nfccard.app;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.IntentFilter;
import android.nfc.NfcAdapter;
import android.nfc.Tag;
import android.nfc.tech.IsoDep;
import android.nfc.tech.MifareClassic;
import android.nfc.tech.MifareUltralight;
import android.nfc.tech.Ndef;
import android.nfc.tech.NfcA;
import android.nfc.tech.NfcB;
import android.nfc.tech.NfcF;
import android.nfc.tech.NfcV;
import android.nfc.NdefMessage;
import android.nfc.NdefRecord;
import android.os.Build;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Helper pro čtení NFC tagů s podporou aktivace/deaktivace čtení.
 */
public class NfcReader {

    private final Activity activity;
    private NfcAdapter nfcAdapter;
    private PendingIntent pendingIntent;
    private boolean enabled = false;

    public NfcReader(Activity activity) {
        this.activity = activity;
        this.nfcAdapter = NfcAdapter.getDefaultAdapter(activity);
        if (this.nfcAdapter != null) {
            Intent intent = new Intent(activity, activity.getClass());
            intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 33) {
                flags |= PendingIntent.FLAG_IMMUTABLE;
            }
            this.pendingIntent = PendingIntent.getActivity(activity, 0, intent, flags);
        }
    }

    public boolean isNfcAvailable() {
        return nfcAdapter != null;
    }

    public boolean isNfcEnabled() {
        return nfcAdapter != null && nfcAdapter.isEnabled();
    }

    /**
     * Zapne foreground dispatch – aktivní čtení NFC.
     */
    public boolean enableForegroundDispatch() {
        if (nfcAdapter == null) return false;
        try {
            // Zachytíme všechny NFC intenty (null = vše)
            nfcAdapter.enableForegroundDispatch(activity, pendingIntent, null, null);
            enabled = true;
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Vypne foreground dispatch.
     */
    public void disableForegroundDispatch() {
        if (nfcAdapter != null) {
            try {
                nfcAdapter.disableForegroundDispatch(activity);
            } catch (Exception ignored) {}
        }
        enabled = false;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Zpracuje NFC intent a načte data z tagu.
     */
    public Card readTag(Intent intent) {
        if (intent == null) return null;
        Tag tag = intent.getParcelableExtra(NfcAdapter.EXTRA_TAG);
        if (tag == null) return null;

        Card card = new Card(tag);

        // Zkusíme přečíst NDEF
        try {
            Ndef ndef = Ndef.get(tag);
            if (ndef != null) {
                ndef.connect();
                NdefMessage msg = ndef.getNdefMessage();
                if (msg != null) {
                    StringBuilder ndefText = new StringBuilder();
                    for (NdefRecord record : msg.getRecords()) {
                        if (record.getTnf() == NdefRecord.TNF_WELL_KNOWN &&
                            Arrays.equals(record.getType(), NdefRecord.RTD_TEXT)) {
                            ndefText.append(parseTextRecord(record));
                        } else if (record.getTnf() == NdefRecord.TNF_WELL_KNOWN &&
                                   Arrays.equals(record.getType(), NdefRecord.RTD_URI)) {
                            ndefText.append(parseUriRecord(record));
                        }
                    }
                    card.ndefMessage = ndefText.toString();
                }
                ndef.close();
            }
        } catch (Exception ignored) {}

        // Zkusíme dumpnout data z Mifare Classic (pouze čitelné bloky)
        try {
            MifareClassic mifare = MifareClassic.get(tag);
            if (mifare != null) {
                mifare.connect();
                int sectorCount = mifare.getSectorCount();
                int totalBlocks = 0;
                for (int s = 0; s < sectorCount; s++) {
                    totalBlocks += mifare.getBlockCountInSector(s);
                }
                byte[] dump = new byte[totalBlocks * 16];
                int offset = 0;
                for (int s = 0; s < sectorCount; s++) {
                    int blockCount = mifare.getBlockCountInSector(s);
                    int sectorStart = mifare.sectorToBlock(s);
                    for (int b = 0; b < blockCount; b++) {
                        try {
                            byte[] blockData = mifare.readBlock(sectorStart + b);
                            System.arraycopy(blockData, 0, dump, offset, blockData.length);
                        } catch (Exception ignored) {
                            // Blok není čitelný (např. key sector)
                        }
                        offset += 16;
                    }
                }
                card.data = dump;
                card.sectorCount = sectorCount;
                card.blockCount = totalBlocks;
                card.size = mifare.getSize();
                mifare.close();
            }
        } catch (Exception ignored) {}

        // Zkusíme dumpnout Mifare Ultralight
        try {
            MifareUltralight ultralight = MifareUltralight.get(tag);
            if (ultralight != null && card.data == null) {
                ultralight.connect();
                byte[] dump = new byte[64 * 4]; // max 64 pages * 4 bytes
                int pages = 0;
                for (int p = 0; p < 64; p++) {
                    try {
                        byte[] pageData = ultralight.readPages(p);
                        System.arraycopy(pageData, 0, dump, p * 4, pageData.length);
                        pages += 4;
                    } catch (Exception e) {
                        break;
                    }
                }
                card.data = Arrays.copyOf(dump, pages * 4);
                card.size = pages * 4;
                ultralight.close();
            }
        } catch (Exception ignored) {}

        return card;
    }

    private String parseTextRecord(NdefRecord record) {
        try {
            byte[] payload = record.getPayload();
            String textEncoding = (payload[0] & 0x80) == 0 ? "UTF-8" : "UTF-16";
            int langCodeLen = payload[0] & 0x3F;
            return new String(payload, langCodeLen + 1, payload.length - langCodeLen - 1, textEncoding);
        } catch (Exception e) {
            return "";
        }
    }

    private String parseUriRecord(NdefRecord record) {
        try {
            byte[] payload = record.getPayload();
            String prefix = "";
            if (payload[0] >= 0 && payload[0] < URI_PREFIXES.length) {
                prefix = URI_PREFIXES[payload[0]];
            }
            return prefix + new String(payload, 1, payload.length - 1, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private static final String[] URI_PREFIXES = {
        "", "http://www.", "https://www.", "http://", "https://",
        "tel:", "mailto:", "ftp://", "ftps://", "content://"
    };
}