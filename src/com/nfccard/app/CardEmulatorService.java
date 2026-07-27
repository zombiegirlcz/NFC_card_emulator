package com.nfccard.app;

import android.nfc.cardemulation.HostApduService;
import android.os.Bundle;
import android.util.Log;

/**
 * HCE služba pro emulaci NFC karet.
 *
 * Emulace Mifare Classic 1K:
 * - SELECT AID řídí, kterou kartu emulovat
 * - APDU příkazy jsou mapovány na Mifare Classic operations
 *
 * Standardní APDU pro Mifare Classic přes ISO-DEP:
 * - 0xFF CA 00 00 00 → Get UID (vrací UID karty)
 * - 0xFF B0 00 00 10 → Read Binary (čtení bloku)
 * - 0x30 00 → Read block (Mifare Classic read)
 * - 0xA0 00 → Write block (pouze echo)
 */
public class CardEmulatorService extends HostApduService {

    private static final String TAG = "CardEmulator";
    private static final String ACTION_SELECT = "00A40400";  // SELECT AID

    // Aktuálně emulovaná karta
    private static Card currentCard = null;

    // Selektovaný AID
    private String selectedAid = "";

    /**
     * Nastaví kartu pro emulaci.
     */
    public static void setCard(Card card) {
        currentCard = card;
    }

    /**
     * Vrátí aktuálně emulovanou kartu.
     */
    public static Card getCard() {
        return currentCard;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "CardEmulatorService vytvořen");
    }

    @Override
    public void onDeactivated(int reason) {
        Log.d(TAG, "Deaktivován, důvod: " + reason);
        selectedAid = "";
    }

    @Override
    public byte[] processCommandApdu(byte[] commandApdu, Bundle extras) {
        Log.d(TAG, "APDU: " + bytesToHex(commandApdu));

        // Pokud není nastavena karta, vrátíme chybu
        if (currentCard == null) {
            Log.d(TAG, "Žádná karta k emulaci");
            return new byte[]{(byte) 0x6A, (byte) 0x82}; // File not found
        }

        String cmdHex = bytesToHex(commandApdu);

        // SELECT AID
        if (cmdHex.startsWith("00A40400")) {
            return handleSelectAid(commandApdu);
        }

        // GET UID (klonování karty)
        if (cmdHex.equals("FFCA000000") || cmdHex.equals("FFCA000001")) {
            return handleGetUid();
        }

        // Mifare Classic Read Block (0x30)
        if (commandApdu.length >= 2 && commandApdu[0] == 0x30) {
            return handleMifareRead(commandApdu);
        }

        // Read Binary (0xB0)
        if (cmdHex.startsWith("FFB0")) {
            return handleReadBinary(commandApdu);
        }

        // UPDATE BINARY / WRITE
        if (cmdHex.startsWith("FFD6") || cmdHex.startsWith("FFD")) {
            // Potvrdíme zápis
            return new byte[]{(byte) 0x90, 0x00};
        }

        // ISO-DEP echo pro testování
        if (cmdHex.startsWith("00A40400")) {
            return new byte[]{(byte) 0x90, 0x00};
        }

        // Unknown - vracíme chybu
        return new byte[]{(byte) 0x6A, (byte) 0x81};
    }

    /**
     * Zpracuje SELECT AID.
     */
    private byte[] handleSelectAid(byte[] cmd) {
        // Extrahujeme AID z APDU
        if (cmd.length > 7) {
            int aidLen = cmd[4] & 0xFF;
            if (cmd.length >= 5 + aidLen) {
                byte[] aid = new byte[aidLen];
                System.arraycopy(cmd, 5, aid, 0, aidLen);
                selectedAid = bytesToHex(aid);
                Log.d(TAG, "Selektován AID: " + selectedAid);
            }
        }
        // Successful SELECT
        return new byte[]{(byte) 0x90, 0x00};
    }

    /**
     * Vrací UID aktuálně emulované karty.
     */
    private byte[] handleGetUid() {
        if (currentCard == null || currentCard.uid == null) {
            return new byte[]{(byte) 0x6A, (byte) 0x82};
        }
        byte[] uidBytes = Card.hexToBytes(currentCard.uid);
        byte[] result = new byte[uidBytes.length + 2];
        System.arraycopy(uidBytes, 0, result, 0, uidBytes.length);
        result[result.length - 2] = (byte) 0x90;
        result[result.length - 1] = 0x00;
        return result;
    }

    /**
     * Zpracuje Mifare Classic Read command.
     */
    private byte[] handleMifareRead(byte[] cmd) {
        if (currentCard.data == null) {
            return new byte[]{(byte) 0x6A, (byte) 0x82};
        }
        int blockIndex = cmd[1] & 0xFF;
        int blockSize = 16;
        int offset = blockIndex * blockSize;

        if (offset + blockSize > currentCard.data.length) {
            return new byte[]{(byte) 0x6A, (byte) 0x83};
        }

        byte[] block = new byte[blockSize + 2];
        System.arraycopy(currentCard.data, offset, block, 0, blockSize);
        block[blockSize] = (byte) 0x90;
        block[blockSize + 1] = 0x00;
        return block;
    }

    /**
     * Zpracuje Read Binary command.
     */
    private byte[] handleReadBinary(byte[] cmd) {
        if (currentCard.data == null) {
            return new byte[]{(byte) 0x6A, (byte) 0x82};
        }
        int offset = ((cmd[2] & 0xFF) << 8) | (cmd[3] & 0xFF);
        int length = cmd[4] & 0xFF;
        if (length == 0) length = 256;

        if (offset + length > currentCard.data.length) {
            length = currentCard.data.length - offset;
        }

        byte[] result = new byte[length + 2];
        System.arraycopy(currentCard.data, offset, result, 0, length);
        result[length] = (byte) 0x90;
        result[length + 1] = 0x00;
        return result;
    }

    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02X", b));
        }
        return sb.toString();
    }
}